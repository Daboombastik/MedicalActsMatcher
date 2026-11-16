# CIM-10 рядом с CCAM

## Context
Сказали, что сопоставлять нужно с CIM-10, а не с CCAM. Но CIM-10 кодирует **диагнозы**, а CCAM кодирует **акты**: это две разные задачи, и одна другую не заменяет (в PMSI нужны обе). Договорились так:
- поддерживаем **обе** номенклатуры, выбирается в запросе;
- для CIM-10 возвращаем **основной диагноз (DP) + сопутствующие (DAS)**;
- файла CIM-10 пока нет, берём официальную **CIM-10 FR à usage PMSI от ATIH** (текстовый файл).

Хорошая новость: архитектура почти не зависит от номенклатуры (`NomenclatureEntry(code, name, embedding)`, retrievers, embeddings, DB). Под CCAM заточены всего несколько мест: regex кода в `XlsNomenclatureParser` и `LlmMatcher`, `Prompts`, путь к файлу в `AppConfig`, тексты в UI и `Handlers`, секция EVOLUTION в `DocxSectionExtractor`.

## Изменения

### 1. Модель: `Nomenclature` (новый enum, `common/model`)
`CCAM`, `CIM10`. В каждом значении:
- regex кода: CCAM `[A-Z]{4}\d{3}`; CIM-10 `[A-Z]\d{2}(\.?[0-9A-Z+]{1,2})?`. Храним коды без точки (`I251`), в ответе показываем с точкой (`I25.1`);
- промпт (из `Prompts`);
- `maxCodes`: CCAM 1, CIM-10 N (DP + DAS);
- `topK` по умолчанию: для CIM-10 больше (~30–50), потому что ищем несколько диагнозов.

### 2. Хранилище
- `NomenclatureTable`: колонка `nomenclature TEXT`, PK `(nomenclature, code)`; `findAll(Nomenclature)` в `NomenclatureDbConnector` и `SqliteNomenclatureDbConnector`.
- Существующую DB придётся пересоздать: заново прогнать ImportMain и EmbedMain. Миграцию не пишем.

### 3. Парсинг и импорт
- Новый `AtihCim10Parser implements Parser<NomenclatureEntry>`: файл ATIH с полями через `|`, кодировка ISO-8859-1. Точный формат колонок сверим, когда скачаем файл. Берём полный libellé.
- `XlsNomenclatureParser` остаётся для CCAM.
- `AppConfig`: `CCAM_FILE_PATH` (старый `ACTS_FILE_PATH` оставляем как fallback) и `CIM10_FILE_PATH`. Обновить `.env`.
- `ImportMain` и `EmbedMain` проходят по всем номенклатурам, у которых задан файл.

### 4. Matching
- `Matcher.match` теперь возвращает `List<NomenclatureEntry>` в порядке значимости (первый элемент — DP). Затрагивает `LlmMatcher`, `TokenOverlapMatcher`, `MatchingPipeline`.
- `LlmMatcher` получает `Nomenclature`: промпт и regex берёт оттуда, `parseAnswer` собирает все валидные коды из кандидатов (без дублей, точку нормализует) и обрезает до `maxCodes`.
- Промпт CIM-10 (по-французски, в стиле текущего): «expert en codage CIM-10 PMSI… diagnostic principal en premier, puis diagnostics associés significatifs, un code par ligne, ou AUCUN».
- Один пайплайн на номенклатуру: `Map<Nomenclature, MatchingPipeline>`, собирается в web `Main`.

### 5. Извлечение секций
`DocxSectionExtractor`: набор секций задаётся параметром. Для CIM-10 диагнозы чаще встречаются в `CONCLUSION` и `MOTIF D'HOSPITALISATION`, поэтому берём EVOLUTION + CONCLUSION + MOTIF.

### 6. Web
- `MatchRequest(text, nomenclature)`: `nomenclature` необязателен, по умолчанию `CCAM` (старые клиенты продолжают работать).
- `MatchResponse(nomenclature, codes: [{code, name}])`, первый код — DP для CIM-10. Пустой список → 404 с сообщением про нужную номенклатуру.
- health: `entries` по каждой номенклатуре.
- UI (`index.html`, `app.js`): переключатель CCAM / CIM-10, вывод списка, DP помечен.

## Риски
- Один запрос в retriever может не поднять кандидатов для второстепенных диагнозов. Начинаем с большего `topK`; если не хватит, следующий шаг — делать retrieval по каждому предложению.
- В CIM-10 ~40k кодов против ~8k в CCAM: эмбеддинги считаются дольше, а поиск полным перебором (как сейчас) медленнее. Пока терпимо.

## Тесты
Обновить `LlmMatcherTest` (несколько кодов, нормализация точки, обрезка по maxCodes), `MatchingPipelineTest`, `AppConfigTest`, `SqliteNomenclatureDbConnectorTest` (фильтр по номенклатуре). Добавить `AtihCim10ParserTest` на маленьком фикстурном файле.

## Verification
1. `mvn test`.
2. Скачать CIM-10 ATIH в `resources/cim10/`, прописать `CIM10_FILE_PATH`, затем `source .env` → ImportMain → EmbedMain.
3. Запустить web, отправить `sample.txt`:
   - `nomenclature: CCAM` → код ангиопластики со стентом (DDAF…);
   - `nomenclature: CIM10` → DP `I25.1` (возможно, ещё DAS).
4. Проверить переключатель в UI.

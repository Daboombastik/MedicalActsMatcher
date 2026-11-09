# MedicalActsMatcher: веб-интерфейс и запуск через Docker

## Контекст

Сейчас приложение — три CLI-`main` (`ImportMain`, `EmbedMain`, matcher `Main`), SQLite-файл `ressources/acts/DB_FILE` (34 МБ, не в git) и локальная Ollama. Чтобы им мог пользоваться кто-то ещё, нужны:
1. **Фронт:** страница, куда вставляют текст или загружают `.docx` и получают код CCAM с кандидатами.
2. **Docker:** запуск на чужой машине одной командой, без ручной установки Java, Ollama и моделей.

Рефакторинг findBy/update/delete отложен. Ваша незакоммиченная правка `SqliteDbConnector.java` в эту задачу не входит: перед началом её стоит закоммитить или убрать в stash.

**Формат работы** (проект учебный): код пишете вы, шаг за шагом. Я объясняю, отвечаю на вопросы и после каждого шага проверяю `git diff`, прогоняю тесты и запуск.

**Решения, принятые с вами:**
- HTTP-сервер — **Javalin** (в `~/.m2` уже есть 7.2.2).
- Фронт — **чистые HTML + JS**, их отдаёт тот же сервер.
- Ollama — **отдельный контейнер в compose**.
- База — **готовый `DB_FILE` вшивается в образ**.

## Целевая структура

```
web/                                    новый Maven-модуль, зависит от matcher и parser
  pom.xml                               javalin, slf4j-simple, shade-plugin → fat jar
  src/main/java/com/medicaltools/web/
    WebMain.java                        AppConfig → Providers → MatchingPipeline (один раз при старте) → Javalin
    MatchController.java                обработчики /api/*
    dto/ MatchRequest, MatchResponse, CandidateDto   records для JSON
  src/main/resources/public/
    index.html, app.js, style.css       статика, Javalin отдаёт её с classpath
Dockerfile                              multi-stage: maven+JDK 21 → сборка, JRE 21 → запуск
.dockerignore                           target/, .idea/, .git/, .env
docker-compose.yml                      ollama + ollama-pull (one-shot) + app
README.md                               как запустить
```

### HTTP API (контракт)

| Метод | Путь | Вход | Выход |
|---|---|---|---|
| GET | `/api/health` | — | `{"status":"ok","entries":8261}` |
| POST | `/api/match` | JSON `{"text":"..."}` | `MatchResponse` |
| POST | `/api/match/docx` | multipart, поле `file` | `MatchResponse` (из секции EVOLUTION) |

`MatchResponse`: `{"match": {"code","name"} | null, "candidates": [{"code","name","score"}]}`.

Ошибки: пустой текст → 400; в `.docx` нет секции EVOLUTION → 422; Ollama недоступна (`ConnectorException`) → 503 с сообщением. Сообщение показывается на странице.

## Шаги (вы пишете, я проверяю после каждого)

### 1. Кандидаты со скором
Сейчас `EmbeddingRetriever` печатает score в `System.out` через `peek`, а возвращает записи без него. Для API score нужен в ответе.
- Добавить `record ScoredEntry(NomenclatureEntry entry, double score)` в `matcher`.
- `CandidateRetriever.retrieve` возвращает `List<ScoredEntry>`. `TokenOverlapRetriever` отдаёт свой overlap как score.
- `MatchingPipeline.match` возвращает результат с найденной записью и кандидатами, например `record MatchResult(Optional<NomenclatureEntry> match, List<ScoredEntry> candidates)`.
- Поправить существующие тесты matcher'а. CLI `Main` печатает кандидатов сам, вместо `peek`.

**Проверка:** `mvn verify` зелёный, CLI `Main` выводит то же, что раньше.

### 2. Модуль `web` и сервер
- Добавить `<module>web</module>` в корневой `pom.xml`, версию Javalin — в `dependencyManagement`.
- `WebMain`: при старте один раз загрузить `findWithEmbedding()` и собрать pipeline. Около 25 МБ векторов в памяти — нормально. Pipeline без состояния, его можно безопасно вызывать из нескольких запросов сразу.
- Порт берётся из `AppConfig.port()` (`PORT`, по умолчанию 8080), по образцу остальных методов.
- Сначала сделать только `/api/health` и `/api/match`. Проверка: `curl -X POST localhost:8080/api/match -H 'Content-Type: application/json' -d @...`.

**Подумать:** куда девать JSON-маппинг. У Javalin свой Jackson-маппер, отдельный от `ObjectMapper` в `OllamaClient`, и это нормально: у каждого слоя свой.

### 3. Загрузка `.docx`
- `/api/match/docx` получает файл через `ctx.uploadedFile("file")`.
- `DocxSectionExtractor.extractEvolutionSection` сейчас принимает `Path`. Решить: сохранить загрузку во временный файл или добавить перегрузку от `InputStream`. Перегрузка чище, и `XWPFDocument` принимает поток.

### 4. Фронт
Страница `index.html` и `app.js`, без фреймворков:
- textarea, кнопка «Найти» и альтернативный выбор `.docx`;
- `fetch` → вывести найденный код крупно, ниже таблицу кандидатов `score | code | name`, совпавшую строку подсветить;
- пока идёт запрос, показывать состояние загрузки: LLM на CPU может отвечать десятки секунд;
- ошибки API выводить текстом на странице.

Для статики в Javalin: `staticFiles` с `Location.CLASSPATH` и каталогом `/public`. Точный синтаксис для версии 7 посмотрите в документации.

> **Решения от 2026-11-08:** вариант (а) — образ собираете вы, публикуете в registry, `DB_FILE` вшит в образ. Dockerfile и shade пишете вы, я ревьюю.
> **Порядок:** shade → таймауты `OllamaClient` → Dockerfile + `docker run` с Ollama на хосте → compose → buildx amd64 + публикация → README.

### 5. Fat jar
`maven-shade-plugin` в `web/pom.xml` (в `~/.m2` уже есть), `mainClass=com.medicaltools.web.Main`. Проверка: `java -jar web/target/web-1.0.0.jar` поднимает сайт локально, с Ollama на хосте.
- **`ServicesResourceTransformer`** обязателен: Jetty находит компоненты через `META-INF/services`, без transformer'а файлы из разных jar'ов перезаписывают друг друга. Jar соберётся, но при запуске упадёт.
- **`ManifestResourceTransformer`** с `mainClass`. Тогда настройка `mainClass` в `maven-jar-plugin` не нужна.
- **Исключить подписи** `META-INF/*.SF`, `*.DSA`, `*.RSA`, иначе будет `SecurityException: Invalid signature file digest`.

### 5a. Таймауты `OllamaClient`
Сейчас `HttpClient.newHttpClient()` создаётся без таймаутов: если Ollama зависнет, поток сервера ждёт бесконечно. Нужны `connectTimeout` и `HttpRequest.timeout(...)`, значение — из `AppConfig`, например `OLLAMA_TIMEOUT_SECONDS`, по умолчанию около 120. Таймаут должен давать `ConnectorException`, то есть 503 с понятным текстом. Первый запрос после старта медленный: Ollama загружает модель. `OLLAMA_KEEP_ALIVE` держит её в памяти дольше пяти минут по умолчанию.

### 6. Dockerfile
- Stage `build`: `maven:3.9-eclipse-temurin-21`. ~~`mvn dependency:go-offline`~~: в многомодульном проекте он пытается скачать ваши `common` и `matcher` из Maven Central и падает. Вместо него cache mount BuildKit: `RUN --mount=type=cache,target=/root/.m2 mvn -pl web -am package -DskipTests`. Зависимости скачаются один раз и переживут пересборку.
- Stage `run`: `eclipse-temurin:21-jre`. Скопировать jar и `ressources/acts/DB_FILE`, задать `ENV DB_FILE_PATH=/app/DB_FILE`, `EXPOSE`, запуск `java -jar`.
  - **Порт:** выбрать одно значение. `SERVER_PORT` по умолчанию 7070, а план писался под 8080.
  - **Пользователь без root:** `USER`. `DB_FILE` должен принадлежать ему, потому что SQLite открывает файл на запись.
  - **`HEALTHCHECK`** по `/api/health`: сначала проверить, есть ли `curl` в образе `eclipse-temurin:21-jre`.
- `.dockerignore`: `target/`, `.git/`, `.idea/`, `.env` (там ваши локальные пути с кавычками). **`DB_FILE` не игнорировать**: он нужен в контексте сборки, хотя исключён из git.
- Javalin слушает на всех интерфейсах (`*:PORT`, проверено через `lsof`), поэтому в контейнере доступен снаружи. Строка `localhost` в логе ни на что не влияет.

### 7. docker-compose.yml
- **`ollama`:** образ `ollama/ollama`, volume `ollama-models:/root/.ollama`, healthcheck `ollama list`.
- **`ollama-pull`:** тот же образ, `OLLAMA_HOST=ollama:11434`, команда `ollama pull ${EMBED_MODEL} && ollama pull ${CHAT_MODEL}`, `depends_on: ollama (service_healthy)`. Модели скачиваются один раз в volume, около 2,5 ГБ. Имена моделей берутся из тех же переменных, что получает `app`: этап 2 может заменить phi4-mini на qwen3:4b.
- **`app`:** `build: .`, порт `8080:8080`, `OLLAMA_BASE_URL=http://ollama:11434`, `depends_on: ollama-pull (service_completed_successfully)`.
- **Mac с быстрой локальной Ollama:** вариант `OLLAMA_BASE_URL=http://host.docker.internal:11434 docker compose up app --no-deps` описать в README.

**Важно:** эмбеддинги в `DB_FILE` посчитаны моделью `nomic-embed-text`. В контейнере `EMBED_MODEL` должен быть тем же, иначе векторы несравнимы.

**GPU:** Docker на macOS не даёт контейнерам доступа к GPU (Metal), поэтому Ollama в compose на Mac работает только на CPU и заметно медленнее. Варианты:
- **Mac:** `app` в Docker, Ollama на хосте (`host.docker.internal`, см. выше).
- **Linux с NVIDIA:** `deploy.resources.reservations.devices` в сервисе `ollama` плюс NVIDIA Container Toolkit.
- **Без GPU:** работает, но медленно. В README написать, сколько ждать.

### 8. Передача на другие машины
Образ вшивает `DB_FILE`, поэтому собирают его у вас, а другим передают готовый образ.
- **Архитектура:** у вас Apple Silicon (arm64), у других чаще amd64. Собирать нужно `docker buildx build --platform linux/amd64,linux/arm64 -t <user>/medical-acts-matcher:1.0 --push .`. sqlite-jdbc содержит native-библиотеки для обеих архитектур.
- **Способ передачи:** Docker Hub или GHCR (тогда в compose вместо `build: .` пишется `image:`), либо `docker save | gzip` и файл.
- **README:** требования (Docker, ~4 ГБ на диске), `docker compose up`, адрес `http://localhost:8080`, предупреждение про долгий первый запуск.

## Проверка в конце

1. `mvn clean verify` — все тесты зелёные, включая обновлённые тесты matcher'а.
2. Локально: `java -jar web/target/web-1.0.0.jar` + локальная Ollama. На странице вставить текст из `ressources/acts/document` — тот же итоговый код, что у CLI `Main`. Загрузка `.docx` работает.
3. Docker с нуля: `docker compose down -v && docker compose up --build` → модели скачались → `curl localhost:8080/api/health` возвращает `entries: 8261` → страница выдаёт тот же результат.
4. Ошибки: остановить контейнер `ollama` → страница показывает понятную ошибку 503, а не зависает.
5. Образ для amd64: `docker buildx build --platform linux/amd64 ...` собирается. Запуск под эмуляцией работает медленно, но работает.

---

# Этап 2: качество сопоставления и выбор врача (2026-11-08)

## Что показал эксперимент

Документ `sample.txt`: реканализация хронической окклюзии правой коронарной артерии со стентом, доступ через лучевые артерии. Верный код — **DDPF002** (*Recanalisation d'artère coronaire avec pose d'endoprothèse, par voie artérielle transcutanée*). Pipeline выдавал DDMA020 и DDMA008, то есть коды шунтирования через торакотомию.

**1. Embeddings (`nomic-embed-text`).** DDPF002 на 4-м месте из 8261, в топ-30 для LLM он попадает. Но scores почти не различаются: 0,72 у первого места против 0,67 у девятого. Ангиопластика, шунтирование и коронарография для англоязычной модели почти одно и то же.
   - Префиксы `search_query: ` / `search_document: `, которые требует `nomic-embed-text`, ничего не дали: DDPF002 по-прежнему 4-й (скрипт `exp.py`).
   - Обрезки контекста нет: промпт с 30 кандидатами занимает ~1450 токенов при контексте phi4-mini 4096.

**2. LLM — главная точка отказа.** Те же 9 кандидатов, `temperature: 0` (скрипт `llm.py`):

| Модель | Текущий промпт | Анализ + JSON со списком кодов |
|---|---|---|
| phi4-mini (3.8B) | DDQH013 ✗ | AUCUN ✗ |
| qwen3:4b | 104 с, рассуждает вместо ответа | **DDPF002 ✓**, 4,5 с |
| qwen2.5-coder:7b | **DDPF002 ✓**, 15 с | DDAA002 ✗ |

Во втором промпте модель сначала называет *geste* и *voie d'abord*: именно ими DDPF002 отличается от DDMA008. Кроме того, ответ ограничен JSON-схемой Ollama (`format`), где `code` — это `enum` из кодов кандидатов. Модель физически не может выдумать код.

**Оговорка:** это один документ. Результаты разных моделей противоречат друг другу, поэтому выводы делать только на тестовом наборе (шаг B).

**Заметка:** у CLI на этом документе score лучшего кандидата 0,804, у `sample.txt` — 0,721. Похоже, CLI (`DocxSectionExtractor`) и веб подают в pipeline разный текст. Нужно сравнить.

## Новые требования

1. **В документе может быть несколько разных актов.** Например, коронарография и ангиопластика со стентом. Один код на документ — неверная модель данных.
2. **Окончательный выбор делает врач.** Анализ LLM может ошибаться. Система **предлагает** ранжированных кандидатов, врач подтверждает или выбирает другой код. LLM из «судьи» превращается в «советчика».

## Что из этого следует

### Pipeline: сначала разделить акты, потом искать
Сейчас один embedding на весь текст усредняет все акты: ищется «нечто среднее» между коронарографией и стентированием.
1. **Извлечение актов (LLM).** По тексту получить список выполненных актов в виде коротких фраз: *geste* + *localisation* + *voie d'abord*. JSON-схема: `{"actes":[{"description","geste","voie"}]}`.
2. **Поиск по каждому акту.** Embedding считается от описания акта, а не от всего текста, и даёт топ-K кандидатов на каждый акт.
3. **Ранжирование по каждому акту (LLM, по желанию).** Предложить лучший код, но вернуть **всех** кандидатов со score, без отсечения.

Если извлечение актов ошиблось, врач должен увидеть исходный текст и иметь возможность добавить акт вручную.

### Новый контракт API
```json
{
  "acts": [
    {
      "description": "angioplastie avec stent de la coronaire droite, voie radiale",
      "suggested": "DDPF002",
      "candidates": [{"code": "DDPF002", "name": "...", "score": 0.78}, ...]
    }
  ]
}
```
- 404 «не найдено» уходит: пустой список `acts` → 200.
- Позже: `POST /api/selections`, куда записывается выбор врача (текст или его хэш, предложенный код, выбранный код).

### Фронт
- На каждый акт своя карточка: описание и список кандидатов (radio), `suggested` выбран заранее и помечен «suggéré».
- Врач может снять акт, выбрать другой код или найти код вручную по названию (`GET /api/nomenclature?q=...`).
- Итог: список выбранных кодов, кнопка «Copier».

### Выбор врача = тестовый набор
Каждое подтверждение врача — это размеченный пример: текст → верные коды. Так тестовый набор копится сам. Но это **медицинские данные** (RGPD, во Франции для хранения — требования HDS). Хранить только с согласия и обезличенно, либо только коды и хэш текста.

## Шаги этапа 2

- **A.** Шаг 1 этапа 1 (`ScoredEntry`, `MatchResult`). Без scores ничего дальше не сделать.
- **B.** Тестовый набор: 15–30 документов с верными кодами (несколько кодов на документ) плюс `EvalMain`. Метрики:
  - **recall@K** retriever'а — какая доля верных кодов попала в кандидаты;
  - **precision / recall** итогового списка кодов.

  Это база для всех остальных решений.
- **C.** Промпт с анализом + `format` с `enum` в `OllamaLlmConnector` (JSON-схема — параметр метода, в интерфейсе `LlmConnector` она без типов Ollama). Сравнить phi4-mini, qwen3:4b и qwen2.5-coder:7b на наборе B.
- **D.** Pipeline с несколькими актами (извлечение → поиск → ранжирование), новый контракт API.
- **E.** Фронт под выбор врача.
- **F.** По результатам B, при низком recall@K: мультиязычные embeddings (`bge-m3` или `nomic-embed-text-v2-moe`). Это значит перезапустить `EmbedMain` и поменять `EMBED_MODEL` в Docker.

**Порядок относительно Docker** (решить): контракт API меняется в шаге D. Если сначала сделать Docker с текущим контрактом, это не страшно: образ просто пересобирается. Фронт же лучше не доводить до блеска до шага D.

## Скрипты эксперимента

Python 3, только стандартная библиотека. Нужна запущенная Ollama с моделями. Запуск из корня проекта:
```bash
python3 exp.py ressources/acts/DB_FILE sample.txt   # embeddings: с префиксами и без
python3 llm.py ressources/acts/DB_FILE sample.txt   # модели × промпты
```
Кандидаты в обоих скриптах — 9 кодов из вывода `EmbeddingRetriever`. Их названия берутся из `DB_FILE`.

### exp.py — влияние префиксов nomic-embed-text на ранжирование
Скрипт считает embedding запроса и названий 9 кандидатов **заново**, поэтому сравнивает варианты честно, на одинаковых данных. Векторы из `DB_FILE` посчитаны без префиксов и для этого сравнения не годятся.
```python
import json, urllib.request, sys, math
codes = ["DDAA002","DDQH013","DDQH015","DDPF002","DDQH011","DDQH014","DDMA008","DDMA033","DDQH010"]
import sqlite3
db = sqlite3.connect(sys.argv[1]); text = open(sys.argv[2], encoding="utf-8").read()
names = {c: db.execute("select name from nomenclature where code=?", (c,)).fetchone()[0] for c in codes}
def emb(inputs):
    req = urllib.request.Request("http://localhost:11434/api/embed", json.dumps({"model":"nomic-embed-text","input":inputs}).encode(), {"Content-Type":"application/json"})
    return json.load(urllib.request.urlopen(req))["embeddings"]
def cos(a,b): return sum(x*y for x,y in zip(a,b))/math.sqrt(sum(x*x for x in a)*sum(y*y for y in b))
for label, qp, dp in [("без префиксов (как сейчас)", "", ""), ("search_query / search_document", "search_query: ", "search_document: ")]:
    vecs = emb([qp+text] + [dp+names[c] for c in codes])
    q, docs = vecs[0], vecs[1:]
    ranked = sorted(zip(codes, (cos(q,d) for d in docs)), key=lambda t: -t[1])
    print(f"== {label}"); [print(f"  {s:.3f} {c}{'  <-- верный' if c=='DDPF002' else ''}") for c,s in ranked]
```

### llm.py — модели × промпты на одном наборе кандидатов
- **Промпт `CURRENT`** — копия `Prompts.DEFAULT`.
- **Промпт `REASON`** — сначала *geste* и *voie*, потом код.
- **`schema`** — JSON-схема для параметра Ollama `format`: `code` ограничен `enum` из кандидатов плюс `AUCUN`.
- **qwen3** без `format` уходит в долгие рассуждения: параметр `think: false` не помог.
```python
import json, urllib.request, sys, sqlite3, time
codes = ["DDAA002","DDQH013","DDQH015","DDPF002","DDQH011","DDQH014","DDMA008","DDMA033","DDQH010"]
db = sqlite3.connect(sys.argv[1]); text = open(sys.argv[2], encoding="utf-8").read()
cands = "\n".join(f"{c}|{db.execute('select name from nomenclature where code=?',(c,)).fetchone()[0]}" for c in codes)
BASE = f"""Tu es un expert en codification médicale CCAM.

Voici la section clinique d'un compte rendu médical :
<texte>
{text}
</texte>

Voici une liste de candidats de la nomenclature CCAM :
<candidats>
{cands}
</candidats>
"""
CURRENT = BASE + """
Réponds UNIQUEMENT avec le code CCAM (format: 4 lettres majuscules + 3 chiffres, ex: DDPF002)
qui correspond le mieux à l'acte décrit dans le texte.
Si aucun candidat ne correspond, réponds AUCUN.
Aucune explication. Uniquement le code."""
REASON = BASE + """
Analyse d'abord le texte : quel geste principal a été réalisé, et par quelle voie d'abord
(voie artérielle transcutanée / percutanée, ou chirurgie par thoracotomie) ?
Élimine les candidats dont le geste ou la voie d'abord ne correspondent pas.
Réponds en JSON : {"geste": "...", "voie": "...", "code": "<code CCAM ou AUCUN>"}"""
schema = {"type":"object","properties":{"geste":{"type":"string"},"voie":{"type":"string"},"code":{"type":"string","enum":codes+["AUCUN"]}},"required":["geste","voie","code"]}
def chat(model, prompt, fmt=None):
    body = {"model":model,"stream":False,"options":{"temperature":0},"messages":[{"role":"user","content":prompt}]}
    if model.startswith("qwen3"): body["think"] = False
    if fmt: body["format"] = fmt
    t=time.time(); r = json.load(urllib.request.urlopen(urllib.request.Request("http://localhost:11434/api/chat", json.dumps(body).encode(), {"Content-Type":"application/json"})))
    return r["message"]["content"].strip().replace("\n"," ")[:230], time.time()-t
for model in ["phi4-mini","qwen3:4b","qwen2.5-coder:7b"]:
    for name, prompt, fmt in [("текущий промпт", CURRENT, None), ("анализ + JSON enum", REASON, schema)]:
        out, s = chat(model, prompt, fmt); print(f"{model:18} | {name:20} | {s:5.1f}s | {out}")
```

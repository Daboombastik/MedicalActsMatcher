'use strict';

// LLM на CPU может думать долго, но не бесконечно
const TIMEOUT_MS = 180_000;

const form = document.getElementById('match-form');
const textArea = document.getElementById('text');
const submitButton = document.getElementById('submit');
const cancelButton = document.getElementById('cancel');
const statusEl = document.getElementById('status');
const errorEl = document.getElementById('error');
const notFoundEl = document.getElementById('not-found');
const resultEl = document.getElementById('result');
const codesEl = document.getElementById('result-codes');
const selectedEl = document.getElementById('selected-codes');
const copyButton = document.getElementById('copy');
const hintEl = document.getElementById('result-hint');
const placeholderEl = document.getElementById('placeholder');

const NOMENCLATURE_LABELS = {CCAM: 'CCAM', CIM10: 'CIM-10'};

let controller = null;   // AbortController текущего запроса
let timer = null;        // setInterval секундомера

form.addEventListener('submit', async (event) => {
    event.preventDefault();   // иначе браузер перезагрузит страницу
    const text = textArea.value.trim();
    if (!text) {
        showError('Le texte est vide.');
        return;
    }
    const nomenclature = form.elements.nomenclature.value;
    await match(text, nomenclature);
});

// Ctrl+Enter / ⌘+Enter — отправка без мыши
textArea.addEventListener('keydown', (event) => {
    if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
        form.requestSubmit();
    }
});

cancelButton.addEventListener('click', () => controller?.abort('cancelled'));

async function match(text, nomenclature) {
    clearOutput();
    setLoading(true);
    controller = new AbortController();
    const timeout = setTimeout(() => controller.abort('timeout'), TIMEOUT_MS);
    try {
        const res = await fetch('/api/match', {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({text, nomenclature}),   // \n, кавычки и пр. экранирует сам
            signal: controller.signal,
        });

        // fetch НЕ бросает исключение на 4xx/5xx — статус проверяем сами
        if (res.ok) {
            showResult(await res.json());
        } else if (res.status === 404) {
            // «не найдено» — не ошибка
            notFoundEl.textContent = `Aucun code ${NOMENCLATURE_LABELS[nomenclature]} correspondant trouvé.`;
            notFoundEl.hidden = false;
        } else {
            showError(await errorMessage(res));
        }
    } catch (e) {
        // сюда попадаем только при сетевой ошибке или отмене
        if (controller.signal.aborted) {
            showError(controller.signal.reason === 'timeout'
                ? `Pas de réponse après ${TIMEOUT_MS / 1000} s.`
                : 'Requête annulée.');
        } else {
            showError('Le serveur ne répond pas. Est-il démarré ?');
        }
    } finally {
        clearTimeout(timeout);
        controller = null;
        setLoading(false);
    }
}

// ApiError.failure (ConnectorFailure на сервере) → текст для врача. Английский message остаётся для логов
const FAILURE_MESSAGES = {
    CONNECTION_TIMEOUT: "Le service d'IA ne répond pas (connexion impossible dans le délai imparti).",
    REQUEST_TIMEOUT: "Le modèle n'a pas répondu à temps. Réessayez, ou raccourcissez le texte.",
    NOT_REACHABLE: "Le service d'IA est injoignable. Est-il démarré ?",
    HTTP_ERROR: "Le service d'IA a renvoyé une erreur.",
    INVALID_RESPONSE: "Réponse inattendue du service d'IA.",
    INTERRUPTED: 'La requête a été interrompue.',
    FAILED: 'Un service interne a échoué. Réessayez plus tard.',
};

// тело ошибки — наш ApiError {"status","error","message","failure"?}, но за прокси может прийти и HTML
async function errorMessage(res) {
    try {
        const body = await res.json();
        // неизвестный код (сервер новее фронта) — показываем исходное сообщение
        return FAILURE_MESSAGES[body.failure] || body.message || `${res.status} ${res.statusText}`;
    } catch {
        return `${res.status} ${res.statusText}`;
    }
}

// ответ {"nomenclature", "findings": [{"problem", "codes": [{"code","name"}]}], "codes"}:
// проблема из текста и кандидаты к ней — выбирает врач, отмечая галочками. problem == null — без заголовка (CCAM).
// Данные с сервера вставляем только через textContent, не innerHTML — защита от XSS
function showResult(data) {
    codesEl.replaceChildren(...data.findings.map(finding => {
        const group = document.createElement('li');
        if (finding.problem) {
            const problem = document.createElement('div');
            problem.className = 'problem';
            problem.textContent = finding.problem;
            group.append(problem);
        }
        const list = document.createElement('ul');
        list.className = 'group-codes';
        list.append(...groupByLetter(finding.codes).map(item => {
            const li = document.createElement('li');
            const label = document.createElement('label');
            const box = document.createElement('input');
            box.type = 'checkbox';
            box.value = item.code;
            box.addEventListener('change', () => syncCode(item.code, box.checked));
            const code = document.createElement('span');
            code.className = 'code';
            code.textContent = item.code;
            const name = document.createElement('span');
            name.className = 'name';
            name.textContent = item.name;
            label.append(box, code, name);
            li.append(label);
            return li;
        }));
        group.append(list);
        return group;
    }));
    hintEl.hidden = data.nomenclature !== 'CIM10';   // CCAM: один код, выбирать не из чего
    updateSelection();
    resultEl.hidden = false;
}

// коды с одной буквой (одна глава CIM-10) — рядом: группы по лучшему коду группы, внутри — по вероятности.
// Сервер отдаёт коды по вероятности: S00.8, T90.0, S09.1 → S00.8, S09.1, T90.0
function groupByLetter(codes) {
    const groups = new Map();
    for (const item of codes) {
        const letter = item.code.charAt(0);
        if (!groups.has(letter)) groups.set(letter, []);
        groups.get(letter).push(item);
    }
    return [...groups.values()].flat();
}

// один код может стоять у двух проблем: отмечаем/снимаем его везде сразу
function syncCode(code, checked) {
    codesEl.querySelectorAll('input[type=checkbox]').forEach(box => {
        if (box.value === code) box.checked = checked;
    });
    updateSelection();
}

// выбранные коды без повторов, в порядке списка
function selectedCodes() {
    const codes = [...codesEl.querySelectorAll('input[type=checkbox]:checked')].map(box => box.value);
    return [...new Set(codes)];
}

function updateSelection() {
    const codes = selectedCodes();
    selectedEl.textContent = codes.length ? codes.join(', ') : '—';
    copyButton.disabled = codes.length === 0;
}

copyButton.addEventListener('click', async () => {
    try {
        await navigator.clipboard.writeText(selectedCodes().join(', '));
        copyButton.textContent = 'Copié';
        setTimeout(() => { copyButton.textContent = 'Copier'; }, 1500);
    } catch {
        // буфер обмена недоступен (не https и не localhost) — строку можно выделить вручную
        copyButton.textContent = 'Copie impossible';
    }
});

function showError(message) {
    errorEl.textContent = message;
    errorEl.hidden = false;
}

function clearOutput() {
    placeholderEl.hidden = true;
    errorEl.hidden = true;
    notFoundEl.hidden = true;
    resultEl.hidden = true;
}

function setLoading(loading) {
    submitButton.disabled = loading;   // защита от двойной отправки
    cancelButton.hidden = !loading;
    clearInterval(timer);
    if (loading) {
        const started = Date.now();
        const tick = () => {
            statusEl.textContent = `Recherche… ${Math.floor((Date.now() - started) / 1000)} s`;
        };
        tick();
        timer = setInterval(tick, 1000);
    } else {
        statusEl.textContent = '';
    }
}

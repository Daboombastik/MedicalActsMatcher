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
const layoutEl = document.querySelector('.layout');
const problemsPanel = document.getElementById('problems-panel');
const problemsArea = document.getElementById('problems');
const searchButton = document.getElementById('search');

const NOMENCLATURE_LABELS = {CCAM: 'CCAM', CIM10: 'CIM-10'};

let controller = null;   // AbortController текущего запроса
let timer = null;        // setInterval секундомера
let proposed = [];       // CIM-10: проблемы, как их предложила программа, — сервер сравнит с правкой врача

// CIM-10 — в два шага, со средней колонкой проблем; CCAM — один шаг, колонки нет
function isCim10() {
    return form.elements.nomenclature.value === 'CIM10';
}

function updateLayout() {
    problemsPanel.hidden = !isCim10();
    layoutEl.classList.toggle('three', isCim10());
}
form.querySelectorAll('input[name=nomenclature]').forEach(r => r.addEventListener('change', updateLayout));
updateLayout();   // браузер мог запомнить выбор CIM-10 после перезагрузки

form.addEventListener('submit', async (event) => {
    event.preventDefault();   // иначе браузер перезагрузит страницу
    const text = textArea.value.trim();
    if (!text) {
        showError('Le texte est vide.');
        return;
    }
    if (isCim10()) {
        await analyze(text);
    } else {
        await match(text, form.elements.nomenclature.value);
    }
});

searchButton.addEventListener('click', () => searchCodes());

// Ctrl+Enter / ⌘+Enter в поле проблем — поиск кодов
problemsArea.addEventListener('keydown', (event) => {
    if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
        event.preventDefault();
        searchCodes();
    }
});

function problemLines() {
    return problemsArea.value.split('\n').map(l => l.trim()).filter(l => l);
}

// шаг 1: текст → проблемы (LLM, долго), затем сразу шаг 2
async function analyze(text) {
    const data = await call('/api/cim10/problems', {text}, 'Analyse…');
    if (!data) return;
    proposed = data.problems;
    problemsArea.value = proposed.join('\n');
    if (proposed.length === 0) {
        notFoundEl.textContent = "Aucun problème trouvé dans le texte. Vous pouvez les écrire dans la colonne « Problèmes ».";
        notFoundEl.hidden = false;
        problemsArea.focus();
        return;
    }
    await searchCodes();
}

// шаг 2: строки проблем → коды (без LLM, быстро). Врач поправил строки — нажимает ещё раз
async function searchCodes() {
    const problems = problemLines();
    if (problems.length === 0) {
        clearOutput();
        showError('Aucun problème à rechercher : écrivez au moins une ligne.');
        return;
    }
    const data = await call('/api/cim10/search', {problems, proposed}, 'Recherche…', 'CIM10');
    // правка уже в журнале: при следующем поиске сравниваем с этим вариантом, а не пишем ту же пару снова
    proposed = problems;
    if (data) showResult(data);
}

// общий POST с секундомером, отменой и разбором ошибок; null — ошибка уже показана
async function call(url, body, label, nomenclature) {
    clearOutput();
    setLoading(true, label);
    controller = new AbortController();
    const timeout = setTimeout(() => controller.abort('timeout'), TIMEOUT_MS);
    try {
        const res = await fetch(url, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(body),
            signal: controller.signal,
        });
        if (res.ok) return await res.json();
        if (res.status === 404 && nomenclature) {
            notFoundEl.textContent = `Aucun code ${NOMENCLATURE_LABELS[nomenclature]} correspondant trouvé.`;
            notFoundEl.hidden = false;
        } else {
            showError(await errorMessage(res));
        }
    } catch (e) {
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
    return null;
}

// Ctrl+Enter / ⌘+Enter — отправка без мыши
textArea.addEventListener('keydown', (event) => {
    if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
        form.requestSubmit();
    }
});

cancelButton.addEventListener('click', () => controller?.abort('cancelled'));

// CCAM (и старый способ для CIM-10): всё за один запрос
async function match(text, nomenclature) {
    const data = await call('/api/match', {text, nomenclature}, 'Recherche…', nomenclature);
    if (data) showResult(data);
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

function setLoading(loading, label = 'Recherche…') {
    submitButton.disabled = loading;   // защита от двойной отправки
    searchButton.disabled = loading;
    cancelButton.hidden = !loading;
    clearInterval(timer);
    if (loading) {
        const started = Date.now();
        const tick = () => {
            statusEl.textContent = `${label} ${Math.floor((Date.now() - started) / 1000)} s`;
        };
        tick();
        timer = setInterval(tick, 1000);
    } else {
        statusEl.textContent = '';
    }
}

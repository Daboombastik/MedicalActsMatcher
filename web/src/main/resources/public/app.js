'use strict';

// LLM на CPU может думать долго, но не бесконечно
const TIMEOUT_MS = 180_000;
// те же пределы, что на сервере (Handlers.MAX_TEXT_LENGTH, MAX_PROBLEM_LENGTH)
const MAX_TEXT_LENGTH = 20_000;
const MAX_PROBLEM_LENGTH = 300;
// сколько кодов проблемы видно сразу; остальные — по «+ N autres»
const SHOWN_CODES = 4;

const form = document.getElementById('match-form');
const textArea = document.getElementById('text');
const backdropEl = document.getElementById('text-backdrop');
const submitButton = document.getElementById('submit');
const cancelButton = document.getElementById('cancel');
const statusEl = document.getElementById('status');
const errorEl = document.getElementById('error');
const notFoundEl = document.getElementById('not-found');
const truncatedEl = document.getElementById('truncated');
const placeholderEl = document.getElementById('placeholder');
const layoutEl = document.querySelector('.layout');
const resultEl = document.getElementById('result');
const hintEl = document.getElementById('result-hint');
const rowsHeadEl = document.getElementById('rows-head');
const rowsEl = document.getElementById('rows');
const addButton = document.getElementById('add-problem');
const chipsEl = document.getElementById('selected-codes');
const copyButton = document.getElementById('copy');

const NOMENCLATURE_LABELS = {CCAM: 'CCAM', CIM10: 'CIM-10'};

let controller = null;   // AbortController анализа текста
let timer = null;        // setInterval секундомера
let current = null;      // номенклатура показанного результата
let analyzed = null;     // текст, к которому относятся позиции фраз (start/end); поменяли текст — подсветки нет
let focusedRow = null;   // строка, чьё поле сейчас правят: её фраза подсвечена, пока мышь не над другой строкой
// строки результата: {problem, source, start, end, searched, codes, expanded, error, el}.
// problem — текст в поле; searched — по какому тексту искали в последний раз (сервер сравнит его с правкой врача
// и запишет в журнал); codes: null — идёт поиск, [] — ничего не нашлось
let rows = [];
const selected = new Map();   // код → название, в порядке выбора
const categoryNames = {};     // "S00" → название категории; копится из ответов сервера

// ---------- раскладка ----------

function isCim10() {
    return form.elements.nomenclature.value === 'CIM10';
}

function updateLayout() {
    layoutEl.classList.toggle('cim10', isCim10());
}
form.querySelectorAll('input[name=nomenclature]').forEach(r => r.addEventListener('change', updateLayout));
updateLayout();   // браузер мог запомнить выбор CIM-10 после перезагрузки

// ---------- анализ текста ----------

form.addEventListener('submit', async (event) => {
    event.preventDefault();   // иначе браузер перезагрузит страницу
    if (controller) return;   // Ctrl+Enter работает и при отключённой кнопке: второй анализ поверх первого не нужен
    const text = textArea.value.trim();
    if (!text) {
        clearOutput();
        showError('Le texte est vide.');
        return;
    }
    if (text.length > MAX_TEXT_LENGTH) {
        clearOutput();
        showError(`Le texte est trop long : ${text.length} caractères, maximum ${MAX_TEXT_LENGTH}. `
            + 'Analysez-le en plusieurs parties.');
        return;
    }
    if (isCim10()) {
        await analyze(text);
    } else {
        await match(text, form.elements.nomenclature.value);
    }
});

// Ctrl+Enter / ⌘+Enter — отправка без мыши
textArea.addEventListener('keydown', (event) => {
    if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
        form.requestSubmit();
    }
});

cancelButton.addEventListener('click', () => controller?.abort('cancelled'));

textArea.addEventListener('scroll', () => { backdropEl.scrollTop = textArea.scrollTop; });
textArea.addEventListener('input', () => highlight(null));   // позиции фраз относятся к старому тексту

// CIM-10: текст → проблемы (LLM, долго) → коды всех проблем одним запросом (без LLM)
async function analyze(text) {
    // сервер считает позиции в тексте без начальных пробелов — сдвигаем к тексту в поле
    const raw = textArea.value;
    const base = raw.length - raw.trimStart().length;
    await runMain('Analyse…', async signal => {
        const found = await post('/api/cim10/problems', {text}, signal);
        analyzed = raw;
        const items = found.data.problems;
        showRows('CIM10', items.map(item => ({
            problem: item.problem,
            source: item.source,
            start: item.start == null ? null : base + item.start,
            end: item.end == null ? null : base + item.end,
            codes: null,
        })));
        truncatedEl.hidden = !found.data.truncated;
        const problems = items.map(item => item.problem);
        if (problems.length === 0) {
            notFoundEl.textContent = 'Aucun problème trouvé dans le texte. Ajoutez-les avec « + Ajouter un problème ».';
            notFoundEl.hidden = false;
            return;
        }
        // пока идёт общий поиск, врач может исправить строку: searchRow сменит searched, и общий ответ её не тронет
        const sent = rows.map(row => ({row, problem: row.problem}));
        sent.forEach(({row, problem}) => { row.searched = problem; });
        const fill = update => sent.filter(({row, problem}) => row.searched === problem).forEach(({row, problem}) => {
            update(row, problem);
            renderCodes(row);
        });
        try {
            // proposed == problems: ничего не исправлено, в журнал писать нечего
            const search = await post('/api/cim10/search', {problems, proposed: problems}, signal);
            Object.assign(categoryNames, search.data?.categories);
            const byProblem = new Map((search.data?.findings ?? []).map(f => [f.problem, f.codes]));
            fill((row, problem) => { row.codes = byProblem.get(problem) ?? []; });
        } catch (e) {
            fill(row => { row.codes = []; row.error = failureText(e, signal); });   // иначе «Recherche…» навсегда
            throw e;
        }
    });
}

// CCAM: один запрос — один код, без строк проблем
async function match(text, nomenclature) {
    await runMain('Recherche…', async signal => {
        const found = await post('/api/match', {text, nomenclature}, signal);
        if (!found.data) {
            notFoundEl.textContent = `Aucun code ${NOMENCLATURE_LABELS[nomenclature]} correspondant trouvé.`;
            notFoundEl.hidden = false;
            return;
        }
        Object.assign(categoryNames, found.data.categories);
        showRows(nomenclature, found.data.findings.map(f => ({problem: f.problem, codes: f.codes})));
    });
}

// долгий запрос с секундомером, отменой и таймаутом; ошибки показывает сам
async function runMain(label, task) {
    clearOutput();
    setLoading(true, label);
    controller = new AbortController();
    const timeout = setTimeout(() => controller.abort('timeout'), TIMEOUT_MS);
    try {
        await task(controller.signal);
    } catch (e) {
        showError(failureText(e, controller.signal));
    } finally {
        clearTimeout(timeout);
        controller = null;
        setLoading(false);
    }
}

// POST JSON → {data} или {data: null} при 404 («не найдено» — не ошибка); прочие ошибки — исключение с текстом для врача
async function post(url, body, signal) {
    const res = await fetch(url, {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify(body),   // \n, кавычки и пр. экранирует сам
        signal,
    });
    // fetch НЕ бросает исключение на 4xx/5xx — статус проверяем сами
    if (res.status === 204) return {data: null};
    if (res.ok) return {data: await res.json()};
    if (res.status === 404) return {data: null};
    throw new Error(await errorMessage(res));
}

function failureText(error, signal) {
    if (signal?.aborted) {
        return signal.reason === 'timeout' ? `Pas de réponse après ${TIMEOUT_MS / 1000} s.` : 'Requête annulée.';
    }
    if (error instanceof TypeError) return 'Le serveur ne répond pas. Est-il démarré ?';   // сетевая ошибка fetch
    return error.message;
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

// ---------- строки «проблема → коды» ----------

function showRows(nomenclature, items) {
    current = nomenclature;
    selected.clear();
    rows = items.map(item => ({...item, searched: null, expanded: false}));
    focusedRow = null;
    highlight(null);
    const editable = nomenclature === 'CIM10';
    hintEl.hidden = !editable;            // CCAM: один код, править и выбирать не из чего
    rowsHeadEl.hidden = !editable;
    addButton.hidden = !editable;
    resultEl.classList.toggle('editable', editable);
    rowsEl.replaceChildren(...rows.map(renderRow));
    updateSelection();
    resultEl.hidden = false;
}

function renderRow(row) {
    const li = document.createElement('li');
    li.className = 'row';
    if (current === 'CIM10') {
        li.append(renderEditor(row));
        li.addEventListener('mouseenter', () => highlight(row));
        li.addEventListener('mouseleave', () => highlight(focusedRow));
    }
    row.el = li;
    renderCodes(row);
    return li;
}

// поле проблемы: Enter или уход из поля — поиск кодов этой строки; Shift+Enter — перенос строки не нужен, запрещён
function renderEditor(row) {
    const editor = document.createElement('div');
    editor.className = 'row-problem';
    const line = document.createElement('div');
    line.className = 'row-edit';
    const input = document.createElement('textarea');
    input.rows = 1;
    input.maxLength = MAX_PROBLEM_LENGTH;
    input.value = row.problem;
    input.setAttribute('aria-label', 'Problème');
    input.placeholder = 'Nouveau problème…';
    input.addEventListener('input', () => {
        row.problem = input.value.replace(/\n/g, ' ');
        autoGrow(input);
    });
    input.addEventListener('keydown', (event) => {
        if (event.key === 'Enter') {
            event.preventDefault();
            searchRow(row);
        }
    });
    input.addEventListener('focus', () => {
        focusedRow = row;
        highlight(row);
    });
    input.addEventListener('blur', () => {
        focusedRow = null;
        highlight(null);
        searchRow(row);
    });
    const remove = document.createElement('button');
    remove.type = 'button';
    remove.className = 'remove';
    remove.textContent = '✕';
    remove.title = 'Supprimer ce problème';
    remove.setAttribute('aria-label', 'Supprimer ce problème');
    remove.addEventListener('click', () => {
        rows = rows.filter(r => r !== row);
        row.el.remove();
        // строку выписала модель (source), врач её отверг — в журнал правок; не записалось — врачу не мешаем
        if (row.source && row.searched) post('/api/cim10/removed', {proposed: [row.searched]}).catch(() => {});
    });
    line.append(input, remove);
    editor.append(line);
    const source = renderSource(row);
    if (source) editor.append(source);
    requestAnimationFrame(() => autoGrow(input));   // высота известна только в DOM
    return editor;
}

// под проблемой — фраза текста, из которой она выписана. Не нашлась в тексте — предупреждение:
// модель могла проблему выдумать. Строки, дописанные врачом, — без фразы
function renderSource(row) {
    if (!row.source) return null;
    const p = document.createElement('p');
    if (row.start != null) {
        p.className = 'source';
        p.textContent = `« ${analyzed.slice(row.start, row.end)} »`;
        p.title = 'Passez la souris sur la ligne pour voir la phrase dans le texte';
    } else {
        p.className = 'source missing';
        p.textContent = `Introuvable dans le texte : « ${row.source} »`;
        p.title = 'Le modèle a peut-être inventé ce problème : vérifiez-le';
    }
    return p;
}

// подсветка фразы строки в тексте; row == null или текст уже изменён — без подсветки.
// Подложка повторяет текст поля (тот же шрифт и переносы), сам текст в ней прозрачный — видна только <mark>
function highlight(row) {
    if (!row || row.start == null || textArea.value !== analyzed) {
        backdropEl.replaceChildren();
        return;
    }
    const mark = document.createElement('mark');
    mark.textContent = analyzed.slice(row.start, row.end);
    // пробел в конце: у textarea последняя пустая строка тоже занимает высоту
    backdropEl.replaceChildren(analyzed.slice(0, row.start), mark, analyzed.slice(row.end) + ' ');
    // фраза за пределами видимой части поля — прокручиваем к ней
    const top = mark.offsetTop;
    if (top < textArea.scrollTop || top > textArea.scrollTop + textArea.clientHeight - mark.offsetHeight) {
        textArea.scrollTop = Math.max(0, top - textArea.clientHeight / 3);
    }
    backdropEl.scrollTop = textArea.scrollTop;
}

function autoGrow(input) {
    input.style.height = 'auto';
    input.style.height = `${input.scrollHeight}px`;
}

// поиск кодов одной строки (без LLM, секунды). Пока ищем, врач может править другие строки
async function searchRow(row) {
    const problem = row.problem.trim();
    if (!problem || (problem === row.searched && !row.error)) return;   // после ошибки Enter ищет снова
    const previous = row.searched ?? '';   // '' — строку дописал врач
    row.searched = problem;
    row.codes = null;
    row.expanded = false;
    row.error = null;
    renderCodes(row);
    let codes = [];
    let error = null;
    try {
        const found = await post('/api/cim10/search', {problems: [problem], proposed: [previous]},
            AbortSignal.timeout(TIMEOUT_MS));
        codes = found.data?.findings[0]?.codes ?? [];
        Object.assign(categoryNames, found.data?.categories);
    } catch (e) {
        error = failureText(e);
    }
    if (row.searched !== problem) return;   // врач успел исправить строку ещё раз — этот ответ устарел
    row.codes = codes;
    row.error = error;
    renderCodes(row);
}

addButton.addEventListener('click', () => {
    const row = {problem: '', searched: null, codes: [], expanded: false};
    rows.push(row);
    rowsEl.append(renderRow(row));
    notFoundEl.hidden = true;
    row.el.querySelector('textarea').focus();
});

// коды строки: первые SHOWN_CODES по вероятности, остальные — по кнопке; внутри — коды одной буквы рядом.
// Данные с сервера вставляем только через textContent, не innerHTML — защита от XSS
function renderCodes(row) {
    const box = document.createElement('div');
    box.className = 'row-codes';
    if (row.codes === null) {
        box.append(note('Recherche…'));
    } else if (row.error) {
        box.append(note(row.error, 'error-text'));
    } else if (row.codes.length === 0) {
        if (row.searched) box.append(note('Aucun code trouvé. Reformulez le problème.'));
    } else {
        const visible = row.expanded ? row.codes : row.codes.slice(0, SHOWN_CODES);
        const list = document.createElement('ul');
        list.className = 'group-codes';
        for (const group of groupCodes(visible)) {
            const header = categoryHeader(group);
            if (header) list.append(header);
            list.append(...group.items.map(renderCode));
        }
        box.append(list);
        const hidden = row.codes.length - SHOWN_CODES;
        if (hidden > 0) {
            const more = document.createElement('button');
            more.type = 'button';
            more.className = 'link more';
            more.textContent = row.expanded ? 'Moins' : `+ ${hidden} autre${hidden > 1 ? 's' : ''}`;
            more.addEventListener('click', () => {
                row.expanded = !row.expanded;
                renderCodes(row);
            });
            box.append(more);
        }
    }
    const old = row.el.querySelector('.row-codes');
    if (old) old.replaceWith(box); else row.el.append(box);
}

function renderCode(item) {
    const li = document.createElement('li');
    const label = document.createElement('label');
    const box = document.createElement('input');
    box.type = 'checkbox';
    box.value = item.code;
    box.checked = selected.has(item.code);
    box.addEventListener('change', () => toggle(item, box.checked));
    const code = document.createElement('span');
    code.className = 'code';
    code.textContent = item.code;
    const name = document.createElement('span');
    name.className = 'name';
    name.textContent = item.name;
    label.append(box, code, name);
    li.append(label);
    return li;
}

function note(text, className = 'muted') {
    const p = document.createElement('p');
    p.className = className;
    p.textContent = text;
    return p;
}

// коды с одной буквой (одна глава CIM-10) — рядом, а внутри буквы — по категориям (S00, S09…), чтобы над ними встал
// заголовок категории. Порядок групп — по лучшему коду группы, внутри — по вероятности:
// S00.8, T90.0, S09.1, S00.1 → [S00: S00.8, S00.1], [S09: S09.1], [T90: T90.0]
function groupCodes(codes) {
    const letters = new Map();
    for (const item of codes) {
        const letter = item.code.charAt(0);
        const category = item.code.slice(0, 3);
        if (!letters.has(letter)) letters.set(letter, new Map());
        const categories = letters.get(letter);
        if (!categories.has(category)) categories.set(category, []);
        categories.get(category).push(item);
    }
    return [...letters.values()].flatMap(categories =>
        [...categories].map(([category, items]) => ({category, items})));
}

// "S00 · Lésions traumatiques superficielles de la tête"; нет названия или код сам и есть категория (R51) — без заголовка
function categoryHeader(group) {
    const name = categoryNames[group.category];
    if (!name || (group.items.length === 1 && group.items[0].code === group.category)) return null;
    const li = document.createElement('li');
    li.className = 'category';
    const code = document.createElement('span');
    code.className = 'category-code';
    code.textContent = group.category;
    li.append(code, ` · ${name}`);
    return li;
}

// ---------- выбранные коды ----------

function toggle(item, checked) {
    if (checked) selected.set(item.code, item.name); else selected.delete(item.code);
    // один код может стоять у двух проблем: отмечаем/снимаем его везде сразу
    rowsEl.querySelectorAll('input[type=checkbox]').forEach(box => {
        box.checked = selected.has(box.value);
    });
    updateSelection();
}

function updateSelection() {
    if (selected.size === 0) {
        chipsEl.replaceChildren(note('aucun'));
    } else {
        chipsEl.replaceChildren(...[...selected].map(([code, name]) => {
            const chip = document.createElement('button');
            chip.type = 'button';
            chip.className = 'chip';
            chip.title = `${name} — cliquer pour retirer`;
            chip.textContent = `${code} ✕`;
            chip.addEventListener('click', () => toggle({code}, false));
            return chip;
        }));
    }
    copyButton.disabled = selected.size === 0;
}

copyButton.addEventListener('click', async () => {
    try {
        await navigator.clipboard.writeText([...selected.keys()].join(', '));
        copyButton.textContent = 'Copié';
        setTimeout(() => { copyButton.textContent = 'Copier'; }, 1500);
    } catch {
        // буфер обмена недоступен (не https и не localhost)
        copyButton.textContent = 'Copie impossible';
    }
});

// ---------- состояние страницы ----------

function showError(message) {
    errorEl.textContent = message;
    errorEl.hidden = false;
}

function clearOutput() {
    highlight(null);
    placeholderEl.hidden = true;
    errorEl.hidden = true;
    notFoundEl.hidden = true;
    truncatedEl.hidden = true;
    resultEl.hidden = true;
}

function setLoading(loading, label = 'Recherche…') {
    submitButton.disabled = loading;   // защита от двойной отправки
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

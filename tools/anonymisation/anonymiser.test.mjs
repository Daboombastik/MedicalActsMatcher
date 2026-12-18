// node --test tools/anonymisation/
// ядро лежит внутри anonymiser.html (страница должна быть одним файлом) — достаём скрипт оттуда
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';

const html = readFileSync(new URL('./anonymiser.html', import.meta.url), 'utf8');
const module = {exports: {}};
new Function('module', html.match(/<script>([\s\S]*)<\/script>/)[1])(module);
const {anonymize, flagWords, parseTerms, shiftDate} = module.exports;

const clean = (text, {terms = '', shift = 0} = {}) => anonymize(text, {terms: parseTerms(terms), shift}).text;
const flagged = text => anonymize(text).segments.filter(s => s.kind === 'plain')
    .flatMap(s => flagWords(s.text).map(f => s.text.slice(f.start, f.end)));

test('overlapping matches are masked completely', () => {
    assert.equal(clean('Habite 12 rue Victor Hugo tel 0612345678'), 'Habite [ADRESSE]');
    assert.equal(clean('M. DUPONT, 12 rue X DUPONT mail a.dupont@free.fr'), 'M. [NOM], [ADRESSE]');
    // номер выходит за предел длины адреса (40 знаков) — обе метки, ни куска исходного текста
    const long = clean('Habite 12 rue du Général Leclerc de Hauteclocque 0612345678 fin');
    assert.doesNotMatch(long, /rue|Leclerc|\d/);
    assert.match(long, /\[ADRESSE\]/);
    assert.match(clean('Vu par Dr Jean Dupont Martin', {terms: 'Martin Durand'}), /^Vu par Dr \[MÉDECIN\]$/);
});

test('partial overlap keeps both tags', () => {
    assert.equal(clean('Vu par Dr Jean Martin Durand Lefebvre hier', {terms: 'Durand Lefebvre'}),
        'Vu par Dr [MÉDECIN] [NOM] hier');
});

test('dates without a year are masked, also when shifting', () => {
    assert.equal(clean('Vu le 12 mars puis le 1er avril'), 'Vu le [DATE] puis le [DATE]');
    assert.equal(clean('du 12 au 15 mars 2024'), 'du [DATE] au [DATE]');
    assert.equal(clean('Vu le 12 mars, sorti le 18/03/2024', {shift: 10}), 'Vu le [DATE], sorti le 28/03/2024');
    assert.equal(clean('2 décès, suivi depuis 2010'), '2 décès, suivi depuis 2010');
});

test('every month, full or abbreviated, shifts to the right date', () => {
    const months = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.',
        'janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'aout', 'septembre', 'octobre', 'novembre', 'décembre'];
    months.forEach((m, i) => assert.equal(shiftDate(`10 ${m} 2024`, 5), `15 ${months[12 + i % 12].replace('aout', 'août')} 2024`));
});

test('ambiguous dates are flagged, blood pressure is not', () => {
    assert.deepEqual(flagged('vu le 15/03 et le 5/4, tension 12/8'), ['15/03', '5/4']);
    assert.equal(clean('vu le 15/03', {terms: '15/03=[DATE]'}), 'vu le [DATE]');
});

test('names after a colon, at sentence start and after a replacement are flagged', () => {
    assert.deepEqual(flagged('Médecin traitant : Martin. Durand a été revu.'), ['Martin', 'Durand']);
    assert.deepEqual(flagged('Adressé par Dr Martin Dupont Durand Lefebvre'), ['Lefebvre']);
    assert.deepEqual(flagged("D'Artagnan est sorti.\nO'Neil aussi."), ["D'Artagnan", "O'Neil"]);
});

test('ordinary sentence starts are not flagged', () => {
    assert.deepEqual(flagged("Patient stable. L'examen est normal.\nAbsence de fièvre. Aujourd’hui, il marche."), []);
});

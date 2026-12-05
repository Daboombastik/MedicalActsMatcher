package com.medicaltools.matcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// словарь соответствий "как пишет врач → как в CIM-10" (resources/cim10/dictionnaire.tsv или CIM10_DICTIONARY_PATH).
// Поиск по словам врача промахивался: "hématome orbitaire" в CIM-10 — "contusion… région péri-oculaire", "FA" — нигде.
// Две секции:
//   [texte]     — к тексту до LLM: сокращения и препараты, модель меньше ошибается при расшифровке;
//   [problèmes] — к каждой строке проблемы перед показом врачу и поиском.
// Термин ищется целым словом, длинный раньше короткого; ВЕРХНИЙ РЕГИСТР (сокращение) — с учётом регистра,
// иначе без регистра, диакритики, различия дефис/пробел и окончаний -e/-s/-x
public final class TermDictionary {

    static final String BUILT_IN = "/cim10/dictionnaire.tsv";

    record Rule(String term, String replacement) {}

    private final Replacer text;
    private final Replacer problems;

    TermDictionary(List<Rule> textRules, List<Rule> problemRules) {
        this.text = new Replacer(textRules);
        this.problems = new Replacer(problemRules);
    }

    public static TermDictionary empty() {
        return new TermDictionary(List.of(), List.of());
    }

    // файл по пути из конфига, иначе встроенный словарь
    public static TermDictionary load(Optional<String> path) {
        if (path.isPresent()) {
            try {
                return parse(Files.readAllLines(Path.of(path.get()), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read dictionary " + path.get(), e);
            }
        }
        try (InputStream in = TermDictionary.class.getResourceAsStream(BUILT_IN)) {
            if (in == null) throw new IllegalStateException("Built-in dictionary not found: " + BUILT_IN);
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read built-in dictionary", e);
        }
    }

    static TermDictionary parse(List<String> lines) {
        List<Rule> textRules = new ArrayList<>();
        List<Rule> problemRules = new ArrayList<>();
        List<Rule> current = null;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            switch (line) {
                case "[texte]" -> current = textRules;
                case "[problèmes]", "[problemes]" -> current = problemRules;
                default -> {
                    String[] parts = lines.get(i).split("\t");
                    if (current == null || parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                        throw new IllegalArgumentException("Dictionary line " + (i + 1)
                                + ": expected 'term<TAB>replacement' inside [texte] or [problèmes]: " + line);
                    }
                    current.add(new Rule(parts[0].strip(), parts[1].strip()));
                }
            }
        }
        return new TermDictionary(textRules, problemRules);
    }

    public String applyToText(String input) {
        return text.apply(input);
    }

    // строка проблемы; первая буква — заглавная, как у названий CIM-10
    public String applyToProblem(String problem) {
        String result = problems.apply(problem).strip();
        return result.isEmpty() ? result : result.substring(0, 1).toUpperCase(Locale.ROOT) + result.substring(1);
    }

    public int size() {
        return text.rules.size() + problems.rules.size();
    }

    // все правила одним регулярным выражением: за один проход, замена не заменяется повторно
    // ("FA" → "fibrillation auriculaire" не попадёт под правило для "fibrillation")
    private static final class Replacer {

        private static final Map<Character, String> ACCENTS = Map.of(
                'a', "aàâä", 'e', "eéèêë", 'i', "iîï", 'o', "oôö", 'u', "uùûü", 'c', "cç", 'y', "yÿ");

        // окончание слова: женский род и множественное число ("temporal" ~ "temporale", "temporales")
        private static final String ENDING = "e?(?:s|x)?";

        private final List<Rule> rules;
        private final Pattern pattern;

        Replacer(List<Rule> rules) {
            // длинный термин раньше: в альтернативе побеждает первый подошедший
            this.rules = rules.stream().sorted(Comparator.comparingInt((Rule r) -> r.term().length()).reversed()).toList();
            StringBuilder regex = new StringBuilder();
            for (Rule rule : this.rules) {
                regex.append(regex.isEmpty() ? "" : "|").append('(').append(termRegex(rule.term())).append(')');
            }
            this.pattern = rules.isEmpty() ? null
                    : Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + regex + ")(?![\\p{L}\\p{N}])");
        }

        String apply(String input) {
            if (pattern == null || input == null) return input;
            Matcher m = pattern.matcher(input);
            StringBuilder out = new StringBuilder();
            while (m.find()) {
                int group = 1;
                while (m.group(group) == null) group++;
                m.appendReplacement(out, Matcher.quoteReplacement(rules.get(group - 1).replacement()));
            }
            m.appendTail(out);
            return out.toString();
        }

        // "hématome orbito-temporal" → без регистра, [eéèêë], дефис ~ пробел, -s/-x в конце каждого слова
        static String termRegex(String term) {
            boolean abbreviation = term.equals(term.toUpperCase(Locale.ROOT)) && term.chars().anyMatch(Character::isLetter);
            if (abbreviation) return Pattern.quote(term);
            StringBuilder regex = new StringBuilder("(?iu:");
            for (char c : term.toLowerCase(Locale.ROOT).toCharArray()) {
                char base = plain(c);
                if (c == ' ' || c == '-') {
                    if (!regex.toString().endsWith("[\\s-]+")) regex.append(ENDING).append("[\\s-]+");
                } else if (c == '\'' || c == '’') {
                    regex.append("['’]\\s*");
                } else if (ACCENTS.containsKey(base)) {
                    regex.append('[').append(ACCENTS.get(base)).append(']');
                } else if (c == 'œ') {
                    regex.append("(?:œ|oe)");
                } else {
                    regex.append(Pattern.quote(String.valueOf(c)));
                }
            }
            return regex.append(ENDING).append(')').toString();
        }

        private static char plain(char c) {
            for (var e : ACCENTS.entrySet()) if (e.getValue().indexOf(c) >= 0) return e.getKey();
            return c;
        }
    }
}

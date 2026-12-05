package com.medicaltools.matcher.eval;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;
import com.medicaltools.matcher.CodeChoice;
import com.medicaltools.matcher.Finding;
import com.medicaltools.matcher.MatchingPipeline;
import com.medicaltools.matcher.Pipelines;
import com.medicaltools.matcher.TermDictionary;
import com.medicaltools.matcher.eval.EvalCase.CaseResult;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// прогон размеченных документов через тот же пайплайн, что у web, и сводка:
//   найдено / нет среди кандидатов (фразу не выписали или поиск не нашёл код) / потеряно выбором (был, LLM не выбрала),
//   лишние коды, запрещённые коды, время.
// Формат папки — см. EvalCase. Аргумент — номенклатура (CIM10 по умолчанию); EVAL_VERBOSE=1 — не глушить вывод пайплайна
public class EvalMain {

    public static void main(String[] args) {
        AppConfig config = AppConfig.fromEnv();
        Nomenclature nomenclature = args.length > 0
                ? Nomenclature.valueOf(args[0].toUpperCase(Locale.ROOT)) : Nomenclature.CIM10;
        List<EvalCase> cases = loadCases(Path.of(config.evalDir(), nomenclature.name().toLowerCase(Locale.ROOT)),
                nomenclature);

        List<NomenclatureEntry> entries;
        Map<String, List<float[]>> synonymVectors;
        try (NomenclatureDbConnector db = Providers.db(config)) {
            entries = db.findWithEmbedding(nomenclature);
            synonymVectors = db.findSynonymEmbeddings(nomenclature);
        }
        LlmConnector llm = Providers.llm(config);
        EmbeddingConnector embedding = Providers.embedding(config);
        CodeChoice choice = CodeChoice.parse(config.cim10CodeChoice());
        var recording = new RecordingRetriever(
                Pipelines.retriever(nomenclature, choice, embedding, entries, synonymVectors));
        // EVAL_DICTIONARY=0 — без словаря соответствий, чтобы сравнить
        boolean withDictionary = !"0".equals(System.getenv("EVAL_DICTIONARY"));
        TermDictionary dictionary = withDictionary ? TermDictionary.load(config.cim10DictionaryPath()) : TermDictionary.empty();
        MatchingPipeline pipeline = Pipelines.llm(nomenclature, choice, llm, recording, dictionary);

        boolean verbose = "1".equals(System.getenv("EVAL_VERBOSE"));
        PrintStream out = System.out;
        List<CaseResult> results = new ArrayList<>();
        List<List<Finding>> answers = new ArrayList<>();
        for (EvalCase c : cases) {
            out.printf("%s … ", c.name());
            long start = System.currentTimeMillis();
            List<Finding> findings;
            if (!verbose) System.setOut(new PrintStream(OutputStream.nullOutputStream()));
            try {
                findings = pipeline.match(c.text());
            } finally {
                System.setOut(out);
            }
            List<String> returned = Finding.allCodes(findings).stream().map(NomenclatureEntry::code).toList();
            CaseResult r = c.score(returned, recording.takeSeen(), System.currentTimeMillis() - start);
            results.add(r);
            answers.add(findings);
            out.printf("%d/%d, %d s%n", r.found().size(), r.expectedCount(), r.millis() / 1000);
        }

        out.println();
        out.printf("%s, codes chosen by %s, model %s, embeddings %s, dictionary %s, %d documents%n%n",
                nomenclature, choice, config.chatModel(), config.embedModel(),
                withDictionary ? dictionary.size() + " rules" : "off", results.size());
        for (int i = 0; i < results.size(); i++) printCase(out, nomenclature, results.get(i), answers.get(i));
        printSummary(out, results);
    }

    static List<EvalCase> loadCases(Path dir, Nomenclature nomenclature) {
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException("No eval directory " + dir + " (EVAL_DIR/<nomenclature>)");
        }
        try (Stream<Path> files = Files.list(dir)) {
            List<EvalCase> cases = files.filter(p -> p.getFileName().toString().endsWith(".txt"))
                    .sorted()
                    .map(p -> EvalCase.load(p, nomenclature))
                    .toList();
            if (cases.isEmpty()) throw new IllegalStateException("No *.txt cases in " + dir);
            return cases;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void printCase(PrintStream out, Nomenclature n, CaseResult r, List<Finding> findings) {
        out.printf("== %s: %d/%d найдено, %d с%n", r.name(), r.found().size(), r.expectedCount(), r.millis() / 1000);
        if (findings.isEmpty()) out.println("   ответ:            —");
        for (Finding f : findings) {
            out.printf("   %-18s %s%n", f.problem() == null ? "ответ:" : f.problem() + ":",
                    codes(n, f.codes().stream().map(NomenclatureEntry::code).toList()));
        }
        if (!r.notRetrieved().isEmpty()) out.println("   нет в кандидатах: " + groups(n, r.notRetrieved()));
        if (!r.notChosen().isEmpty())    out.println("   потерян выбором:  " + groups(n, r.notChosen()));
        if (!r.extra().isEmpty())        out.println("   лишние:           " + codes(n, r.extra()));
        if (!r.forbiddenHits().isEmpty()) out.println("   ЗАПРЕЩЁННЫЕ:      " + codes(n, r.forbiddenHits()));
    }

    static String summary(List<CaseResult> results) {
        int expected = results.stream().mapToInt(CaseResult::expectedCount).sum();
        int found = results.stream().mapToInt(r -> r.found().size()).sum();
        int notRetrieved = results.stream().mapToInt(r -> r.notRetrieved().size()).sum();
        int notChosen = results.stream().mapToInt(r -> r.notChosen().size()).sum();
        int returned = results.stream().mapToInt(r -> r.returned().size()).sum();
        int extra = results.stream().mapToInt(r -> r.extra().size()).sum();
        int forbidden = results.stream().mapToInt(r -> r.forbiddenHits().size()).sum();
        long seconds = results.stream().mapToLong(CaseResult::millis).sum() / 1000;
        return String.format(Locale.ROOT, """
                найдено:            %d/%d (%s)
                  нет в кандидатах: %d
                  потеряно выбором: %d
                точность ответа:    %d/%d кодов верные (%s), лишних %d
                запрещённых кодов:  %d
                время:              %d с всего, %d с на документ""",
                found, expected, pct(found, expected), notRetrieved, notChosen,
                returned - extra, returned, pct(returned - extra, returned), extra,
                forbidden, seconds, results.isEmpty() ? 0 : seconds / results.size());
    }

    private static void printSummary(PrintStream out, List<CaseResult> results) {
        out.println();
        out.println("ИТОГО");
        out.println(summary(results));
    }

    private static String pct(int part, int whole) {
        return whole == 0 ? "—" : Math.round(100.0 * part / whole) + "%";
    }

    private static String codes(Nomenclature n, List<String> codes) {
        return codes.isEmpty() ? "—" : codes.stream().map(n::display).collect(Collectors.joining(", "));
    }

    private static String groups(Nomenclature n, List<Set<String>> groups) {
        return groups.stream()
                .map(g -> g.stream().map(n::display).collect(Collectors.joining("|")))
                .collect(Collectors.joining(", "));
    }
}

//source .env && mvn -q install -DskipTests && mvn -pl matcher exec:java -Dexec.mainClass="com.medicaltools.matcher.eval.EvalMain" [-Dexec.args=CCAM]

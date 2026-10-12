import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import models.NomenclatureEntry;
import java.util.Comparator;
import utils.Utils;


public class TokenOverlapMatcher implements Matcher<NomenclatureEntry> {
		private static final double MIN_OVERLAP = 0.3; // минимум 40% токенов названия должны встречаться в тексте

	@Override
	public Optional<NomenclatureEntry> findMatch(String text, List<NomenclatureEntry> nomenclature) {

        Set<String> documentTokens = Utils.tokenize(text);

        return nomenclature.stream()
            .map(entry -> {
                Set<String> nameTokens = Utils.tokenize(entry.name());
                long common = nameTokens.stream()
                    .filter(documentTokens::contains)
                    .filter(e -> nameTokens.size() >= 2) // минимум 2 содержательных слова в названии акта
                    .count();
                double overlap = nameTokens.isEmpty() ? 0 : (double) common / nameTokens.size();
                return Map.entry(entry, overlap);
            })
            .filter(e -> e.getValue() >= MIN_OVERLAP)
            // .peek(e -> System.out.println("Act: " + e.getKey().name() + "\n" + "Overlap: " + e.getValue()))
            // .filter(e -> e.getKey().code().equals("DDPF002"))
            // .peek(e -> System.out.println("Act: " + e.getKey().name() + "\n" + "Overlap: " + e.getValue()))
            .max(Comparator.comparingDouble(Map.Entry::getValue))
            .map(Map.Entry::getKey);
	}

	@Override
	public List<NomenclatureEntry> score(String text, List<NomenclatureEntry> nomenclature) {
	    Set<String> documentTokens = Utils.tokenize(text);
        return nomenclature.stream()
            .filter(entry -> Utils.tokenize(entry.name()).size() >= 2) // фильтр до map
            .map(entry -> {
                Set<String> nameTokens = Utils.tokenize(entry.name());
                long common = nameTokens.stream()
                    .filter(documentTokens::contains)
                    .count();
                double overlap = (double) common / nameTokens.size();
                return Map.entry(entry, overlap);
            })
            .filter(e -> e.getValue() >= MIN_OVERLAP)
            .sorted(Comparator.comparingDouble(Map.Entry<NomenclatureEntry, Double>::getValue).reversed())
            .limit(15)
            .map(e -> e.getKey())
            .toList();
	}
}

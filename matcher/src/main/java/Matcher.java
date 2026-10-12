import java.util.Collections;
import java.util.List;
import java.util.Optional;

public interface Matcher<T> {
    Optional<T> findMatch(String text, List<T> nomenclature);

    default List<T> score(String text, List<T> nomenclature) {
        return Collections.emptyList();
    }
}

package lib;

import java.util.List;
import org.jspecify.annotations.NullMarked;

@NullMarked
public interface Source {

    <T> List<T> items(Class<T> type);

    <K, V> V pick(K key, Class<V> type);
}

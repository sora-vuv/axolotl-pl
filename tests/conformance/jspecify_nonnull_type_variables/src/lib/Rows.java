package lib;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/** Stands in for JdbcClient: a single column may hold SQL NULL, but `single()` and `optional()` never give null. */
@NullMarked
public final class Rows {
    private Rows() {}

    public static <T> Spec<@Nullable T> query(Class<T> type, @Nullable Object value) {
        return new Spec<@Nullable T>(type.cast(value));
    }

    public static final class Spec<T extends @Nullable Object> {
        private final T value;

        Spec(T value) {
            this.value = value;
        }

        public @NonNull T single() {
            T found = value;
            if (found == null) {
                throw new IllegalStateException("no value");
            }
            return found;
        }

        public Optional<@NonNull T> optional() {
            return Optional.ofNullable(value);
        }

        public List<T> list() {
            return Collections.singletonList(value);
        }
    }
}

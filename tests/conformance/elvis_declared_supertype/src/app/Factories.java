package app;

import java.util.List;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class Factories {
    private static int count;
    private Factories() {}
    public static <T> List<T> emptyAfter(List<?> ignored) {
        count++;
        return List.of();
    }
    public static int calls() { return count; }
}

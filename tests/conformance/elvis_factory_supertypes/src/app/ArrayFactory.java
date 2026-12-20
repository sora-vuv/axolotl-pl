package app;

import java.util.ArrayList;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class ArrayFactory {
    private ArrayFactory() {}
    public static <T> ArrayList<T> of() { return new ArrayList<>(); }
}

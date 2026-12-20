package app;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class Mixed {
    private Mixed() {}
    public static final Instance Factory = new Instance();
    public static final class Factory {
        private Factory() {}
        public static <T> List<T> of() { return List.of(); }
    }
    public static final class Instance {
        public <T> ArrayList<T> of() { return new ArrayList<>(); }
    }
}

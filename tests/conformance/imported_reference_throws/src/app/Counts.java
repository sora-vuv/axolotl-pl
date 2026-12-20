package app;

import java.io.StringReader;

@org.jspecify.annotations.NullMarked
public final class Counts {
    public static final int first = 0;

    public interface Reader<T> {
        T read(StringReader input, int row);
    }

    @SafeVarargs
    public static String batch(long value, Reader<String>... readers) {
        return readers[0].read(new StringReader(Long.toString(value)), 0);
    }

    public static <T> T first(long value, Reader<T> reader) {
        return reader.read(new StringReader(Long.toString(value)), 0);
    }

    // The instance method does not take part in a static import.
    public <T> T first(String text, Reader<T> reader) {
        return reader.read(new StringReader(text), 0);
    }
}

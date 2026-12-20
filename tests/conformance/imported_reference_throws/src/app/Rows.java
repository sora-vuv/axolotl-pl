package app;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;

@org.jspecify.annotations.NullMarked
public final class Rows {
    private Rows() {}

    public interface Reader<T> {
        T read(StringReader in, int row) throws IOException;
    }

    public static String batch(String text, Reader<String> reader) {
        return first(text, reader);
    }

    @SafeVarargs
    public static String many(String text, Reader<String>... readers) {
        return first(text, readers[0]) + first(text, readers[1]);
    }

    public static <T> T first(String text, Reader<T> reader) {
        try {
            return reader.read(new StringReader(text), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

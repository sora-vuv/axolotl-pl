package app;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.function.Function;

@org.jspecify.annotations.NullMarked
public final class Rows {
    public interface Reader {
        String take(StringReader input) throws IOException;
    }

    static String local(String text, Reader reader) {
        return start(text, reader);
    }

    protected static String nearby(String text, Reader reader) {
        return start(text, reader);
    }

    public static String start(String text, Reader reader) {
        try {
            return reader.take(new StringReader(text));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String start(int value, Function<StringReader, String> reader) {
        return reader.apply(new StringReader(Integer.toString(value)));
    }

    protected static String start(long value, Function<StringReader, String> reader) {
        return reader.apply(new StringReader(Long.toString(value)));
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.IOException;

@NullMarked public final class Files {
    private Files() {}
    public static final class Writer {
        @Throws(IOException.class) public void writeTo(
                Appendable out) throws IOException {
            Nulls.param(out, "out");
            out.append("class A {}");
        }
        @Throws({IOException.class, InterruptedException.class}) public void pause(
                Appendable out) throws IOException, InterruptedException {
            Nulls.param(out, "out");
            Thread.sleep(1L);
            out.append("!");
        }
    }
    @Throws(IOException.class) public static void flush(
            Appendable out) throws IOException {
        Nulls.param(out, "out");
        out.append("\nflushed");
    }
    public interface Sink {
        @Throws(IOException.class) void put(
                String text) throws IOException;
    }
    public static final class Collecting implements Sink {
        public final String prefix;
        public final StringBuilder lines;
        @Throws(IOException.class) public Collecting(String prefix) throws IOException {
            Nulls.param(prefix, "prefix");
            this.prefix = prefix;
            this.lines = new StringBuilder();
        }
        @Throws(IOException.class) public Collecting() throws IOException {
            this("> ");
        }
        @Override @Throws(IOException.class) public void put(
                String text) throws IOException {
            Nulls.param(text, "text");
            lines.append(prefix).append(text).append("\n");
        }
    }
}

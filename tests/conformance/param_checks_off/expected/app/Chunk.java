package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public record Chunk(int position, List<String> lines) {
    /**
     * Returns a copy with {@code position} set to the given value.
     *
     * @param position the new value
     * @return the copy
     */
    public Chunk withPosition(int position) {
        return new Chunk(position, lines);
    }
    /**
     * Returns a copy with {@code lines} set to the given value.
     *
     * @param lines the new value
     * @return the copy
     */
    public Chunk withLines(List<String> lines) {
        return new Chunk(position, lines);
    }
    public static final class Patch {
        public final String name;
        public Patch(String name) {
            this.name = name;
        }
        public Patch(String name, String suffix) {
            this(name + suffix);
        }
        public String describe(String prefix) {
            return prefix + name;
        }
    }
    public static int last(Chunk c) {
        return c.position() + c.lines().size() - 1;
    }
}

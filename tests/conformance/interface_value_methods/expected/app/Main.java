package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Room {
        String title();
    }
    public record Hall(boolean lit) implements Room {
        /**
         * Returns a copy with {@code lit} set to the given value.
         *
         * @param lit the new value
         * @return the copy
         */
        public Hall withLit(boolean lit) {
            return new Hall(lit);
        }
        @Override public String title() {
            return (lit ? "Bright hall" : "Dark hall");
        }
    }
    public record Cellar(int depth) implements Room {
        /**
         * Returns a copy with {@code depth} set to the given value.
         *
         * @param depth the new value
         * @return the copy
         */
        public Cellar withDepth(int depth) {
            return new Cellar(depth);
        }
        @Override public String title() {
            return "Cellar at " + depth;
        }
    }
    public static String describe(Room r) {
        Nulls.param(r, "r");
        return r.title() + " / " + r.title();
    }
    public static void main(String[] args) {
        System.out.println(describe(new Hall(true)));
        System.out.println(describe(new Cellar(3)));
        final var h = new Hall(false);
        System.out.println(h.title());
    }
}

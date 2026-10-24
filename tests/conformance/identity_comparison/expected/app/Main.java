package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    private static final String NO_PACKAGE = new String();
    public static boolean isUnset(String packageName) {
        Nulls.param(packageName, "packageName");
        return Nulls.identical(packageName, NO_PACKAGE);
    }
    public enum Level { LOW, HIGH }
    public record Point(int x, int y) {
        /**
         * Returns a copy with {@code x} set to the given value.
         *
         * @param x the new value
         * @return the copy
         */
        public Point withX(int x) {
            return new Point(x, y);
        }
        /**
         * Returns a copy with {@code y} set to the given value.
         *
         * @param y the new value
         * @return the copy
         */
        public Point withY(int y) {
            return new Point(x, y);
        }
    }
    public static final class Name {
        public final String text;
        public Name(String text) {
            Nulls.param(text, "text");
            this.text = text;
        }
        @Override public boolean equals(@Nullable Object other) {
            if (this == other) {
                return true;
            }
            return other instanceof Name other$1 && text.equals(other$1.text);
        }
        @Override public int hashCode() {
            return text.hashCode();
        }
        public boolean sameAs(Name that) {
            Nulls.param(that, "that");
            return Nulls.identical(that, this);
        }
    }
    public static void main(String[] args) {
        System.out.println(isUnset(""));
        System.out.println(isUnset(NO_PACKAGE));
        final var a = new Name("a");
        final var b = new Name("a");
        System.out.println(Nulls.identical(a, a));
        System.out.println(Nulls.identical(a, b));
        System.out.println(!Nulls.identical(a, b));
        System.out.println(a.equals(b));
        System.out.println(a.sameAs(b));
        final var p = new Point(1, 2);
        final var q = new Point(1, 2);
        System.out.println(Nulls.identical(p, q));
        System.out.println(p.equals(q));
        final @Nullable String n = null;
        System.out.println(n == null);
        System.out.println(n != null);
        System.out.println(Nulls.identical(Level.LOW, Level.LOW));
        System.out.println(!Nulls.identical(Level.LOW, Level.HIGH));
    }
}

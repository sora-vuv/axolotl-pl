package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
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
    public static boolean same(String a, String b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return a.equals(b);
    }
    public static boolean samePoint(Point a, Point b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return !a.equals(b);
    }
    public static void main(String[] args) {
        System.out.println(same("a", "a"));
        System.out.println(same("a", "b"));
        System.out.println(same("ab", "a".concat("b")));
        System.out.println(samePoint(new Point(1, 2), new Point(1, 2)));
        System.out.println(samePoint(new Point(1, 2), new Point(3, 4)));
    }
}

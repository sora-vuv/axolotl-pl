package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    public record Person(String name, @Nullable String nickname) {
        /** Creates the record, checking the values of its fields. */
        public Person {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Person withName(String name) {
            return new Person(name, nickname);
        }
        /**
         * Returns a copy with {@code nickname} set to the given value.
         *
         * @param nickname the new value
         * @return the copy
         */
        public Person withNickname(@Nullable String nickname) {
            return new Person(name, nickname);
        }
    }
    public enum Color { RED, GREEN }
    public interface Shape {}
    public record Circle(int r) implements Shape {
        /**
         * Returns a copy with {@code r} set to the given value.
         *
         * @param r the new value
         * @return the copy
         */
        public Circle withR(int r) {
            return new Circle(r);
        }
    }
    public static boolean strings(String a, String b, @Nullable String c) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return a.equals(b) && !a.equals("x") && !java.util.Objects.equals(c, a) && !"k".equals(c);
    }
    public static boolean concatenated(String a, String b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return (a + b).equals("ab") && "ab".equals(a + b);
    }
    public static boolean dataClasses(Point p, Point q, @Nullable Point r) {
        Nulls.param(p, "p");
        Nulls.param(q, "q");
        return p.equals(q) && !p.equals(r) && r != null;
    }
    public static boolean fields(Person a, Person b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return a.name().equals(b.name()) && java.util.Objects.equals(a.nickname(), b.nickname()) && !java.util.Objects.equals(a.nickname(), b.name());
    }
    public static boolean lists(List<Integer> xs, List<Integer> ys) {
        Nulls.param(xs, "xs");
        Nulls.param(ys, "ys");
        return xs.equals(ys) && ((int) xs.get(0)) == ((int) ys.get(0)) && xs.size() == ys.size();
    }
    public static boolean javaObjects(Path a, Path b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return a.equals(b) && java.util.Objects.equals(a.getFileName(), b.getFileName());
    }
    public static boolean interfaces(Shape a, Shape b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return a.equals(b);
    }
    public static <T extends @Nullable Object> boolean generic(T a, T b, @Nullable T c) {
        return java.util.Objects.equals(a, b) && !java.util.Objects.equals(a, c);
    }
    public static boolean boxed(@Nullable Integer n, @Nullable Integer k, int m, @Nullable Long l) {
        return java.util.Objects.equals(n, k) && java.util.Objects.equals(n, m) && java.util.Objects.equals(m, n) && java.util.Objects.equals(n, 2) && java.util.Objects.equals(l, 3L) && !java.util.Objects.equals(l, 5L) && java.util.Objects.equals(3L, l);
    }
    public static boolean boxedKinds(@Nullable Boolean b, @Nullable Character c) {
        return java.util.Objects.equals(b, true) && java.util.Objects.equals(c, 'x') && java.util.Objects.equals('x', c);
    }
    public static boolean anyObject(Object o, Point p, Shape s, Circle c) {
        Nulls.param(o, "o");
        Nulls.param(p, "p");
        Nulls.param(s, "s");
        Nulls.param(c, "c");
        return o.equals(p) && p.equals(o) && !o.equals("x") && s.equals(c) && c.equals(s);
    }
    public static boolean widened(@Nullable Float f, @Nullable Double d) {
        return Nulls.same(f, 2f) && Nulls.same(d, 1.0) && Nulls.same(1.0, d);
    }
    public static boolean map(Map<String, Integer> m) {
        Nulls.param(m, "m");
        return java.util.Objects.equals(m.get("a"), 1000) && java.util.Objects.equals(m.get("a"), m.get("b")) && !java.util.Objects.equals(m.get("c"), 1000);
    }
    public static boolean primitives(int a, int b, long c, double d, boolean e) {
        return a == b && a == c && d == 1 && e == true && a != 4;
    }
    public static boolean enums(Color c, @Nullable Color d) {
        Nulls.param(c, "c");
        return c == d && c != Color.GREEN && d != null;
    }
    public static int lambdas(List<Person> people, Person wanted) {
        Nulls.param(people, "people");
        Nulls.param(wanted, "wanted");
        final var named = people.stream().filter(it -> it.name().equals(wanted.name())).map(Nulls.asGiven(it -> it.nickname())).toList();
        final var same = people.stream().filter(it -> it.equals(wanted)).toList();
        return named.size() + same.size();
    }
    public static void main(String[] args) {
        System.out.println(strings("a", "a", null));
        System.out.println(strings("a", "b", "a"));
        System.out.println(concatenated("a", "b"));
        System.out.println("a".concat("b").equals("ab"));
        System.out.println(dataClasses(new Point(1, 2), new Point(1, 2), new Point(3, 4)));
        System.out.println(dataClasses(new Point(1, 2), new Point(1, 3), null));
        System.out.println(fields(new Person("a", null), new Person("a", null)));
        System.out.println(fields(new Person("a", "b"), new Person("a", "b")));
        System.out.println(lists(List.of(1000, 2), List.of(1000, 2)));
        System.out.println(lists(List.of(1000, 2), List.of(1001, 2)));
        System.out.println(javaObjects(Path.of("a/b"), Path.of("a/b")));
        System.out.println(interfaces(new Circle(1), new Circle(1)));
        System.out.println(interfaces(new Circle(1), new Circle(2)));
        System.out.println(anyObject(new Point(1, 2), new Point(1, 2), new Circle(1), new Circle(1)));
        System.out.println(anyObject(new Point(1, 2), new Point(1, 2), new Circle(1), new Circle(2)));
        System.out.println(widened(2.0f, 1.0));
        System.out.println(widened(2.0f, null));
        System.out.println(generic("x", "x", null));
        System.out.println(generic(1000, 1000, 1000));
        System.out.println(boxed(2, 2, 2, 3L));
        System.out.println(boxed(null, null, 2, 3L));
        System.out.println(boxed(2, 2, 2, 5L));
        System.out.println(boxedKinds(true, 'x'));
        System.out.println(boxedKinds(null, 'x'));
        final var m = new HashMap<String, Integer>();
        m.put("a", 1000);
        m.put("b", 1000);
        System.out.println(map(m));
        m.put("c", 1000);
        System.out.println(map(m));
        System.out.println(primitives(3, 3, 3L, 1.0, true));
        System.out.println(enums(Color.RED, Color.RED));
        System.out.println(enums(Color.RED, null));
        System.out.println(lambdas(List.of(new Person("a", "x"), new Person("b", null)), new Person("a", "x")));
        final var parts = new ArrayList<String>();
        parts.add("ab");
        System.out.println(parts.get(0).equals("a" + "b"));
        System.out.println(!parts.get(0).equals("a" + "c"));
    }
}

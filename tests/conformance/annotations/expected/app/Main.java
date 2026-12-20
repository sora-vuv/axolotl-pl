package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    @Marker("record") public record Point(
            @Marker("x") int x, int y) {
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
    @Marker(value = "class", weight = 2, type = Integer.class, tags = {"a", "b"}) public static final class Counter {
        public final int start;
        @Marker("prop") public int count;
        public Counter(int start) {
            this.start = start;
            this.count = start;
        }
        @Marker(weight = -1) public int next(
                @Marker("p") int step) {
            count += step;
            return count;
        }
        @Override public String toString() {
            return "Counter " + count;
        }
    }
    @Marker("enum") public enum Color { RED, GREEN }
    @Deprecated public static int old() {
        return 1;
    }
    @Marker("value") public static final int limit =
            3;
    public static java.lang.reflect.Method method(Class<? extends @Nullable Object> c, String name) {
        Nulls.param(c, "c");
        Nulls.param(name, "name");
        return java.util.Objects.requireNonNull((Nulls.first(Nulls.stream(List.of(c.getDeclaredMethods())).filter(it -> it.getName().equals(name)).iterator())));
    }
    public static java.lang.reflect.Field field(Class<? extends @Nullable Object> c, String name) {
        Nulls.param(c, "c");
        Nulls.param(name, "name");
        return java.util.Objects.requireNonNull((Nulls.first(Nulls.stream(List.of(c.getDeclaredFields())).filter(it -> it.getName().equals(name)).iterator())));
    }
    @Marker("fn") public static void main(String[] args) {
        System.out.println(java.util.Objects.requireNonNull(method(Main.class, "main").getAnnotation(Marker.class)).value());
        final var counter = java.util.Objects.requireNonNull(Counter.class.getAnnotation(Marker.class));
        System.out.println(counter.value() + " " + counter.weight() + " " + counter.type().getSimpleName() + " " + List.of(counter.tags()));
        final var next = method(Counter.class, "next");
        System.out.println(java.util.Objects.requireNonNull(next.getAnnotation(Marker.class)).weight() + " " + java.util.Objects.requireNonNull(List.of(next.getParameters()).get(0).getAnnotation(Marker.class)).value());
        System.out.println(java.util.Objects.requireNonNull(field(Counter.class, "count").getAnnotation(Marker.class)).value());
        System.out.println(java.util.Objects.requireNonNull(field(Main.class, "limit").getAnnotation(Marker.class)).value());
        System.out.println(java.util.Objects.requireNonNull(Point.class.getAnnotation(Marker.class)).value() + " " + java.util.Objects.requireNonNull(List.of(Point.class.getRecordComponents()).get(0).getAnnotation(Marker.class)).value());
        System.out.println(java.util.Objects.requireNonNull(Color.class.getAnnotation(Marker.class)).value());
        System.out.println(method(Main.class, "old").isAnnotationPresent(Deprecated.class));
        System.out.println(new Counter(1).next(2) + " " + new Counter(3) + " " + old());
    }
}

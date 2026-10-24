package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static final int LIMIT = 3;
    public static final class Greeter {
        public final String title;
        public Greeter(String title) {
            Nulls.param(title, "title");
            this.title = title;
        }
        public String greet(String name) {
            Nulls.param(name, "name");
            return "Hello, $name";
        }
        public String heading() {
            return "== $title ==";
        }
        public String plain() {
            return "$unknown $L";
        }
    }
    public static String texts(int count) {
        final var format = "package $L; class $T { $S }";
        final var price = "costs $5 or $1";
        final var limit = "at most $LIMIT";
        final var total = "$count items";
        final var local = "$format";
        return format + price + limit + total + local + "$nobody";
    }
    public static void main(String[] args) {
        System.out.println(texts(2));
        System.out.println(new Greeter("t").plain());
    }
}

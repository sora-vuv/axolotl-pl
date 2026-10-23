package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@NullMarked public final class Main {
    private Main() {}
    @Service public static class Accounts {
        public final String owner;
        public Accounts(String owner) {
            Nulls.param(owner, "owner");
            this.owner = owner;
        }
        public String describe() {
            return "accounts of " + owner;
        }
        public <T extends @Nullable Object> int count(T... items) {
            java.util.List<T> items$ = Nulls.varargs(Nulls.param(items, "items"));
            return items$.size();
        }
    }
    @Configuration public static class Settings {
        public String name() {
            return "settings";
        }
    }
    public static class Ledger {
        @Transactional public String post(
                int amount) {
            return "posted " + amount;
        }
    }
    @Audited public static class Report {
        public String title() {
            return "report";
        }
    }
    public sealed interface Shape {
        int area();
    }
    @Service public static non-sealed class Circle implements Shape {
        public final int radius;
        public Circle(int radius) {
            this.radius = radius;
        }
        @Override public int area() {
            return 3 * radius * radius;
        }
    }
    @Service public static class Tally {
        public int calls = 0;
        @Transactional public void record() {
            calls += 1;
        }
        public int calls() {
            return calls;
        }
    }
    public static final class Plain {
        public String text() {
            return "plain";
        }
    }
    @Service public record Point(
            int x, int y) {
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
    public static void main(String[] args) {
        final var accounts = Proxies.around(new Accounts("ann"));
        System.out.println(accounts.describe() + ", " + accounts.count("a", "b"));
        System.out.println(Proxies.around(new Settings()).name());
        System.out.println(Proxies.around(new Ledger()).post(5));
        System.out.println(Proxies.around(new Report()).title());
        final Shape shape = Proxies.around(new Circle(2));
        final var kind = switch (shape) {
            case Circle shape$1 -> "a circle of area " + shape$1.area();
        };
        System.out.println(kind);
        final var tally = Proxies.around(new Tally());
        tally.record();
        tally.record();
        System.out.println("recorded " + tally.calls());
        System.out.println(new Plain().text() + " " + new Point(1, 2));
    }
}

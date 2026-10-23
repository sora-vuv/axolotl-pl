package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Check {
        String url();
        long millis();
    }
    public sealed interface Failure extends Check {
        String reason();
    }
    public record Good(String url, long millis) implements Check {
        /** Creates the record, checking the values of its fields. */
        public Good {
            Nulls.param(url, "url");
        }
        /**
         * Returns a copy with {@code url} set to the given value.
         *
         * @param url the new value
         * @return the copy
         */
        public Good withUrl(String url) {
            return new Good(url, millis);
        }
        /**
         * Returns a copy with {@code millis} set to the given value.
         *
         * @param millis the new value
         * @return the copy
         */
        public Good withMillis(long millis) {
            return new Good(url, millis);
        }
    }
    public record Bad(String url, long millis, String reason) implements Failure {
        /** Creates the record, checking the values of its fields. */
        public Bad {
            Nulls.param(url, "url");
            Nulls.param(reason, "reason");
        }
        /**
         * Returns a copy with {@code url} set to the given value.
         *
         * @param url the new value
         * @return the copy
         */
        public Bad withUrl(String url) {
            return new Bad(url, millis, reason);
        }
        /**
         * Returns a copy with {@code millis} set to the given value.
         *
         * @param millis the new value
         * @return the copy
         */
        public Bad withMillis(long millis) {
            return new Bad(url, millis, reason);
        }
        /**
         * Returns a copy with {@code reason} set to the given value.
         *
         * @param reason the new value
         * @return the copy
         */
        public Bad withReason(String reason) {
            return new Bad(url, millis, reason);
        }
    }
    public static List<Check> sortedByMillis(List<Check> checks) {
        Nulls.param(checks, "checks");
        return checks.stream().sorted((a, b) -> Long.compare(b.millis(), a.millis())).toList();
    }
    public static Consumer<Check> printer(List<String> lines) {
        Nulls.param(lines, "lines");
        return c -> lines.add(c.url());
    }
    public static String inherited(Failure f) {
        Nulls.param(f, "f");
        return f.url() + " " + f.reason();
    }
    public static Map<String, List<Failure>> reasons(List<Check> checks) {
        Nulls.param(checks, "checks");
        final var failing = checks.stream().filter(it -> it instanceof Failure it$1).<Failure>map(Failure.class::cast).toList();
        return Nulls.groupBy(Nulls.stream(failing), it -> it.reason());
    }
    public static void main(String[] args) {
        final List<Check> checks = List.<Check>of(new Good("a", 5L), new Bad("b", 9L, "timeout"), new Good("c", 7L), new Bad("d", 1L, "timeout"));
        System.out.println(sortedByMillis(checks).stream().map(Nulls.asGiven(it -> it.url())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        final var lines = new ArrayList<String>();
        checks.forEach(printer(lines));
        System.out.println(lines);
        System.out.println(inherited(new Bad("e", 2L, "refused")));
        final var byReason = reasons(checks);
        System.out.println((java.util.Objects.requireNonNull(byReason.get("timeout"))).stream().map(Nulls.nonNull(it -> it.url())).toList());
    }
}

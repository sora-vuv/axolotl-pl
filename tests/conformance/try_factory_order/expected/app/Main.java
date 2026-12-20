package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@NullMarked public final class Main {
    private Main() {}
    public static Result<Integer, String> append(List<String> xs) {
        Nulls.param(xs, "xs");
        xs.add("later");
        return new Ok<>(xs.size());
    }
    public static String describe(List<Object> before, int after) {
        Nulls.param(before, "before");
        return before.toString() + " -> " + after;
    }
    public static String wrapped(Result<List<Object>, String> before, int after) {
        Nulls.param(before, "before");
        return before.toString() + " -> " + after;
    }
    public static Result<String, String> snapshot() {
        final var xs = new ArrayList<String>();
        xs.add("first");
        final List<Object> $t1 = List.copyOf(xs);
        final var $t2 = append(xs);
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(describe($t1, Attempts.unwrap($t2)));
    }
    public static Result<String, String> labeled() {
        final var xs = new ArrayList<String>();
        xs.add("first");
        final List<Object> $t1 = List.copyOf(xs);
        final var $t2 = append(xs);
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(describe($t1, Attempts.unwrap($t2)));
    }
    public static Result<String, String> nested() {
        final var xs = new ArrayList<String>();
        xs.add("first");
        final Result<List<Object>, String> $t1 = new Ok<>(List.copyOf(xs));
        final var $t2 = append(xs);
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(wrapped($t1, Attempts.unwrap($t2)));
    }
    public static Result<String, String> viaJava() {
        final var xs = new ArrayList<String>();
        xs.add("first");
        final var $t1 = Receiver.open(xs);
        final java.util.List<java.lang.Object> $t2 = List.copyOf(xs);
        final var $t3 = append(xs);
        if ($t3.isErr()) return Attempts.propagate($t3);
        return new Ok<>($t1.take($t2, Attempts.unwrap($t3)));
    }
    public static Result<String, String> custom() {
        final var xs = new ArrayList<String>();
        xs.add("first");
        final var $t1 = Receiver.open(xs);
        final java.util.List<java.lang.Object> $t2 = Receiver.copyOf(xs);
        final var $t3 = append(xs);
        if ($t3.isErr()) return Attempts.propagate($t3);
        return new Ok<>($t1.take($t2, Attempts.unwrap($t3)).trim());
    }
    public static Result<String, String> nestedJava() {
        final var xs = new ArrayList<String>();
        xs.add("first");
        final var $t1 = Receiver.open(xs);
        final java.util.List<java.lang.Object> $t2 = List.copyOf(Receiver.of(xs));
        final var $t3 = append(xs);
        if ($t3.isErr()) return Attempts.propagate($t3);
        return new Ok<>($t1.take($t2, Attempts.unwrap($t3)));
    }
    public static String asText(List<Appendable> xs, int n) {
        Nulls.param(xs, "xs");
        return xs.size() + " -> " + n;
    }
    public static Result<Integer, String> appendText(List<StringBuilder> xs) {
        Nulls.param(xs, "xs");
        xs.add(new StringBuilder());
        return new Ok<>(xs.size());
    }
    public static <Appendable extends @Nullable Object> Result<String, String> shadow(List<StringBuilder> xs) {
        Nulls.param(xs, "xs");
        final List<java.lang.Appendable> $t1 = List.copyOf(xs);
        final var $t2 = appendText(xs);
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(asText($t1, Attempts.unwrap($t2)));
    }
    public static final class Reader<Appendable extends @Nullable Object> {
        public Result<String, String> run(List<StringBuilder> xs) {
            Nulls.param(xs, "xs");
            final List<java.lang.Appendable> $t1 = List.copyOf(xs);
            final var $t2 = appendText(xs);
            if ($t2.isErr()) return Attempts.propagate($t2);
            return new Ok<>(asText($t1, Attempts.unwrap($t2)));
        }
    }
    public static Result<Integer, String> next() {
        System.out.println("next");
        return new Err<>("absent");
    }
    public static int consume(Set<Integer> keys, int n) {
        Nulls.param(keys, "keys");
        return keys.size() + n;
    }
    public static Result<Integer, String> duplicate(int first, int second) {
        final Set<Integer> $t1 = Set.of(first, second);
        final var $t2 = next();
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(consume($t1, Attempts.unwrap($t2)));
    }
    public static Result<Integer, String> javaDuplicate(int first, int second) {
        final java.util.Set<java.lang.Integer> $t1 = Set.of(first, second);
        final var $t2 = next();
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(Receiver.consume($t1, Attempts.unwrap($t2)));
    }
    public static void main(String[] args) {
        System.out.println(snapshot());
        System.out.println(labeled());
        System.out.println(nested());
        System.out.println(viaJava());
        System.out.println(custom());
        System.out.println(nestedJava());
        System.out.println(shadow(new ArrayList<StringBuilder>()));
        System.out.println(new Reader<String>().run(new ArrayList<StringBuilder>()));
        try {
            System.out.println(duplicate(1, 1));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("duplicate");
        }
        try {
            System.out.println(javaDuplicate(1, 1));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("java duplicate");
        }
        System.out.println(duplicate(1, 2));
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

@NullMarked public final class Main {
    private Main() {}
    public static String describe(Exception e) {
        Nulls.param(e, "e");
        return "failed: " + e.toString();
    }
    public static void fetched(Future<Integer> one) {
        Nulls.param(one, "one");
        final var answer = Attempts.attempt(() -> one.get(), e -> describe(e));
        switch (answer) {
            case Ok(var answer$1) -> {
                System.out.println("when " + answer$1);
            }
            case Err(var answer$2) -> {
                System.out.println("when " + answer$2);
            }
        }
        if (answer instanceof Ok(var answer$3)) {
            System.out.println("if " + answer$3);
        }
    }
    public static String shown(Result<Integer, String> r) {
        Nulls.param(r, "r");
        return (r instanceof Ok(var r$1) ? "ok " + (r$1 + 1) : "err");
    }
    public static void leaves(Result<Integer, String> r) {
        Nulls.param(r, "r");
        if (r instanceof Err(var r$1)) {
            System.out.println("error " + r$1.length());
            return;
        }
        System.out.println("value " + Attempts.unwrap(r));
    }
    public static void main(String[] args) {
        fetched(CompletableFuture.completedFuture(1));
        System.out.println(shown(new Ok<>(2)));
        System.out.println(shown(new Err<>("no")));
        leaves(new Ok<>(3));
        leaves(new Err<>("bad"));
    }
}

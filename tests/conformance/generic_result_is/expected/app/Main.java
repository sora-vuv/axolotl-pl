package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.concurrent.Callable;

@NullMarked public final class Main {
    private Main() {}
    public static String yes(boolean b) {
        return (b ? "yes" : "no");
    }
    public static void main(String[] args) {
        final var outcome = Retry.run(() -> "done");
        System.out.println(yes(outcome instanceof Outcome.Success(var outcome$1, var outcome$2)));
        System.out.println(outcome.attempts());
        final var other = Retry.failing(() -> 3);
        System.out.println(yes(other instanceof Outcome.Success(var other$3, var other$4)) + " " + yes(other instanceof Outcome.GaveUp(var other$5, var other$6)));
        if (outcome instanceof Outcome.Success(var outcome$7, var outcome$8)) {
            System.out.println(outcome$8);
        }
        final Outcome<String> boxed = Retry.run(() -> "typed");
        System.out.println(yes(boxed instanceof Outcome.Success<String> boxed$9));
    }
}

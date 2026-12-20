package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.concurrent.Callable;
import app.Outcome.Success;
import app.Outcome.GaveUp;

@NullMarked public final class Retry {
    private Retry() {}
    public static <T> Outcome<T> run(Callable<T> task) {
        Nulls.param(task, "task");
        final var r = Attempts.attempt(() -> task.call(), e -> e);
        if (r instanceof Ok(var r$1)) {
            return new Success<T>(r$1, List.of("ok"));
        }
        return new GaveUp<T>(Nulls.or(Attempts.unwrapError(r).getMessage(), () -> "failed"), List.of("failed"));
    }
    public static <T> Outcome<T> failing(Callable<T> task) {
        Nulls.param(task, "task");
        return new GaveUp<T>("no", List.of());
    }
}

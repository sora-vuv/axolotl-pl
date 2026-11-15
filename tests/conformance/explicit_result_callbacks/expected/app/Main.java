package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@NullMarked public final class Main {
    private Main() {}
    public static final AtomicInteger started = new AtomicInteger();
    public static final AtomicInteger transformed = new AtomicInteger();
    public static final AtomicInteger flattened = new AtomicInteger();
    public static final AtomicInteger recovered = new AtomicInteger();
    public static Result<Integer, String> parse(String text) {
        Nulls.param(text, "text");
        return Attempts.attempt(() -> Integer.parseInt(text), $ex1 -> "invalid");
    }
    public static CompletableFuture<Result<Integer, String>> pipeline(String input, Executor executor) {
        Nulls.param(input, "input");
        Nulls.param(executor, "executor");
        return CompletableFuture.<String>supplyAsync(() -> {
            if (!Thread.currentThread().isVirtual()) {
                throw new IllegalStateException("expected virtual worker");
            }
            started.incrementAndGet();
            if (input.equals("throw")) {
                throw new IllegalStateException("worker failure");
            }
            return input;
        },
                executor)
                .<Result<Integer, String>>thenApply(text -> {
            final var $t1 = parse(text);
            if ($t1.isErr()) return Attempts.propagate($t1);
            final var number = Attempts.unwrap($t1);
            if (number < 0) {
                return new Err<>("negative");
            }
            transformed.incrementAndGet();
            return new Ok<>(Math.multiplyExact(number, 2));
        })
                .<Result<Integer, String>>thenCompose(result -> {
            flattened.incrementAndGet();
            return CompletableFuture.<Result<Integer, String>>completedFuture(result);
        })
                .<Result<Integer, String>>handle((result, error) -> {
            if (error != null) {
                recovered.incrementAndGet();
                return new Err<>("worker-failed");
            }
            return java.util.Objects.requireNonNull(result);
        });
    }
    public static void batch(List<String> inputs) {
        Nulls.param(inputs, "inputs");
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            final var pending = new ArrayList<CompletableFuture<Result<Integer, String>>>();
            for (final var input : inputs) {
                pending.add(pipeline(input, executor));
            }
            CompletableFuture.allOf(Nulls.arrayOf(pending, CompletableFuture.class)).join();
            for (final var future : pending) {
                System.out.println(future.join());
            }
        }
        System.out.println("counts=" + started.get() + ":" + transformed.get() + ":" + flattened.get() + ":" + recovered.get());
    }
    public static void ordered() {
        final var events = new ArrayList<String>();
        final var left = new CompletableFuture<Result<Integer, String>>();
        final var right = new CompletableFuture<Result<Integer, String>>();
        final var first = left.<Result<Integer, String>>thenApply(result -> {
            events.add("first");
            final var $t1 = result;
            if ($t1.isErr()) return Attempts.propagate($t1);
            final var number = Attempts.unwrap($t1);
            return new Ok<>(number + 1);
        });
        final var second = right.<Result<Integer, String>>thenApply(result -> {
            events.add("second");
            final var $t2 = result;
            if ($t2.isErr()) return Attempts.propagate($t2);
            final var number = Attempts.unwrap($t2);
            return new Ok<>(number + 1);
        });
        right.complete(new Ok<>(2));
        left.complete(new Err<>("blocked"));
        System.out.println("completion=" + events);
        System.out.println("ordered=" + List.of(first.join(), second.join()));
    }
    public static Result<Integer, String> handled(CompletableFuture<@Nullable String> future) {
        Nulls.param(future, "future");
        return future.<Result<Integer, String>>handle((text, error) -> {
            if (error != null) {
                return new Err<>("exception");
            }
            if (text == null) {
                return new Err<>("null");
            }
            final var $t1 = parse(text);
            if ($t1.isErr()) return Attempts.propagate($t1);
            final var number = Attempts.unwrap($t1);
            return new Ok<>(number);
        })
                .join();
    }
    public static void main(String[] args) {
        final var inputs = List.of(args);
        batch((inputs.isEmpty() ? List.of("21", "bad", "-1", "1073741824", "throw", "0") : inputs));
        ordered();
        System.out.println(handled(CompletableFuture.<@Nullable String>completedFuture("9")));
        System.out.println(handled(CompletableFuture.<@Nullable String>completedFuture(null)));
        System.out.println(handled(CompletableFuture.<@Nullable String>failedFuture(new IllegalStateException("failure"))));
    }
}

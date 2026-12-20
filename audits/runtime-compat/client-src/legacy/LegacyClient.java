package legacy;

import axl.lang.Console;
import axl.lang.Contract;
import axl.lang.Err;
import axl.lang.Nulls;
import axl.lang.Ok;
import axl.lang.Result;
import axl.lang.ThrowingCall;
import axl.lang.ThrowingSupplier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** A legacy invoice reader plus assertions for the helpers used by its generated-code equivalent. */
public final class LegacyClient {
    private static int checks;

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
    }

    private static Throwable expect(Class<? extends Throwable> type, String message, ThrowingSupplier<?> action) {
        try {
            action.get();
        } catch (Throwable error) {
            check(type.isInstance(error), "exception type: " + error);
            if (message != null) check(message.equals(error.getMessage()), "exception message: " + error);
            return error;
        }
        throw new AssertionError("missing exception " + type.getName());
    }

    private static Result<Integer, String> parse(String text) {
        return Result.attempt(() -> Integer.parseInt(text), error -> "invalid:" + text);
    }

    private static Result<Integer, String> invoice(Path file) {
        Result<List<String>, IOException> read = Result.attempt(() -> Files.readAllLines(file), error -> error, IOException.class);
        if (read.isErr()) return Result.propagate(read.mapErr(error -> "read:" + error.getClass().getSimpleName()));
        int total = 0;
        for (String line : Result.unwrap(read)) {
            String[] parts = line.split(",");
            Result<Integer, String> quantity = parse(parts[0]);
            if (quantity.isErr()) return Result.propagate(quantity);
            Result<Integer, String> cents = parse(parts[1]);
            if (cents.isErr()) return Result.propagate(cents);
            total += Result.unwrap(quantity) * Result.unwrap(cents);
        }
        return new Ok<>(total);
    }

    private static void helpers() {
        Result<Integer, String> ok = parse("21");
        Result<Integer, String> bad = parse("oops");
        check(ok.isOk() && !ok.isErr(), "Ok predicates");
        check(bad.isErr() && !bad.isOk(), "Err predicates");
        check(ok.map(n -> n * 2).equals(new Ok<>(42)), "map Ok");
        check(bad.map(n -> { throw new AssertionError("map on Err"); }).equals(new Err<>("invalid:oops")), "map skips Err");
        check(ok.mapErr(error -> { throw new AssertionError("mapErr on Ok"); }).equals(new Ok<>(21)), "mapErr skips Ok");
        check(bad.mapErr(String::length).equals(new Err<>(12)), "mapErr Err");
        check(ok.getOrElse(99) == 21 && bad.getOrElse(99) == 99, "getOrElse");
        check(Result.unwrap(ok) == 21 && Result.unwrapError(bad).equals("invalid:oops"), "unwrap paths");
        Result<Long, Object> widened = Result.propagate(bad);
        check(widened.equals(new Err<>("invalid:oops")), "propagate widens value/error types");
        check(new Ok<>(null).value() == null && new Err<>(null).error() == null, "nullable record payloads");
        check(new Ok<>(21).hashCode() == new Ok<>(21).hashCode(), "record hashCode");
        check(new Err<>("bad").toString().equals("Err[error=bad]"), "record toString/accessor");
        expect(IllegalStateException.class, "unwrap on Err", () -> Result.unwrap(bad));
        expect(IllegalStateException.class, "unwrapError on Ok", () -> Result.unwrapError(ok));
        expect(IllegalStateException.class, "propagate on Ok", () -> Result.propagate(ok));
        check(Result.orThrow(() -> "valid", error -> new IllegalArgumentException(error)).equals("valid"), "orThrow success");
        IOException io = new IOException("disk");
        Throwable wrapped = expect(IllegalStateException.class, "wrapped", () -> Result.orThrow(() -> { throw io; }, error -> new IllegalStateException("wrapped", error)));
        check(wrapped.getCause() == io, "orThrow cause identity");
        Result<String, String> typed = Result.attempt(() -> { throw io; }, error -> error.getMessage(), IOException.class);
        check(typed.equals(new Err<>("disk")), "typed attempt catches matching checked exception");
        check(Result.orThrow(() -> "typed", error -> new IllegalStateException(error), IOException.class).equals("typed"), "typed orThrow success");
        Throwable typedWrapped = expect(IllegalStateException.class, "typed wrapped", () -> Result.orThrow(() -> { throw io; }, error -> new IllegalStateException("typed wrapped", error), IOException.class));
        check(typedWrapped.getCause() == io, "typed orThrow cause identity");
        IllegalArgumentException other = new IllegalArgumentException("unmatched");
        check(expect(IllegalArgumentException.class, "unmatched", () -> Result.attempt(() -> { throw other; }, error -> "wrong", IOException.class)) == other, "typed attempt passes other exception unchanged");
        check(expect(IllegalArgumentException.class, "unmatched", () -> Result.orThrow(() -> { throw other; }, error -> new IllegalStateException("wrong"), IOException.class)) == other, "typed orThrow passes other exception unchanged");
        AssertionError fatal = new AssertionError("fatal");
        check(expect(AssertionError.class, "fatal", () -> Result.attempt(() -> { throw fatal; }, error -> "wrong")) == fatal, "untyped attempt passes Error unchanged");
        check(expect(AssertionError.class, "fatal", () -> Result.attempt(() -> { throw fatal; }, error -> "wrong", IOException.class)) == fatal, "typed attempt passes Error unchanged");
        try {
            Result.mayThrow(IOException.class);
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
        check(true, "mayThrow links and does not throw");
    }

    private static void interrupts() {
        Thread.interrupted();
        Result<String, String> a = Result.attempt(() -> { throw new InterruptedException("pause"); }, error -> {
            check(Thread.currentThread().isInterrupted(), "attempt handler sees interrupt");
            return "interrupted";
        });
        check(a.equals(new Err<>("interrupted")) && Thread.interrupted(), "attempt preserves flag");
        expect(IllegalStateException.class, "pause", () -> Result.orThrow(() -> { throw new InterruptedException("pause"); }, error -> {
            check(Thread.currentThread().isInterrupted(), "orThrow handler sees interrupt");
            return new IllegalStateException(error.getMessage());
        }));
        check(Thread.interrupted(), "orThrow preserves flag");
        Result<String, String> b = Result.attempt(() -> { throw new InterruptedException("pause"); }, error -> {
            check(Thread.currentThread().isInterrupted(), "typed attempt handler sees interrupt");
            return error.getMessage();
        }, InterruptedException.class);
        check(b.equals(new Err<>("pause")) && Thread.interrupted(), "typed attempt preserves flag");
        expect(IllegalStateException.class, "pause", () -> Result.orThrow(() -> { throw new InterruptedException("pause"); }, error -> {
            check(Thread.currentThread().isInterrupted(), "typed orThrow handler sees interrupt");
            return new IllegalStateException(error.getMessage());
        }, InterruptedException.class));
        check(Thread.interrupted(), "typed orThrow preserves flag");
    }

    private static void nullHelpers() {
        check(Nulls.or((Integer) null, 7) == 7 && Nulls.or((Long) null, 9L) == 9L, "numeric fallbacks");
        check(Nulls.or((Float) null, 2.0f) == 2.0f, "float fallback");
        check(Double.doubleToRawLongBits(Nulls.or((Double) null, -0.0)) == Double.doubleToRawLongBits(-0.0), "double fallback signed zero");
        check(Nulls.or((String) null, (Nulls.Fallback<String>) () -> "fallback").equals("fallback"), "lazy fallback interface");
        check(Nulls.or("existing", (Nulls.Fallback<String>) () -> { throw new AssertionError(); }).equals("existing"), "fallback laziness");
        check(Nulls.map(null, value -> { throw new AssertionError(); }) == null, "safe call skips null");
        check(Nulls.map("hello", String::length) == 5, "safe call maps value");
        check(Nulls.toLong(3).equals(3L) && Nulls.toFloat(3).equals(3.0f) && Nulls.toDouble(3).equals(3.0), "numeric conversion helpers");
        check(Nulls.toLong(null) == null && Nulls.toChar(65) == 'A', "null numeric conversion and character");
        check(Nulls.same(1, 1L) && !Nulls.same(Double.NaN, Double.NaN), "legacy numeric equality");
        check(!Nulls.same(new String("a"), new String("a")), "legacy identity semantics stay identity");
        check(Nulls.typed("typed").value().equals("typed") && Nulls.inferred(4).value() == 4 && Nulls.present(5).value() == 5, "helper records");
        check(Nulls.<String, Integer>nonNull(String::length).apply("abc") == 3, "nonNull SAM linkage");
        check(Nulls.<String, String>nullable(value -> null).apply("a") == null, "nullable SAM linkage");
        check(Nulls.<String, String>asGiven(value -> value).apply("a").equals("a"), "asGiven SAM linkage");
        check(Nulls.first(List.of("first").iterator()).equals("first") && Nulls.first(List.of().iterator()) == null, "first helper");
        check(Nulls.nonNulls(java.util.stream.Stream.of("a", null, "b")).toList().equals(List.of("a", "b")), "nonNulls helper");
        String[] array = Nulls.arrayOf(List.of("a", "b"), String.class);
        check(array.length == 2 && array[1].equals("b"), "generic array interop");
        check(Nulls.stream(List.of(1, 2)).count() == 2 && Nulls.stream(java.util.stream.Stream.of(1)).count() == 1, "stream overloads");
        check(Nulls.param("value", "name").equals("value") && Nulls.sure("value").equals("value"), "parameter and assertion helpers");
        expect(NullPointerException.class, null, () -> Nulls.param(null, "name"));
    }

    public static void main(String[] args) throws Exception {
        Path data = Path.of(args[0]);
        Path expectedRuntime = Path.of(args[1]).toRealPath();
        for (Class<?> type : List.of(Result.class, Ok.class, Err.class, Nulls.class, ThrowingCall.class, ThrowingSupplier.class, Contract.class, Console.class)) {
            Path actual = Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
            check(actual.equals(expectedRuntime), "runtime source for " + type + ": " + actual);
        }
        check(invoice(data.resolve("valid.csv")).equals(new Ok<>(1700)), "valid invoice");
        check(invoice(data.resolve("invalid.csv")).equals(new Err<>("invalid:oops")), "invalid invoice");
        check(invoice(data.resolve("missing.csv")).equals(new Err<>("read:NoSuchFileException")), "missing invoice");
        System.out.println("invoices: Ok[value=1700], Err[error=invalid:oops], Err[error=read:NoSuchFileException]");
        helpers();
        interrupts();
        nullHelpers();
        System.out.println("PASS: " + checks + " legacy assertions; interrupts cleared after checks");
    }
}

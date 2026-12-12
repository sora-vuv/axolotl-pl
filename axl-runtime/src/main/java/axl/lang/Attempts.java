package axl.lang;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * Support for the Java that the Axolotl compiler writes for {@code attempt} and {@code try}.
 *
 * <p>This class is public only because generated code in other packages calls it. It is not for direct use: the
 * methods may change or move in any release, and the Java the compiler writes is not an interface. Java and Kotlin
 * code reads a {@link Result} with its own methods, such as {@link Result#map}, {@link Result#getOrElse}
 * and {@link Result#fold}, or with a {@code switch} over {@link Ok} and {@link Err}.
 */
@NullMarked
public final class Attempts {
    private Attempts() {}
    public static <T extends @Nullable Object, E extends @Nullable Object> Result<T, E> attempt(ThrowingSupplier<T> x, Function<Exception, E> y) {
        try { return new Ok<>(x.get()); } catch (Exception ex) { keepInterrupt(ex); return new Err<>(y.apply(ex)); }
    }
    // `attempt X else e -> throw Y`: the value of X, or Y thrown instead of an Err.
    public static <T extends @Nullable Object> T orThrow(ThrowingSupplier<T> x, Function<Exception, ? extends RuntimeException> y) {
        try { return x.get(); } catch (Exception ex) { keepInterrupt(ex); throw y.apply(ex); }
    }
    // `attempt X else e: IOException -> Y`: only an exception of that class becomes an Err; any other is thrown on.
    public static <T extends @Nullable Object, X extends Throwable, E extends @Nullable Object> Result<T, E> attempt(ThrowingCall<T, X> x, Function<? super X, E> y, Class<X> type) {
        try { return new Ok<>(x.get()); } catch (Throwable ex) { return new Err<>(y.apply(caught(ex, type))); }
    }
    public static <T extends @Nullable Object, X extends Throwable> T orThrow(ThrowingCall<T, X> x, Function<? super X, ? extends RuntimeException> y, Class<X> type) {
        try { return x.get(); } catch (Throwable ex) { throw y.apply(caught(ex, type)); }
    }
    // Starts the body of the statement `attempt X else e: IOException -> Y`: javac then accepts the catch of a checked
    // exception that X does not declare, as it accepts the value form's ThrowingCall; Axolotl code throws them undeclared.
    public static <X extends Throwable> void mayThrow(Class<X> type) throws X { }
    // Ends the body of an override of a Java method: what that method declares is thrown on as its `throws` would.
    public static RuntimeException passOn(Throwable ex) {
        throw Attempts.<RuntimeException>sneaky(ex);
    }
    // The exception as the class the handler takes; another one is thrown on as it is.
    private static <X extends Throwable> X caught(Throwable ex, Class<X> type) {
        if (!type.isInstance(ex)) throw Attempts.<RuntimeException>sneaky(ex);
        keepInterrupt(ex);
        return type.cast(ex);
    }
    // Throws what the handler does not take as it is: the body's ThrowingCall leaves it unchecked or an error.
    @SuppressWarnings("unchecked")
    private static <X extends Throwable> RuntimeException sneaky(Throwable ex) throws X { throw (X) ex; }
    // Catching InterruptedException clears the flag; setting it again lets a loop over isInterrupted() end.
    private static void keepInterrupt(Throwable ex) {
        if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
    }
    // for `try`: the value from Ok
    public static <T extends @Nullable Object> T unwrap(Result<T, ?> r) {
        if (r instanceof Ok<T, ?>(var v)) return v;
        throw new IllegalStateException("unwrap on Err");
    }
    // mapResult writes to a list whose element type can be wider than the mapper's value.
    // Ordinary try keeps the exact T in unwrap so inferred locals retain its nullness.
    public static <T extends @Nullable Object> T mappedValue(Result<? extends T, ?> r) {
        return unwrap(r);
    }
    // for `r.error()` after `if (r is Ok) { return }`: the error from Err
    public static <E extends @Nullable Object> E unwrapError(Result<?, E> r) {
        if (r instanceof Err<?, E>(var e)) return e;
        throw new IllegalStateException("unwrapError on Ok");
    }
    // for `try`: the same Err with a new T (U and E are inferred from the function return type, whose
    // error type may be a supertype of the error, such as a sealed interface the error implements)
    public static <T extends @Nullable Object, U extends @Nullable Object, E extends @Nullable Object> Result<U, E> propagate(Result<T, ? extends E> r) {
        if (r instanceof Err<T, ? extends E>(var e)) return new Err<>(e);
        throw new IllegalStateException("propagate on Ok");
    }
}

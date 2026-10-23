package axl.lang;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
// Null-marked so that NullAway checks the value type: Ok(null) does not fit Result<String, E>.
@NullMarked
public sealed interface Result<T extends @Nullable Object, E extends @Nullable Object> permits Ok, Err {
    // The static methods below are what code compiled by 0.3.0 calls; the compiler now writes calls of Attempts.
    /** @deprecated for generated code only; moved to {@link Attempts#attempt(ThrowingSupplier, Function)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <T extends @Nullable Object, E extends @Nullable Object> Result<T, E> attempt(ThrowingSupplier<T> x, Function<Exception, E> y) {
        return Attempts.attempt(x, y);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#orThrow(ThrowingSupplier, Function)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <T extends @Nullable Object> T orThrow(ThrowingSupplier<T> x, Function<Exception, ? extends RuntimeException> y) {
        return Attempts.orThrow(x, y);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#attempt(ThrowingCall, Function, Class)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <T extends @Nullable Object, X extends Throwable, E extends @Nullable Object> Result<T, E> attempt(ThrowingCall<T, X> x, Function<? super X, E> y, Class<X> type) {
        return Attempts.attempt(x, y, type);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#orThrow(ThrowingCall, Function, Class)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <T extends @Nullable Object, X extends Throwable> T orThrow(ThrowingCall<T, X> x, Function<? super X, ? extends RuntimeException> y, Class<X> type) {
        return Attempts.orThrow(x, y, type);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#mayThrow(Class)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <X extends Throwable> void mayThrow(Class<X> type) throws X { }
    /** @deprecated for generated code only; moved to {@link Attempts#passOn(Throwable)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static RuntimeException passOn(Throwable ex) {
        return Attempts.passOn(ex);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#unwrap(Result)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <T extends @Nullable Object> T unwrap(Result<T, ?> r) {
        return Attempts.unwrap(r);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#unwrapError(Result)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <E extends @Nullable Object> E unwrapError(Result<?, E> r) {
        return Attempts.unwrapError(r);
    }
    /** @deprecated for generated code only; moved to {@link Attempts#propagate(Result)}. */
    @Deprecated(since = "0.4.0", forRemoval = true)
    static <T extends @Nullable Object, U extends @Nullable Object, E extends @Nullable Object> Result<U, E> propagate(Result<T, ? extends E> r) {
        return Attempts.propagate(r);
    }
    default boolean isOk() { return this instanceof Ok; }
    default boolean isErr() { return this instanceof Err; }
    // Converts the value of an Ok and keeps an Err as it is.
    default <U extends @Nullable Object> Result<U, E> map(Function<? super T, ? extends U> f) {
        if (this instanceof Ok<T, E>(var v)) return new Ok<>(f.apply(v));
        return new Err<>(((Err<T, E>) this).error());
    }
    // Converts the value of an Ok to another Result, as a function that returns one does; an Err stays as it is.
    default <U extends @Nullable Object> Result<U, E> flatMap(Function<? super T, ? extends Result<? extends U, ? extends E>> f) {
        if (this instanceof Ok<T, E>(var v)) {
            Result<? extends U, ? extends E> next = f.apply(v);
            if (next instanceof Ok<? extends U, ? extends E>(var u)) return new Ok<>(u);
            return new Err<>(((Err<? extends U, ? extends E>) next).error());
        }
        return new Err<>(((Err<T, E>) this).error());
    }
    // The value of an Ok, or the fallback for an Err.
    default T getOrElse(T fallback) {
        if (this instanceof Ok<T, E>(var v)) return v;
        return fallback;
    }
    // Converts the error, so that `try` works where the function returns another error type.
    default <F extends @Nullable Object> Result<T, F> mapErr(Function<? super E, ? extends F> f) {
        if (this instanceof Err<T, E>(var e)) return new Err<>(f.apply(e));
        return new Ok<>(((Ok<T, E>) this).value());
    }
}

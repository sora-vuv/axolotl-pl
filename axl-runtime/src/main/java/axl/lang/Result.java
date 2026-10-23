package axl.lang;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * Either the value of a call that worked ({@link Ok}) or the reason it failed ({@link Err}).
 *
 * <p>Axolotl functions return a {@code Result<T, E>} for failures a caller is expected to handle, where Java would
 * throw a checked exception. A library written in Axolotl shows it in its signatures, and Java and Kotlin callers read
 * it with the methods below or by matching on the two records. {@code Result} is sealed: {@code Ok} and {@code Err}
 * are its only implementations.
 *
 * <p>From Java 21, a {@code switch} needs no {@code default}:
 * <pre>{@code
 * String text = switch (result) {
 *     case Ok<Integer, String>(var n) -> "got " + n;
 *     case Err<Integer, String>(var e) -> "failed: " + e;
 * };
 * }</pre>
 *
 * <p>From Kotlin, import {@code axl.lang.Result}: without the import the name means {@code kotlin.Result}. A
 * {@code when} needs no {@code else}, {@code isOk} is a property of the interface, and the records have the properties
 * {@code value} and {@code error}:
 * <pre>{@code
 * when (result) {
 *     is Ok -> println(result.value)
 *     is Err -> println(result.error)
 * }
 * }</pre>
 * Writing a constructor, {@code Ok<Int, String>(1)}, needs both type arguments.
 *
 * <p>The types are null-marked (JSpecify): the value of an {@code Ok} is null only where the type argument is
 * nullable, as in {@code Result<@Nullable String, E>}, which Axolotl writes {@code Result<String?, E>}.
 *
 * @param <T> the type of the value of an {@link Ok}
 * @param <E> the type of the error of an {@link Err}
 */
@NullMarked
public sealed interface Result<T extends @Nullable Object, E extends @Nullable Object> permits Ok, Err {
    /** Whether this is an {@link Ok}. */
    default boolean isOk() { return this instanceof Ok; }
    /** Whether this is an {@link Err}. */
    default boolean isErr() { return this instanceof Err; }
    /**
     * Converts the value of an {@link Ok} and keeps an {@link Err} as it is.
     *
     * @param f converts the value; it is not called for an {@code Err}
     * @param <U> the type of the converted value
     * @return an {@code Ok} of the converted value, or this {@code Err}'s error in a new {@code Err}
     */
    default <U extends @Nullable Object> Result<U, E> map(Function<? super T, ? extends U> f) {
        if (this instanceof Ok<T, E>(var v)) return new Ok<>(f.apply(v));
        return new Err<>(((Err<T, E>) this).error());
    }
    /**
     * Converts the value of an {@link Ok} to another {@code Result}, as a function that returns one does; an
     * {@link Err} stays as it is.
     *
     * @param f gives the next step from the value; it is not called for an {@code Err}
     * @param <U> the value type of the next step
     * @return what {@code f} returned, or this {@code Err}'s error in a new {@code Err}
     */
    default <U extends @Nullable Object> Result<U, E> flatMap(Function<? super T, ? extends Result<? extends U, ? extends E>> f) {
        if (this instanceof Ok<T, E>(var v)) {
            Result<? extends U, ? extends E> next = f.apply(v);
            if (next instanceof Ok<? extends U, ? extends E>(var u)) return new Ok<>(u);
            return new Err<>(((Err<? extends U, ? extends E>) next).error());
        }
        return new Err<>(((Err<T, E>) this).error());
    }
    /**
     * The value of an {@link Ok}, or the fallback for an {@link Err}.
     *
     * @param fallback what an {@code Err} gives; it is always evaluated, as any argument is
     * @return the value or the fallback
     */
    default T getOrElse(T fallback) {
        if (this instanceof Ok<T, E>(var v)) return v;
        return fallback;
    }
    /**
     * The value of an {@link Ok}, or null for an {@link Err}. Where the value type is itself nullable, null does not
     * tell the two apart: use {@link #isOk()} or a {@code switch} then.
     *
     * @return the value or null
     */
    default @Nullable T getOrNull() {
        if (this instanceof Ok<T, E>(var v)) return v;
        return null;
    }
    /**
     * The value of an {@link Ok}; for an {@link Err} it throws, as {@link java.util.Optional#orElseThrow()} does for
     * an empty one. If the error is an unchecked exception ({@link RuntimeException} or {@link Error}) that exception
     * is thrown itself; any other error, including a checked exception, is thrown in an {@link ErrException} that
     * carries it, so that callers need no {@code throws} clause.
     *
     * @return the value
     * @throws RuntimeException the error of an {@code Err} that is one
     * @throws Error the error of an {@code Err} that is one
     * @throws ErrException for any other error
     */
    default T orElseThrow() {
        if (this instanceof Ok<T, E>(var v)) return v;
        Object error = ((Err<T, E>) this).error();
        if (error instanceof RuntimeException unchecked) throw unchecked;
        if (error instanceof Error unchecked) throw unchecked;
        throw new ErrException(error);
    }
    /**
     * Turns either case into one result: {@code onOk} for the value of an {@link Ok}, {@code onErr} for the error of
     * an {@link Err}. Only one of them is called.
     *
     * @param onOk gives the result for a value
     * @param onErr gives the result for an error
     * @param <R> the type of the result
     * @return what the function for this case returned
     */
    default <R extends @Nullable Object> R fold(Function<? super T, ? extends R> onOk, Function<? super E, ? extends R> onErr) {
        if (this instanceof Ok<T, E>(var v)) return onOk.apply(v);
        return onErr.apply(((Err<T, E>) this).error());
    }
    /**
     * Converts the error of an {@link Err} and keeps an {@link Ok} as it is. Axolotl's {@code try} uses it where the
     * function returns another error type.
     *
     * @param f converts the error; it is not called for an {@code Ok}
     * @param <F> the type of the converted error
     * @return an {@code Err} of the converted error, or this {@code Ok}'s value in a new {@code Ok}
     */
    default <F extends @Nullable Object> Result<T, F> mapErr(Function<? super E, ? extends F> f) {
        if (this instanceof Err<T, E>(var e)) return new Err<>(f.apply(e));
        return new Ok<>(((Ok<T, E>) this).value());
    }
    // What code compiled by 0.3.0 calls: the helpers moved to Attempts. Remove them in 0.5.0 or later.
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
}

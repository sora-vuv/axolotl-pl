package axl.lang;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * The {@link Result} of a call that failed, holding the reason.
 *
 * <p>In Kotlin, {@code err.error} reads the error. {@code Err} is a record, so Java 21 can take it apart in a pattern:
 * {@code case Err<Integer, String>(var e) -> ...} or, with the type arguments inferred, {@code case Err(var e) -> ...}.
 * Two {@code Err} are equal when their errors are equal. To get the error
 * out as an exception, see {@link Result#orElseThrow()}.
 *
 * @param error the error; null only where the error type is declared nullable
 * @param <T> the type of the value of the {@code Result} this stands for; an {@code Err} never holds one
 * @param <E> the type of the error
 */
@NullMarked
public record Err<T extends @Nullable Object, E extends @Nullable Object>(E error) implements Result<T, E> {}

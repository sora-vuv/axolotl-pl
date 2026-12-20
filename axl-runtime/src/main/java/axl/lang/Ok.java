package axl.lang;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * The {@link Result} of a call that worked, holding its value.
 *
 * <p>In Kotlin, {@code ok.value} reads the value. {@code Ok} is a record, so Java 21 can take it apart in a pattern:
 * {@code case Ok<Integer, String>(var n) -> ...} or, with the type arguments inferred, {@code case Ok(var n) -> ...}.
 * Two {@code Ok} are equal when their values are equal.
 *
 * @param value the value; null only where the value type is declared nullable, such as {@code Result<String?, E>}
 * @param <T> the type of the value
 * @param <E> the type of the error of the {@code Result} this stands for; an {@code Ok} never holds one
 */
@NullMarked
public record Ok<T extends @Nullable Object, E extends @Nullable Object>(T value) implements Result<T, E> {}

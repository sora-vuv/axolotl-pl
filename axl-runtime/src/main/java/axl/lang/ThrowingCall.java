package axl.lang;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * The body of {@code attempt body else e: IOException -> handler}: Java checks that the body throws no checked
 * exception but the one the handler takes. For generated code.
 *
 * @param <T> the type of the value
 * @param <X> the exception the handler takes
 */
@NullMarked
@FunctionalInterface public interface ThrowingCall<T extends @Nullable Object, X extends Throwable> { T get() throws X; }

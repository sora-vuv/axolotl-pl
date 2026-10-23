package axl.lang;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * A body that may throw any {@link Exception}, as the body of an Axolotl {@code attempt} may. For generated code.
 *
 * @param <T> the type of the value
 */
@NullMarked
@FunctionalInterface public interface ThrowingSupplier<T extends @Nullable Object> { T get() throws Exception; }

package axl.lang;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * What {@link Result#orElseThrow()} throws for an {@link Err} whose error is not an unchecked exception. It carries
 * the error, and when the error is a {@link Throwable} it is also the cause.
 */
@NullMarked
public final class ErrException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    // An arbitrary error object need not be serializable.
    private final transient @Nullable Object error;

    /**
     * Creates the exception for an error.
     *
     * @param error the error of the {@code Err}; null only where its type is nullable
     */
    public ErrException(@Nullable Object error) {
        super("Result is an Err: " + error, error instanceof Throwable cause ? cause : null);
        this.error = error;
    }

    /**
     * The error of the {@code Err}. After serialization it is null, and the cause remains if the error was a
     * {@link Throwable}.
     *
     * @return the error; null for a null error
     */
    public @Nullable Object error() {
        return error;
    }
}

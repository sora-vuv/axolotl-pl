package app;
import axl.lang.*;
import org.jspecify.annotations.*;

/**
 * The settings, the type of its file.
 * @param port The port.
 */
@NullMarked public record Settings(int port) {
    /**
     * Returns a copy with {@code port} set to the given value.
     *
     * @param port the new value
     * @return the copy
     */
    public Settings withPort(int port) {
        return new Settings(port);
    }
}

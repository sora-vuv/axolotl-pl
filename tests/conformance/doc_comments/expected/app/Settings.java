package app;
import axl.lang.*;
import org.jspecify.annotations.*;

/**
 * The settings, the type of its file.
 * @param port The port.
 */
@NullMarked public record Settings(int port) {
    public Settings withPort(int port) {
        return new Settings(port);
    }
}

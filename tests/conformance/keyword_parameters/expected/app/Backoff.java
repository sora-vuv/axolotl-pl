package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public interface Backoff {
    long delayMillis(int attempt);
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Widget(int size) {
    /**
     * Returns a copy with {@code size} set to the given value.
     *
     * @param size the new value
     * @return the copy
     */
    public Widget withSize(int size) {
        return new Widget(size);
    }
}

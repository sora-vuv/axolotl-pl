package core;

import org.jspecify.annotations.*;

@NullMarked
public sealed interface Stock<A extends @Nullable Object, B extends @Nullable Object> {
    record Entry<B extends @Nullable Object, A extends @Nullable Object>(
            B zone, A label, @Nullable String note) implements Stock<A, B> {}
}

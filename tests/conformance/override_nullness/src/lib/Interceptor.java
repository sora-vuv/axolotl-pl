package lib;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public interface Interceptor {

    default void afterCompletion(String request, @Nullable Exception ex) {
    }
}

package lib.marked;

import java.util.function.Consumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** Stands in for Spring's builders, whose signatures give JDK functional interfaces their type arguments. */
public class Builder {
    public Builder headers(Consumer<StringBuilder> headers) {
        headers.accept(new StringBuilder());
        return this;
    }

    public Builder status(Predicate<Integer> test) {
        test.test(404);
        return this;
    }

    public Builder fallback(Consumer<@Nullable String> value) {
        value.accept(null);
        return this;
    }
}

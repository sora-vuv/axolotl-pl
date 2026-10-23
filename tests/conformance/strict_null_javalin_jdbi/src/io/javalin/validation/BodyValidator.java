package io.javalin.validation;

import kotlin.jvm.functions.Function1;
import org.jetbrains.annotations.NotNull;

public class BodyValidator<T> {

    @NotNull
    public final BodyValidator<T> check(@NotNull Function1<? super T, Boolean> check, @NotNull String error) {
        return this;
    }

    @NotNull
    public T get() {
        throw new IllegalStateException();
    }
}

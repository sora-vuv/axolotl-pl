package io.javalin.validation;

import kotlin.jvm.functions.Function1;
import org.jetbrains.annotations.NotNull;

public class Validator<T> {

    @NotNull
    public final Validator<T> check(@NotNull Function1<? super T, Boolean> check, @NotNull String error) {
        return this;
    }

    @NotNull
    public final NullableValidator<T> allowNullable() {
        return new NullableValidator<>();
    }

    public final T getOrDefault(T defaultValue) {
        return defaultValue;
    }
}

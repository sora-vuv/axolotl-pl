package io.javalin.validation;

import kotlin.jvm.functions.Function1;
import org.jetbrains.annotations.NotNull;

public class NullableValidator<T> {

    @NotNull
    public final NullableValidator<T> check(@NotNull Function1<? super T, Boolean> check, @NotNull String error) {
        return this;
    }
}

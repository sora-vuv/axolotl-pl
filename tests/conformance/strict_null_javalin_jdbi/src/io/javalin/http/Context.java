package io.javalin.http;

import io.javalin.validation.BodyValidator;
import io.javalin.validation.Validator;
import org.jetbrains.annotations.NotNull;

public interface Context {

    default <T> T bodyAsClass(@NotNull Class<T> clazz) {
        return null;
    }

    @NotNull
    <T> Validator<T> queryParamAsClass(@NotNull String key, @NotNull Class<T> clazz);

    @NotNull
    <T> BodyValidator<T> bodyValidator(@NotNull Class<T> clazz);
}

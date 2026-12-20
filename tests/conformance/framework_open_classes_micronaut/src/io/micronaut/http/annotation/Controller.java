package io.micronaut.http.annotation;

import io.micronaut.context.annotation.Bean;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Stands in for Micronaut's annotation of the same name, which carries @Bean.
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE})
@Bean
public @interface Controller {
    String value() default "/";
}

package io.micronaut.context.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

// Stands in for Micronaut's annotation of the same name, which has no @Target.
@Retention(RetentionPolicy.RUNTIME)
public @interface Property {
    String name();
}

package io.micronaut.runtime.context.scope;

import io.micronaut.aop.Around;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Stands in for Micronaut's annotation of the same name, which carries @Around.
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.ANNOTATION_TYPE})
@Around
public @interface ScopedProxy {}

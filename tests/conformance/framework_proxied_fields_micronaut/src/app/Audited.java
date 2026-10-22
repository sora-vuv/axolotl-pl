package app;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Carries @Proxied, so that `allOpen` opens its classes too.
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Proxied
public @interface Audited {}

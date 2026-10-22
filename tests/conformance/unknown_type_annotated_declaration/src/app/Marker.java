package app;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

// An annotation that frameworks read, as Micronaut's @Serdeable; `allOpen` in case.properties lists it.
@Retention(RetentionPolicy.RUNTIME)
public @interface Marker {
    String value() default "";
}

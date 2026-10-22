package app;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stands in for an annotation whose string a framework resolves, as Spring's @Value. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Setting {
    String value();
}

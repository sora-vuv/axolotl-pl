package app;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Without `@Target`: every declaration may take it. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Marker {
}

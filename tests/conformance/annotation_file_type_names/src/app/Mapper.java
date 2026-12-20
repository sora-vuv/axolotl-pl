package app;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Names the class rows are read into, as JDBI's `@RegisterConstructorMapper` does. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Mapper {
    Class<?> value();

    Class<?>[] also() default {};
}

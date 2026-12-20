package app;

import java.lang.reflect.Field;
import java.util.List;

/** Sets the fields marked @Injected by reflection, as a framework does after it makes the object. */
public final class Inject {

    private Inject() {}

    public static void into(Object target) {
        for (Field field : target.getClass().getDeclaredFields()) {
            if (field.isAnnotationPresent(Injected.class)) {
                field.setAccessible(true);
                try {
                    field.set(target, field.getType() == String.class ? "injected" : List.of("a", "b"));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }
}

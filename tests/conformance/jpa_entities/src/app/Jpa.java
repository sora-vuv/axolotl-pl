package app;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

// Creates an object as JPA does, through the constructor without parameters, and shows its fields.
public final class Jpa {
    private Jpa() {}

    public static String created(Class<?> type) {
        try {
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object created = constructor.newInstance();
            StringBuilder sb = new StringBuilder(type.getSimpleName() + "() " + Modifier.toString(constructor.getModifiers()) + ":");
            for (Field field : type.getDeclaredFields()) {
                field.setAccessible(true);
                sb.append(' ').append(field.getName()).append('=').append(field.get(created));
            }
            return sb.toString();
        } catch (ReflectiveOperationException e) {
            return type.getSimpleName() + ": " + e;
        }
    }
}

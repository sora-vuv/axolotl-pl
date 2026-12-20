package app;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;

/** Runs the test methods of a class as a test engine does: each one between the methods before and after it. */
public final class Engine {

    private Engine() {
    }

    public static void run(Class<?> type) throws ReflectiveOperationException {
        Method[] methods = type.getDeclaredMethods();
        Arrays.sort(methods, Comparator.comparing(Method::getName));
        for (Method test : methods) {
            if (!test.isAnnotationPresent(org.junit.jupiter.api.Test.class) && !test.isAnnotationPresent(org.junit.Test.class)) {
                continue;
            }
            Object instance = type.getConstructor().newInstance();
            try {
                invoke(methods, instance, org.junit.jupiter.api.BeforeEach.class);
                invoke(methods, instance, org.junit.Before.class);
                test.invoke(instance);
                invoke(methods, instance, org.junit.jupiter.api.AfterEach.class);
                System.out.println(test.getName() + " passed");
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                // The JDK reports a missing file with the host file separator.
                String failure = cause instanceof java.nio.file.NoSuchFileException
                        ? cause.toString().replace(java.io.File.separatorChar, '/') : cause.toString();
                System.out.println(test.getName() + " failed: " + failure);
            }
        }
    }

    private static void invoke(Method[] methods, Object instance, Class<? extends java.lang.annotation.Annotation> annotation)
            throws ReflectiveOperationException {
        for (Method m : methods) {
            if (m.isAnnotationPresent(annotation)) {
                m.invoke(instance);
            }
        }
    }
}

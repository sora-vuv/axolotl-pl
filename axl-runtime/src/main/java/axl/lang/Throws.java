package axl.lang;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the checked exceptions that a function, method or constructor written in Axolotl can throw, as a {@code throws}
 * clause does in Java: {@code @Throws(IOException.class)} gives {@code throws IOException} in the Java signature, so that Java
 * callers can catch it. The name and the use are Kotlin's.
 *
 * <p>Axolotl callers treat the function like a Java method that declares the exceptions, with {@code attempt}. Without the
 * annotation a function declares nothing, and a Java {@code catch} of a checked exception around its call does not compile.
 */
@Retention(RetentionPolicy.SOURCE)
@Target({ElementType.METHOD, ElementType.CONSTRUCTOR})
public @interface Throws {
    Class<? extends Throwable>[] value();
}

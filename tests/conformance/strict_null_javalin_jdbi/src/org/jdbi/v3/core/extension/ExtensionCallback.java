package org.jdbi.v3.core.extension;

@FunctionalInterface
public interface ExtensionCallback<T, E, X extends Exception> {

    T withExtension(E extension) throws X;
}

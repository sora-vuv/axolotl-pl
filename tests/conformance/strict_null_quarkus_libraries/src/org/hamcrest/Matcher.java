package org.hamcrest;

// Stands in for Hamcrest's interface of the same name.
public interface Matcher<T> {
    boolean matches(Object actual);
}

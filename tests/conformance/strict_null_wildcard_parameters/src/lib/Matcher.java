package lib;

// A matcher as Hamcrest's, whose factories give types with type arguments of their own.
public interface Matcher<T> {
    boolean matches(Object actual);
}

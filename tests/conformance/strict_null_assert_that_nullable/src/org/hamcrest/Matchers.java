package org.hamcrest;

public class Matchers {

    public static <T> Matcher<T> is(Matcher<T> matcher) {
        return matcher;
    }

    public static Matcher<Object> nullValue() {
        return item -> item == null;
    }
}

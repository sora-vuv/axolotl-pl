package org.junit;

import org.hamcrest.Matcher;

public class Assert {

    public static <T> void assertThat(T actual, Matcher<? super T> matcher) {
        if (!matcher.matches(actual)) {
            throw new AssertionError("the value did not match");
        }
    }
}

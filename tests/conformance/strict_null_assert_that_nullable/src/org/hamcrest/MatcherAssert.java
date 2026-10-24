package org.hamcrest;

public class MatcherAssert {

    public static <T> void assertThat(T actual, Matcher<? super T> matcher) {
        if (!matcher.matches(actual)) {
            throw new AssertionError("the value did not match");
        }
    }

    public static <T> void assertThat(String reason, T actual, Matcher<? super T> matcher) {
        if (!matcher.matches(actual)) {
            throw new AssertionError(reason);
        }
    }
}

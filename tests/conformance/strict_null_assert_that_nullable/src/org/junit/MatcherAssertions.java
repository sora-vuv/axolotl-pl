package org.junit;

import org.hamcrest.Matcher;

class MatcherAssertions {

    static void check(Object actual, Matcher<?> matcher) {
        if (!matcher.matches(actual)) {
            throw new AssertionError("the value did not match");
        }
    }
}

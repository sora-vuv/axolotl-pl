package org.assertj.core.api;

public class Assertions {

    public static StringAssert assertThat(String actual) {
        return new StringAssert(actual);
    }

    public static Throwable catchThrowable(Runnable code) {
        return null;
    }
}

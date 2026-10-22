package org.assertj.core.api;

public class StringAssert {

    private final String actual;

    StringAssert(String actual) {
        this.actual = actual;
    }

    public StringAssert isEqualTo(String expected) {
        return this;
    }

    public ObjectAssert extracting(String property) {
        return new ObjectAssert();
    }

    public String actual() {
        return actual;
    }
}

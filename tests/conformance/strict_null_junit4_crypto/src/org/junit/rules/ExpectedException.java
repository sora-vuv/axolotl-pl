package org.junit.rules;

public class ExpectedException {

    private Class<? extends Throwable> expected;

    public static ExpectedException none() {
        return new ExpectedException();
    }

    public void expect(Class<? extends Throwable> type) {
        expected = type;
    }

    public boolean expects(Throwable thrown) {
        return expected != null && expected.isInstance(thrown);
    }
}

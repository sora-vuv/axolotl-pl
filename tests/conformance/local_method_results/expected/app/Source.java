package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.Reader;

@NullMarked public final class Source extends Reader {
    private final String text;
    private int pos;
    public Source(String text) {
        Nulls.param(text, "text");
        this.text = text;
        this.pos = 0;
    }
    @Override public int read() {
        try {
            Attempts.mayThrow(java.io.IOException.class);
            if (pos >= text.length()) {
                return -1;
            }
            final int c = text.charAt(pos);
            pos += 1;
            return c;
        } catch (java.io.IOException $ex1) {
            throw Attempts.passOn($ex1);
        }
    }
    @Override public int read(char[] buf, int off, int len) {
        Nulls.param(buf, "buf");
        try {
            Attempts.mayThrow(java.io.IOException.class);
            return -1;
        } catch (java.io.IOException $ex1) {
            throw Attempts.passOn($ex1);
        }
    }
    @Override public void close() {
    }
}

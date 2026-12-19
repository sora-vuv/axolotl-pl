package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.StringWriter;
import java.io.Writer;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static final class Recording implements Appendable {
        private final Appendable delegate;
        public Character lastChar;
        public Recording(Appendable delegate) {
            Nulls.param(delegate, "delegate");
            this.delegate = delegate;
            this.lastChar = Character.MIN_VALUE;
        }
        @Override public Appendable append(@Nullable CharSequence csq) {
            try {
                Attempts.mayThrow(java.io.IOException.class);
                delegate.append(csq);
                return this;
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
        @Override public Appendable append(@Nullable CharSequence csq, int start, int end) {
            try {
                Attempts.mayThrow(java.io.IOException.class);
                delegate.append(csq, start, end);
                return this;
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
        @Override public Appendable append(char c) {
            Character c$ = c;
            try {
                Attempts.mayThrow(java.io.IOException.class);
                lastChar = c$;
                final Supplier<Character> again = () -> c$;
                delegate.append(again.get());
                return this;
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static final class Repeated implements CharSequence {
        public final Character letter;
        public final int times;
        public Repeated(Character letter, int times) {
            Nulls.param(letter, "letter");
            this.letter = letter;
            this.times = times;
        }
        @Override public int length() {
            return times;
        }
        @Override public char charAt(int index) {
            return (index < times ? letter : Nulls.toChar('?'));
        }
        @Override public CharSequence subSequence(int start, int end) {
            return new Repeated(letter, end - start);
        }
        @Override public String toString() {
            return String.valueOf(letter).repeat(times);
        }
    }
    public static final class Upper extends Writer {
        private final StringBuilder out;
        public Upper(StringBuilder out) {
            Nulls.param(out, "out");
            this.out = out;
        }
        @Override public void write(int c) {
            try {
                Attempts.mayThrow(java.io.IOException.class);
                out.append(String.valueOf(Character.toChars(c)).toUpperCase());
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
        @Override public Writer append(char c) {
            Character c$ = c;
            try {
                Attempts.mayThrow(java.io.IOException.class);
                out.append(Character.toUpperCase(c$));
                return this;
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
        @Override public void write(char[] cbuf, int off, int len) {
            Nulls.param(cbuf, "cbuf");
            try {
                Attempts.mayThrow(java.io.IOException.class);
                out.append(String.valueOf(cbuf, off, len).toUpperCase());
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
        @Override public void flush() {
        }
        @Override public void close() {
        }
    }
    public static void record(Recording recording) {
        Nulls.param(recording, "recording");
        try {
            recording.append('a').append("bc").append('d');
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e);
        }
    }
    public static void write(Writer writer) {
        Nulls.param(writer, "writer");
        try {
            writer.write("hello");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e);
        }
        try {
            writer.append('!');
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e);
        }
    }
    public static void main(String[] args) {
        final var out = new StringBuilder();
        final var recording = new Recording(out);
        record(recording);
        System.out.println(out.toString() + " " + recording.lastChar);
        final var seq = new Repeated('x', 3);
        System.out.println(seq.toString() + " " + seq.length() + " " + seq.charAt(1) + " " + seq.charAt(5) + " " + seq.subSequence(0, 2));
        final var upper = new StringBuilder();
        write(new Upper(upper));
        System.out.println(upper.toString());
    }
}

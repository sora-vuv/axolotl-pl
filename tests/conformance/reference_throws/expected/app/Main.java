package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.StringReader;

@NullMarked public final class Main {
    private Main() {}
    private static String letter(StringReader in, int row) throws java.io.IOException {
        return Character.toString(in.read());
    }
    public static final Rows.Reader<String> reader = Main::letter;
    public static Rows.Reader<String> readerOf() {
        return Main::letter;
    }
    public static final class Doubled {
        public final int times;
        public Doubled(int times) {
            this.times = times;
        }
        public String first(String text) {
            Nulls.param(text, "text");
            return Rows.first(text, this::repeated);
        }
        private String repeated(StringReader in, int row) throws java.io.IOException {
            return Character.toString(in.read()).repeat(times);
        }
    }
    public static void main(String[] args) {
        System.out.println(Rows.first("abc", Main::letter));
        System.out.println(Rows.first("xyz", reader));
        System.out.println(Rows.first("q", readerOf()));
        System.out.println(new Doubled(3).first("ok"));
    }
}

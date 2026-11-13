package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    /**
     * Type example {@code \u005cu0041}; entity {@code &#92;u0041}.
     * @param value Field example {@code \u005c\u005cu0041}.
     */
    public record Note(String value) {
        /** Creates the record, checking the values of its fields. */
        public Note {
            Nulls.param(value, "value");
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Note withValue(String value) {
            return new Note(value);
        }
    }
    public enum Mark { /** Run 1 {@code \u005cu0041}. */ ONE, /** Run 2 {@code \u005c\u005cu0041}. */ TWO, /** Run 3 {@code \u005c\u005c\u005cu0041}. */ THREE, /** Run 4 {@code \u005c\u005c\u005c\u005cu0041}. */ FOUR }
    /** Function examples {@code \u005cu000a}, {@code \u005cu002a\u005cu002f}, {@code \u005cuuuu0041} and {@code C:\u005cusers}. */
    public static String marker() {
        return "safe";
    }
    public static void main(String[] args) {
        System.out.println(marker());
        System.out.println(new Note("ok").value());
        System.out.println(Mark.FOUR);
    }
}

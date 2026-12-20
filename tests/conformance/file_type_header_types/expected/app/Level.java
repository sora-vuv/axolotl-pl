package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.function.Supplier;

@NullMarked public enum Level implements Supplier<Level.Note> { LOW, HIGH;
    @Override public Note get() {
        return new Note(name());
    }
    public record Note(String text) {
        /** Creates the record, checking the values of its fields. */
        public Note {
            Nulls.param(text, "text");
        }
        /**
         * Returns a copy with {@code text} set to the given value.
         *
         * @param text the new value
         * @return the copy
         */
        public Note withText(String text) {
            return new Note(text);
        }
    }
}

package lib;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Records {
    private Records() {}
    public record View(long id, List<String> tags) {
        /** Creates the record, checking the values of its fields. */
        public View {
            Nulls.elements(tags, "tags");
        }
        /**
         * Returns a copy with {@code id} set to the given value.
         *
         * @param id the new value
         * @return the copy
         */
        public View withId(long id) {
            return new View(id, tags);
        }
        /**
         * Returns a copy with {@code tags} set to the given value.
         *
         * @param tags the new value
         * @return the copy
         */
        public View withTags(List<String> tags) {
            return new View(id, tags);
        }
    }
    public static View view(String text) {
        Nulls.param(text, "text");
        return new View(Long.parseLong(text), List.of("t" + text));
    }
    public static List<View> views() {
        return List.of(view("1"), view("2"));
    }
}

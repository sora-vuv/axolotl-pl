package lib;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Records {
    private Records() {}
    public record View(long id, List<String> tags) {
        public View {
            Nulls.elements(tags, "tags");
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

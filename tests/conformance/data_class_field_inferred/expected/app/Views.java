package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Views {
    private Views() {}
    public record View(long id, List<String> tags) {
        public View {
            Nulls.elements(tags, "tags");
        }
        public View withId(long id) {
            return new View(id, tags);
        }
        public View withTags(List<String> tags) {
            return new View(id, tags);
        }
    }
    public static View view(String text) {
        Nulls.param(text, "text");
        return new View(Long.parseLong(text), List.of("a", text));
    }
}

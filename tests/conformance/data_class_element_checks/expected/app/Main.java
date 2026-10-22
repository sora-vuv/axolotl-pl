package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

@NullMarked public final class Main {
    private Main() {}
    public record Request(String title, List<String> tags, Map<String, Integer> scores, List<@Nullable String> notes,
            Set<Long> ids) {
        public Request {
            Nulls.param(title, "title");
            Nulls.elements(tags, "tags");
            Nulls.entries(scores, "scores", true, true);
            Nulls.param(notes, "notes");
            Nulls.elements(ids, "ids");
        }
    }
    public record Box<T extends @Nullable Object>(List<T> items) {
        public Box {
            Nulls.param(items, "items");
        }
    }
    public record Optional(@Nullable List<String> tags, @Nullable Map<String, String> labels, @Nullable List<@Nullable String> notes) {
        public Optional {
            if (tags != null) {
                Nulls.elements(tags, "tags");
            }
            if (labels != null) {
                Nulls.entries(labels, "labels", true, true);
            }
        }
    }
    public record Strict<T>(List<T> items) {
        public Strict {
            Nulls.elements(items, "items");
        }
    }
    public static void main(String[] args) {
        for (final var line : Requests.attempts()) {
            System.out.println(line);
        }
    }
}

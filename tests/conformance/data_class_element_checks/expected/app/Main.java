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
        public Request withTitle(String title) {
            return new Request(title, tags, scores, notes, ids);
        }
        public Request withTags(List<String> tags) {
            return new Request(title, tags, scores, notes, ids);
        }
        public Request withScores(Map<String, Integer> scores) {
            return new Request(title, tags, scores, notes, ids);
        }
        public Request withNotes(List<@Nullable String> notes) {
            return new Request(title, tags, scores, notes, ids);
        }
        public Request withIds(Set<Long> ids) {
            return new Request(title, tags, scores, notes, ids);
        }
    }
    public record Box<T extends @Nullable Object>(List<T> items) {
        public Box {
            Nulls.param(items, "items");
        }
        public Box<T> withItems(List<T> items) {
            return new Box<>(items);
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
        public Optional withTags(@Nullable List<String> tags) {
            return new Optional(tags, labels, notes);
        }
        public Optional withLabels(@Nullable Map<String, String> labels) {
            return new Optional(tags, labels, notes);
        }
        public Optional withNotes(@Nullable List<@Nullable String> notes) {
            return new Optional(tags, labels, notes);
        }
    }
    public record Strict<T>(List<T> items) {
        public Strict {
            Nulls.elements(items, "items");
        }
        public Strict<T> withItems(List<T> items) {
            return new Strict<>(items);
        }
    }
    public static void main(String[] args) {
        for (final var line : Requests.attempts()) {
            System.out.println(line);
        }
    }
}

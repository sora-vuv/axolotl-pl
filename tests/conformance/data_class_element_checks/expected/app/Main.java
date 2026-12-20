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
        /** Creates the record, checking the values of its fields. */
        public Request {
            Nulls.param(title, "title");
            Nulls.elements(tags, "tags");
            Nulls.entries(scores, "scores", true, true);
            Nulls.param(notes, "notes");
            Nulls.elements(ids, "ids");
        }
        /**
         * Returns a copy with {@code title} set to the given value.
         *
         * @param title the new value
         * @return the copy
         */
        public Request withTitle(String title) {
            return new Request(title, tags, scores, notes, ids);
        }
        /**
         * Returns a copy with {@code tags} set to the given value.
         *
         * @param tags the new value
         * @return the copy
         */
        public Request withTags(List<String> tags) {
            return new Request(title, tags, scores, notes, ids);
        }
        /**
         * Returns a copy with {@code scores} set to the given value.
         *
         * @param scores the new value
         * @return the copy
         */
        public Request withScores(Map<String, Integer> scores) {
            return new Request(title, tags, scores, notes, ids);
        }
        /**
         * Returns a copy with {@code notes} set to the given value.
         *
         * @param notes the new value
         * @return the copy
         */
        public Request withNotes(List<@Nullable String> notes) {
            return new Request(title, tags, scores, notes, ids);
        }
        /**
         * Returns a copy with {@code ids} set to the given value.
         *
         * @param ids the new value
         * @return the copy
         */
        public Request withIds(Set<Long> ids) {
            return new Request(title, tags, scores, notes, ids);
        }
    }
    public record Box<T extends @Nullable Object>(List<T> items) {
        /** Creates the record, checking the values of its fields. */
        public Box {
            Nulls.param(items, "items");
        }
        /**
         * Returns a copy with {@code items} set to the given value.
         *
         * @param items the new value
         * @return the copy
         */
        public Box<T> withItems(List<T> items) {
            return new Box<>(items);
        }
    }
    public record Optional(@Nullable List<String> tags, @Nullable Map<String, String> labels, @Nullable List<@Nullable String> notes) {
        /** Creates the record, checking the values of its fields. */
        public Optional {
            if (tags != null) {
                Nulls.elements(tags, "tags");
            }
            if (labels != null) {
                Nulls.entries(labels, "labels", true, true);
            }
        }
        /**
         * Returns a copy with {@code tags} set to the given value.
         *
         * @param tags the new value
         * @return the copy
         */
        public Optional withTags(@Nullable List<String> tags) {
            return new Optional(tags, labels, notes);
        }
        /**
         * Returns a copy with {@code labels} set to the given value.
         *
         * @param labels the new value
         * @return the copy
         */
        public Optional withLabels(@Nullable Map<String, String> labels) {
            return new Optional(tags, labels, notes);
        }
        /**
         * Returns a copy with {@code notes} set to the given value.
         *
         * @param notes the new value
         * @return the copy
         */
        public Optional withNotes(@Nullable List<@Nullable String> notes) {
            return new Optional(tags, labels, notes);
        }
    }
    public record Strict<T>(List<T> items) {
        /** Creates the record, checking the values of its fields. */
        public Strict {
            Nulls.elements(items, "items");
        }
        /**
         * Returns a copy with {@code items} set to the given value.
         *
         * @param items the new value
         * @return the copy
         */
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

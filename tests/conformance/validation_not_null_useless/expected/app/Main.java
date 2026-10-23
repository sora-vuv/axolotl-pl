package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@NullMarked public final class Main {
    private Main() {}
    public record Request(
            @NotNull String title,
            @NotNull @Nullable String subtitle,
            @NotBlank String name,
            @javax.validation.constraints.NotNull List<String> tags) {
        /** Creates the record, checking the values of its fields. */
        public Request {
            Nulls.param(title, "title");
            Nulls.param(name, "name");
            Nulls.elements(tags, "tags");
        }
        /**
         * Returns a copy with {@code title} set to the given value.
         *
         * @param title the new value
         * @return the copy
         */
        public Request withTitle(String title) {
            return new Request(title, subtitle, name, tags);
        }
        /**
         * Returns a copy with {@code subtitle} set to the given value.
         *
         * @param subtitle the new value
         * @return the copy
         */
        public Request withSubtitle(@Nullable String subtitle) {
            return new Request(title, subtitle, name, tags);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Request withName(String name) {
            return new Request(title, subtitle, name, tags);
        }
        /**
         * Returns a copy with {@code tags} set to the given value.
         *
         * @param tags the new value
         * @return the copy
         */
        public Request withTags(List<String> tags) {
            return new Request(title, subtitle, name, tags);
        }
    }
    public static final class Form {
        @NotNull public final String id;
        @NotNull public String label;
        @NotNull public final @Nullable String note;
        public Form(@NotNull String id, @NotNull String label, @NotNull @Nullable String note) {
            Nulls.param(id, "id");
            Nulls.param(label, "label");
            this.id = id;
            this.label = label;
            this.note = note;
        }
    }
    public static final class Hidden {
        @NotNull public final String id;
        private Hidden(@NotNull String id) {
            this.id = id;
        }
        public Hidden again() {
            return new Hidden(id);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Local(@NotNull String id) {}
    public record Box<T extends @Nullable Object>(@NotNull T value) {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Box<T> withValue(T value) {
            return new Box<>(value);
        }
    }
    public static void main(String[] args) {
        System.out.println(new Request("a", null, "n", List.of()));
        System.out.println(new Form("1", "l", null).label);
        System.out.println(new Local("2").id() + new Box<@Nullable String>(null));
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public record Item(String name) {
        /** Creates the record, checking the values of its fields. */
        public Item {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Item withName(String name) {
            return new Item(name);
        }
    }
    public record Order(List<@NotBlank String> tags, Map<String, @Positive Integer> counts, java.util.List<@Valid Item> items) {
        /** Creates the record, checking the values of its fields. */
        public Order {
            Nulls.elements(tags, "tags");
            Nulls.entries(counts, "counts", true, true);
            Nulls.elements(items, "items");
        }
        /**
         * Returns a copy with {@code tags} set to the given value.
         *
         * @param tags the new value
         * @return the copy
         */
        public Order withTags(List<@NotBlank String> tags) {
            return new Order(tags, counts, items);
        }
        /**
         * Returns a copy with {@code counts} set to the given value.
         *
         * @param counts the new value
         * @return the copy
         */
        public Order withCounts(Map<String, @Positive Integer> counts) {
            return new Order(tags, counts, items);
        }
        /**
         * Returns a copy with {@code items} set to the given value.
         *
         * @param items the new value
         * @return the copy
         */
        public Order withItems(java.util.List<@Valid Item> items) {
            return new Order(tags, counts, items);
        }
    }
    public static int accept(List<@Valid Item> items, List<List<@NotBlank String>> nested) {
        Nulls.param(items, "items");
        Nulls.param(nested, "nested");
        return items.size() + nested.size();
    }
    public static int optional(List<@NotBlank @Nullable String> names, List<java.time.@Positive LocalDate> dates) {
        Nulls.param(names, "names");
        Nulls.param(dates, "dates");
        return names.size() + dates.size();
    }
    public static String describe(AnnotatedType type) {
        Nulls.param(type, "type");
        if (type instanceof AnnotatedParameterizedType type$1) {
            final var args = Nulls.stream(List.of(type$1.getAnnotatedActualTypeArguments())).map(Nulls.asGiven(a -> describe(a))).toList();
            return type$1.getType().getTypeName().replaceAll("<.*", "") + "<" + String.join(", ", args) + ">";
        }
        final var annotations = Nulls.stream(List.of(type.getAnnotations())).map(Nulls.asGiven(a -> "@" + a.annotationType().getSimpleName() + " ")).toList();
        return String.join("", annotations) + type.getType().getTypeName().replaceAll(".*\\.", "");
    }
    public static void main(String[] args) {
        for (final var c : List.of(Order.class.getRecordComponents())) {
            System.out.println(c.getName() + ": " + describe(Nulls.sure(c.getAnnotatedType())));
        }
        for (final var m : Nulls.stream(List.of(Main.class.getMethods())).filter(it -> it.getName().equals("accept")).toList()) {
            for (final var p : List.of(m.getParameters())) {
                System.out.println("parameter: " + describe(Nulls.sure(p.getAnnotatedType())));
            }
        }
    }
}

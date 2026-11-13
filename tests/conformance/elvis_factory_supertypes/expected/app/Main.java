package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import static java.util.Collections.emptyList;

@NullMarked public final class Main {
    private Main() {}
    public static List<String> assigned(@Nullable ArrayList<String> values) {
        List<String> selected = List.of();
        selected = Nulls.<java.util.List<String>>or(values, () -> List.of());
        return selected;
    }
    public static final class Bucket {
        public List<String> items = List.of();
        public void update(@Nullable ArrayList<String> values) {
            items = Nulls.<java.util.List<String>>or(values, () -> List.of());
        }
    }
    public static int take(List<String> values) {
        Nulls.param(values, "values");
        return values.size();
    }
    public static int called(@Nullable ArrayList<String> values) {
        return take(Nulls.<java.util.List<String>>or(values, () -> List.of()));
    }
    public static final class CustomFactory {
        public <T extends @Nullable Object> ArrayList<T> of() {
            return new ArrayList<T>();
        }
    }
    public record Label(String text) {
        /** Creates the record, checking the values of its fields. */
        public Label {
            Nulls.param(text, "text");
        }
        /**
         * Returns a copy with {@code text} set to the given value.
         *
         * @param text the new value
         * @return the copy
         */
        public Label withText(String text) {
            return new Label(text);
        }
    }
    public static String labels(@Nullable ArrayList<Label> values) {
        final var common = Nulls.<java.util.List<Label>>or(values, () -> List.of());
        return (common.isEmpty() ? "none" : common.getFirst().text());
    }
    public static <T extends @Nullable Object> List<T> empty() {
        return List.of();
    }
    public static int swapped(@Nullable Flipped<Integer, String> values) {
        final var map = Nulls.<java.util.Map<String, Integer>>or(values, () -> java.util.Map.of());
        return Nulls.or(map.get("key"), -1);
    }
    public static void main(String[] args) {
        final var values = new ArrayList<String>();
        values.add("present");
        System.out.println(assigned(values));
        System.out.println(assigned(null));
        final var bucket = new Bucket();
        bucket.update(values);
        System.out.println(bucket.items);
        bucket.update(null);
        System.out.println(bucket.items);
        System.out.println(called(values));
        System.out.println(called(null));
        final var inferred = Nulls.<java.util.List<String>>or(values, () -> List.of());
        System.out.println(inferred.getFirst().length());
        final @Nullable ArrayList<String> absent = null;
        final var fromOwn = Nulls.or(absent, () -> empty());
        System.out.println(fromOwn.size());
        final var fromImported = Nulls.<java.util.List<String>>or(absent, () -> emptyList());
        System.out.println(fromImported.size());
        final var qualified = Nulls.<java.util.List<String>>or(values, () -> java.util.List.of());
        System.out.println(qualified.getFirst().length());
        final var set = new java.util.LinkedHashSet<String>();
        set.add("ab");
        final var commonSet = Nulls.<java.util.Set<String>>or(set, () -> java.util.Set.of());
        System.out.println(commonSet.iterator().next().length());
        final var map = new java.util.LinkedHashMap<Integer, String>();
        map.put(1, "mapped");
        final var commonMap = Nulls.<java.util.Map<Integer, String>>or(map, () -> java.util.Map.of());
        System.out.println(Nulls.or(commonMap.get(1), () -> "").length());
        final var flipped = new Flipped<Integer, String>();
        flipped.put("key", 7);
        System.out.println(swapped(flipped));
        System.out.println(swapped(null));
        final @Nullable List<String> listed = values;
        final var fromSubtype = Nulls.<List<String>>or(listed, () -> ArrayFactory.of());
        System.out.println(fromSubtype.getFirst().length());
        final var List = new CustomFactory();
        final var shadowed = Nulls.<ArrayList<String>>or(values, () -> List.of());
        shadowed.ensureCapacity(32);
        System.out.println(shadowed.getFirst().length());
        final var records = new ArrayList<Label>();
        records.add(new Label("record"));
        System.out.println(labels(records));
        System.out.println(labels(null));
        final var throughField = Nulls.<ArrayList<String>>or(values, () -> Mixed.Factory.of());
        throughField.ensureCapacity(4);
        System.out.println(throughField.getFirst().length());
        final var missingThroughField = Nulls.<ArrayList<String>>or(absent, () -> Mixed.Factory.of());
        missingThroughField.ensureCapacity(4);
        System.out.println(missingThroughField.size());
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;

@NullMarked public record Row(List<String> tags, Map<String, List<Integer>> counts) {
    /** Creates the record, checking the values of its fields. */
    public Row {
        Nulls.elements(tags, "tags");
        Nulls.nested(counts, "counts", Nulls.mapOf(Nulls.REQUIRED, Nulls.collectionOf(Nulls.REQUIRED)));
    }
    /**
     * Returns a copy with {@code tags} set to the given value.
     *
     * @param tags the new value
     * @return the copy
     */
    public Row withTags(List<String> tags) {
        return new Row(tags, counts);
    }
    /**
     * Returns a copy with {@code counts} set to the given value.
     *
     * @param counts the new value
     * @return the copy
     */
    public Row withCounts(Map<String, List<Integer>> counts) {
        return new Row(tags, counts);
    }
    public List<String> firstTags(int n) {
        return tags.subList(0, n);
    }
}

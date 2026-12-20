package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Set;

@NullMarked public final class Batch {
    private Batch() {}
    public static void sample() {
        final BatchList<String> ordered = List::of;
        final BatchSet<String> distinct = Set::of;
        System.out.println(ordered.from("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K").size());
        System.out.println(distinct.from("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K").size());
    }
}

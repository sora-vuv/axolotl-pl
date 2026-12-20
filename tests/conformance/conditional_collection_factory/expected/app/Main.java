package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Task(String name) {
        /** Creates the record, checking the values of its fields. */
        public Task {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Task withName(String name) {
            return new Task(name);
        }
    }
    public static List<Task> pending() {
        return List.of(new Task("pending"));
    }
    public static List<Task> done() {
        return List.of(new Task("done"));
    }
    public static List<Task> direct(boolean show) {
        final List<Task> chosen = (show ? pending() : List.of());
        return chosen;
    }
    public static List<Task> viaLocal(boolean show, boolean open) {
        final var tasks = (open ? pending() : done());
        final List<Task> chosen = (show ? tasks : List.of());
        return chosen;
    }
    public static List<Task> viaParam(boolean show, boolean open, List<Task> a, List<Task> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var tasks = (open ? a : b);
        final List<Task> chosen = (show ? List.of() : tasks);
        return chosen;
    }
    public static List<Task> inline(boolean show, boolean open) {
        final List<Task> chosen = (show ? ((open ? pending() : done())) : List.of());
        return chosen;
    }
    public static void loop(boolean show, boolean open) {
        final var tasks = (open ? pending() : done());
        final List<Task> chosen = (show ? tasks : List.of());
        for (final var task : chosen) {
            System.out.println(task.name());
        }
    }
    public static void main(String[] args) {
        System.out.println(direct(true));
        System.out.println(viaLocal(true, true));
        System.out.println(viaLocal(false, true));
        System.out.println(viaParam(false, false, pending(), done()));
        System.out.println(inline(true, false));
        loop(true, true);
        Control.controls();
        Portfolio.check();
        Orders.check();
        Choices.check();
    }
}

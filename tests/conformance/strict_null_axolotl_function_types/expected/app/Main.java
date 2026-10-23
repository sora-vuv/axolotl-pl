package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static final Consumer<String> PRINT_LENGTH = s -> System.out.println(s.length());
    public static final Function<String, Integer> LENGTH = String::length;
    public static void each(List<String> items, Consumer<String> action) {
        Nulls.param(items, "items");
        Nulls.param(action, "action");
        for (final var item : items) {
            action.accept(item);
        }
    }
    public static Function<String, String> shouter(boolean loud) {
        return (loud ? (s -> s.toUpperCase()) : (s -> s.toLowerCase()));
    }
    public static final class Line {
        private final BiConsumer<String, Integer> command;
        public Line(BiConsumer<String, Integer> command) {
            Nulls.param(command, "command");
            this.command = command;
        }
        public void run() {
            command.accept("x", 1);
        }
    }
    public static final class Tags {
        public Function<Boolean, String> open = f -> (f ? "<b>" : "</b>");
    }
    public static void show(String text, int n) {
        Nulls.param(text, "text");
        System.out.println(text + n);
    }
    public static void main(String[] args) {
        Function<Boolean, String> tag = f -> (f ? "<b>" : "</b>");
        System.out.println(tag.apply(true));
        tag = f -> (f ? "<i>" : "</i>");
        each(List.of("a", "bb"), s -> System.out.println(s.length()));
        PRINT_LENGTH.accept("abc");
        System.out.println(LENGTH.apply("abcd") + tag.apply(true));
        System.out.println(shouter(true).apply("Hey") + shouter(false).apply("Hey"));
        final var tags = new Tags();
        tags.open = f -> (f ? "<u>" : "</u>");
        System.out.println(tags.open.apply(false));
        new Line(Main::show).run();
    }
}

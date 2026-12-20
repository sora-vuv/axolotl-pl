package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.Writer;
import java.util.List;
import java.util.stream.Stream;
import app.Config$Private.Minimal;
import app.Config$Private.Pair;
import app.Config$Private.Mode;
import app.Config$Private.Step;
import static app.Config$Private.prefix;
import static app.Config$Private.decorate;
import static app.Config$Private.count;
import static app.Config.*;

@NullMarked public interface Config {
    String create(Writer writer);
    public static final Config MINIMAL = new Minimal(Mode.PLAIN);
    public static List<String> decorated() {
        return Stream.of("a", "b").map(Config$Private::decorate).toList();
    }
    public static String qualified() {
        return Config$Private.decorate("c");
    }
    public static String describe(Config config) {
        Nulls.param(config, "config");
        switch (config) {
            case Minimal config$1 -> {
                return "the minimal one: " + config$1.create(Writer.nullWriter());
            }
            default -> {
                return "another";
            }
        }
    }
    public static int demo() {
        final List<Mode> modes = List.of(Mode.PLAIN);
        return count(Nulls.<app.Config$Private.Mode>spread(modes));
    }
}

@SuppressWarnings("MultipleTopLevelClasses") @NullMarked final class Config$Private {
    private Config$Private() {}
    static String prefix() {
        return "minimal";
    }
    static String decorate(String text) {
        return prefix() + ":" + text;
    }
    static final class Minimal implements Config, Step {
        public final Mode mode;
        public Minimal(Mode mode) {
            this.mode = mode;
        }
        @Override public String create(Writer writer) {
            return prefix() + " " + mode + " " + new Pair(1, 2).sum() + " " + apply(3);
        }
        @Override public int apply(int n) {
            return n * 2;
        }
    }
    record Pair(int a, int b) {
        public int sum() {
            return a + b;
        }
    }
    enum Mode { PLAIN, PRETTY }
    interface Step {
        int apply(int n);
    }
    static int count(Mode... items) {
        List<Mode> items$ = Nulls.varargs(items);
        return items$.size();
    }
}

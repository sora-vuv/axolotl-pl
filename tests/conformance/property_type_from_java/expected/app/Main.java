package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

@NullMarked public final class Main {
    private Main() {}
    public static final class Matcher {
        private final java.util.regex.Pattern pattern;
        private final java.util.regex.Matcher first;
        public final TreeMap<String, Integer> sorted;
        public AtomicInteger hits;
        public final @Nullable String home;
        public final int count;
        public Matcher(String regex, List<String> words) {
            Nulls.param(regex, "regex");
            Nulls.param(words, "words");
            this.pattern = Pattern.compile(regex);
            this.first = pattern.matcher(words.getFirst());
            this.sorted = new TreeMap<String, Integer>(Map.of("b", 2, "a", 1));
            this.hits = new AtomicInteger(0);
            this.home = System.getProperty("axl.surely.not.set");
            this.count = words.size() + 1;
        }
        public boolean test(String s) {
            Nulls.param(s, "s");
            hits.incrementAndGet();
            return pattern.matcher(s).matches() && first.matches();
        }
    }
    public static void main(String[] args) {
        final var m = new Matcher("a+", List.of("aa"));
        System.out.println(m.test("aaa") + " " + m.test("b") + " " + m.hits.get() + " " + m.sorted.firstKey() + " " + Nulls.or(m.home, () -> "unset") + " " + m.count);
    }
}

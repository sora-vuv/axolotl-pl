package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Service extends Base<String> {
        @Override public String check(String request, List<String> seen) {
            Nulls.param(request, "request");
            Nulls.param(seen, "seen");
            seen.add(request);
            return "checked " + request;
        }
        @Override public int count(int n) {
            return n + 1;
        }
        @Override public void accept(String value) {
            Nulls.param(value, "value");
            System.out.println("accepted " + value);
        }
        @Override public String describe() {
            return "service";
        }
        public String check(String request) {
            Nulls.param(request, "request");
            return check(request, new ArrayList<String>());
        }
    }
    public static final class Both extends Base<String> {
        public void accept(String value) {
            Nulls.param(value, "value");
            System.out.println("string " + value);
        }
        public void accept(int value) {
            System.out.println("int " + value);
        }
    }
    public static final class ByLength implements Comparator<String> {
        @Override public int compare(String a, String b) {
            Nulls.param(a, "a");
            Nulls.param(b, "b");
            return Integer.compare(a.length(), b.length());
        }
    }
    public static final class Job implements Runnable {
        public final String name;
        public Job(String name) {
            Nulls.param(name, "name");
            this.name = name;
        }
        @Override public void run() {
            System.out.println("ran " + name);
        }
    }
    public static void main(String[] args) {
        final var service = new Service();
        System.out.println(service.check("a") + ", " + service.count(1) + ", " + service.describe());
        service.accept("b");
        new Both().accept("c");
        new Both().accept(2);
        final var words = new ArrayList<String>(List.of("ccc", "a", "bb"));
        words.sort(new ByLength());
        System.out.println(words);
        new Job("job").run();
    }
}

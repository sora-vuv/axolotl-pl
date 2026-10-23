package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Stubs.when;

@NullMarked public final class Main {
    private Main() {}
    public static final class Always implements Rule {
        @Override public String when() {
            return "always";
        }
    }
    public static void main(String[] args) {
        System.out.println(Stubs.when("x"));
        System.out.println(when("y"));
        System.out.println(Stubs.is("a", "a"));
        System.out.println(Stubs.val);
        System.out.println(new Stubs().attempt());
        final Rule rule = new Always();
        System.out.println(rule.when());
    }
}

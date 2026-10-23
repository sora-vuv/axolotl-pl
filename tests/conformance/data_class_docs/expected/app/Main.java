package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Pair.Box;
import app.Pair.Plain;
import app.Pair.Range;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        System.out.println(new Pair<String, Integer>("a", 1).withSecond(2));
        System.out.println(new Box<String>("x").withValue("y"));
        System.out.println(new Plain<Integer>(1).withValue(2));
        System.out.println(new Range(1, null).withHigh(5));
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import lib.Legacy;

@NullMarked public final class Main {
    private Main() {}
    public static final String greeting = Legacy.greeting("top");
    public static void main(String[] args) {
        System.out.println(Legacy.greeting("Ann").length());
        System.out.println(greeting);
    }
}

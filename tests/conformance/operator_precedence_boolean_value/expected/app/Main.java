package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static boolean both(boolean a, boolean b) {
        return (a || b ? b : true);
    }
    public static boolean either(int a, boolean b) {
        return (a == 1 && !b ? false : true);
    }
    public static boolean grouped(boolean a, boolean b, boolean c) {
        return (a || b) && c;
    }
    public static boolean mixed(boolean a, boolean b, boolean c) {
        return a || b && c;
    }
    public static void main(String[] args) {
        System.out.println(both(false, false));
        System.out.println(either(1, false));
        System.out.println(grouped(true, false, true));
        System.out.println(mixed(true, false, false));
    }
}

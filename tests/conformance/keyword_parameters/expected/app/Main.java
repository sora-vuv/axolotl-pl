package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static final class Doubling implements Backoff {
        @Override public long delayMillis(int attempt) {
            return 100L * attempt;
        }
    }
    public static int pick(int when, int val) {
        return when + val;
    }
    public static void main(String[] args) {
        final Backoff backoff = new Doubling();
        System.out.println(backoff.delayMillis(3));
        System.out.println(pick(1, 2));
        System.out.println(Names.of());
    }
}

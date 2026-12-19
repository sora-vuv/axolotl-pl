package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.concurrent.ThreadLocalRandom;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var $t1 = Nulls.bound(ThreadLocalRandom.current().nextInt(2, 3));
        for (var i = Math.min(0, $t1); i < $t1; i++) {
            System.out.println(i);
        }
        final var $t2 = Nulls.bound(ThreadLocalRandom.current().nextLong(60, 61));
        final var $t3 = $t2 - Math.floorMod(Math.floorMod($t2, 20) - Math.floorMod(1, 20), 20);
        boolean $t4 = 1 <= $t2;
        for (var i = Math.min(1, $t3); $t4; $t4 = i != $t3, i += 20) {
            System.out.println(i + Long.MAX_VALUE - 41);
        }
        var visits = 0;
        final var $t5 = Nulls.bound(ThreadLocalRandom.current().nextLong(start(), 2147483649L));
        final var $t6 = end();
        final var $t7 = by();
        if ($t7 <= 0) throw new IllegalArgumentException("Step must be positive, was: " + $t7 + ".");
        final var $t8 = Math.min($t5, $t6);
        final var $t9 = $t8 + Math.floorMod(Math.floorMod($t5, $t7) - Math.floorMod($t8, $t7), $t7);
        boolean $t10 = $t5 >= $t6;
        for (var i = Math.max($t5, $t9); $t10; $t10 = i != $t9, i -= $t7) {
            System.out.println(i);
            visits += 1;
            if (visits == 2) {
                break;
            }
        }
    }
    public static long start() {
        System.out.print("from ");
        return 2147483648L;
    }
    public static int end() {
        System.out.print("to ");
        return 2147483647;
    }
    public static int by() {
        System.out.print("step ");
        return 2;
    }
}

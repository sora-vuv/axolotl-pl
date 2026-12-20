package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var n = 3;
        for (int i = n; i >= 1; i--) {
            System.out.println("down " + i);
        }
        final int $t1 = n - 1 - Math.floorMod(Math.floorMod(n - 1, 2) - Math.floorMod(0, 2), 2);
        boolean $t2 = 0 < n;
        for (int i = 0; $t2; $t2 = i != $t1, i += 2) {
            System.out.println("step " + i);
        }
        for (int i = n - 1; i >= 0; i -= 2) {
            System.out.println("both " + i);
        }
        boolean $t3 = 1 <= n;
        for (int i = 1; $t3; $t3 = i != n, i++) {
            System.out.println("up " + i);
        }
        final var step = 2;
        final var downTo = step + 1;
        System.out.println(downTo);
    }
}

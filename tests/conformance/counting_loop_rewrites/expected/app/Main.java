package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static List<Integer> downOriginal(int a, int b) {
        final var seen = new ArrayList<Integer>();
        boolean $t1 = a >= b;
        for (int i = a; $t1; $t1 = i != b, i--) {
            if (i % 2 == 0) {
                continue;
            }
            if (i == -2) {
                break;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> downRewritten(int a, int b) {
        final var seen = new ArrayList<Integer>();
        final int $t1 = (a - b);
        boolean $t2 = 0 <= $t1;
        for (int j = 0; $t2; $t2 = j != $t1, j++) {
            final var i = a - j;
            if (i % 2 == 0) {
                continue;
            }
            if (i == -2) {
                break;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> upOriginal(int a, int b, int k) {
        final var seen = new ArrayList<Integer>();
        if (k <= 0) throw new IllegalArgumentException("Step must be positive, was: " + k + ".");
        final int $t1 = b - Math.floorMod(Math.floorMod(b, k) - Math.floorMod(a, k), k);
        boolean $t2 = a <= b;
        for (int i = a; $t2; $t2 = i != $t1, i += k) {
            if (i % 3 == 0) {
                continue;
            }
            if (i == 7) {
                break;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> upRewritten(int a, int b, int k) {
        final var seen = new ArrayList<Integer>();
        for (int j = 0, $t1 = (b - a + k) / k; j < $t1; j++) {
            final var i = a + j * k;
            if (i % 3 == 0) {
                continue;
            }
            if (i == 7) {
                break;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> untilOriginal(int a, int b, int k) {
        final var seen = new ArrayList<Integer>();
        if (k <= 0) throw new IllegalArgumentException("Step must be positive, was: " + k + ".");
        final int $t1 = b - 1 - Math.floorMod(Math.floorMod(b - 1, k) - Math.floorMod(a, k), k);
        boolean $t2 = a < b;
        for (int i = a; $t2; $t2 = i != $t1, i += k) {
            if (i % 3 == 0) {
                continue;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> untilRewritten(int a, int b, int k) {
        final var seen = new ArrayList<Integer>();
        for (int j = 0, $t1 = (b - a + k - 1) / k; j < $t1; j++) {
            final var i = a + j * k;
            if (i % 3 == 0) {
                continue;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> downStepOriginal(int a, int b, int k) {
        final var seen = new ArrayList<Integer>();
        if (k <= 0) throw new IllegalArgumentException("Step must be positive, was: " + k + ".");
        final int $t1 = b + Math.floorMod(Math.floorMod(a, k) - Math.floorMod(b, k), k);
        boolean $t2 = a >= b;
        for (int i = a; $t2; $t2 = i != $t1, i -= k) {
            if (i % 3 == 0) {
                continue;
            }
            if (i == -4) {
                break;
            }
            seen.add(i);
        }
        return seen;
    }
    public static List<Integer> downStepRewritten(int a, int b, int k) {
        final var seen = new ArrayList<Integer>();
        for (int j = 0, $t1 = (a - b + k) / k; j < $t1; j++) {
            final var i = a - j * k;
            if (i % 3 == 0) {
                continue;
            }
            if (i == -4) {
                break;
            }
            seen.add(i);
        }
        return seen;
    }
    public static void main(String[] args) {
        var different = 0;
        for (int a = -5; a <= 9; a++) {
            for (int b = -5; b <= 9; b++) {
                if (!downOriginal(a, b).equals(downRewritten(a, b))) {
                    different += 1;
                }
                for (int k = 1; k <= 4; k++) {
                    if (!upOriginal(a, b, k).equals(upRewritten(a, b, k))) {
                        different += 1;
                    }
                    if (!untilOriginal(a, b, k).equals(untilRewritten(a, b, k))) {
                        different += 1;
                    }
                    if (!downStepOriginal(a, b, k).equals(downStepRewritten(a, b, k))) {
                        different += 1;
                    }
                }
            }
        }
        System.out.println("different: " + different);
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static final AtomicInteger calls = new AtomicInteger();
    public static int counted(int n) {
        calls.incrementAndGet();
        return n;
    }
    public static String upTo(List<String> xs) {
        Nulls.param(xs, "xs");
        final var sb = new StringBuilder();
        for (int i = 0, $t1 = xs.size(); i < $t1; i++) {
            sb.append(i).append(xs.get(i));
        }
        for (int i = 0, $t2 = counted(3); i < $t2; i++) {
            sb.append(i);
        }
        return sb.toString();
    }
    public static String diagonals(int d) {
        final var sb = new StringBuilder();
        final int $t1 = -d;
        final int $t2 = d - Math.floorMod(Math.floorMod(d, 2) - Math.floorMod($t1, 2), 2);
        boolean $t3 = $t1 <= d;
        for (int k = $t1; $t3; $t3 = k != $t2, k += 2) {
            sb.append(" ").append(k);
        }
        return sb.toString();
    }
    public static String backwards(int n) {
        final var sb = new StringBuilder();
        for (int i = n - 1; i >= 0; i -= 2) {
            sb.append(" ").append(i);
        }
        final int $t1 = n - 2;
        boolean $t2 = n >= $t1;
        for (int i = n; $t2; $t2 = i != $t1, i--) {
            sb.append(" ").append(i);
        }
        return sb.toString();
    }
    public static void limits() {
        var count = 0;
        final var $t1 = Nulls.bound(Integer.MAX_VALUE - 2);
        final var $t2 = Nulls.bound(Integer.MAX_VALUE);
        boolean $t3 = $t1 <= $t2;
        for (var i = Math.min($t1, $t2); $t3; $t3 = i != $t2, i++) {
            count += 1;
        }
        final var $t4 = Nulls.bound(Integer.MIN_VALUE + 1);
        final var $t5 = Nulls.bound(Integer.MIN_VALUE);
        boolean $t6 = $t4 >= $t5;
        for (var i = Math.max($t4, $t5); $t6; $t6 = i != $t5, i--) {
            count += 1;
        }
        final var $t7 = Nulls.bound(Integer.MAX_VALUE - 5);
        final var $t8 = Nulls.bound(Integer.MAX_VALUE);
        final var $t9 = Math.max($t7, $t8);
        final var $t10 = $t9 - 1 - Math.floorMod(Math.floorMod($t9 - 1, 2) - Math.floorMod($t7, 2), 2);
        boolean $t11 = $t7 < $t8;
        for (var i = Math.min($t7, $t10); $t11; $t11 = i != $t10, i += 2) {
            count += 1;
        }
        final var $t12 = Nulls.bound(Integer.MAX_VALUE - 6);
        final var $t13 = Nulls.bound(Integer.MAX_VALUE);
        final var $t14 = Math.max($t12, $t13);
        final var $t15 = $t14 - Math.floorMod(Math.floorMod($t14, 3) - Math.floorMod($t12, 3), 3);
        boolean $t16 = $t12 <= $t13;
        for (var i = Math.min($t12, $t15); $t16; $t16 = i != $t15, i += 3) {
            if (i == Integer.MAX_VALUE - 3) {
                continue;
            }
            count += 1;
        }
        boolean $t17 = true;
        for (int i = 2147483645; $t17; $t17 = i != 2147483647, i++) {
            count += 1;
        }
        System.out.println("at the limits: " + count);
        final var longs = new StringBuilder();
        final var $t18 = Nulls.bound(Long.MAX_VALUE - 1);
        final var $t19 = Nulls.bound(Long.MAX_VALUE);
        boolean $t20 = $t18 <= $t19;
        for (var i = Math.min($t18, $t19); $t20; $t20 = i != $t19, i++) {
            longs.append(" ").append(i - Long.MAX_VALUE);
        }
        final long $t21 = 9223372036854775807L - Math.floorMod(Math.floorMod(9223372036854775807L, 4) - Math.floorMod(9223372036854775800L, 4), 4);
        boolean $t22 = true;
        for (long i = 9223372036854775800L; $t22; $t22 = i != $t21, i += 4) {
            longs.append(" ").append(i - Long.MAX_VALUE);
        }
        System.out.println("long ends:" + longs);
    }
    public static void signedLiterals() {
        final var trace = new StringBuilder();
        for (int i = 0; i <= 0xFFFF_FFFF; i++) {
            trace.append(" unexpected ").append(i);
            break;
        }
        for (long i = 0; i <= 0xffff_ffff_ffff_ffffL; i++) {
            trace.append(" unexpected ").append(i);
            break;
        }
        boolean $t1 = true;
        for (long i = 0xFFFFFFFF; $t1; $t1 = i != 0x7fff_ffff_ffff_ffffL, i++) {
            trace.append(" ").append(i);
            break;
        }
        for (long i = 0xFFFFFFFFL; i <= 0xFFFFFFFFL; i++) {
            trace.append(" ").append(i);
            break;
        }
        boolean $t2 = true;
        for (int i = -(-2147483648); $t2; $t2 = i != 2147483647, i++) {
            trace.append(" ").append(i);
            break;
        }
        var steps = 0;
        boolean $t3 = true;
        for (int i = 0x80000001; $t3; $t3 = i != 0x80000000, i--) {
            trace.append(" ").append(i);
            steps += 1;
            if (steps == 3) {
                break;
            }
        }
        for (int i = 1; i <= 2; i += -0xFFFFFFFF) {
            trace.append(" ").append(i);
            if (i == 2) {
                break;
            }
        }
        System.out.println("signed:" + trace);
    }
    public static void wideCounter(int end, int step) {
        var visits = 0;
        final long $t1 = +2147483647;
        if (step <= 0) throw new IllegalArgumentException("Step must be positive, was: " + step + ".");
        final long $t2 = $t1 + Math.floorMod(Math.floorMod(2147483648L, step) - Math.floorMod($t1, step), step);
        boolean $t3 = true;
        for (long i = 2147483648L; $t3; $t3 = i != $t2, i -= step) {
            System.out.println(i);
            visits += 1;
            if (visits == 2) {
                break;
            }
        }
        visits = 0;
        final long $t4 = +0x80000000;
        if (step <= 0) throw new IllegalArgumentException("Step must be positive, was: " + step + ".");
        final long $t5 = $t4 - 1 - Math.floorMod(Math.floorMod($t4 - 1, step) - Math.floorMod(-2147483650L, step), step);
        boolean $t6 = true;
        for (long i = -2147483650L; $t6; $t6 = i != $t5, i += step) {
            System.out.println(i);
            visits += 1;
            if (visits == 2) {
                break;
            }
        }
        visits = 0;
        final long $t7 = end;
        final long $t8 = $t7 + Math.floorMod(Math.floorMod(2147483648L, +2) - Math.floorMod($t7, +2), +2);
        boolean $t9 = 2147483648L >= $t7;
        for (long i = 2147483648L; $t9; $t9 = i != $t8, i -= +2) {
            System.out.println(i);
            visits += 1;
            if (visits == 2) {
                break;
            }
        }
    }
    public static void longRange() {
        var sum = 0L;
        for (long i = 0; i < 3L; i++) {
            sum += i;
        }
        final var big = 3000000000L;
        final long $t1 = big + 2;
        boolean $t2 = big <= $t1;
        for (long i = big; $t2; $t2 = i != $t1, i++) {
            sum += i;
        }
        final var start = Duration.ofSeconds(4000000000L);
        for (long i = start.toSeconds(), $t3 = start.toSeconds() + 2; i < $t3; i++) {
            sum += i;
        }
        System.out.println("long sum: " + sum);
        final var days = new StringBuilder();
        final int $t4 = LocalDate.of(2024, 2, 3).getDayOfMonth();
        boolean $t5 = 1 <= $t4;
        for (int day = 1; $t5; $t5 = day != $t4, day++) {
            days.append(day);
        }
        System.out.println("days: " + days);
    }
    public static String steps(int step) {
        final var sb = new StringBuilder();
        if (step <= 0) throw new IllegalArgumentException("Step must be positive, was: " + step + ".");
        final int $t1 = 10 - Math.floorMod(Math.floorMod(10, step) - Math.floorMod(0, step), step);
        boolean $t2 = true;
        for (int i = 0; $t2; $t2 = i != $t1, i += step) {
            sb.append(" ").append(i);
        }
        return sb.toString();
    }
    public static void emptyRanges() {
        var runs = 0;
        for (int i = 5; i < 5; i++) {
            runs += 1;
        }
        for (int i = 3; i <= 1; i++) {
            runs += 1;
        }
        for (int i = 1; i >= 3; i--) {
            runs += 1;
        }
        final var n = 0;
        final int $t1 = n - Math.floorMod(Math.floorMod(n, 2) - Math.floorMod(1, 2), 2);
        boolean $t2 = 1 <= n;
        for (int i = 1; $t2; $t2 = i != $t1, i += 2) {
            runs += 1;
        }
        System.out.println("empty ranges ran " + runs + " times");
        final var until = 2;
        final var downTo = 1;
        var sum = 0;
        boolean $t3 = until >= downTo;
        for (int i = until; $t3; $t3 = i != downTo, i--) {
            sum += i;
        }
        System.out.println("2 downTo 1 adds up to " + sum);
    }
    public static String jumps() {
        final var sb = new StringBuilder();
        loop$1: for (int i = 1; i <= 20; i++) {
            if (i % 2 == 0) {
                continue;
            }
            switch (i) {
                case 9 -> {
                    break loop$1;
                }
                default -> {
                    sb.append(i);
                }
            }
        }
        var limit = 4;
        for (int i = 0, $t1 = limit; i < $t1; i++) {
            limit -= 1;
            sb.append("-").append(i);
        }
        return sb.toString();
    }
    public static int nested(int n) {
        var pairs = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                pairs += 1;
            }
        }
        return pairs;
    }
    public static List<Integer> captured() {
        final var suppliers = new ArrayList<Supplier<Integer>>();
        for (int i$1 = 1; i$1 <= 3; i$1++) {
            final int i = i$1;
            suppliers.add(() -> i * 10);
        }
        return suppliers.stream().map(Nulls.nonNull(s -> s.get())).toList();
    }
    public static String repeated() {
        final var sb = new StringBuilder();
        for (int $unused1 = 1; $unused1 <= 3; $unused1++) {
            sb.append("x");
        }
        return sb.toString();
    }
    public static void main(String[] args) {
        System.out.println(upTo(List.of("a", "b")) + ", end read " + calls.get() + " time");
        System.out.println("diagonals:" + diagonals(3));
        System.out.println("backwards:" + backwards(6));
        limits();
        signedLiterals();
        wideCounter(2147483647, 2);
        longRange();
        System.out.println("steps of 4:" + steps(4));
        System.out.println(Attempts.attempt(() -> steps(0), e -> "" + Nulls.or(e.getMessage(), () -> "")));
        System.out.println(Attempts.attempt(() -> steps(-1), e -> "" + Nulls.or(e.getMessage(), () -> "")));
        emptyRanges();
        System.out.println(jumps());
        System.out.println("pairs: " + nested(4));
        System.out.println(captured());
        System.out.println(repeated());
    }
}

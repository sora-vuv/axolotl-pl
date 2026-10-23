package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;

@NullMarked public final class Main {
    private Main() {}
    public static int raise(AtomicInteger peak, int now) {
        Nulls.param(peak, "peak");
        return peak.accumulateAndGet(now, Math::max);
    }
    public static long raiseLong(AtomicLong peak, long now) {
        Nulls.param(peak, "peak");
        return peak.accumulateAndGet(now, Math::max);
    }
    public static void main(String[] args) {
        final var peak = new AtomicInteger(3);
        raise(peak, 9);
        raise(peak, 5);
        System.out.println(peak.get());
        final var big = new AtomicLong(1L);
        System.out.println(raiseLong(big, 7L));
        final IntPredicate digit = Character::isDigit;
        System.out.println(digit.test(55));
        final ToIntFunction<String> length = String::length;
        System.out.println(length.applyAsInt("axolotl"));
        final List<String> words = List.of("ccc", "a", "bb");
        final var sorted = new ArrayList<String>(words);
        sorted.sort(Comparator.comparingInt(String::length));
        System.out.println(sorted);
    }
}

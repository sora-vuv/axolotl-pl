package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

@NullMarked public final class Main {
    private Main() {}
    public static boolean common(List<Integer> xs, List<Integer> ys) {
        Nulls.param(xs, "xs");
        Nulls.param(ys, "ys");
        for (final var a : xs) {
            for (final var b : ys) {
                if (Nulls.same(a, b)) {
                    return true;
                }
            }
        }
        return false;
    }
    public static int differing(List<Long> xs, List<Long> ys) {
        Nulls.param(xs, "xs");
        Nulls.param(ys, "ys");
        var n = 0;
        for (final var a : xs) {
            for (final var b : ys) {
                if (!Nulls.same(a, b)) {
                    n += 1;
                }
            }
        }
        return n;
    }
    public static long inPipe(List<Integer> xs, List<Integer> ys) {
        Nulls.param(xs, "xs");
        Nulls.param(ys, "ys");
        return xs.stream().filter(x -> ys.stream().anyMatch(y -> Nulls.same(x, y))).count();
    }
    public static BiPredicate<Integer, Integer> same() {
        return (a, b) -> Nulls.same(a, b);
    }
    public static BiPredicate<Character, Character> sameCharacters() {
        return (Character a, Character b) -> Nulls.same(Nulls.param(a, "a"), Nulls.param(b, "b"));
    }
    public static Predicate<Character> equalTo(Character c) {
        Nulls.param(c, "c");
        return (Character x) -> Nulls.same(Nulls.param(x, "x"), c);
    }
    public static void main(String[] args) {
        System.out.println(common(List.of(1000, 2000), List.of(3000, 2000)));
        System.out.println(common(List.of(1000), List.of(2000)));
        System.out.println(differing(List.of(5000L, 6000L), List.of(5000L)));
        System.out.println(inPipe(List.of(300, 400, 500), List.of(400, 500, 600)));
        System.out.println(same().test(1000, 1000));
        System.out.println(sameCharacters().test('я', 'я'));
        System.out.println(equalTo('я').test('я'));
        System.out.println(equalTo('я').test('ю'));
    }
}

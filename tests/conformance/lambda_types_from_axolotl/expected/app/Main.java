package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

@NullMarked public final class Main {
    private Main() {}
    public record Token(String text, int line) {
        /** Creates the record, checking the values of its fields. */
        public Token {
            Nulls.param(text, "text");
        }
        /**
         * Returns a copy with {@code text} set to the given value.
         *
         * @param text the new value
         * @return the copy
         */
        public Token withText(String text) {
            return new Token(text, line);
        }
        /**
         * Returns a copy with {@code line} set to the given value.
         *
         * @param line the new value
         * @return the copy
         */
        public Token withLine(int line) {
            return new Token(text, line);
        }
    }
    public record Pair<A extends @Nullable Object, B extends @Nullable Object>(A first, B second) {
        /**
         * Returns a copy with {@code first} set to the given value.
         *
         * @param first the new value
         * @return the copy
         */
        public Pair<A, B> withFirst(A first) {
            return new Pair<>(first, second);
        }
        /**
         * Returns a copy with {@code second} set to the given value.
         *
         * @param second the new value
         * @return the copy
         */
        public Pair<A, B> withSecond(B second) {
            return new Pair<>(first, second);
        }
    }
    public interface Parser<T extends @Nullable Object> {
        @Nullable T parse(String input, int pos);
        default <U extends @Nullable Object> Parser<U> map(Function<T, U> f) {
            Nulls.param(f, "f");
            return (input, pos) -> {
                final var v = parse(input, pos);
                return (v == null ? null : f.apply(v));
            };
        }
        default Parser<T> keep(Predicate<T> test) {
            Nulls.param(test, "test");
            return (input, pos) -> {
                final var v = parse(input, pos);
                return (v != null && test.test(v) ? v : null);
            };
        }
    }
    public interface Matcher {
        boolean matches(Character c, Character other);
    }
    public static boolean satisfy(Predicate<Character> test) {
        Nulls.param(test, "test");
        return test.test('a');
    }
    public static boolean ch(Character c) {
        Nulls.param(c, "c");
        return satisfy(x -> Nulls.same(x, c));
    }
    public static boolean same(Matcher m) {
        Nulls.param(m, "m");
        return m.matches('a', 'a');
    }
    public static boolean both(BiFunction<Character, Character, Boolean> f) {
        Nulls.param(f, "f");
        return f.apply('b', 'b');
    }
    public static <T extends @Nullable Object, U extends @Nullable Object> List<U> mapAll(List<T> xs, Function<T, U> f) {
        Nulls.param(xs, "xs");
        Nulls.param(f, "f");
        return xs.stream().map(Nulls.nonNull(x -> f.apply(x))).toList();
    }
    public static Parser<Integer> digits() {
        return (input, pos) -> (pos < input.length() && input.charAt(pos) == '7' ? 7 : null);
    }
    public static final class Lexer {
        public final Predicate<Token> keep;
        public Lexer(Predicate<Token> keep) {
            Nulls.param(keep, "keep");
            this.keep = keep;
        }
        public boolean accepts(Token t) {
            Nulls.param(t, "t");
            return keep.test(t);
        }
    }
    public static final Predicate<Token> limit = t -> t.line() < 10;
    public static void main(String[] args) {
        System.out.println(ch('a'));
        System.out.println(ch('b'));
        System.out.println(same((a, b) -> Nulls.same(a, b)));
        System.out.println(both((a, b) -> Nulls.same(a, b)));
        System.out.println(satisfy(x -> Nulls.same(x, Nulls.toChar('a'))));
        final var tokens = List.of(new Token("a", 1), new Token("b", 2));
        System.out.println(mapAll(tokens, t -> t.text() + t.line()));
        System.out.println(mapAll(tokens, t -> t.line() == 1));
        final var p = digits().map(n -> n + 1);
        System.out.println(p.parse("7", 0));
        System.out.println(digits().keep(n -> n == 7).parse("7", 0));
        final var lexer = new Lexer(t -> t.text().equals("a"));
        System.out.println(lexer.accepts(new Token("a", 1)));
        System.out.println(lexer.accepts(new Token("b", 1)));
        System.out.println(limit.test(new Token("c", 12)));
        final Function<Pair<String, Integer>, Boolean> pair = q -> q.first().equals("x");
        System.out.println(pair.apply(new Pair<>("x", 1)));
        System.out.println(mapAll(tokens, it -> it.line()));
    }
}

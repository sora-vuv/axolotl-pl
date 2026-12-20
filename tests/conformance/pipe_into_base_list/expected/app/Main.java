package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Token {}
    public record Num(int n) implements Token {
        /**
         * Returns a copy with {@code n} set to the given value.
         *
         * @param n the new value
         * @return the copy
         */
        public Num withN(int n) {
            return new Num(n);
        }
    }
    public record Word(String w) implements Token {
        /** Creates the record, checking the values of its fields. */
        public Word {
            Nulls.param(w, "w");
        }
        /**
         * Returns a copy with {@code w} set to the given value.
         *
         * @param w the new value
         * @return the copy
         */
        public Word withW(String w) {
            return new Word(w);
        }
    }
    public static List<Token> numbers(List<Token> tokens) {
        Nulls.param(tokens, "tokens");
        return tokens.stream().filter(it -> it instanceof Num it$1).toList();
    }
    public static void main(String[] args) {
        final List<Token> tokens = List.<Token>of(new Num(1), new Word("a"), new Num(2));
        final List<Token> kept = tokens.stream().filter(it -> it instanceof Num it$1).toList();
        final var nums = tokens.stream().filter(it -> it instanceof Num it$2).<Num>map(Num.class::cast).toList();
        System.out.println(kept.size());
        System.out.println(numbers(tokens));
        System.out.println(nums.getFirst().n() + nums.getLast().n());
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Inline {
    private Inline() {}
    public static String fallback() {
        System.out.println("fallback evaluated");
        return "none";
    }
    public static String name(@Nullable String s) {
        final var $t1 = Nulls.map(s, $n1 -> $n1.trim());
        return java.util.Objects.nonNull($t1) ? $t1 : fallback();
    }
    public static final class Account {
        public int balance;
        public Account(int balance) {
            this.balance = balance;
        }
        public @Nullable Integer amount() {
            System.out.println("amount");
            balance = 100;
            return null;
        }
        public Account select() {
            System.out.println("select");
            return this;
        }
        public void update() {
            final var $t1 = select();
            var $t2 = $t1.balance;
            final var $t3 = amount();
            $t2 += java.util.Objects.nonNull($t3) ? $t3 : 1;
            $t1.balance = $t2;
            System.out.println(balance);
            final var $t4 = select();
            final var $t5 = amount();
            $t4.balance = java.util.Objects.nonNull($t5) ? $t5 : 1;
            System.out.println(balance);
        }
    }
    public static @Nullable Integer replace() {
        Holder.current = new Holder();
        return null;
    }
    public static void qualified() {
        var add = 2;
        final var $c1 = add;
        Holder.Nested.value += Nulls.<Integer>or(replace(), () -> $c1);
        System.out.println(Holder.Nested.value);
        final var first = Holder.current;
        add += 1;
        final var $c2 = add;
        Holder.current.value += Nulls.<Integer>or(replace(), () -> $c2);
        System.out.println(first.value);
        System.out.println(Holder.current.value);
    }
    public static void main(String[] args) {
        System.out.println(name(" axl "));
        System.out.println(name(null));
        var count = 1;
        final @Nullable Integer boxed = null;
        final var $t1 = boxed;
        final int n = java.util.Objects.nonNull($t1) ? $t1 : count;
        count = n + 1;
        System.out.println(count);
        new Account(2).update();
        qualified();
    }
}

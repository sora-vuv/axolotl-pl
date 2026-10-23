package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static final class Left {
        private final int value;
        private Left(int value) {
            this.value = value;
        }
        public Left() {
            this(1);
        }
        private int twice() {
            return value * 2;
        }
        public int pair(Right right) {
            Nulls.param(right, "right");
            return right.hidden + right.helper() + new Right(4).hidden;
        }
    }
    public static final class Right {
        private final int hidden;
        private Right(int hidden) {
            this.hidden = hidden;
        }
        public Right() {
            this(2);
        }
        private int helper() {
            return hidden + 1;
        }
        public int pair(Left left) {
            Nulls.param(left, "left");
            return left.value + left.twice() + new Left(5).value;
        }
    }
    public static void main(String[] args) {
        final var spec = FieldSpec.builder("ab").tagged(3).build();
        System.out.println(spec.toBuilder().build().name);
        System.out.println(spec.peek(FieldSpec.builder("xyz")));
        System.out.println(FieldSpec.builder("q").describe(spec));
        System.out.println(new Left().pair(new Right()));
        System.out.println(new Right().pair(new Left()));
    }
}

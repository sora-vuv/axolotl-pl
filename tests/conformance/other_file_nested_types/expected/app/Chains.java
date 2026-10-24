package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Chains {
    private Chains() {}
    public record Chain(List<String> steps, String name) {
        /** Creates the record, checking the values of its fields. */
        public Chain {
            Nulls.elements(steps, "steps");
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code steps} set to the given value.
         *
         * @param steps the new value
         * @return the copy
         */
        public Chain withSteps(List<String> steps) {
            return new Chain(steps, name);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Chain withName(String name) {
            return new Chain(steps, name);
        }
    }
    public static final class Link {
        public @Nullable Chain next;
        public final int weight;
        public Link(@Nullable Chain next, int weight) {
            this.next = next;
            this.weight = weight;
        }
        public boolean heavy() {
            return weight > 3;
        }
    }
    public sealed interface Node {}
    public record Leaf(int value) implements Node {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Leaf withValue(int value) {
            return new Leaf(value);
        }
    }
    public record Branch(Node left, Node right) implements Node {
        /** Creates the record, checking the values of its fields. */
        public Branch {
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
        /**
         * Returns a copy with {@code left} set to the given value.
         *
         * @param left the new value
         * @return the copy
         */
        public Branch withLeft(Node left) {
            return new Branch(left, right);
        }
        /**
         * Returns a copy with {@code right} set to the given value.
         *
         * @param right the new value
         * @return the copy
         */
        public Branch withRight(Node right) {
            return new Branch(left, right);
        }
    }
    public interface Named {
        String label();
    }
    public enum Kind { ONE, TWO }
    public interface Walker {
        int walk(Node n);
        default int twice(Node n) {
            Nulls.param(n, "n");
            return walk(n) * 2;
        }
    }
    public static Chain make() {
        return new Chain(List.of("a"), "c");
    }
}

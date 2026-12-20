package org.axl.bench.handwritten;

public final class BinaryTrees {

    sealed interface Tree permits Leaf, Node {}

    record Leaf(int item) implements Tree {}

    record Node(Tree left, Tree right) implements Tree {}

    private BinaryTrees() {}

    private static Tree bottomUp(int depth) {
        if (depth == 0) {
            return new Leaf(depth);
        }
        return new Node(bottomUp(depth - 1), bottomUp(depth - 1));
    }

    private static int check(Tree tree) {
        return switch (tree) {
            case Leaf leaf -> 1;
            case Node node -> 1 + check(node.left()) + check(node.right());
        };
    }

    /** The checks of the trees of depths minDepth, minDepth + 4, ... up to maxDepth, as the benchmarks game does. */
    public static long run(int maxDepth) {
        int minDepth = 4;
        int stretch = check(bottomUp(maxDepth + 1));
        Tree longLived = bottomUp(maxDepth);
        long total = stretch;
        for (int depth = minDepth; depth <= maxDepth; depth += 4) {
            int iterations = 1;
            for (int k = 0; k < maxDepth - depth + minDepth; k++) {
                iterations *= 2;
            }
            int sum = 0;
            for (int i = 0; i < iterations; i++) {
                sum += check(bottomUp(depth));
            }
            total = total * 31 + sum;
        }
        return total * 31 + check(longLived);
    }
}

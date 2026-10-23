package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public sealed interface Node {
    String label();
    public record Leaf(String label) implements Node {
        public Leaf {
            Nulls.param(label, "label");
        }
        public Leaf withLabel(String label) {
            return new Leaf(label);
        }
    }
    public record Branch(String label, java.util.List<Node> children) implements Node {
        public Branch {
            Nulls.param(label, "label");
            Nulls.elements(children, "children");
        }
        public Branch withLabel(String label) {
            return new Branch(label, children);
        }
        public Branch withChildren(java.util.List<Node> children) {
            return new Branch(label, children);
        }
    }
    public static final Node root = new Branch("root", java.util.List.of(new Leaf("a"), new Leaf("b")));
    public static int count(Node node) {
        Nulls.param(node, "node");
        switch (node) {
            case Leaf node$1 -> {
                return 1;
            }
            case Branch node$2 -> {
                var total = 1;
                for (final var child : node$2.children()) {
                    total += count(child);
                }
                return total;
            }
        }
    }
}

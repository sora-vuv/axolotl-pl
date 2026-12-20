package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.use.Remote;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static int count(Chains.Chain chain) {
        Nulls.param(chain, "chain");
        return chain.steps().size();
    }
    public static Chains.Chain rename(Chains.Chain chain) {
        Nulls.param(chain, "chain");
        return chain.withName("renamed");
    }
    public static int sum(Chains.Node n) {
        Nulls.param(n, "n");
        switch (n) {
            case Chains.Leaf n$1 -> {
                return n$1.value();
            }
            case Chains.Branch n$2 -> {
                return sum(n$2.left()) + sum(n$2.right());
            }
        }
    }
    public static boolean heavy(Chains.Link l) {
        Nulls.param(l, "l");
        return l.heavy();
    }
    public static int weight(Chains.Link l) {
        Nulls.param(l, "l");
        return l.weight;
    }
    public static String label(Chains.Named n) {
        Nulls.param(n, "n");
        return n.label();
    }
    public static String kind(Chains.Kind k) {
        Nulls.param(k, "k");
        switch (k) {
            case Chains.Kind.ONE -> {
                return "one";
            }
            case Chains.Kind.TWO -> {
                return "two";
            }
            default -> throw new IllegalStateException();
        }
    }
    public static String narrow(Object x) {
        Nulls.param(x, "x");
        if (x instanceof Chains.Chain x$1) {
            return x$1.name();
        }
        return "other";
    }
    public static final class Tag implements Chains.Named {
        public final Chains.Chain chain;
        public final String label;
        public Tag(Chains.Chain chain) {
            Nulls.param(chain, "chain");
            this.chain = chain;
            this.label = chain.name();
        }
        @Override public String label() { return label; }
    }
    public static final class Counting implements Chains.Walker {
        @Override public int walk(Chains.Node n) {
            Nulls.param(n, "n");
            return sum(n);
        }
        @Override public int twice(Chains.Node n) {
            Nulls.param(n, "n");
            return Chains.Walker.super.twice(n) + 1;
        }
    }
    public static boolean equal(Chains.Chain a, Chains.Chain b, Chains.Kind k) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        Nulls.param(k, "k");
        return a.equals(b) && k == Chains.Kind.ONE;
    }
    public static final Chains.Chain FIRST = new Chains.Chain(List.of("t"), "first");
    public static final class Box {
        public final app.Chains.Chain chain = new Chains.Chain(List.of("x", "y"), "box");
        public int size() {
            return chain.steps().size();
        }
    }
    public static void main(String[] args) {
        final var c = new Chains.Chain(List.of("a", "b"), "n");
        System.out.println(count(c));
        System.out.println(rename(c).name());
        System.out.println(sum(new Chains.Branch(new Chains.Leaf(1), new Chains.Leaf(2))));
        System.out.println(heavy(new Chains.Link(null, 5)));
        System.out.println(weight(new Chains.Link(null, 5)));
        System.out.println(kind(Chains.Kind.ONE));
        System.out.println(narrow(c) + " " + narrow(3));
        System.out.println(label(new Tag(c)));
        System.out.println(new Chains.Link(null, 7).weight);
        System.out.println(new Counting().twice(new Chains.Branch(new Chains.Leaf(1), new Chains.Leaf(2))));
        System.out.println(FIRST.steps().size());
        System.out.println(new Box().size() + new Box().chain.name().length());
        System.out.println(equal(c, new Chains.Chain(List.of("a", "b"), "n"), Chains.Kind.ONE));
        final List<Chains.Chain> xs = List.of(c);
        for (final var x : xs) {
            System.out.println(x.steps().size());
        }
        System.out.println(xs.stream().map(Nulls.asGiven(it -> it.name())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        final Map<String, Chains.Chain> byName = Map.of("n", c);
        System.out.println(java.util.Objects.requireNonNull(byName.get("n")).name());
        System.out.println(Remote.total(c));
        System.out.println(Remote.describe(new Chains.Branch(new Chains.Leaf(1), new Chains.Leaf(2))));
        System.out.println(Nulls.stream(Remote.all()).map(Nulls.asGiven(it -> it.name())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
    }
}

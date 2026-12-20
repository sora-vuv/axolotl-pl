package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Same {
    private Same() {}
    public static int total(Chains.Chain chain) {
        Nulls.param(chain, "chain");
        return chain.steps().size() + chain.name().length();
    }
    public static String describe(Chains.Node n) {
        Nulls.param(n, "n");
        switch (n) {
            case Chains.Leaf n$1 -> {
                return "leaf " + n$1.value();
            }
            case Chains.Branch n$2 -> {
                return "branch of " + describe(n$2.left()) + " and " + describe(n$2.right());
            }
        }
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
    public static Chains.Chain renamed(Chains.Chain chain) {
        Nulls.param(chain, "chain");
        return chain.withName("renamed");
    }
    public static List<Chains.Chain> chains() {
        return List.of(Chains.make(), new Chains.Chain(List.of("x", "y"), "named"));
    }
}

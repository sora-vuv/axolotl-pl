package app.use;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Chains;
import java.util.List;

@NullMarked public final class Remote {
    private Remote() {}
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
    public static List<Chains.Chain> all() {
        return List.of(Chains.make(), new Chains.Chain(List.of("x", "y"), "named"));
    }
}

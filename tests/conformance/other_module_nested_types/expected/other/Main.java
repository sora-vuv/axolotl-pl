package other;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Chains;
import static app.Same.total;
import static app.Same.describe;
import static app.Same.kind;
import static app.Same.renamed;
import static app.Same.chains;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Tag implements Chains.Named {
        public final Chains.Chain chain;
        public Tag(Chains.Chain chain) {
            Nulls.param(chain, "chain");
            this.chain = chain;
        }
        @Override public String label() {
            return chain.name();
        }
    }
    public static void main(String[] args) {
        final var c = new Chains.Chain(List.of("a", "b"), "n");
        System.out.println(total(c));
        System.out.println(renamed(c).name());
        System.out.println(describe(new Chains.Branch(new Chains.Leaf(1), new Chains.Leaf(2))));
        System.out.println(kind(Chains.Kind.TWO));
        System.out.println(chains().stream().map(Nulls.asGiven(it -> it.name())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        System.out.println(new Tag(c).label());
        System.out.println(new Chains.Link(null, 5).heavy());
    }
}

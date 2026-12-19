package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static int area(Point p) {
        Nulls.param(p, "p");
        return p.x() * p.twice() + p.label().length();
    }
    public static int old(Point p) {
        Nulls.param(p, "p");
        return p.x();
    }
    public static void main(String[] args) {
        final var ps = List.of(new Point(1, "a"), new Point(2, "bb"));
        System.out.println(area(ps.get(0)));
        System.out.println(old(ps.get(1)));
        for (final var q : ps) {
            System.out.println(q.x());
        }
        System.out.println(Nulls.sum(new Nulls.Ordered<>(ps.stream().map(Nulls.asGiven(it -> it.x()))).reduce(Nulls::plus), 0));
        final var first = ps.get(0);
        System.out.println(first.label());
    }
}

package lib;

import java.util.List;
import java.util.Map;

public class Chain<T> extends Links<T> {
    public interface Pred<X> {
        boolean test(X value);
    }

    public interface Merge<A, B, C> {
        C merge(A first, B second);
    }

    public Chain(Transformer<? super T, String> naming) {}

    public Chain() {}

    public boolean anyMatch(Pred<? super T> test) {
        return false;
    }

    public <U, V> V combine(Chain<U> other, Merge<? super T, ? super U, ? extends V> merge) {
        return null;
    }

    public void sort(Transformer<? super T, Integer> key) {}

    protected void hook(List<? extends Number> numbers, Map<String, ? super T> sink) {}

    public static boolean fixed(Pred<String> test) {
        return false;
    }
}

abstract class Links<E> {
    public void filter(Chain.Pred<? super E> test) {}

    public E first() {
        return null;
    }

    protected int[] ints() {
        return new int[0];
    }
}

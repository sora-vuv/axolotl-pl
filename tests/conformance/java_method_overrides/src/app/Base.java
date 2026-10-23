package app;

import java.util.List;

public abstract class Base<T> {
    public String check(String request, List<String> seen) {
        return "unimplemented " + request;
    }

    protected int count(int n) {
        return n;
    }

    public void accept(T value) {
    }

    public String describe() {
        return "base";
    }
}

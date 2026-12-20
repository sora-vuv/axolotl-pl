package app;

public interface Joiner {
    String join(String... parts);

    String prefixed(String prefix, String... parts);
}

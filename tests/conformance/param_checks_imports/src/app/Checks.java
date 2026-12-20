package app;

public final class Checks {
    public static <T> T check(T value) {
        return java.util.Objects.requireNonNull(value, "missing");
    }

    public static <T> T accepts(T value) {
        return check(value);
    }

    public static String equals(String value) {
        return check(value);
    }
}

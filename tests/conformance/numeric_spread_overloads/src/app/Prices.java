package app;

public final class Prices {
    private static String store(float amount, Object[] tags) {
        tags[0] = 1;
        return "float " + Math.round(amount);
    }

    public static String write(float amount, Object... tags) { return store(amount, tags); }

    public static String write(int amount, CharSequence... tags) {
        tags[0] = new StringBuilder();
        return "int " + amount;
    }

    public static String reverse(int amount, String... tags) { return "int " + amount; }
    public static String reverse(float amount, Object... tags) { return store(amount, tags); }

    public static String boxed(Integer amount, String... tags) { return "boxed"; }
    public static String boxed(float amount, Object... tags) { return store(amount, tags); }

    public static String wide(String key, double amount, Object... tags) { return "double"; }
    public static String wide(String key, long amount, String... tags) { return key + " " + amount; }
}

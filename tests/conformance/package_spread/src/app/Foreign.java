package app;

public final class Foreign {
    public static final String mark = "val";

    static String select(String key, Object... tags) {
        tags[0] = 1;
        return key + " Java " + tags.length;
    }

    static String mark(String key, Object... tags) {
        return select(key, tags);
    }

    public static String select(long number) { return "wrong arity"; }
    public static String mark(long x, long y) { return "not varargs"; }
    public static String store(String key, Object[] tags) { return select(key, tags); }
    public static String count(String[] xs) { return "unrelated"; }
    public static String label(String key, String[] xs) { return "unrelated"; }
    public static String pick(Object key, CharSequence... tags) { return "public varargs"; }
    static String pick(String key, Object... tags) { return select(key, tags); }
}

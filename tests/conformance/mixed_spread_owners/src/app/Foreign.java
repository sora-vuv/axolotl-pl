package app;

public final class Foreign {
    public static final String mark = "val";

    public static String select(String key, Object... tags) {
        tags[0] = 1;
        return key + " Java " + tags.length;
    }

    public static String mark(String key, Object... tags) {
        return select(key, tags);
    }
}

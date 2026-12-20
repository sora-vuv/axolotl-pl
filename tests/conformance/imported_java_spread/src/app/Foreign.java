package app;

public final class Foreign {
    public static final String mark = "val";
    public static final String solo = "solo";
    public static String objects(String... xs) { return "J strings " + xs.length; }
    public static String mark(String key, String... xs) { return "J mark " + key + " " + xs.length; }
    public static String solo(String... xs) { return "J solo " + xs.length; }
    public static String mutable(CharSequence... xs) { xs[0] = new StringBuilder(); return "J mut " + xs.getClass().getSimpleName(); }
    public static String price(int amount, String... xs) { return "J int " + amount; }
    public static String fixed(String key, String... xs) { return "J fixed " + key; }
    public static String primitive(int... xs) { return "J int " + xs.length; }
    public static String nullable(Object... xs) { return "J nullable " + xs[0]; }
    public static String cautious(@org.jspecify.annotations.NonNull String... xs) { return "must not run " + xs[0].length(); }
    public static String boxes(Integer... xs) { return "J boxed " + xs[0]; }
    public String staticOnly(String... xs) { return "instance"; }
    public static String staticOnly(Object... xs) { xs[0] = 1; return "J static " + xs.getClass().getSimpleName(); }
    public String elsewhere(String... xs) { return "instance"; }
    public static String elsewhere(int arg, String... xs) { return "bad arity"; }
    public static String fewer(String... xs) { return "J fewer"; }
    public static String local(String... xs) { return "bad local"; }
    public static String member(String... xs) { return "bad member"; }
    public static String inherited(String... xs) { return "bad inherited"; }
    public static String writable(String... xs) { return "bad protected"; }
    public static String nearby(String... xs) { return "bad package"; }
    public static int quantity(int... xs) { return 4; }
}

package app;

public class Claims {
    public String claim(String name, String[] items) { return name + " strings " + items.length; }
    public String claim(String name, Integer[] items) { return name + " integers " + items.length; }
    public String claim(String name, Long[] items) { return name + " longs " + items.length; }
    public static String of(Double[] items) { return "doubles " + items.length; }
    public static String of(Boolean[] items) { return "booleans " + items.length; }
}

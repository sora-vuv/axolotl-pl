package library;

public class Numbers {
    public static int external(long value) { return 1; }
    public static int external(int value) { return 2; }

    public static int count(int value) { return 2; }
    public static int countText(String value) { return 9; }
    public static int amount(String value) { return 9; }
    public static int total(String... values) { return 9; }
    public static int total(String[]... values) { return 9; }
    public static int label() { return 0; }

    public int inherited(long value) { return 1; }
    public int inherited(int value) { return 2; }
}

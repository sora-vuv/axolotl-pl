package app;

public class Holder {
    public static class Nested {
        public static int value = 3;
    }

    public static Holder current = new Holder();
    public int value = 10;
}

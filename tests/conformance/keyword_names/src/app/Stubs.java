package app;

public class Stubs {
    public static int val = 3;

    public static String when(String value) {
        return "when " + value;
    }

    public static boolean is(Object a, Object b) {
        return a.equals(b);
    }

    public String attempt() {
        return "attempt";
    }
}

package app;

public final class Lib {
    private Lib() {}

    public static String greet(String name, int times) {
        return ("hello " + name + " ").repeat(times).trim();
    }
}

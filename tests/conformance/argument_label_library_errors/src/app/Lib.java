package app;

public final class Lib {
    private final String greeting;

    public Lib(String greeting) {
        this.greeting = greeting;
    }

    public String to(String name) {
        return greeting + ", " + name;
    }

    public static String greet(String name, int times) {
        return ("hello " + name + " ").repeat(times).trim();
    }
}

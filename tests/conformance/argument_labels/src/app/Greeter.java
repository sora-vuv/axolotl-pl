package app;

public final class Greeter {
    private final String greeting;

    public Greeter(String greeting) {
        this.greeting = greeting;
    }

    public String to(String name) {
        return greeting + ", " + name;
    }

    public static String greet(String name, int times) {
        return ("hello " + name + " ").repeat(times).trim();
    }
}

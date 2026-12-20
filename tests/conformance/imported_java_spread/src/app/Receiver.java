package app;

public class Receiver {
    public String inherited(Object... xs) { xs[0] = 1; return "J inherited " + xs.getClass().getSimpleName(); }
    protected String writable(Object... xs) { xs[0] = 1; return "J protected " + xs.getClass().getSimpleName(); }
    String nearby(Object... xs) { xs[0] = 1; return "J package " + xs.getClass().getSimpleName(); }
}

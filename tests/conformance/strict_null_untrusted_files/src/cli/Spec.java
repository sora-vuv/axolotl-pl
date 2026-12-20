package cli;

// A library without nullness annotations, as picocli's CommandSpec.
public class Spec {
    public static Spec current() {
        return new Spec();
    }

    public String name() {
        return "tool";
    }

    public String version() {
        return "1.0";
    }

    public String usage() {
        return "usage";
    }
}

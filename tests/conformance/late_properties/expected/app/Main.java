package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static final class Command {
        @Injected @SuppressWarnings("NullAway.Init") public String spec;
        @Injected @SuppressWarnings("NullAway.Init") private List<String> parent;
        public int runs = 0;
        public String describe() {
            return Nulls.late(spec, "spec", "Command") + " " + Nulls.late(this.spec, "spec", "Command").length() + " " + Nulls.late(parent, "parent", "Command").size();
        }
        public void rename(String name) {
            Nulls.param(name, "name");
            spec = name;
            this.spec = name + "!";
            runs += 1;
        }
        public String later() {
            final Supplier<String> upper = () -> Nulls.late(spec, "spec", "Command").toUpperCase();
            return upper.get();
        }
        public boolean sameSpec(Command other) {
            Nulls.param(other, "other");
            return Nulls.late(spec, "spec", "Command").equals(Nulls.late(other.spec, "spec", "Command"));
        }
    }
    public static void main(String[] args) {
        final var command = new Command();
        try {
            System.out.println(command.describe());
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e.getMessage());
        }
        Inject.into(command);
        System.out.println(command.describe());
        command.rename("renamed");
        System.out.println(command.describe() + " " + command.later());
        command.spec = "set";
        System.out.println(command.describe());
        try {
            System.out.println(command.sameSpec(new Command()));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e.getMessage());
        }
    }
}

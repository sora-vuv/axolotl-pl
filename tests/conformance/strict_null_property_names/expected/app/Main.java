package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Properties;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var props = new Properties();
        props.setProperty("a", "1");
        final var names = props.propertyNames();
        while (names.hasMoreElements()) {
            System.out.println(names.nextElement().toString());
        }
        System.out.println(props.propertyNames().nextElement().hashCode() == "a".hashCode());
        for (final var n : props.stringPropertyNames()) {
            System.out.println(n.length());
        }
    }
}

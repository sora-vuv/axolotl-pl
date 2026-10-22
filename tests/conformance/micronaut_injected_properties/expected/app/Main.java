package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import io.micronaut.context.annotation.Property;
import io.micronaut.context.annotation.Value;
import java.lang.reflect.AnnotatedElement;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Greeter {
        public final String greeting;
        public String punctuation;
        public Greeter(@Value("${greeting:hello}") String greeting, @Property(name = "punctuation") String punctuation) {
            Nulls.param(greeting, "greeting");
            Nulls.param(punctuation, "punctuation");
            this.greeting = greeting;
            this.punctuation = punctuation;
        }
        public String greet(String name) {
            Nulls.param(name, "name");
            return greeting + ", " + name + punctuation;
        }
    }
    public static final class Settings {
        @Value("${zone:UTC}") public final String zone = "unset";
        @Property(name = "retries") public final int retries = 0;
        @Value("${region:eu}") public String region = "unset";
    }
    public static List<String> names(AnnotatedElement element) {
        Nulls.param(element, "element");
        return Nulls.stream(List.of(element.getAnnotations())).map(Nulls.nonNull(it -> it.annotationType().getSimpleName())).toList();
    }
    public static void main(String[] args) {
        final var constructor = List.of(Greeter.class.getConstructors()).get(0);
        for (final var p : List.of(constructor.getParameters())) {
            System.out.println("parameter " + names(p));
        }
        for (final var f : List.of(Greeter.class.getDeclaredFields())) {
            System.out.println("field " + f.getName() + " " + names(f));
        }
        final var settings = new Settings();
        System.out.println(new Greeter("hi", "!").greet("ann") + " " + settings.zone + " " + settings.retries + " " + settings.region);
    }
}

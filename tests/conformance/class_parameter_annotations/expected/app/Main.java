package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotBlank;
import java.lang.reflect.AnnotatedElement;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;

@NullMarked public final class Main {
    private Main() {}
    public static final class Service {
        private final String greeting;
        @Qualifier("fast") public final String store;
        private final @Nullable String other;
        @NotBlank @JsonProperty("full_name") public final String name;
        @Id public long id;
        @Marker public final String tag;
        public Service(@Value("greeting") String greeting, @Qualifier("fast") String store, @Autowired(required = false) @Nullable String other, @NotBlank @JsonProperty("full_name") String name, long id, @Marker String tag) {
            Nulls.param(greeting, "greeting");
            Nulls.param(store, "store");
            Nulls.param(name, "name");
            Nulls.param(tag, "tag");
            this.greeting = greeting;
            this.store = store;
            this.other = other;
            this.name = name;
            this.id = id;
            this.tag = tag;
        }
        public String describe() {
            return greeting + " " + String.valueOf(other) + " " + id;
        }
    }
    public static final class Counter {
        public final int start;
        @Marker public int count;
        public Counter(int start) {
            this.start = start;
            this.count = start;
        }
    }
    public static List<String> names(AnnotatedElement element) {
        Nulls.param(element, "element");
        return Nulls.stream(List.of(element.getAnnotations())).map(Nulls.nonNull(it -> it.annotationType().getSimpleName())).toList();
    }
    public static void main(String[] args) {
        final var constructor = List.of(Service.class.getConstructors()).get(0);
        for (final var p : List.of(constructor.getParameters())) {
            System.out.println("parameter " + names(p));
        }
        for (final var f : List.of(Service.class.getDeclaredFields())) {
            System.out.println("field " + f.getName() + " " + names(f));
        }
        for (final var f : List.of(Counter.class.getDeclaredFields())) {
            System.out.println("field " + f.getName() + " " + names(f));
        }
        System.out.println(new Service("hello", "fast", null, "n", 1L, "t").describe());
    }
}

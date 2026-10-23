package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Problem {}
    public record NotFound(long id) implements Problem {
        public NotFound withId(long id) {
            return new NotFound(id);
        }
    }
    public record TooLong(String name) implements Problem {
        public TooLong {
            Nulls.param(name, "name");
        }
        public TooLong withName(String name) {
            return new TooLong(name);
        }
    }
    public static final Map<Long, String> names = Map.of(1L, "ann", 2L, "bartholomew");
    public static Result<String, Problem> find(long id) {
        return Optional.ofNullable(names.get(id)).<Result<String, Problem>>map(it -> new Ok<>(it)).orElse(new Err<>(new NotFound(id)));
    }
    public static Result<String, Problem> brief(String name) {
        Nulls.param(name, "name");
        return (name.length() > 5 ? new Err<>(new TooLong(name)) : new Ok<>(name));
    }
    public static void main(String[] args) {
        final Result<String, Problem> first = Optional.of("x").<Result<String, Problem>>map(it -> new Ok<>(it)).orElseGet(() -> new Err<>(new NotFound(0L)));
        System.out.println(first);
        List.of(1L, 2L, 3L).forEach(id -> System.out.println(find(id).flatMap(it -> brief(it)).map(it -> it.toUpperCase())));
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

@NullMarked public final class Main {
    private Main() {}
    public record Person(String name, String city) {
        /** Creates the record, checking the values of its fields. */
        public Person {
            Nulls.param(name, "name");
            Nulls.param(city, "city");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Person withName(String name) {
            return new Person(name, city);
        }
        /**
         * Returns a copy with {@code city} set to the given value.
         *
         * @param city the new value
         * @return the copy
         */
        public Person withCity(String city) {
            return new Person(name, city);
        }
    }
    public static Person person(String name, String city) {
        Nulls.param(name, "name");
        Nulls.param(city, "city");
        return new Person(name.toUpperCase(), city.toUpperCase());
    }
    public static void main(String[] args) {
        final List<Person> people = new ArrayList<Person>();
        people.add(person("ann", "oslo"));
        people.add(person("bob", "oslo"));
        people.add(person("cid", "rome"));
        people.add(person("ann", "oslo"));
        System.out.println(people.stream().anyMatch(a -> people.stream().anyMatch(b -> !a.name().equals(b.name()) && a.city().equals(b.city()))));
        System.out.println(people.stream().filter(a -> a.city().equals("ROME")).anyMatch(a -> a.name().equals(person("cid", "x").name())));
        System.out.println(people.stream().anyMatch(it -> it.name().equals(it.city())));
        final Map<String, String> owners = new TreeMap<String, String>();
        owners.put("ANN", "ANN".toLowerCase().toUpperCase());
        owners.put("BOB", "ROME");
        owners.forEach((k, v) -> System.out.println(k + " " + (java.util.Objects.equals(k, v))));
        final Map<String, Long> counts = new TreeMap<String, Long>();
        counts.put("a", 3L);
        counts.put("b", 4L);
        final @Nullable Long limit = 3L;
        counts.forEach((k, v) -> System.out.println(k + " " + (java.util.Objects.equals(v, limit))));
        final var other = person("bob", "x");
        people.removeIf(p -> p.name().equals(other.name()));
        System.out.println(people.size());
        people.sort((a, b) -> (a.city().equals(b.city()) ? a.name().compareTo(b.name()) : b.city().compareTo(a.city())));
        System.out.println(people.stream().map(Nulls.asGiven(it -> it.name())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        final Optional<Person> first = people.stream().findFirst();
        System.out.println(first.filter(p -> p.city().equals(person("x", "rome").city())).isPresent());
        final CompletableFuture<Person> future = CompletableFuture.completedFuture(people.get(0));
        System.out.println(future.thenApply(p -> p.name().equals(person("cid", "x").name())).getNow(false));
        final var reversed = new TreeMap<String, Integer>((a, b) -> (java.util.Objects.equals(a, b) ? Integer.valueOf(0) : java.util.Objects.requireNonNull(b).compareTo(java.util.Objects.requireNonNull(a))));
        reversed.put("x".toUpperCase(), 1);
        reversed.put("y".toUpperCase(), 2);
        reversed.put("x".toUpperCase(), 3);
        System.out.println(reversed);
    }
}

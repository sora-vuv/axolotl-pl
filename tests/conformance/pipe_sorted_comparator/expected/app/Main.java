package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Comparator;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Person(String name, int age) {
        /** Creates the record, checking the values of its fields. */
        public Person {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Person withName(String name) {
            return new Person(name, age);
        }
        /**
         * Returns a copy with {@code age} set to the given value.
         *
         * @param age the new value
         * @return the copy
         */
        public Person withAge(int age) {
            return new Person(name, age);
        }
    }
    public static final Comparator<Person> byAge = Comparator.comparingInt(p -> p.age());
    public static void main(String[] args) {
        final var people = List.of(new Person("ann", 41), new Person("bob", 29), new Person("cid", 35));
        System.out.println(people.stream().sorted(byAge).map(Nulls.nonNull(it -> it.name())).toList());
        System.out.println(people.stream().sorted(Comparator.comparing((Person p) -> Nulls.param(p, "p").name()).reversed()).map(Nulls.nonNull(it -> it.name())).toList());
        System.out.println(people.stream().sorted((a, b) -> b.age() - a.age()).map(Nulls.nonNull(it -> it.age())).toList());
    }
}

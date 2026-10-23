package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public interface Named {
        String name();
        default String shout() {
            return name().toUpperCase();
        }
    }
    public record Person(String name, @Nullable String nick, @Nullable Person boss) implements Named {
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
            return new Person(name, nick, boss);
        }
        /**
         * Returns a copy with {@code nick} set to the given value.
         *
         * @param nick the new value
         * @return the copy
         */
        public Person withNick(@Nullable String nick) {
            return new Person(name, nick, boss);
        }
        /**
         * Returns a copy with {@code boss} set to the given value.
         *
         * @param boss the new value
         * @return the copy
         */
        public Person withBoss(@Nullable Person boss) {
            return new Person(name, nick, boss);
        }
    }
    public static final class Robot implements Named {
        public final String name;
        public Robot(String name) {
            Nulls.param(name, "name");
            this.name = name;
        }
        @Override public String name() { return name; }
    }
    public enum Pet {
        CAT("cat");
        public final String name2;
        Pet(String name2) {
            this.name2 = name2;
        }
    }
    public record Team(Person lead, List<Person> members) {
        /** Creates the record, checking the values of its fields. */
        public Team {
            Nulls.param(lead, "lead");
            Nulls.elements(members, "members");
        }
        /**
         * Returns a copy with {@code lead} set to the given value.
         *
         * @param lead the new value
         * @return the copy
         */
        public Team withLead(Person lead) {
            return new Team(lead, members);
        }
        /**
         * Returns a copy with {@code members} set to the given value.
         *
         * @param members the new value
         * @return the copy
         */
        public Team withMembers(List<Person> members) {
            return new Team(lead, members);
        }
    }
    public static String byParam(Person p) {
        Nulls.param(p, "p");
        return p.name();
    }
    public static String named(Named n) {
        Nulls.param(n, "n");
        return n.name();
    }
    public static String nested(Team t) {
        Nulls.param(t, "t");
        return t.lead().name() + t.lead().name().length();
    }
    public static @Nullable String safe(@Nullable Person p) {
        return Nulls.map(p, $n1 -> $n1.name());
    }
    public static @Nullable String bossName(Person p) {
        Nulls.param(p, "p");
        return Nulls.map(p.boss(), $n1 -> $n1.name());
    }
    public static String nick(Person p) {
        Nulls.param(p, "p");
        if (p.nick() != null) {
            return p.nick().trim();
        }
        return "-";
    }
    public static List<String> pipe(Team t) {
        Nulls.param(t, "t");
        return t.members().stream().map(Nulls.nonNull(it -> it.name())).toList();
    }
    public static List<String> pipe2(List<Person> people) {
        Nulls.param(people, "people");
        return people.stream().filter(it -> it.nick() != null).map(Nulls.nonNull(p -> p.name())).toList();
    }
    public static void loop(List<Person> people) {
        Nulls.param(people, "people");
        for (final var p : people) {
            System.out.println(p.name());
        }
    }
    public static String fromMap(Map<String, Person> m) {
        Nulls.param(m, "m");
        return Nulls.<String>or(Nulls.map(m.get("a"), $n1 -> $n1.name()), () -> "none");
    }
    public static void main(String[] args) {
        final var p = new Person("ann", " a ", null);
        final var r = new Robot("r2");
        final Named n = r;
        System.out.println(p.name());
        System.out.println(r.name);
        System.out.println(n.name());
        System.out.println(Pet.CAT.name2);
        final var $t1 = Nulls.map(new Person("bob", null, p).boss(), $n1 -> $n1.name());
        System.out.println($t1);
        final var t = new Team(p, List.of(p));
        System.out.println(nested(t) + nick(p) + pipe(t) + pipe2(List.of(p)));
        loop(List.of(p));
        System.out.println(t.members().get(0).name());
        System.out.println(p.name());
        System.out.println(named(p) + p.shout());
        final var first = Nulls.first(t.members().stream().iterator());
        final var $t2 = Nulls.map(first, $n2 -> $n2.name());
        System.out.println($t2);
        switch (n) {
            case Person n$1 -> {
                System.out.println(n$1.name());
            }
            default -> {
                System.out.println("other " + n.name());
            }
        }
    }
}

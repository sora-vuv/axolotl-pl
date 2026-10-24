package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import model.Model;
import model.Model.Level;
import model.Model.Team;
import model.Model.User;
import model.Person;

@NullMarked public final class Main {
    private Main() {}
    public static boolean sameCity(User a, User b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return a.city().equals(b.city());
    }
    public static boolean leads(Team t, Person p) {
        Nulls.param(t, "t");
        Nulls.param(p, "p");
        return t.lead().name().equals(p.name());
    }
    public static boolean qualified(Model.Team t, Model.User u) {
        Nulls.param(t, "t");
        Nulls.param(u, "u");
        return t.lead().city().equals(u.city());
    }
    public static boolean twins(List<User> users) {
        Nulls.param(users, "users");
        return users.stream().anyMatch(a -> users.stream().anyMatch(b -> !a.name().equals(b.name()) && a.city().equals(b.city())));
    }
    public static boolean insiders(Team t) {
        Nulls.param(t, "t");
        return t.members().stream().anyMatch(m -> m.name().equals(t.lead().name()));
    }
    public static boolean high(Level l, User u) {
        Nulls.param(l, "l");
        Nulls.param(u, "u");
        return l == Level.HIGH && u.city().equals("OSLO");
    }
    public static User user(String name, String city) {
        Nulls.param(name, "name");
        Nulls.param(city, "city");
        return new User(name.toUpperCase(), city.toUpperCase());
    }
    public static void main(String[] args) {
        final var ann = user("ann", "oslo");
        final var bob = user("bob", "oslo");
        final var team = new Team(ann, List.of(bob, user("ann", "rome")));
        System.out.println(sameCity(ann, bob));
        System.out.println(leads(team, new Person("ann".toUpperCase())));
        System.out.println(qualified(team, bob));
        System.out.println(twins(List.of(ann, bob)));
        System.out.println(twins(List.of(ann, user("cid", "rome"))));
        System.out.println(insiders(team));
        System.out.println(high(Level.HIGH, ann));
    }
}

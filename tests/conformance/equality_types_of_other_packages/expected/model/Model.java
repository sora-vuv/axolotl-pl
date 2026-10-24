package model;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Model {
    private Model() {}
    public record User(String name, String city) {
        /** Creates the record, checking the values of its fields. */
        public User {
            Nulls.param(name, "name");
            Nulls.param(city, "city");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public User withName(String name) {
            return new User(name, city);
        }
        /**
         * Returns a copy with {@code city} set to the given value.
         *
         * @param city the new value
         * @return the copy
         */
        public User withCity(String city) {
            return new User(name, city);
        }
    }
    public record Team(User lead, List<User> members) {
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
        public Team withLead(User lead) {
            return new Team(lead, members);
        }
        /**
         * Returns a copy with {@code members} set to the given value.
         *
         * @param members the new value
         * @return the copy
         */
        public Team withMembers(List<User> members) {
            return new Team(lead, members);
        }
    }
    public enum Level { LOW, HIGH }
}

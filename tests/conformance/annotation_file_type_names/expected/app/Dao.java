package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked @Mapper(value = Dao.Summary.class, also = {Dao.Level.class}) public interface Dao {
    default Summary summary() {
        return new Summary(1L, "a");
    }
    public record Summary(long id, String title) {
        public Summary {
            Nulls.param(title, "title");
        }
        public Summary withId(long id) {
            return new Summary(id, title);
        }
        public Summary withTitle(String title) {
            return new Summary(id, title);
        }
    }
    public enum Level { LOW, HIGH }
    public static final class Impl implements Dao {
    }
    public static void main(String[] args) {
        final var mapper = java.util.Objects.requireNonNull(Dao.class.getAnnotation(Mapper.class));
        System.out.println(mapper.value().getSimpleName());
        System.out.println(new Impl().summary());
    }
}

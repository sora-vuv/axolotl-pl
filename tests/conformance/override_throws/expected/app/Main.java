package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.concurrent.Callable;
import lib.Chain;
import lib.Filter;
import lib.RowMapper;
import lib.Rows;

@NullMarked public final class Main {
    private Main() {}
    public static final class RequestIdFilter extends Filter {
        @Override public void doFilterInternal(String request, Chain chain) {
            Nulls.param(request, "request");
            Nulls.param(chain, "chain");
            try {
                Attempts.mayThrow(lib.ServletException.class);
                Attempts.mayThrow(java.io.IOException.class);
                System.out.println("filtering " + request);
                chain.doFilter(request);
            } catch (lib.ServletException | java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static final class IdMapper implements RowMapper<Long> {
        @Override public Long mapRow(Rows rs, int rowNum) {
            Nulls.param(rs, "rs");
            try {
                Attempts.mayThrow(java.sql.SQLException.class);
                return rs.getLong("id") + rowNum;
            } catch (java.sql.SQLException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public record Job(long millis) implements Callable<Integer> {
        /**
         * Returns a copy with {@code millis} set to the given value.
         *
         * @param millis the new value
         * @return the copy
         */
        public Job withMillis(long millis) {
            return new Job(millis);
        }
        @Override public Integer call() {
            try {
                Thread.sleep(millis);
                return 42;
            } catch (Exception $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static final class Tracker implements AutoCloseable {
        @Override public void close() {
            try {
                System.out.println("closed");
            } catch (Exception $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static void main(String[] args) {
        final var filter = new RequestIdFilter();
        System.out.println(filter.run("a", Chain.printing()));
        System.out.println(filter.run("b", Chain.failing()));
        System.out.println(new IdMapper().mapRow(new Rows(5L), 1));
        final var failed = Attempts.attempt(() -> new IdMapper().mapRow(new Rows(-1L), 0), e -> e.getClass().getSimpleName() + ": " + Nulls.or(e.getMessage(), () -> ""));
        System.out.println(failed);
        System.out.println(new Job(1L).call());
        try (var t = new Tracker()) {
            System.out.println("using");
        }
    }
}

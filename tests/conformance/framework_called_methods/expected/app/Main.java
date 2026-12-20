package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.ws.rs.GET;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;

@NullMarked public final class Main {
    private Main() {}
    public record Ping(int n) {
        /**
         * Returns a copy with {@code n} set to the given value.
         *
         * @param n the new value
         * @return the copy
         */
        public Ping withN(int n) {
            return new Ping(n);
        }
    }
    public static final class Beans {
        private final AtomicInteger seen = new AtomicInteger();
        @Produces private Clock clock() {
            return Clock.systemUTC();
        }
        private void close(@Disposes Clock clock) {
            seen.incrementAndGet();
        }
        private void onPing(@Observes Ping ping) {
            seen.addAndGet(ping.n());
        }
        private void onStart(@ObservesAsync String event) {
            seen.incrementAndGet();
        }
        @Scheduled(every = "10s") private void tick() {
            seen.incrementAndGet();
        }
        @GET private int count() {
            return seen.get();
        }
        private int forgotten(int n) {
            return n + 1;
        }
    }
}

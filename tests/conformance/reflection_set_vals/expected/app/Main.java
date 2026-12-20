package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import jakarta.inject.Inject;
import java.time.Clock;
import java.util.List;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import picocli.CommandLine;
import picocli.CommandLine.Option;

@NullMarked public final class Main {
    private Main() {}
    public static final class Command {
        @Option(names = {"-n"}) public final int count = 1;
        @CommandLine.Parameters(index = "0") public final List<String> files = List.of();
        @Option(names = {"-v"}) public boolean verbose = false;
    }
    public static final class Service {
        public final String zone;
        public final Clock fallback;
        @Autowired public final @Nullable Clock clock;
        @Inject public final @Nullable Clock other;
        @Value("${app.name}") public @Nullable String name;
        public Service(@Value("${zone}") String zone, @Autowired Clock fallback) {
            Nulls.param(zone, "zone");
            Nulls.param(fallback, "fallback");
            this.zone = zone;
            this.fallback = fallback;
            this.clock = null;
            this.other = null;
            this.name = null;
        }
    }
    public static final class ServiceTest {
        @Mock public final @Nullable Clock clock = null;
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import io.quarkus.test.InjectMock;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Context;
import java.time.Clock;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@NullMarked public final class Main {
    private Main() {}
    public static final class Settings {
        @ConfigProperty(name = "app.zone") public final String zone;
        @ConfigProperty(name = "app.name") public final String name;
        @ConfigProperty(name = "app.region") @SuppressWarnings("NullAway.Init") public String region;
        @Inject public final @Nullable Clock clock;
        @Context public final @Nullable Clock context;
        public Settings(@ConfigProperty(name = "app.zone") String zone) {
            Nulls.param(zone, "zone");
            this.zone = zone;
            this.name = "unset";
            this.clock = null;
            this.context = null;
        }
    }
    public static final class SettingsTest {
        @InjectMock public final @Nullable Settings settings = null;
    }
}

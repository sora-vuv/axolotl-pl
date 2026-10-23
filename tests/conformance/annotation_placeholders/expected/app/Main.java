package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    @Setting("${app.name:demo}") public static final class Config {
        @Setting("${app.zone:UTC}") public final String zone;
        public Config(@Setting("${app.zone:UTC}") String zone) {
            Nulls.param(zone, "zone");
            this.zone = zone;
        }
        @Setting(value = "${jobs.delay:PT1M}") public String report() {
            return "at $zone";
        }
    }
    public static void main(String[] args) {
        System.out.println(new Config("UTC").report());
    }
}

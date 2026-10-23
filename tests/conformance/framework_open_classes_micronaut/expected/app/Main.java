package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import io.micronaut.cache.annotation.Cacheable;
import io.micronaut.http.annotation.Controller;
import io.micronaut.retry.annotation.Retryable;
import io.micronaut.runtime.context.scope.Refreshable;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@NullMarked public final class Main {
    private Main() {}
    @Singleton public static class Timings {
        @Timed public String work() {
            return "timed";
        }
    }
    @Singleton public static class Rates {
        @Retryable @Cacheable("rates") public int rate(
                String currency) {
            Nulls.param(currency, "currency");
            return currency.length();
        }
    }
    @Singleton @Transactional public static class Ledger {
        public String post(int amount) {
            return "posted " + amount;
        }
    }
    @Refreshable public static class Settings {
        public String name() {
            return "settings";
        }
    }
    @Controller("/items") public static class Items {
        public String create(@Valid Request request) {
            Nulls.param(request, "request");
            return "created " + request.name();
        }
        public String rename(@NotBlank String name) {
            Nulls.param(name, "name");
            return "renamed " + name;
        }
    }
    public record Request(String name) {
        /** Creates the record, checking the values of its fields. */
        public Request {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Request withName(String name) {
            return new Request(name);
        }
    }
    public static final class Names {
        public String check(@NotBlank String name) {
            Nulls.param(name, "name");
            return name;
        }
    }
    @Singleton public static final class Clock {
        public long now() {
            return 0L;
        }
    }
    public static class Prices {
        public long priceOf(String sku) {
            Nulls.param(sku, "sku");
            return 5L;
        }
    }
    public static void main(String[] args) {
        System.out.println(Proxies.around(new Timings()).work());
        System.out.println(Proxies.around(new Rates()).rate("EUR"));
        System.out.println(Proxies.around(new Ledger()).post(5));
        System.out.println(Proxies.around(new Settings()).name());
        final var items = Proxies.around(new Items());
        System.out.println(items.create(new Request("lamp")) + ", " + items.rename("desk"));
        System.out.println(Proxies.around(new Prices()).priceOf("a") + " " + Proxies.around(new Catalog()).size());
        System.out.println(new Names().check("plain") + " " + new Clock().now());
    }
}

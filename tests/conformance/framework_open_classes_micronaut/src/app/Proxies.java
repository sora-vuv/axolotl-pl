package app;

// Subclasses as Micronaut's generated advice is, which Java can write only for classes that are not final.
public final class Proxies {
    private Proxies() {}

    public static Main.Timings around(Main.Timings target) {
        return new Main.Timings() {
            @Override
            public String work() {
                return "intercepted " + super.work();
            }
        };
    }

    public static Main.Rates around(Main.Rates target) {
        return new Main.Rates() {
            @Override
            public int rate(String currency) {
                return super.rate(currency) * 100;
            }
        };
    }

    public static Main.Ledger around(Main.Ledger target) {
        return new Main.Ledger() {
            @Override
            public String post(int amount) {
                return "in a transaction: " + super.post(amount);
            }
        };
    }

    public static Main.Settings around(Main.Settings target) {
        return new Main.Settings() {
            @Override
            public String name() {
                return "refreshed " + super.name();
            }
        };
    }

    public static Main.Items around(Main.Items target) {
        return new Main.Items() {
            @Override
            public String create(Main.Request request) {
                return "validated " + super.create(request);
            }

            @Override
            public String rename(String name) {
                return "validated " + super.rename(name);
            }
        };
    }

    public static Main.Prices around(Main.Prices target) {
        return new Main.Prices() {
            @Override
            public long priceOf(String sku) {
                return 7L;
            }
        };
    }

    public static Catalog around(Catalog target) {
        return new Catalog() {
            @Override
            public int size() {
                return 0;
            }
        };
    }
}

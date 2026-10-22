package app;

// Subclasses as a framework's proxies are, which Java can write only for classes that are not final.
public final class Proxies {
    private Proxies() {}

    public static Main.Accounts around(Main.Accounts target) {
        return new Main.Accounts(target.owner) {
            @Override
            public String describe() {
                return "proxied " + super.describe();
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T> int count(T... items) {
                return super.count(items) + 100;
            }
        };
    }

    public static Main.Settings around(Main.Settings target) {
        return new Main.Settings() {
            @Override
            public String name() {
                return "enhanced " + super.name();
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

    public static Main.Report around(Main.Report target) {
        return new Main.Report() {
            @Override
            public String title() {
                return "audited " + super.title();
            }
        };
    }

    public static Main.Circle around(Main.Circle target) {
        return new Main.Circle(target.radius) {
            @Override
            public int area() {
                return -super.area();
            }
        };
    }

    public static Main.Tally around(Main.Tally target) {
        return new Main.Tally() {
            @Override
            public void record() {
                target.record();
            }

            @Override
            public int calls() {
                return target.calls();
            }
        };
    }
}

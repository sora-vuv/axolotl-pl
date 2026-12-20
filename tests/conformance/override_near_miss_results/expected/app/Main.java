package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Opt implements Values {
        private final List<String> values;
        public Opt(List<String> values) {
            Nulls.param(values, "values");
            this.values = values;
        }
        @Override public List<String> valuesList() {
            return values;
        }
        public @Nullable String getValue() {
            return (values.isEmpty() ? null : values.get(0));
        }
    }
    public static final class Checks extends Service {
        public String Count() {
            return "count";
        }
        public void Check(String request) {
            Nulls.param(request, "request");
            System.out.println("checked " + request);
        }
        public void handle(String request) {
            Nulls.param(request, "request");
            System.out.println("handled " + request);
        }
        @SuppressWarnings("AXL001") public void wach(
                String request) {
            Nulls.param(request, "request");
            System.out.println("not a watch " + request);
        }
    }
    public static void main(String[] args) {
        final var o = new Opt(List.of("a", "b"));
        System.out.println(Nulls.<String>or(o.getValue(), () -> "-") + " " + o.getValues().length);
        final var c = new Checks();
        System.out.println(c.Count() + " " + c.count());
        c.check("x");
        c.handles("y");
        c.wach("z");
    }
}

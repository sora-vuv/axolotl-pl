package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@NullMarked public final class Params {
    private Params() {}
    public static final ArrayList<Object> defaults = new ArrayList<Object>();
    public static final List<Object> headers = new ArrayList<>();
    public static final class Request {
        public final String method;
        public final ArrayList<Object> values;
        public final Map<Object, Object> attributes;
        public Request(String method) {
            Nulls.param(method, "method");
            this.method = method;
            this.values = new java.util.ArrayList<Object>();
            this.attributes = new HashMap<>();
        }
    }
    public static List<Object> params(String name, int id) {
        Nulls.param(name, "name");
        final List<Object> values = new ArrayList<>();
        values.add(name);
        values.add(id);
        return values;
    }
    public static Collection<Object> empty() {
        return new ArrayList<>();
    }
    public static Result<String, String> loaded(String key) {
        Nulls.param(key, "key");
        return new Ok<>(key);
    }
    public static Result<List<Object>, String> mapped(List<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<Object> $p1 = new java.util.ArrayList<>();
        for (final var it : rows) {
            final var $t1 = loaded(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<Object>mappedValue($t1));
        }
        final java.util.List<Object> $p2 = java.util.Collections.unmodifiableList($p1);
        final List<Object> names = $p2;
        return new Ok<>(names);
    }
    public static void main(String[] args) {
        final var request = new Request("GET");
        request.values.add(request.method);
        request.attributes.put("id", 5);
        headers.add("version");
        headers.add(2);
        System.out.println(params("Ada", 7));
        System.out.println(empty());
        System.out.println(request.values);
        System.out.println(request.attributes);
        System.out.println(headers);
        List<Object> options = defaults;
        System.out.println(options);
        options = new ArrayList<>();
        options.add(1);
        System.out.println(options);
        System.out.println(mapped(List.of("A", "B")));
    }
}

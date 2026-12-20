package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Broad.label;
import static app.Exact.label;
import static app.Broad.price;
import static app.Exact.price;
import static app.Broad.alias;
import static app.Exact.alias;
import static app.Broad.count;
import static app.Exact.count;
import static app.Broad.batch;
import static app.Exact.batch;
import static app.Broad.missing;
import static app.Exact.missing;
import static app.Broad.dates;
import static app.Exact.dates;
import static app.Broad.boxed;
import static app.Exact.boxed;
import java.util.Collections;
import java.util.Date;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final List<String> tags = List.of("one", "two");
        final List<String> none = List.of();
        System.out.println(label("spread", Nulls.<java.lang.String>spread(tags)));
        System.out.println(label("direct", "one", "two"));
        System.out.println(label("empty", Nulls.<java.lang.String>spread(none)));
        System.out.println(price(16_777_217, Nulls.<java.lang.String>spread(tags)));
        System.out.println(price(16_777_217, "one", "two"));
        Reverse.check(tags);
        final List<@Nullable Date> optional = List.of();
        System.out.println(alias(optional, Nulls.<java.lang.String>spread(tags)));
        final List<Date> days = List.of();
        final List<java.sql.Date> sqlDays = List.of();
        System.out.println(dates("util", Nulls.<java.util.Date>spread(days)));
        System.out.println(dates("sql", Nulls.<java.sql.Date>spread(sqlDays)));
        final List<Integer> ids = List.of(1, 2);
        System.out.println(count(new Date(0L), Nulls.<java.lang.Object>spread(ids)));
        System.out.println(batch(days, Nulls.<java.lang.Object>spread(ids)));
        final List<@Nullable String> missingDays = Collections.singletonList(null);
        System.out.println(missing(missingDays, Nulls.<java.lang.Object>spread(tags)));
        final List<@Nullable Integer> maybe = Collections.singletonList(null);
        System.out.println(boxed("null", Nulls.<java.lang.Integer>spread(maybe)));
        System.out.println(boxed("ids", Nulls.intArray(ids)));
    }
}

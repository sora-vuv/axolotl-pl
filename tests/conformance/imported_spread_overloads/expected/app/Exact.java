package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.sql.Date;
import java.util.List;

@NullMarked public final class Exact {
    private Exact() {}
    public static String dates(String tag, Date... items) {
        Nulls.param(tag, "tag");
        List<Date> items$ = Nulls.varargs(items, "items");
        return tag + " " + Date.class.getName() + " " + items$.size();
    }
    public static String label(String tag, String... words) {
        Nulls.param(tag, "tag");
        List<String> words$ = Nulls.varargs(words, "words");
        return tag + " strings " + words$.size();
    }
    public static String price(int amount, String... tags) {
        List<String> tags$ = Nulls.varargs(tags, "tags");
        return "int " + amount + " " + tags$.size();
    }
    public static String alias(java.util.List<java.util.@Nullable Date> days, String... tags) {
        Nulls.param(days, "days");
        List<String> tags$ = Nulls.varargs(tags, "tags");
        return days.size() + " strings " + tags$.size();
    }
    public static String count(Date day, int... items) {
        Nulls.param(day, "day");
        List<Integer> items$ = Nulls.varargs(items);
        return day.getTime() + " ints " + items$.size();
    }
    public static String batch(List<Date> days, int... items) {
        Nulls.param(days, "days");
        List<Integer> items$ = Nulls.varargs(items);
        return days.size() + " ints " + items$.size();
    }
    public static String missing(List<String> days, String... items) {
        Nulls.param(days, "days");
        List<String> items$ = Nulls.varargs(items, "items");
        return days.size() + " strings " + items$.size();
    }
    public static String boxed(String tag, @Nullable Integer... items) {
        Nulls.param(tag, "tag");
        List<@Nullable Integer> items$ = Nulls.varargs(items);
        return tag + " boxed " + items$;
    }
}

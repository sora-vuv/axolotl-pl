package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Date;
import java.util.List;

@NullMarked public final class Broad {
    private Broad() {}
    public static String dates(String tag, Date... items) {
        Nulls.param(tag, "tag");
        List<Date> items$ = Nulls.varargs(items, "items");
        return tag + " " + Date.class.getName() + " " + items$.size();
    }
    public static String label(String tag, Object... words) {
        Nulls.param(tag, "tag");
        List<Object> words$ = Nulls.varargs(words, "words");
        return tag + " objects " + words$.size();
    }
    public static String price(float amount, Object... tags) {
        List<Object> tags$ = Nulls.varargs(tags, "tags");
        return "float " + Math.round(amount) + " " + tags$.size();
    }
    public static String alias(List<@Nullable Date> days, Object... tags) {
        Nulls.param(days, "days");
        List<Object> tags$ = Nulls.varargs(tags, "tags");
        return days.size() + " objects " + tags$.size();
    }
    public static String count(Date day, Object... items) {
        Nulls.param(day, "day");
        List<Object> items$ = Nulls.varargs(items, "items");
        return day.getTime() + " objects " + items$.size();
    }
    public static String batch(List<Date> days, Object... items) {
        Nulls.param(days, "days");
        List<Object> items$ = Nulls.varargs(items, "items");
        return days.size() + " objects " + items$.size();
    }
    public static String missing(List<@Nullable String> days, Object... items) {
        Nulls.param(days, "days");
        List<Object> items$ = Nulls.varargs(items, "items");
        return days.size() + " objects " + items$.size();
    }
    public static String boxed(String tag, int... items) {
        Nulls.param(tag, "tag");
        List<Integer> items$ = Nulls.varargs(items);
        return tag + " primitive " + items$;
    }
}

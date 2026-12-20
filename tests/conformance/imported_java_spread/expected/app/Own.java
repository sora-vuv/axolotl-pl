package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Own {
    private Own() {}
    public static String objects(Object... words) {
        java.util.List<Object> words$ = Nulls.varargs(words, "words");
        return "A objects " + words$.size();
    }
    public static String mark(String key, Object... words) {
        Nulls.param(key, "key");
        java.util.List<Object> words$ = Nulls.varargs(words, "words");
        return "A mark " + key + words$.size();
    }
    public static String mutable(Object... words) {
        java.util.List<Object> words$ = Nulls.varargs(words, "words");
        return "A mutable " + words$.size();
    }
    public static String price(float amount, Object... tags) {
        java.util.List<Object> tags$ = Nulls.varargs(tags, "tags");
        return "A float " + Math.round(amount) + " " + tags$.size();
    }
    public static String fixed(String tag, Object... words) {
        Nulls.param(tag, "tag");
        java.util.List<Object> words$ = Nulls.varargs(words, "words");
        return "A fixed " + tag + words$.size();
    }
    public static String primitive(@Nullable Integer... nums) {
        java.util.List<@Nullable Integer> nums$ = Nulls.varargs(nums);
        return "A boxed " + nums$;
    }
    public static String nullable(String... words) {
        java.util.List<String> words$ = Nulls.varargs(words, "words");
        return "A non-null " + words$;
    }
    public static String boxes(int... nums) {
        java.util.List<Integer> nums$ = Nulls.varargs(nums);
        return "A int " + nums$;
    }
    public static String elsewhere(Object... nums) {
        java.util.List<Object> nums$ = Nulls.varargs(nums, "nums");
        return "A elsewhere " + nums$.size();
    }
    public static String fewer(String arg) {
        Nulls.param(arg, "arg");
        return "A fewer " + arg;
    }
    public static String cautious(@Nullable Object... values) {
        java.util.List<@Nullable Object> values$ = Nulls.varargs(values);
        return "A nullable " + values$;
    }
    public static String writable(Object... words) {
        java.util.List<Object> words$ = Nulls.varargs(words, "words");
        return "hidden";
    }
    public static String nearby(Object... words) {
        java.util.List<Object> words$ = Nulls.varargs(words, "words");
        return "hidden";
    }
    public static int quantity(Object... xs) {
        java.util.List<Object> xs$ = Nulls.varargs(xs, "xs");
        return 5;
    }
}

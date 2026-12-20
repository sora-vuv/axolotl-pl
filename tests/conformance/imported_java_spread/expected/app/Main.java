package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Own.objects;
import static app.Own.mark;
import static app.Own.mutable;
import static app.Own.price;
import static app.Own.fixed;
import static app.Own.primitive;
import static app.Own.nullable;
import static app.Own.cautious;
import static app.Own.boxes;
import static app.Own.elsewhere;
import static app.Own.fewer;
import static app.Foreign.objects;
import static app.Foreign.mark;
import static app.Foreign.solo;
import static app.Foreign.mutable;
import static app.Foreign.price;
import static app.Foreign.fixed;
import static app.Foreign.primitive;
import static app.Foreign.nullable;
import static app.Foreign.cautious;
import static app.Foreign.boxes;
import static app.Foreign.staticOnly;
import static app.Foreign.elsewhere;
import static app.Foreign.fewer;
import static app.Foreign.local;
import static app.Foreign.member;
import static app.Foreign.inherited;
import static app.Own.writable;
import static app.Foreign.writable;
import static app.Own.nearby;
import static app.Foreign.nearby;
import static app.Own.quantity;
import static app.Foreign.quantity;
import java.util.List;
import java.util.Collections;

@NullMarked public final class Main {
    private Main() {}
    public static String local(Object... words) {
        List<Object> words$ = Nulls.varargs(words, "words");
        return "A local " + words$.size();
    }
    public interface Parent {
        default int quantity(Object... xs) {
            List<Object> xs$ = Nulls.varargs(xs, "xs");
            return xs$.size();
        }
    }
    public static final class Child implements Parent {
        public int test(List<Integer> xs) {
            Nulls.param(xs, "xs");
            return quantity(Nulls.<java.lang.Object>spread(xs));
        }
    }
    public static final class Holder extends Receiver {
        public String member(Object... words) {
            List<Object> words$ = Nulls.varargs(words, "words");
            return "A member " + words$.size();
        }
        public void test(List<String> words) {
            Nulls.param(words, "words");
            System.out.println(member(Nulls.<java.lang.Object>spread(words)));
            System.out.println(inherited(Nulls.<java.lang.Object>spread(words)));
            System.out.println(writable(Nulls.<java.lang.Object>spread(words)));
            System.out.println(nearby(Nulls.<java.lang.Object>spread(words)));
        }
    }
    public static void main(String[] args) {
        final List<String> words = List.of("a", "b");
        final List<Object> objectsList = List.of("a", "b");
        final List<String> empty = List.of();
        final List<Integer> numbers = List.of(1, 2);
        final List<@Nullable Integer> maybe = Collections.singletonList(null);
        final List<@Nullable String> text = Collections.singletonList(null);
        System.out.println(objects(Nulls.<java.lang.String>spread(words)));
        System.out.println(objects(Nulls.<java.lang.Object>spread(objectsList)));
        System.out.println(objects(Nulls.<java.lang.String>spread(empty)));
        System.out.println(mark(mark, Nulls.<java.lang.String>spread(words)));
        System.out.println(solo(Nulls.<java.lang.String>spread(words)));
        System.out.println(mutable(Nulls.<java.lang.CharSequence>spread(words)));
        System.out.println(price(16_777_217, Nulls.<java.lang.String>spread(words)));
        System.out.println(price(16_777_217L, Nulls.<java.lang.Object>spread(words)));
        System.out.println(fixed("key", Nulls.<java.lang.String>spread(words)));
        System.out.println(primitive(Nulls.intArray(numbers)));
        System.out.println(primitive(Nulls.<java.lang.Integer>spread(maybe)));
        System.out.println(nullable(Nulls.<java.lang.Object>spread(text)));
        System.out.println(cautious(Nulls.<java.lang.Object>spread(text)));
        System.out.println(boxes(Nulls.intArray(numbers)));
        System.out.println(boxes(Nulls.<java.lang.Integer>spread(maybe)));
        System.out.println(staticOnly(Nulls.<java.lang.Object>spread(words)));
        System.out.println(elsewhere(Nulls.<java.lang.Object>spread(words)));
        System.out.println(fewer(Nulls.<java.lang.String>spread(words)));
        System.out.println(local(Nulls.<java.lang.Object>spread(words)));
        new Holder().test(words);
        System.out.println(new Child().test(numbers));
    }
}

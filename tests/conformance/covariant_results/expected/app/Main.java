package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.Callable;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface TypeName {
        TypeName label();
        TypeName withoutAnnotations();
        TypeName annotated(List<String> names);
        Collection<String> items();
        Wrap<TypeName> box();
        Object describe();
    }
    public interface Wrap<T extends @Nullable Object> {
        T get();
    }
    public static final class ClassName implements TypeName, Comparable<ClassName> {
        public final String name;
        public final ClassName label;
        public ClassName(String name) {
            Nulls.param(name, "name");
            this.name = name;
            this.label = this;
        }
        @Override public ClassName withoutAnnotations() {
            return new ClassName(name);
        }
        @Override public ClassName annotated(List<String> names) {
            Nulls.param(names, "names");
            return new ClassName(name + names.size());
        }
        @Override public List<String> items() {
            return List.of(name);
        }
        @Override public Box box() {
            return new Box(this);
        }
        @Override public String describe() {
            return "class " + name;
        }
        @Override public int compareTo(ClassName other) {
            Nulls.param(other, "other");
            return name.compareTo(other.name);
        }
        @Override public ClassName label() { return label; }
    }
    public static final class Box implements Wrap<TypeName> {
        public final ClassName inside;
        public Box(ClassName inside) {
            Nulls.param(inside, "inside");
            this.inside = inside;
        }
        @Override public ClassName get() {
            return inside;
        }
    }
    public enum Primitive implements TypeName {
        INT, LONG;
        @Override public Primitive label() {
            return this;
        }
        @Override public Primitive withoutAnnotations() {
            return this;
        }
        @Override public Primitive annotated(List<String> names) {
            Nulls.param(names, "names");
            return this;
        }
        @Override public List<String> items() {
            return List.of(name());
        }
        @Override public Wrapper box() {
            return new Wrapper();
        }
        @Override public Primitive describe() {
            return this;
        }
    }
    public static final class Wrapper implements Wrap<TypeName> {
        @Override public Primitive get() {
            return Primitive.INT;
        }
    }
    public record Pair(ClassName first, Primitive second) implements Holder {
        /** Creates the record, checking the values of its fields. */
        public Pair {
            Nulls.param(first, "first");
            Nulls.param(second, "second");
        }
        /**
         * Returns a copy with {@code first} set to the given value.
         *
         * @param first the new value
         * @return the copy
         */
        public Pair withFirst(ClassName first) {
            return new Pair(first, second);
        }
        /**
         * Returns a copy with {@code second} set to the given value.
         *
         * @param second the new value
         * @return the copy
         */
        public Pair withSecond(Primitive second) {
            return new Pair(first, second);
        }
        @Override public Primitive pick() {
            return second;
        }
    }
    public interface Holder {
        TypeName first();
        TypeName pick();
    }
    public static final class Job implements Callable<Collection<String>> {
        @Override public List<String> call() {
            try {
                return List.of("job");
            } catch (Exception $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static void main(String[] args) {
        final ClassName c = new ClassName("a").withoutAnnotations().annotated(List.of("x", "y"));
        System.out.println(c.name);
        System.out.println(c.label.name + " " + c.items() + " " + c.box().get().name + " " + c.describe().length());
        System.out.println(Primitive.LONG.withoutAnnotations().label().name());
        System.out.println(new Pair(c, Primitive.INT).first().name + " " + new Pair(c, Primitive.INT).pick().name());
        System.out.println(new Job().call().size());
        final TypeName t = c;
        System.out.println(t.describe());
    }
}

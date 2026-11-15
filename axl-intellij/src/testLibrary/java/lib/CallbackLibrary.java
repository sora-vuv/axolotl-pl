package lib;

import java.lang.annotation.*;
import java.util.List;

public class CallbackLibrary<T> {
    @Target({ElementType.TYPE_USE, ElementType.METHOD})
    @Retention(RetentionPolicy.CLASS)
    public @interface Nullable {}
    public interface Step<X> { X get(); }
    public interface Child<X> extends Step<X> {}
    public interface NullableChild<X> extends Step<@Nullable X> {}
    public interface Two<A,B> { B apply(A value); }
    public interface Maybe<X> { @Nullable X get(); }
    public interface Fixed { String get(); }
    public interface Generic { <X> X get(); }
    public static <R> R run(Step<R> source) { return source.get(); }
    public static <R> R child(Child<R> source) { return source.get(); }
    public static <R> R nullableChild(NullableChild<R> source) { throw new UnsupportedOperationException(); }
    public static <R> R nullableInput(Two<@Nullable String,R> source) { throw new UnsupportedOperationException(); }
    public static <R> R maybe(Maybe<R> source) { throw new UnsupportedOperationException(); }
    public static <R> R nullable(Step<@Nullable R> source) { throw new UnsupportedOperationException(); }
    public static <R> R covariant(Step<? extends @Nullable R> source) { throw new UnsupportedOperationException(); }
    public static <R> R nested(Step<List<R>> source) { throw new UnsupportedOperationException(); }
    public static <R> R overloaded(Step<R> source) { return source.get(); }
    public static <R> R overloaded(Fixed source) { throw new UnsupportedOperationException(); }
    public static <R> R chosen(Step<R> source) { return source.get(); }
    public static <R> R chosen(String value) { throw new UnsupportedOperationException(); }
    public static <A,B> B second(A value, Step<B> source) { return source.get(); }
    public static <R> R generic(Generic source) { throw new UnsupportedOperationException(); }
    public static <R> R many(Step<R> source, R... rest) { return source.get(); }
    protected <R> R hidden(Step<R> source) { return source.get(); }
    public <R> T receiver(Step<T> source) { return source.get(); }
    public <T> T shadow(Step<T> source) { return source.get(); }
}

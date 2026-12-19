package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static boolean same(@Nullable Float x, @Nullable Float y) {
        return Nulls.same(x, y);
    }
    public static boolean sameDouble(@Nullable Double x, double y) {
        return Nulls.same(x, y) || Nulls.same(y, x);
    }
    public static boolean different(@Nullable Double x, @Nullable Double y) {
        return !Nulls.same(x, y);
    }
    public record Reading(@Nullable Double value) {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Reading withValue(@Nullable Double value) {
            return new Reading(value);
        }
    }
    public static boolean matchesNaN(@Nullable Double d) {
        return Nulls.same(d, Double.NaN);
    }
    public static boolean differsFromNaN(@Nullable Float f) {
        return !Nulls.same(Float.NaN, f);
    }
    public static void compare(Reading r, Sample sample) {
        Nulls.param(r, "r");
        Nulls.param(sample, "sample");
        final var value = sample.boxed;
        System.out.println(Nulls.same(r.value(), java.lang.Double.NaN));
        System.out.println(Nulls.same(sample.value, r.value()));
        System.out.println(Nulls.same(r.value(), value));
        System.out.println(Nulls.same(r.value(), java.util.Objects.requireNonNull(sample.boxed)));
        System.out.println(java.util.Objects.equals(r.value(), sample.opaque));
    }
    public static boolean literal(java.lang.@Nullable Double d) {
        return Nulls.same(d, 1.0);
    }
    public static void main(String[] args) {
        final double nan = 0.0 / 0.0;
        final double zero = 0.0;
        final double minusZero = -0.0;
        System.out.println(same(1.5f, 1.5f));
        System.out.println(same(1.5f, null));
        System.out.println(same(null, null));
        System.out.println(same(0.0f / 0.0f, 0.0f / 0.0f));
        System.out.println(sameDouble(nan, nan));
        System.out.println(sameDouble(zero, minusZero));
        System.out.println(sameDouble(null, 2.0));
        System.out.println(different(nan, nan));
        System.out.println(different(zero, minusZero));
        System.out.println(different(null, 1.0));
        System.out.println(different(null, null));
        System.out.println(matchesNaN(Double.NaN));
        System.out.println(matchesNaN(null));
        System.out.println(differsFromNaN(Float.NaN));
        System.out.println(literal(1.0));
        compare(new Reading(nan), new Sample());
        final var constant = Double.NaN;
        final @Nullable Double boxed = nan;
        System.out.println(Nulls.same(constant, boxed));
        System.out.println(Nulls.same(Sample.zero(), minusZero));
        System.out.println(Nulls.same(Sample.mark("left").boxed, Sample.mark("right").value));
    }
}

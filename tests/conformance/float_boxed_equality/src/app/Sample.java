package app;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked public final class Sample {
    public final double value = Double.NaN;
    public final @Nullable Double boxed = Double.NaN;
    public final Object opaque = Double.NaN;

    public static Double zero() { return 0.0; }

    public static Sample mark(String label) {
        System.out.println(label);
        return new Sample();
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;

/** Version 1.1 of a retry policy: the field timeoutMillis is new, and the constructor of 1.0 stays for compiled callers. */
@NullMarked public record Policy(int attempts, @Nullable String label, long timeoutMillis) {
    /** The constructor of version 1.0. */
    @Deprecated public Policy(
            int attempts, @Nullable String label) {
        this(attempts, label, 0L);
    }
    public Policy(int attempts) {
        this(attempts, null, 0L);
    }
    public Policy(String label) {
        this(1, Nulls.param(label, "label"));
    }
    private Policy(int attempts, @Nullable String label, int seconds, boolean unused) {
        this(attempts, label, seconds * 1000L);
    }
    /**
     * Returns a copy with {@code attempts} set to the given value.
     *
     * @param attempts the new value
     * @return the copy
     */
    public Policy withAttempts(int attempts) {
        return new Policy(attempts, label, timeoutMillis);
    }
    /**
     * Returns a copy with {@code label} set to the given value.
     *
     * @param label the new value
     * @return the copy
     */
    public Policy withLabel(@Nullable String label) {
        return new Policy(attempts, label, timeoutMillis);
    }
    /**
     * Returns a copy with {@code timeoutMillis} set to the given value.
     *
     * @param timeoutMillis the new value
     * @return the copy
     */
    public Policy withTimeoutMillis(long timeoutMillis) {
        return new Policy(attempts, label, timeoutMillis);
    }
    public String describe() {
        return "" + attempts + "/" + Nulls.<String>or(label, () -> "-") + "/" + timeoutMillis;
    }
    public Policy seconds() {
        return new Policy(attempts, label, 3, true);
    }
}

package lib.marked;

/** A callback in a @NullMarked scope: its parameter is not null, whoever calls it. */
public interface Callback {
    void call(String value);
}

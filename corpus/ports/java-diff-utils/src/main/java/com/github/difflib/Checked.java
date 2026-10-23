package com.github.difflib;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;

/**
 * PORT: support for the Axolotl port. Axolotl functions cannot declare or throw checked exceptions, so they
 * return {@code Result<V, E>}; these helpers turn such a result back into Java's checked form.
 */
public final class Checked {
    private Checked() {}

    /** The value of an {@code Ok}, or throws the error of an {@code Err}. */
    public static <V, E extends Exception> V get(Result<V, E> result) throws E {
        return switch (result) {
            case Ok<V, E>(var v) -> v;
            case Err<V, E>(var e) -> throw e;
        };
    }

    /** Throws {@code t} without declaring it, for static methods whose Java signature declared it. */
    public static RuntimeException sneaky(Throwable t) {
        throw Checked.<RuntimeException>doThrow(t);
    }

    @SuppressWarnings("unchecked")
    private static <X extends Throwable> X doThrow(Throwable t) throws X {
        throw (X) t;
    }
}

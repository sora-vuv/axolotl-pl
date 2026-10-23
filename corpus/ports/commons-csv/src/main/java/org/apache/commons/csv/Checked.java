/*
 * Licensed to the Apache Software Foundation (ASF) under the Apache License, Version 2.0.
 */
package org.apache.commons.csv;

/**
 * Port support: Axolotl functions cannot declare or throw checked exceptions. {@code throw Checked.sneaky(e)} rethrows
 * {@code e} (an IOException, a CSVException, ...) unchanged, so callers see the same exception as with the original
 * library, only without a {@code throws} clause.
 */
public final class Checked {

    private Checked() {
    }

    /** Throws {@code t} without declaring it; the return type lets callers write {@code throw Checked.sneaky(e)}. */
    public static RuntimeException sneaky(final Throwable t) {
        throw Checked.<RuntimeException>doThrow(t);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E doThrow(final Throwable t) throws E {
        throw (E) t;
    }
}

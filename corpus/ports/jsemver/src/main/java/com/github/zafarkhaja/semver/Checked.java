/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver;

/** Java support for the Axolotl port: Axolotl cannot throw a checked exception. */
public final class Checked {

    private Checked() {
    }

    /** Throws {@code t} without declaring it; the result type lets callers write {@code throw Checked.sneaky(e)}. */
    public static RuntimeException sneaky(Throwable t) {
        throw Checked.<RuntimeException>raise(t);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T raise(Throwable t) throws T {
        throw (T) t;
    }
}

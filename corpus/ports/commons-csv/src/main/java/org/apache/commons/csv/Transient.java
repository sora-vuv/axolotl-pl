/*
 * Licensed to the Apache Software Foundation (ASF) under the Apache License, Version 2.0.
 */
package org.apache.commons.csv;

import java.io.Serializable;

/**
 * Port support: Axolotl has no {@code transient} modifier. A field of this type is serialized, but the value it holds is
 * not, and reads as {@code null} after deserialization.
 *
 * @param <T> the type of the value.
 */
public final class Transient<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private final transient T value;

    public Transient(final T value) {
        this.value = value;
    }

    public T get() {
        return value;
    }
}

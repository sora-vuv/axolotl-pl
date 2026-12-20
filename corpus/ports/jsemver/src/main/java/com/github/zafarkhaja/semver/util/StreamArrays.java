/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver.util;

import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Java support for the Axolotl port: the varargs and array forms of {@link Stream}'s API, which Axolotl cannot
 * declare. Each delegates to the list form of the Axolotl class.
 */
public interface StreamArrays<E> {

    <T extends Stream.ElementType<E>> @Nullable E consume(List<T> expected);

    <T extends Stream.ElementType<E>> boolean positiveLookahead(List<T> expected);

    <T extends Stream.ElementType<E>> boolean positiveLookaheadBefore(Stream.ElementType<E> before, List<T> expected);

    <T extends Stream.ElementType<E>> boolean positiveLookaheadUntil(int until, List<T> expected);

    List<E> remaining();

    @SuppressWarnings("unchecked")
    default <T extends Stream.ElementType<E>> @Nullable E consume(T... expected) {
        return consume(Arrays.asList(expected));
    }

    @SuppressWarnings("unchecked")
    default <T extends Stream.ElementType<E>> boolean positiveLookahead(T... expected) {
        return positiveLookahead(Arrays.asList(expected));
    }

    @SuppressWarnings("unchecked")
    default <T extends Stream.ElementType<E>> boolean positiveLookaheadBefore(Stream.ElementType<E> before, T... expected) {
        return positiveLookaheadBefore(before, Arrays.asList(expected));
    }

    @SuppressWarnings("unchecked")
    default <T extends Stream.ElementType<E>> boolean positiveLookaheadUntil(int until, T... expected) {
        return positiveLookaheadUntil(until, Arrays.asList(expected));
    }

    /** The elements left in the stream. An Object[], since the interface cannot create an E[]. */
    default Object[] toArray() {
        return remaining().toArray();
    }
}

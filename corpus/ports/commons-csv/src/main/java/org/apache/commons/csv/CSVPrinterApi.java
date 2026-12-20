/*
 * Licensed to the Apache Software Foundation (ASF) under the Apache License, Version 2.0.
 */
package org.apache.commons.csv;

import java.io.IOException;
import java.util.Arrays;

/**
 * Port support: the varargs methods of CSVPrinter, which Axolotl cannot declare.
 */
public interface CSVPrinterApi {

    void printRecord(Iterable<?> values) throws IOException;

    void printRecords(Iterable<?> values) throws IOException;

    /**
     * Prints the given values as a single record of delimiter-separated values followed by the record separator.
     *
     * @param values values to output.
     * @throws IOException If an I/O error occurs
     */
    default void printRecord(final Object... values) throws IOException {
        printRecord(Arrays.asList(values));
    }

    /**
     * Prints all the objects in the given array handling nested collections/arrays as records.
     *
     * @param values the values to print.
     * @throws IOException If an I/O error occurs
     */
    default void printRecords(final Object... values) throws IOException {
        printRecords(Arrays.asList(values));
    }
}

/*
 * Licensed to the Apache Software Foundation (ASF) under the Apache License, Version 2.0.
 */
package org.apache.commons.csv;

import java.util.Arrays;
import java.util.List;

/**
 * Port support: the parts of the CSVFormat.Builder API that Axolotl cannot declare. Static methods of a superclass are
 * reachable through the subclass, so {@code CSVFormat.Builder.create()} works although an Axolotl nested class has no
 * static members. The {@code char} overloads keep {@code setRecordSeparator(null)} unambiguous, which a
 * {@code Character} overload next to the {@code String} one would not.
 */
public abstract class CSVFormatBuilderBase {

    /**
     * Creates a new default builder, as for {@link CSVFormat#RFC4180} but allowing empty lines.
     *
     * @return a copy of the builder
     */
    public static CSVFormat.Builder create() {
        return CSVFormat.createBuilder();
    }

    /**
     * Creates a new builder for the given format.
     *
     * @param csvFormat the source format.
     * @return a new builder.
     */
    public static CSVFormat.Builder create(final CSVFormat csvFormat) {
        return CSVFormat.createBuilder(csvFormat);
    }

    public abstract CSVFormat.Builder setDelimiter(String delimiter);

    public abstract CSVFormat.Builder setHeaderCommentList(List<?> headerComments);

    public abstract CSVFormat.Builder setHeaderList(List<String> header);

    public abstract CSVFormat.Builder setRecordSeparator(String recordSeparator);

    /**
     * Sets the delimiter character.
     *
     * @param delimiter the delimiter character.
     * @return This instance.
     */
    public CSVFormat.Builder setDelimiter(final char delimiter) {
        return setDelimiter(String.valueOf(delimiter));
    }

    /**
     * Sets the header to the given values. The header can be parsed automatically from the input file with no values.
     *
     * @param header the header, {@code null} if disabled, empty if parsed automatically, user-specified otherwise.
     * @return This instance.
     */
    public CSVFormat.Builder setHeader(final String... header) {
        return setHeaderList(header != null ? Arrays.asList(header) : null);
    }

    /**
     * Sets the header comments to write before the CSV data.
     *
     * @param headerComments the headerComments which will be printed by the Printer before the CSV data.
     * @return This instance.
     */
    public CSVFormat.Builder setHeaderComments(final Object... headerComments) {
        return setHeaderCommentList(headerComments != null ? Arrays.asList(headerComments) : null);
    }

    /**
     * Sets the header comments to write before the CSV data.
     *
     * @param headerComments the headerComments which will be printed by the Printer before the CSV data.
     * @return This instance.
     */
    public CSVFormat.Builder setHeaderComments(final String... headerComments) {
        return setHeaderCommentList(headerComments != null ? Arrays.asList(headerComments) : null);
    }

    /**
     * Sets the record separator to use for output.
     *
     * @param recordSeparator the record separator to use for output.
     * @return This instance.
     */
    public CSVFormat.Builder setRecordSeparator(final char recordSeparator) {
        return setRecordSeparator(String.valueOf(recordSeparator));
    }
}

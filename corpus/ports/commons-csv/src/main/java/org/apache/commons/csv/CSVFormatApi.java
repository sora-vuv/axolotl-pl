/*
 * Licensed to the Apache Software Foundation (ASF) under the Apache License, Version 2.0.
 */
package org.apache.commons.csv;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Port support: the parts of the CSVFormat API that Axolotl cannot declare (arrays, varargs, {@code throws}), as default
 * methods over the list-based Axolotl methods.
 */
public interface CSVFormatApi {

    String formatValues(List<?> values);

    List<String> getHeaderCommentList();

    List<String> getHeaderList();

    void printRecordValues(Appendable appendable, List<?> values);

    CSVFormat copyWithHeaderComments(List<?> headerComments);

    CSVFormat copyWithHeader(List<String> header);

    String getDelimiterString();

    CSVFormat withRecordSeparator(String recordSeparator);

    /**
     * Gets the first character delimiting the values (typically ';', ',' or '\t').
     *
     * @return the first delimiter character.
     * @deprecated Use {@link #getDelimiterString()}.
     */
    @Deprecated
    default char getDelimiter() {
        return getDelimiterString().charAt(0);
    }

    /**
     * Builds a new {@code CSVFormat} with the record separator of the format set to the specified character.
     *
     * @param recordSeparator the record separator to use for output.
     * @return A new CSVFormat that is equal to this but with the specified output record separator
     * @deprecated Use {@link CSVFormat.Builder#setRecordSeparator(char)}
     */
    @Deprecated
    default CSVFormat withRecordSeparator(final char recordSeparator) {
        return withRecordSeparator(String.valueOf(recordSeparator));
    }

    /**
     * Formats the specified values as a CSV record string.
     *
     * @param values the values to format.
     * @return the formatted values.
     */
    default String format(final Object... values) {
        return formatValues(Arrays.asList(values));
    }

    /**
     * Gets a copy of the header array.
     *
     * @return a copy of the header array; {@code null} if disabled, the empty array if to be read from the file
     */
    default String[] getHeader() {
        final List<String> header = getHeaderList();
        return header != null ? header.toArray(new String[0]) : null;
    }

    /**
     * Gets a copy of the header comment array to write before the CSV data.
     *
     * @return a copy of the header comment array; {@code null} if disabled.
     */
    default String[] getHeaderComments() {
        final List<String> comments = getHeaderCommentList();
        return comments != null ? comments.toArray(new String[0]) : null;
    }

    /**
     * Prints the given {@code values} to {@code out} as a single record of delimiter-separated values followed by the
     * record separator.
     *
     * @param appendable where to write.
     * @param values     values to output.
     * @throws IOException If an I/O error occurs.
     */
    default void printRecord(final Appendable appendable, final Object... values) throws IOException {
        printRecordValues(appendable, Arrays.asList(values));
    }

    /**
     * Builds a new {@code CSVFormat} with the header of the format set to the given values.
     *
     * @param header the header, {@code null} if disabled, empty if parsed automatically, user-specified otherwise.
     * @return A new CSVFormat that is equal to this but with the specified header
     * @deprecated Use {@link CSVFormat.Builder#setHeader(String...)}
     */
    @Deprecated
    default CSVFormat withHeader(final String... header) {
        return copyWithHeader(header != null ? Arrays.asList(header) : null);
    }

    /**
     * Builds a new {@code CSVFormat} with the header comments of the format set to the given values.
     *
     * @param headerComments the headerComments which will be printed by the Printer before the actual CSV data.
     * @return A new CSVFormat that is equal to this but with the specified header
     * @deprecated Use {@link CSVFormat.Builder#setHeaderComments(Object...)}
     */
    @Deprecated
    default CSVFormat withHeaderComments(final Object... headerComments) {
        return copyWithHeaderComments(headerComments != null ? Arrays.asList(headerComments) : null);
    }
}

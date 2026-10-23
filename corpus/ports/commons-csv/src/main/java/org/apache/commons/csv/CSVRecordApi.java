/*
 * Licensed to the Apache Software Foundation (ASF) under the Apache License, Version 2.0.
 */
package org.apache.commons.csv;

import java.util.List;

/**
 * Port support: {@code String[] values()} of CSVRecord, which Axolotl cannot declare.
 */
public interface CSVRecordApi {

    List<String> toList();

    /**
     * Gets the values for this record.
     *
     * @return the values for this record.
     */
    default String[] values() {
        return toList().toArray(new String[0]);
    }
}

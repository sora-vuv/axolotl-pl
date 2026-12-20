package com.fasterxml.jackson.dataformat.csv;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.MapperBuilder;

public class CsvMapper extends ObjectMapper {

    public static Builder builder() {
        return new Builder();
    }

    public CsvSchema schemaFor(Class<?> type) {
        return new CsvSchema();
    }

    public static class Builder extends MapperBuilder<CsvMapper, Builder> {
        @Override
        public CsvMapper build() {
            return new CsvMapper();
        }
    }
}

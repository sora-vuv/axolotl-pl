package org.jdbi.v3.core.result;

import org.jdbi.v3.core.mapper.RowMapper;

public interface ResultBearing {

    default <T> ResultIterable<T> map(RowMapper<T> mapper) {
        return null;
    }

    default <T> ResultIterable<T> mapTo(Class<T> type) {
        return null;
    }
}

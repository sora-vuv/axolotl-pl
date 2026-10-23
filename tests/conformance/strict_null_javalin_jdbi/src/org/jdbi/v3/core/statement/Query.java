package org.jdbi.v3.core.statement;

import org.jdbi.v3.core.result.ResultBearing;

public class Query implements ResultBearing {

    public Query bind(String name, Object value) {
        return this;
    }
}

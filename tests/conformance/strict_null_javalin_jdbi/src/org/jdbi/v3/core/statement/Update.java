package org.jdbi.v3.core.statement;

import org.jdbi.v3.core.result.ResultBearing;

public class Update {

    public ResultBearing executeAndReturnGeneratedKeys(String... columnNames) {
        return new ResultBearing() {};
    }
}

package org.jdbi.v3.core;

import org.jdbi.v3.core.statement.Query;
import org.jdbi.v3.core.statement.Update;

public class Handle {

    public Query createQuery(String sql) {
        return new Query();
    }

    public Update createUpdate(String sql) {
        return new Update();
    }

    public int execute(String sql, Object... args) {
        return 0;
    }
}

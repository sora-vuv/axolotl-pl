package lib;

import java.sql.SQLException;

/** Stands in for a JDBC ResultSet. */
public class Rows {
    private final long id;

    public Rows(long id) {
        this.id = id;
    }

    public long getLong(String column) throws SQLException {
        if (id < 0) {
            throw new SQLException("no row");
        }
        return id;
    }
}

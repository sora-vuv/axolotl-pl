package lib;

import java.sql.SQLException;

/** Stands in for Spring's RowMapper. */
public interface RowMapper<T> {
    T mapRow(Rows rs, int rowNum) throws SQLException;
}

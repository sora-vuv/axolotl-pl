package lib;

import org.jspecify.annotations.Nullable;

/** Stands in for Spring's JdbcTemplate, whose queryForObject may return null. */
public class Jdbc {
    public <T> @Nullable T queryForObject(String sql, Class<T> type) {
        return null;
    }
}

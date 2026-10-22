package lib;

import org.springframework.lang.Nullable;

/** Stands in for a fluent client such as JdbcClient. */
public class Client {
    public String name = "client";

    public Client sql(String query) {
        return this;
    }

    public String single() {
        return "one";
    }

    @Nullable
    public String find(String key) {
        return null;
    }

    public <T> T query(Mapper<T> mapper) {
        return mapper.map("row");
    }
}

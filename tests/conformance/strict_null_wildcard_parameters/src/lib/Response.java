package lib;

import java.util.List;

// As RestAssured's `body(path, Matcher<?>)`: a `?` without a bound takes any matcher.
public class Response {
    public Response body(String path, Matcher<?> matcher) {
        return this;
    }

    public Response exact(Matcher<List<String>> matcher) {
        return this;
    }

    public Response rows(List<List<String>> rows) {
        return this;
    }
}

package legacy;

import axl.lang.Ok;
import axl.lang.Result;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

public class Lookup {
    public static Result<String, String> name(String key) { return new Ok<>(null); }
    public static Result<List<String>, String> group(String key) { return new Ok<>(Arrays.asList(key, null)); }
    @NullMarked public static Result<@Nullable String, String> optional(String key) { return new Ok<>(null); }
    @NullMarked public static Result<String, String> present(String key) { return new Ok<>(key); }
}

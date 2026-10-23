package core;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;

/** Plain Java that calls Axolotl code. */
public final class Report {
    private Report() {}

    public static String describe(String raw) {
        return describe(Titles.title(raw));
    }

    /** Reads the result with its methods: the slug, or "none" when the title was refused. */
    public static String slugOrNone(String raw) {
        String slug = Titles.title(raw).getOrNull();
        return slug == null ? "none" : slug;
    }

    public static String summary(String raw) {
        return Titles.title(raw).fold(slug -> "title: " + slug, error -> "error: " + error);
    }

    public static String describe(Result<String, String> result) {
        return switch (result) {
            case Ok<String, String>(var slug) -> "title: " + slug;
            case Err<String, String>(var error) -> "error: " + error;
        };
    }
}

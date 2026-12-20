package support;

import java.util.function.Consumer;

/** Java of the build without nullness annotations, which strict null mode trusts as the default mode does. */
public final class Slugs {
    private Slugs() {}

    public static String slug(String raw) {
        return raw.strip().toLowerCase().replace(' ', '-');
    }

    public static final String SEPARATOR = String.valueOf('-');

    public static void each(String text, Consumer<String> action) {
        for (String word : text.split(" ")) {
            action.accept(word);
        }
    }
}

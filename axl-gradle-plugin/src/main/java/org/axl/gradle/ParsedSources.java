package org.axl.gradle;

import java.lang.ref.SoftReference;
import java.util.LinkedHashMap;
import java.util.Map;
import org.axl.compiler.Translator;
import org.axl.compiler.parse.SourceParser;
import org.axl.javac.Translation;

/**
 * The parses of the .axl files of earlier builds, which the Gradle daemon keeps with the classes of the plugin. A build
 * reads every file of a source set and of the source sets it compiles against for their declarations; only the
 * files whose text changed are parsed again. The translation does not change the trees. The collector may take
 * them back when the daemon runs short of memory.
 */
final class ParsedSources {

    private static final int KEPT = 20_000;
    private static final Map<String, SoftReference<Parsed>> PARSED = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SoftReference<Parsed>> eldest) {
            return size() > KEPT;
        }
    };

    private record Parsed(String text, SourceParser.Result result) {}

    private ParsedSources() {}

    /** The file as {@link Translator#parse} gives it. */
    static SourceParser.Result parse(Translation.Input input) {
        // The display path is absolute; the source path gives the class name.
        String key = input.sourcePath() + "\n" + input.displayPath();
        Parsed parsed;
        synchronized (PARSED) {
            SoftReference<Parsed> kept = PARSED.get(key);
            parsed = kept == null ? null : kept.get();
        }
        if (parsed != null && parsed.text().equals(input.text())) {
            return parsed.result();
        }
        parsed = new Parsed(input.text(), Translator.parse(input.sourcePath(), input.displayPath(), input.text()));
        synchronized (PARSED) {
            PARSED.put(key, new SoftReference<>(parsed));
        }
        return parsed.result();
    }
}

package org.axl.javac;

import java.lang.ref.SoftReference;
import java.util.LinkedHashMap;
import java.util.Map;
import org.axl.compiler.Translator;
import org.axl.compiler.parse.SourceParser;

/**
 * The parses of the .axl files of earlier builds, which a process that builds again and again keeps with the classes
 * of the compiler, such as the Gradle daemon or the compiler daemon of `axl`. A build reads every file of a source set
 * and of the source sets it compiles against for their declarations; only the files whose text changed are parsed
 * again. The translation does not change the trees. The collector may take them back when the process runs short of
 * memory.
 */
public final class ParsedSources {

    private static final int KEPT = 20_000;
    private static final Map<String, SoftReference<Parsed>> PARSED = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SoftReference<Parsed>> eldest) {
            return size() > KEPT;
        }
    };

    private record Parsed(String text, SourceParser.BuildParse result) {}

    private ParsedSources() {}

    /** The file as {@link Translator#parse} gives it. */
    public static SourceParser.Result parse(Translation.Input input) {
        return buildParse(input).result();
    }

    /**
     * Inferred values and argument labels can depend on declarations in any package. An import alone
     * cannot identify the callee of a qualified call or a method of a factory's result.
     */
    public static boolean dependsOnOtherPackages(Translation.Input input) {
        SourceParser.BuildParse parsed = buildParse(input);
        return parsed.hasArgumentLabels() || Translator.infersValueTypes(parsed.result().file());
    }

    private static SourceParser.BuildParse buildParse(Translation.Input input) {
        // The source path gives the class name and the display path what diagnostics show.
        String key = input.sourcePath() + "\n" + input.displayPath();
        Parsed parsed;
        synchronized (PARSED) {
            SoftReference<Parsed> kept = PARSED.get(key);
            parsed = kept == null ? null : kept.get();
        }
        if (parsed != null && parsed.text().equals(input.text())) {
            return parsed.result();
        }
        parsed = new Parsed(input.text(), SourceParser.parseForBuild(input.displayPath(),
                Translator.className(input.sourcePath()), input.text()));
        synchronized (PARSED) {
            PARSED.put(key, new SoftReference<>(parsed));
        }
        return parsed.result();
    }
}

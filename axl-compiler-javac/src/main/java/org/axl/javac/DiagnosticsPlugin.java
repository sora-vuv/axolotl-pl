package org.axl.javac;

import com.sun.source.util.JavacTask;
import com.sun.source.util.Plugin;
import com.sun.tools.javac.api.BasicJavacTask;
import com.sun.tools.javac.util.Options;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * javac plugin that reports errors in generated .java files at their .axl lines.
 * Build tools enable it with {@code -Xplugin:AxlDiagnostics <generated-dir>=<axl-dir> ...}. Directories are
 * file URIs, so that paths with spaces survive javac's argument splitting, or plain paths. The plugin
 * also makes the null checks NullAway cannot make, in strict null mode (see NullChecker) unless the argument
 * {@code no-strict} turns it off; {@code trust=<names>} names the packages, classes and members it trusts,
 * separated by commas. {@code open=<names>} gives the build's `allOpen`, which messages about the classes it opens name.
 */
public final class DiagnosticsPlugin implements Plugin {

    public static final String NAME = "AxlDiagnostics";
    public static final String NO_STRICT = "no-strict";
    /** Asked for strict null mode before it was the default; still read. */
    public static final String STRICT = "strict";
    /**
     * Marks the generated Java and .axl directories of a source set that this one compiles against, such as main for
     * test: an unknown name declared there gets the import it needs, as one of the compiled files does.
     */
    public static final String CONTEXT = "context:";
    public static final String TRUST = "trust=";
    public static final String OPEN = "open=";
    private static final String MAX_ERRORS = "-Xmaxerrs";

    /** A directory of generated Java and the .axl source directory it was generated from. */
    public record Root(Path generated, Path sources) {

        /** File URIs do not escape `=`, which separates the two directories. */
        public String argument() {
            return uri(generated) + "=" + uri(sources);
        }

        /** The argument for the sources of another source set that this one compiles against, see {@link #CONTEXT}. */
        public String contextArgument() {
            return CONTEXT + argument();
        }

        private static String uri(Path dir) {
            return dir.toUri().toString().replace("=", "%3D");
        }

        static Root parse(String argument) {
            int eq = argument.indexOf('=');
            return new Root(path(argument.substring(0, eq)), path(argument.substring(eq + 1)));
        }

        private static Path path(String text) {
            return text.startsWith("file:") ? Path.of(URI.create(text)) : Path.of(text);
        }
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public void init(JavacTask task, String... args) {
        List<Root> roots = new ArrayList<>();
        List<Root> context = new ArrayList<>();
        boolean strict = true;
        List<String> trusted = new ArrayList<>();
        List<String> allOpen = new ArrayList<>();
        for (String arg : args) {
            if (arg.equals(STRICT)) {
                strict = true;
            } else if (arg.equals(NO_STRICT)) {
                strict = false;
            } else if (arg.startsWith(CONTEXT)) {
                context.add(Root.parse(arg.substring(CONTEXT.length())));
            } else if (arg.startsWith(TRUST)) {
                trusted.addAll(names(arg.substring(TRUST.length())));
            } else if (arg.startsWith(OPEN)) {
                allOpen.addAll(names(arg.substring(OPEN.length())));
            } else {
                roots.add(Root.parse(arg));
            }
        }
        // Before the handler, which sets the format that javac makes again when its options change.
        if (internals() && task instanceof BasicJavacTask basic) {
            showAllErrors(basic);
        }
        if (!roots.isEmpty()) {
            new AxlDiagnosticHandler(((BasicJavacTask) task).getContext(), roots, context);
        }
        NullAwayReports nullAwayReports = nullAwayReports(task);
        if (nullAwayReports != null) {
            new CharacterEquality((BasicJavacTask) task);
            new RecordComponents((BasicJavacTask) task);
            new FrameworkCalls((BasicJavacTask) task);
            new HiddenStatics((BasicJavacTask) task);
        }
        if (RecordConstructors.available()) {
            task.addTaskListener(new RecordConstructors());
        }
        NullChecker nullChecker = new NullChecker(task, strict, trusted, nullAwayReports);
        InitCycles initCycles = new InitCycles(task);
        task.addTaskListener(nullChecker);
        task.addTaskListener(initCycles);
        RawTypes rawTypes = new RawTypes(task);
        task.addTaskListener(rawTypes);
        PrivateAccess privateAccess = new PrivateAccess(task);
        task.addTaskListener(privateAccess);
        ProxiedFields proxiedFields = new ProxiedFields(task, allOpen);
        task.addTaskListener(proxiedFields);
        LateProperties lateProperties = new LateProperties(task);
        task.addTaskListener(lateProperties);
        ListAsValues listAsValues = new ListAsValues(task);
        task.addTaskListener(listAsValues);
        TextPlus textPlus = new TextPlus(task);
        task.addTaskListener(textPlus);
        task.addTaskListener(new AnalysisEnd(task, () -> {
            rawTypes.report();
            privateAccess.report();
            proxiedFields.report();
            lateProperties.report();
            listAsValues.report();
            textPlus.report();
            initCycles.report();
            nullChecker.report();
        }));
    }

    /**
     * Installed after the handler that moves diagnostics to .axl files, so that it sees them first,
     * at their Java positions. Null without access to javac's internals, which Error Prone needs too.
     */
    private static NullAwayReports nullAwayReports(JavacTask task) {
        return internals() && task instanceof BasicJavacTask basic ? new NullAwayReports(basic) : null;
    }

    private static boolean internals() {
        return ModuleLayer.boot().findModule("jdk.compiler")
                .map(m -> m.isExported("com.sun.tools.javac.util", DiagnosticsPlugin.class.getModule()))
                .orElse(false);
    }

    /**
     * javac shows the first 100 errors and, to a build tool or the `axl` command that collects them, does not say that
     * more were left out. A file moved to strict null mode can give more, and each of them counts, so they are all shown
     * unless the build sets `-Xmaxerrs` itself.
     */
    private static void showAllErrors(BasicJavacTask task) {
        Options options = Options.instance(task.getContext());
        if (!options.isSet(MAX_ERRORS)) {
            options.put(MAX_ERRORS, String.valueOf(Integer.MAX_VALUE));
            options.notifyListeners();
        }
    }

    /** The argument that trusts these packages, classes and members in strict mode; empty when there are none. */
    public static String trustArgument(List<String> trusted) {
        return trusted.isEmpty() ? "" : TRUST + String.join(",", trusted);
    }

    /** The argument that gives the build's `allOpen` to the messages; empty when it lists nothing. */
    public static String openArgument(List<String> allOpen) {
        return allOpen.isEmpty() ? "" : OPEN + String.join(",", allOpen);
    }

    private static List<String> names(String text) {
        return Stream.of(text.split(",")).map(String::strip).filter(n -> !n.isEmpty()).toList();
    }

    public static String option(List<Root> roots) {
        StringBuilder sb = new StringBuilder("-Xplugin:" + NAME);
        roots.forEach(r -> sb.append(' ').append(r.argument()));
        return sb.toString();
    }
}

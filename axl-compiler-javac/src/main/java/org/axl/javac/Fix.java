package org.axl.javac;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.fix.Rewrites;
import org.axl.compiler.fix.Verification;
import org.axl.compiler.parse.SourceParser;

/**
 * `axl fix`: rewrites the code that the language has left behind (`a.equals(b)`, `p.x()` for a data class field, `downTo` and
 * `step`, `this == other` in `equals`) as the compiler now reads it, and keeps a rewrite only where the Java the compiler generates stays the same, or
 * changes as the rewrite means. The rewrites are found from the syntax ({@link Rewrites}); which of them hold is found by
 * translating the module with them and comparing the Java of each file ({@link Verification}). Files are tested together, a
 * group of rewrites per file at a time, so that a file with rewrites that do not hold needs a few translations of the module,
 * not one per rewrite.
 */
public final class Fix {

    /**
     * @param text      the file after the rewrites; the text as it was when nothing was rewritten
     * @param applied   how many rewrites of each kind were made
     * @param refused   the places that look like a rewrite and were not made, with the reason
     * @param failure   why the file is left as it was although it has rewrites, or null
     * @param errors    the errors of the file, which leave it unchanged
     */
    public record FileResult(String displayPath, String text, Map<Rewrites.Kind, Integer> applied, List<Refusal> refused,
                             String failure, List<AxlDiagnostic> errors) {

        public int count() {
            return applied.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    public record Refusal(Rewrites.Kind kind, int line, int column, String reason) {}

    /** The classpath and options the module is compiled with, as for `axl check`. */
    public record Settings(List<Path> classpath, List<Path> sourceDirs, Options options, boolean strictNull, List<String> trusted) {}

    /** The state of the rewrites of one file in one pass. */
    private static final class State {
        final String text;
        final List<Rewrites.Site> sites;
        final Set<Integer> accepted = new TreeSet<>();
        final Map<Integer, String> refused = new LinkedHashMap<>();
        final Deque<List<Integer>> pending = new ArrayDeque<>();
        boolean serial;

        State(String text, List<Rewrites.Site> sites) {
            this.text = text;
            this.sites = sites;
            if (!sites.isEmpty()) {
                pending.add(IntStream.range(0, sites.size()).boxed().toList());
            }
        }

        List<Rewrites.Site> sitesOf(Set<Integer> indexes) {
            return indexes.stream().sorted().map(sites::get).toList();
        }

        String rewritten(Set<Integer> indexes) {
            return Rewrites.apply(text, sitesOf(indexes));
        }
    }

    /** A file as it is on disk: how it ends its lines, and whether it starts with a byte order mark. */
    private record Encoding(String lineEnd, boolean bom) {

        String encode(String text) {
            return (bom ? "\uFEFF" : "") + text.replace("\n", lineEnd);
        }
    }

    private static final int MAX_CONFIRMATIONS = 6;

    /** The translation of the module, which the tests replace with one that goes wrong. */
    interface Translating {
        List<Translator.Result> translate(List<Translation.Input> inputs, Path output) throws IOException;
    }

    private final Settings settings;
    private final Path scratch;
    private final List<Path> javaSources;
    private final Translating translating;
    private int round;

    private Fix(Settings settings, Path scratch, Translating translating) throws IOException {
        this.settings = settings;
        this.javaSources = JavaRecords.sources(settings.sourceDirs());
        this.scratch = scratch;
        this.translating = translating;
    }

    /**
     * @param inputs  every .axl file of the module, which are all translated; their text as it is on disk
     * @param targets the indexes of the files to rewrite
     * @param scratch a directory for the Java that the translations write
     */
    public static List<FileResult> run(List<Translation.Input> inputs, Set<Integer> targets, Settings settings, Path scratch)
            throws IOException {
        return run(inputs, targets, settings, scratch, (texts, output) -> Translation.run(texts, List.of(), settings.options(),
                classpath(settings), settings.sourceDirs(), output, settings.strictNull(), settings.trusted()));
    }

    static List<FileResult> run(List<Translation.Input> inputs, Set<Integer> targets, Settings settings, Path scratch,
                                Translating translating) throws IOException {
        return new Fix(settings, scratch, translating).run(inputs, targets);
    }

    /**
     * Passes of the rewrites until one makes none: a rewrite can depend on another, such as `a.b().equals(c)` on the type of
     * `a.b`, which the compiler knows only once `a.b()` is read as the field.
     */
    private List<FileResult> run(List<Translation.Input> inputs, Set<Integer> targets) throws IOException {
        int count = inputs.size();
        List<Encoding> encodings = new ArrayList<>();
        List<Translation.Input> current = new ArrayList<>();
        for (Translation.Input input : inputs) {
            boolean bom = input.text().startsWith("\uFEFF");
            String text = (bom ? input.text().substring(1) : input.text()).replace("\r\n", "\n").replace('\r', '\n');
            encodings.add(new Encoding(input.text().contains("\r\n") ? "\r\n" : "\n", bom));
            current.add(new Translation.Input(input.sourcePath(), input.displayPath(), text));
        }
        List<Map<Rewrites.Kind, Integer>> applied = new ArrayList<>();
        List<List<Refusal>> refused = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            applied.add(new EnumMap<>(Rewrites.Kind.class));
            refused.add(List.of());
            failures.add(null);
        }
        Set<String> javaNames = JavaRecords.components(classpath(settings), settings.sourceDirs(), javaSources, importedTypes(current));
        List<Translator.Result> first = null;
        List<Translator.Result> before = identity(current, targets, applied);
        // Each accepted rewrite removes a deprecated form. An outer call or loop can hide one more at any depth.
        while (true) {
            before = before != null ? before : translate(current);
            first = first != null ? first : before;
            ValueCalls beforeCalls = new ValueCalls(before, classpath(settings), javaSources);
            Set<String> readNames = readNames(current);
            readNames.addAll(javaNames);
            List<State> states = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                boolean fixable = targets.contains(i) && before.get(i).unit() != null && failures.get(i) == null;
                String text = current.get(i).text();
                states.add(new State(text, fixable ? Rewrites.find(text, readNames) : List.of()));
            }
            List<Translator.Result> after = null;
            boolean verified = true;
            for (int confirmation = 1; ; confirmation++) {
                while (states.stream().anyMatch(s -> !s.pending.isEmpty())) {
                    roundOf(states, current, before, beforeCalls);
                }
                if (states.stream().allMatch(s -> s.accepted.isEmpty())) {
                    break;
                }
                // Everything accepted, together, against the files as they were: rewrites that hold one by one may not hold
                // together, when one changes what the compiler knows about the code of another. The ones that do not hold
                // are tried again with the others.
                after = translate(withRewrites(states, current));
                ValueCalls afterCalls = new ValueCalls(after, classpath(settings), javaSources);
                boolean again = false;
                for (int i = 0; i < count; i++) {
                    State state = states.get(i);
                    if (state.accepted.isEmpty()) {
                        continue;
                    }
                    Verification.Verdict verdict = Verification.check(state.sitesOf(state.accepted), unit(before.get(i)),
                            unit(after.get(i)), beforeCalls.in(i), afterCalls.in(i));
                    if (verdict.passed()) {
                        continue;
                    }
                    if (confirmation < MAX_CONFIRMATIONS) {
                        state.pending.add(new ArrayList<>(state.accepted));
                        again = true;
                    } else {
                        verified = false;
                        failures.set(i, "the rewritten file is translated differently from the file: "
                                + (verdict.unexplained() != null ? verdict.unexplained() : verdict.blamed().values().iterator().next()));
                    }
                    state.accepted.clear();
                }
                if (!again) {
                    break;
                }
            }
            for (int i = 0; i < count; i++) {
                refused.set(i, refusals(states.get(i)));
                State state = states.get(i);
                if (!state.accepted.isEmpty()) {
                    Map<Rewrites.Kind, Integer> counts = applied.get(i);
                    state.accepted.forEach(index -> counts.merge(state.sites.get(index).kind(), 1, Integer::sum));
                    current.set(i, new Translation.Input(current.get(i).sourcePath(), current.get(i).displayPath(), state.rewritten(state.accepted)));
                }
            }
            if (states.stream().allMatch(s -> s.accepted.isEmpty())) {
                break;
            }
            // The translation of the rewritten files is the one the next pass starts from, unless a file was left as it was.
            before = verified ? after : null;
        }
        List<FileResult> results = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            boolean rewritten = !applied.get(i).isEmpty();
            List<AxlDiagnostic> errors = first.get(i).diagnostics().stream().filter(AxlDiagnostic::isError).toList();
            results.add(new FileResult(inputs.get(i).displayPath(), rewritten ? encodings.get(i).encode(current.get(i).text()) : inputs.get(i).text(),
                    applied.get(i), refused.get(i), failures.get(i), errors));
        }
        return results;
    }

    /**
     * `this == other` in `equals` is an error, so the files with it are not translated and the rewrites below would leave them
     * alone. It meant identity before and `===` says so, which makes the rewrite safe by itself; a file that still has errors
     * with it is put back as it was. Returns the translation of the files as they are now, or null when it was not made.
     */
    private List<Translator.Result> identity(List<Translation.Input> current, Set<Integer> targets, List<Map<Rewrites.Kind, Integer>> applied)
            throws IOException {
        List<Translation.Input> originals = new ArrayList<>(current);
        List<Integer> changed = new ArrayList<>();
        for (int i = 0; i < current.size(); i++) {
            Translation.Input input = current.get(i);
            if (!targets.contains(i) || SourceParser.parse(input.displayPath(), Translator.className(input.sourcePath()), input.text()).file() == null) {
                continue;
            }
            List<Rewrites.Site> sites = Rewrites.findIdentity(input.text());
            if (!sites.isEmpty()) {
                current.set(i, new Translation.Input(input.sourcePath(), input.displayPath(), Rewrites.apply(input.text(), sites)));
                applied.get(i).put(Rewrites.Kind.IDENTITY, sites.size());
                changed.add(i);
            }
        }
        if (changed.isEmpty()) {
            return null;
        }
        List<Translator.Result> translated = translate(current);
        List<Integer> failing = changed.stream().filter(i -> translated.get(i).unit() == null).toList();
        for (int i : failing) {
            current.set(i, originals.get(i));
            applied.get(i).remove(Rewrites.Kind.IDENTITY);
        }
        return failing.isEmpty() ? translated : null;
    }

    private static List<Refusal> refusals(State state) {
        List<Refusal> refused = new ArrayList<>();
        state.refused.forEach((index, reason) -> {
            Rewrites.Site site = state.sites.get(index);
            refused.add(new Refusal(site.kind(), site.line(), site.column(), reason));
        });
        refused.sort(Comparator.comparingInt(Refusal::line).thenComparingInt(Refusal::column));
        return refused;
    }

    /** One translation of the module, with one group of rewrites tested per file, or several that touch other lines. */
    private void roundOf(List<State> states, List<Translation.Input> originals, List<Translator.Result> before,
                         ValueCalls beforeCalls) throws IOException {
        Map<Integer, List<List<Integer>>> chosen = new LinkedHashMap<>();
        List<Translation.Input> texts = new ArrayList<>();
        for (int i = 0; i < states.size(); i++) {
            State state = states.get(i);
            Set<Integer> tested = new TreeSet<>(state.accepted);
            if (!state.pending.isEmpty()) {
                List<List<Integer>> groups = choose(state);
                chosen.put(i, groups);
                groups.forEach(tested::addAll);
            }
            texts.add(new Translation.Input(originals.get(i).sourcePath(), originals.get(i).displayPath(), state.rewritten(tested)));
        }
        List<Translator.Result> after = translate(texts);
        ValueCalls afterCalls = new ValueCalls(after, classpath(settings), javaSources);
        for (var entry : chosen.entrySet()) {
            State state = states.get(entry.getKey());
            Set<Integer> tested = new TreeSet<>(state.accepted);
            entry.getValue().forEach(tested::addAll);
            int i = entry.getKey();
            Verification.Verdict verdict = Verification.check(state.sitesOf(tested), unit(before.get(i)), unit(after.get(i)),
                    beforeCalls.in(i), afterCalls.in(i));
            judge(state, entry.getValue(), tested, verdict, after.get(i));
        }
    }

    /** The groups to test together: the first, and those after it that stand on other lines, unless the file is tested one by one. */
    private static List<List<Integer>> choose(State state) {
        List<List<Integer>> groups = new ArrayList<>();
        BitSet taken = new BitSet();
        for (List<Integer> group : state.pending) {
            BitSet lines = lines(state, group);
            if (!groups.isEmpty() && (state.serial || lines.intersects(taken))) {
                continue;
            }
            groups.add(group);
            taken.or(lines);
        }
        groups.forEach(state.pending::remove);
        return groups;
    }

    private static BitSet lines(State state, List<Integer> group) {
        BitSet lines = new BitSet();
        for (int index : group) {
            Rewrites.Site site = state.sites.get(index);
            lines.set(site.firstLine(), site.lastLine() + 1);
        }
        return lines;
    }

    private void judge(State state, List<List<Integer>> groups, Set<Integer> tested, Verification.Verdict verdict,
                       Translator.Result afterResult) {
        List<Integer> order = tested.stream().sorted().toList();
        Map<Integer, String> blamed = new LinkedHashMap<>();
        verdict.blamed().forEach((position, reason) -> blamed.put(order.get(position),
                explained(state, tested, order.get(position), afterResult.unit(), reason)));
        List<List<Integer>> ambiguous = verdict.ambiguous().stream()
                .map(cluster -> cluster.stream().map(order::get).toList()).toList();
        boolean crossing = ambiguous.stream().anyMatch(cluster -> groups.stream().filter(g -> cluster.stream().anyMatch(g::contains)).count() > 1);
        // The Java of rewrites made before, or of other groups, may differ because of these.
        Set<Integer> chosen = new HashSet<>();
        groups.forEach(chosen::addAll);
        String elsewhere = blamed.entrySet().stream().filter(e -> !chosen.contains(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(null);
        String unattributed = verdict.unexplained() != null ? verdict.unexplained()
                : elsewhere != null ? "it changes the Java of a rewrite made before: " + elsewhere : null;
        if (groups.size() > 1 && (unattributed != null || crossing)) {
            // Which group the difference belongs to is not known; the groups are tested one at a time from here.
            state.serial = true;
            groups.reversed().forEach(state.pending::addFirst);
            return;
        }
        List<List<Integer>> retry = new ArrayList<>();
        for (List<Integer> group : groups) {
            List<Integer> blamedHere = group.stream().filter(blamed::containsKey).toList();
            List<Integer> fine = group.stream().filter(site -> !blamed.containsKey(site)).toList();
            if (blamedHere.isEmpty() && unattributed == null) {
                state.accepted.addAll(group);
            } else if (blamedHere.isEmpty() && group.size() == 1) {
                state.refused.put(group.getFirst(), unattributed);
            } else if (blamedHere.isEmpty()) {
                int half = group.size() / 2;
                retry.add(group.subList(0, half));
                retry.add(group.subList(half, group.size()));
            } else {
                // Sites that share their Java with others are blamed together, and tested apart: the first of each
                // group of them, then the second. A blamed site that shares it with none is to blame alone.
                List<List<Integer>> shared = ambiguous.stream().map(cluster -> cluster.stream().filter(group::contains).toList())
                        .filter(cluster -> cluster.size() > 1).toList();
                Set<Integer> inShared = new HashSet<>();
                shared.forEach(inShared::addAll);
                blamedHere.stream().filter(site -> !inShared.contains(site)).forEach(site -> state.refused.put(site, blamed.get(site)));
                if (!fine.isEmpty()) {
                    retry.add(fine);
                }
                for (int rank = 0; ; rank++) {
                    int r = rank;
                    List<Integer> members = shared.stream().filter(cluster -> cluster.size() > r).map(cluster -> cluster.get(r)).toList();
                    if (members.isEmpty()) {
                        break;
                    }
                    retry.add(members);
                }
            }
        }
        retry.reversed().forEach(state.pending::addFirst);
    }

    /**
     * Why a rewrite does not hold, in the terms of the code where the compiler can say: that the comparison stays Java's `==`
     * because of an enum constant, a `Double`, a `Long` next to an `Int` or a type it does not know, or that it does not know
     * the type of what a field is read from. Otherwise the reason the check gave.
     */
    private static String explained(State state, Set<Integer> tested, int index, GeneratedUnit after, String reason) {
        Rewrites.Site site = state.sites.get(index);
        if (site.kind() == Rewrites.Kind.READ) {
            return readReason(state.text, site, reason);
        }
        if (after == null || (site.kind() != Rewrites.Kind.EQUALS && site.kind() != Rewrites.Kind.OBJECTS)) {
            return reason;
        }
        List<Rewrites.Site> applied = state.sitesOf(tested);
        String text = state.rewritten(tested);
        int offset = Rewrites.moved(applied, site.start());
        int line = 1;
        int lineStart = 0;
        for (int i = text.indexOf('\n'); i >= 0 && i < offset; i = text.indexOf('\n', i + 1)) {
            line++;
            lineStart = i + 1;
        }
        int column = text.codePointCount(lineStart, Math.min(offset, text.length())) + 1;
        GeneratedUnit.Kept nearest = null;
        for (GeneratedUnit.Kept kept : after.kept()) {
            if (kept.line() == line && (nearest == null || Math.abs(kept.column() - column) < Math.abs(nearest.column() - column))) {
                nearest = kept;
            }
        }
        return nearest == null || Math.abs(nearest.column() - column) > MAX_COLUMN_GAP ? reason
                : "`==` would not call `equals` there: " + nearest.reason();
    }

    /** How far the left side of a comparison may stand from the start of the call that became it: a `(` or a `!` in between. */
    private static final int MAX_COLUMN_GAP = 2;

    private static String readReason(String text, Rewrites.Site site, String reason) {
        String name = site.name();
        int dot = site.edits().getFirst().start() - name.length() - 1;
        if (dot <= site.start() || text.charAt(dot) != '.') {
            return reason;
        }
        String receiver = text.substring(site.start(), dot).strip();
        boolean safe = receiver.endsWith("?");
        if (safe) {
            receiver = receiver.substring(0, receiver.length() - 1);
        }
        if (receiver.isEmpty() || receiver.contains("\n") || receiver.length() > MAX_SHOWN) {
            return reason;
        }
        return "the compiler does not read `" + receiver + (safe ? "?." : ".") + name + "` as a field there: `" + name
                + "` is not a field of the type of `" + receiver + "`, or the compiler does not know that type";
    }

    private static final int MAX_SHOWN = 60;

    private static Verification.Unit unit(Translator.Result result) {
        return new Verification.Unit(result.unit() == null ? null : result.unit().javaSource(),
                result.unit() == null ? null : result.unit().lineMap(), result.diagnostics());
    }

    private static List<Translation.Input> withRewrites(List<State> states, List<Translation.Input> originals) {
        List<Translation.Input> texts = new ArrayList<>();
        for (int i = 0; i < states.size(); i++) {
            texts.add(new Translation.Input(originals.get(i).sourcePath(), originals.get(i).displayPath(),
                    states.get(i).rewritten(states.get(i).accepted)));
        }
        return texts;
    }

    // ---- the compiler

    private List<Translator.Result> translate(List<Translation.Input> inputs) throws IOException {
        Path output = scratch.resolve("round" + round++);
        try {
            return translating.translate(inputs, output);
        } finally {
            deleteRecursively(output);
        }
    }

    private static List<Path> classpath(Settings settings) {
        List<Path> entries = new ArrayList<>(RuntimeClasspath.entries());
        entries.addAll(settings.classpath());
        return entries;
    }

    private static void deleteRecursively(Path directory) throws IOException {
        if (Files.isDirectory(directory)) {
            try (Stream<Path> walk = Files.walk(directory)) {
                for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        }
    }

    /** The canonical names of the classes the files import. */
    private static Set<String> importedTypes(List<Translation.Input> inputs) {
        Set<String> names = new HashSet<>();
        for (Translation.Input input : inputs) {
            SourceFile file = SourceParser.parse(input.displayPath(), Translator.className(input.sourcePath()), input.text()).file();
            if (file != null) {
                file.imports().stream().filter(i -> i.kind() == Import.Kind.TYPE).forEach(i -> names.add(i.name()));
            }
        }
        return names;
    }

    /**
     * The names of the data class fields and interface vals of the module, and of the fields of `Ok` and `Err` in every module:
     * the names of `p.x()` that may be a field read. The components of Java records are added by the caller.
     */
    private static Set<String> readNames(List<Translation.Input> inputs) {
        Set<String> names = new HashSet<>(Set.of("value", "error"));
        for (Translation.Input input : inputs) {
            SourceFile file = SourceParser.parse(input.displayPath(), Translator.className(input.sourcePath()), input.text()).file();
            if (file == null) {
                continue;
            }
            for (Decl decl : file.decls()) {
                if (decl instanceof Decl.DataClass data) {
                    data.fields().forEach(f -> names.add(f.name()));
                } else if (decl instanceof Decl.Interface iface) {
                    iface.members().forEach(m -> names.add(m.name()));
                }
            }
        }
        return names;
    }
}

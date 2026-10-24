package org.axl.compiler.fix;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.LineMap;

/**
 * Decides whether a file keeps its meaning under some rewrites by what the compiler makes of the two: the Java of the
 * rewritten file must be the Java of the file, except where a comparison now calls `equals` another way, and where a counting
 * loop was rewritten. Whatever else differs is blamed on the rewrites whose lines it is generated for, or on none, when the
 * rewrites do not explain it.
 */
public final class Verification {

    /** What the compiler made of a file: java is null when it had errors. */
    public record Unit(String java, LineMap lineMap, List<AxlDiagnostic> diagnostics) {}

    /**
     * @param blamed      the indexes of the tested sites whose rewrites do not hold, with the reason of each
     * @param ambiguous   the groups of blamed sites that share the Java that differs, so that any of them may be the one
     *                    to blame; a blamed site in none of them is to blame alone
     * @param unexplained why the file differs where no site is to blame, or null
     */
    public record Verdict(Map<Integer, String> blamed, List<List<Integer>> ambiguous, String unexplained) {

        public boolean passed() {
            return blamed.isEmpty() && unexplained == null;
        }
    }

    private static final int MAX_EDITS = 1200;
    private static final int SHOWN = 90;
    private static final int CONTEXT = 30;
    private static final int CONTEXT_LINES = 3;

    private final List<Rewrites.Site> tested;
    private final Map<Integer, String> blamed = new LinkedHashMap<>();
    private final List<List<Integer>> ambiguous = new ArrayList<>();
    private String unexplained;

    private Verification(List<Rewrites.Site> tested) {
        this.tested = tested;
    }

    /**
     * @param tested the rewrites that were applied to the file to give after
     * @param before the translation of the file as it was
     */
    public static Verdict check(List<Rewrites.Site> tested, Unit before, Unit after) {
        Verification verification = new Verification(tested);
        verification.compare(before, after);
        return new Verdict(verification.blamed, verification.ambiguous, verification.unexplained);
    }

    private void compare(Unit before, Unit after) {
        compareDiagnostics(before, after);
        if (after.java() == null) {
            if (blamed.isEmpty() && unexplained == null) {
                unexplained = "the rewritten code does not compile";
            }
            return;
        }
        String[] old = before.java().split("\n", -1);
        String[] now = after.java().split("\n", -1);
        List<int[]> hunks = LineDiff.hunks(old, now, MAX_EDITS);
        if (hunks == null) {
            unexplain("the Java changes in too many places");
            return;
        }
        // Hunks that share a site are judged together.
        List<Set<Integer>> clusterSites = new ArrayList<>();
        List<List<int[]>> clusterHunks = new ArrayList<>();
        for (int[] hunk : hunks) {
            Set<Integer> sites = sitesAt(originalLines(before, after, hunk));
            if (sites.isEmpty()) {
                unexplain("the Java changes at line " + (hunk[2] + 1) + " where no rewrite is: "
                        + excerpt(joined(Arrays.asList(old).subList(hunk[0], hunk[1])), joined(Arrays.asList(now).subList(hunk[2], hunk[3]))));
                continue;
            }
            List<int[]> joined = new ArrayList<>(List.of(hunk));
            for (int c = clusterSites.size() - 1; c >= 0; c--) {
                if (clusterSites.get(c).stream().anyMatch(sites::contains)) {
                    sites.addAll(clusterSites.remove(c));
                    joined.addAll(0, clusterHunks.remove(c));
                }
            }
            clusterSites.add(sites);
            clusterHunks.add(joined);
        }
        for (int c = 0; c < clusterSites.size(); c++) {
            List<String> was = new ArrayList<>();
            List<String> is = new ArrayList<>();
            for (int[] hunk : clusterHunks.get(c).stream().sorted((x, y) -> Integer.compare(x[0], y[0])).toList()) {
                // A call that the Java writes over several lines may change on only some of them.
                was.addAll(Arrays.asList(old).subList(Math.max(0, hunk[0] - CONTEXT_LINES), Math.min(old.length, hunk[1] + CONTEXT_LINES)));
                is.addAll(Arrays.asList(now).subList(Math.max(0, hunk[2] - CONTEXT_LINES), Math.min(now.length, hunk[3] + CONTEXT_LINES)));
            }
            if (!holds(clusterSites.get(c), was, is)) {
                blame(clusterSites.get(c), was, is);
            }
        }
    }

    /**
     * Blames the rewrites of a cluster whose Java changes in a way that none of them means. The rewrites that failed are told
     * from the Java where they can be: a field read that failed leaves `p.x()` out of the new Java, and a comparison that
     * stayed Java's `==` adds one. A rewrite whose failure cannot be told from others is blamed with them.
     */
    private void blame(Set<Integer> cluster, List<String> was, List<String> is) {
        String change = excerpt(joined(was), joined(is));
        List<String> before = Canonical.tokens(String.join("\n", was));
        List<String> after = Canonical.tokens(String.join("\n", is));
        Map<String, List<Integer>> reads = new LinkedHashMap<>();
        List<Integer> comparisons = new ArrayList<>();
        boolean refinable = true;
        for (int site : cluster) {
            switch (tested.get(site).kind()) {
                case READ -> reads.computeIfAbsent(tested.get(site).name(), k -> new ArrayList<>()).add(site);
                case EQUALS, OBJECTS -> comparisons.add(site);
                case COUNT, IDENTITY -> refinable = false;
            }
        }
        List<List<Integer>> failing = new ArrayList<>();
        List<Boolean> all = new ArrayList<>();
        if (refinable) {
            for (var entry : reads.entrySet()) {
                int missing = count(before, ".", entry.getKey(), "(", ")") - count(after, ".", entry.getKey(), "(", ")");
                if (missing > 0) {
                    failing.add(entry.getValue());
                    all.add(missing >= entry.getValue().size());
                }
            }
            int stayed = count(after, "=", "=") + count(after, "!", "=") - count(before, "=", "=") - count(before, "!", "=");
            if (stayed > 0 && !comparisons.isEmpty()) {
                failing.add(comparisons);
                all.add(stayed >= comparisons.size());
            }
        }
        if (failing.isEmpty()) {
            cluster.forEach(s -> blamed.putIfAbsent(s, reason(tested.get(s).kind(), change)));
            share(cluster);
            return;
        }
        for (int i = 0; i < failing.size(); i++) {
            failing.get(i).forEach(s -> blamed.putIfAbsent(s, reason(tested.get(s).kind(), change)));
            if (!all.get(i)) {
                share(new LinkedHashSet<>(failing.get(i)));
            }
        }
    }

    private static int count(List<String> tokens, String... pattern) {
        int count = 0;
        for (int i = 0; i + pattern.length <= tokens.size(); i++) {
            if (tokens.subList(i, i + pattern.length).equals(List.of(pattern))) {
                count++;
            }
        }
        return count;
    }

    /** Whether the change of the Java is what the rewrites of those sites mean. */
    private boolean holds(Set<Integer> sites, List<String> was, List<String> is) {
        Set<Rewrites.Kind> kinds = new LinkedHashSet<>();
        sites.forEach(s -> kinds.add(tested.get(s).kind()));
        if (kinds.equals(Set.of(Rewrites.Kind.COUNT))) {
            return true;
        }
        if (kinds.contains(Rewrites.Kind.COUNT)) {
            return false;
        }
        for (boolean parenthesized : new boolean[] {false, true}) {
            if (Canonical.of(String.join("\n", was), parenthesized).equals(Canonical.of(String.join("\n", is), parenthesized))) {
                return true;
            }
        }
        return false;
    }

    private static String reason(Rewrites.Kind kind, String change) {
        return switch (kind) {
            case READ -> "it is not read as a field there: " + change;
            case COUNT -> "it shares its lines with a rewrite that changes the Java: " + change;
            default -> "`==` would not compare by value there, or its line has another rewrite that changes the Java: " + change;
        };
    }

    /** Diagnostics the rewrites add are blamed on the rewrites at their lines; those they remove are no harm. */
    private void compareDiagnostics(Unit before, Unit after) {
        Map<String, Integer> remaining = new HashMap<>();
        for (AxlDiagnostic d : before.diagnostics()) {
            remaining.merge(key(d, d.line()), 1, Integer::sum);
        }
        for (AxlDiagnostic d : after.diagnostics()) {
            int line = Rewrites.original(tested, d.line());
            if (remaining.merge(key(d, line), -1, Integer::sum) >= 0) {
                continue;
            }
            String what = (d.isError() ? "an error" : "a warning") + ": " + d.message();
            Set<Integer> sites = sitesAt(Set.of(line));
            if (sites.isEmpty()) {
                unexplain("the rewritten code has " + what + " (line " + line + ")");
            }
            sites.forEach(s -> blamed.putIfAbsent(s, "the rewritten code has " + what));
            share(sites);
        }
    }

    private void share(Set<Integer> sites) {
        if (sites.size() > 1) {
            ambiguous.add(sites.stream().sorted().toList());
        }
    }

    private static String key(AxlDiagnostic d, int line) {
        return d.severity() + "|" + d.code().id() + "|" + d.message() + "|" + line;
    }

    private void unexplain(String reason) {
        if (unexplained == null) {
            unexplained = reason;
        }
    }

    /** The sites whose lines include one of these lines of the original; failing that, the lines of their outermost statement. */
    private Set<Integer> sitesAt(Set<Integer> lines) {
        Set<Integer> tight = new LinkedHashSet<>();
        Set<Integer> wide = new LinkedHashSet<>();
        for (int i = 0; i < tested.size(); i++) {
            Rewrites.Site site = tested.get(i);
            for (int line : lines) {
                if (line >= site.firstLine() && line <= site.lastLine()) {
                    tight.add(i);
                }
                if (line >= site.outerLine() && line <= site.lastLine()) {
                    wide.add(i);
                }
            }
        }
        return tight.isEmpty() ? wide : tight;
    }

    /** The lines of the original that the Java of a hunk is generated for, on both sides. */
    private Set<Integer> originalLines(Unit before, Unit after, int[] hunk) {
        Set<Integer> lines = new TreeSet<>();
        for (int j = hunk[0]; j < hunk[1]; j++) {
            int line = before.lineMap().nearestAxlLine(j + 1);
            if (line > 0) {
                lines.add(line);
            }
        }
        for (int j = hunk[2]; j < hunk[3]; j++) {
            int line = after.lineMap().nearestAxlLine(j + 1);
            if (line > 0) {
                lines.add(Rewrites.original(tested, line));
            }
        }
        return lines;
    }

    /** The Java from the first difference on, on both sides: "the Java would change from `...` to `...`". */
    private static String excerpt(String was, String is) {
        int at = 0;
        while (at < was.length() && at < is.length() && was.charAt(at) == is.charAt(at)) {
            at++;
        }
        int from = Math.max(0, at - CONTEXT);
        return "the Java would change from `" + clip(was, from) + "` to `" + clip(is, from) + "`";
    }

    private static String clip(String text, int from) {
        String shown = text.substring(Math.min(from, text.length()), Math.min(text.length(), from + SHOWN));
        return (from > 0 ? "..." : "") + shown + (from + SHOWN < text.length() ? "..." : "");
    }

    private static String joined(List<String> lines) {
        return String.join(" ", lines.stream().map(String::strip).toList()).strip();
    }
}

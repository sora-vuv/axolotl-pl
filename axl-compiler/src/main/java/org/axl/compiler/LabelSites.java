package org.axl.compiler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.axl.compiler.ast.Expr;

/** Argument positions used only between Java generation and the completion pass. */
public final class LabelSites {
    // A lone high surrogate cannot appear in UTF-8 input. Escaped surrogates in literals stay escaped.
    private static final Pattern MARK = Pattern.compile("\\ud800axl:([0-9]+)\\ud800");
    private final List<Expr.Label> pending = new ArrayList<>();

    /** An argument can move to another line while its enclosing call is generated. */
    public String mark(Expr.Label label) {
        int index = pending.size();
        pending.add(label);
        return "\ud800axl:" + index + "\ud800";
    }

    /** Replace markers with UTF-16 offsets before anyone sees the generated Java. */
    public GeneratedUnit finish(GeneratedUnit unit) {
        if (pending.isEmpty()) {
            return unit;
        }
        var marks = MARK.matcher(unit.javaSource());
        StringBuilder java = new StringBuilder();
        Map<Integer, Expr.Label> labels = new HashMap<>();
        while (marks.find()) {
            marks.appendReplacement(java, "");
            labels.put(java.length(), pending.get(Integer.parseInt(marks.group(1))));
        }
        return new GeneratedUnit(unit.sourcePath(), unit.packageName(), unit.className(), marks.appendTail(java).toString(),
                unit.lineMap().withLabels(labels), unit.accessorReads(), unit.referred(), unit.kept());
    }

    public static Map<Integer, Expr.Label> of(GeneratedUnit unit) {
        return unit.lineMap().labels;
    }

    /** Shift each later argument past inserted parentheses and throws clauses. */
    public static GeneratedUnit complete(GeneratedUnit unit, String java, NavigableMap<Long, String> inserts) {
        if (of(unit).isEmpty()) {
            return unit.withJavaSource(java);
        }
        Map<Integer, Expr.Label> result = new HashMap<>();
        var insertion = inserts.firstEntry();
        int shift = 0;
        for (var site : new TreeMap<>(of(unit)).entrySet()) {
            while (insertion != null && insertion.getKey() <= site.getKey()) {
                shift += insertion.getValue().length();
                insertion = inserts.higherEntry(insertion.getKey());
            }
            result.put(site.getKey() + shift, site.getValue());
        }
        return new GeneratedUnit(unit.sourcePath(), unit.packageName(), unit.className(), java, unit.lineMap().withLabels(result),
                unit.accessorReads(), unit.referred(), unit.kept());
    }
}

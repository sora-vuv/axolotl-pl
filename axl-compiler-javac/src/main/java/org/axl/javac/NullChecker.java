package org.axl.javac;

import com.sun.source.tree.AnnotatedTypeTree;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.BindingPatternTree;
import com.sun.source.tree.BreakTree;
import com.sun.source.tree.CaseLabelTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ContinueTree;
import com.sun.source.tree.DeconstructionPatternTree;
import com.sun.source.tree.DefaultCaseLabelTree;
import com.sun.source.tree.DoWhileLoopTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.InstanceOfTree;
import com.sun.source.tree.LabeledStatementTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.PatternCaseLabelTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.PrimitiveType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import org.axl.compiler.JavaNullness;

/**
 * The null checks NullAway cannot make in generated code. NullAway trusts JDK generics and lambdas,
 * so it misses what a lambda returns to a JDK functional interface, values whose type is a type
 * argument written with `?` (`List<String?>.get`, the elements of a pipe), values passed where a
 * type argument without `?` is expected, and stores into locals whose type has no `?`.
 *
 * In strict null mode a value from Java code without nullness annotations may also be null, as if it
 * had the type `T?`. Checks only generated classes; null checks, early exits and `&&`/`||` narrow
 * values as NullAway does.
 */
final class NullChecker implements TaskListener {

    static final String PREFIX = "null: ";
    static final String STRICT_PREFIX = "strict null: ";
    static final String RAW_PREFIX = "raw type: ";

    private static final String FIX = "use `?.`, `?:`, a null check or `!!`";
    // What the parameter of the lambda of `?.` stands for while the .axl code of its body is written.
    private static final String SAFE_CALL = "\0";
    private static final String FROM_JAVA = "a type argument of the value comes from Java code without nullness "
            + "annotations and may hold null, but ";
    private static final String DROP_NULLS = "drop the nulls first: `|> filter { it != null }`";
    // For a value that holds no elements to filter, such as a Hamcrest matcher.
    private static final String TRUST_INSIDE = "`!!` does not reach inside a type argument, so if the Java code never puts "
            + "null there, name it in `trustedPackages` or `--trust`";
    private static final String CHANGING_FIX = "a null check does not narrow a `var` property, a value of an interface or "
            + "the result of a call, which may change in between; copy it to a local `val` first, or use `?.`, `?:` or `!!`";
    private static final String REASSIGNED_FIX = "a null check does not narrow a property of a local that is assigned "
            + "again; copy the property to a local `val` first, or use `?.`, `?:` or `!!`";
    private static final String UNCHECKED_FIX = "copy it to a local `val` to check it for null, or use `?.`, `?:` or `!!`";
    private static final Set<String> BOXES = Set.of("java.lang.Integer", "java.lang.Long", "java.lang.Double",
            "java.lang.Boolean", "java.lang.Character", "java.lang.Short", "java.lang.Byte", "java.lang.Float");
    /** The runtime methods whose `.value()` only gives their argument a type of its own. */
    private static final Set<String> TYPING_CALLS = Set.of("typed", "inferred", "present");
    /** The runtime methods that wrap the lambda of a pipe's `map` or `flatMap`. */
    private static final Set<String> PIPE_MAPS = Set.of("nonNull", "nullable", "asGiven", "flat");
    // JDK methods whose function argument may return null: Java documents what null means for them.
    // The Map methods then store or return null, so they allow it only for a value type with `?`.
    private static final Set<String> NULL_RESULT_ALLOWED = Set.of("java.util.Optional.map");
    private static final Set<String> NULL_VALUE_ALLOWED = Set.of("java.util.Map.computeIfAbsent",
            "java.util.Map.computeIfPresent", "java.util.Map.compute", "java.util.Map.merge");
    // The methods of Optional that call their function only with the value, which is never null.
    private static final Set<String> OPTIONAL_COMBINATORS = Set.of("ifPresent", "ifPresentOrElse", "map", "flatMap",
            "filter", "or");
    // The methods of a JDK collection or map that call their function only with what it holds, the elements or the
    // keys and values that are there, so the type arguments of the receiver say whether they may be null. Not `compute`,
    // which passes null for a missing value.
    private static final Set<String> COLLECTION_CALLBACKS = Set.of("forEach", "removeIf", "replaceAll", "computeIfAbsent",
            "computeIfPresent", "merge", "sort");
    // Trusted JDK methods that call their function with null: `handle` and `whenComplete` give the result or the
    // exception and null for the other, `compute` gives null for a missing value.
    private static final Set<String> NULL_PASSING = Set.of("java.util.concurrent.CompletableFuture.handle",
            "java.util.concurrent.CompletableFuture.handleAsync", "java.util.concurrent.CompletableFuture.whenComplete",
            "java.util.concurrent.CompletableFuture.whenCompleteAsync", "java.util.Map.compute");
    // JDK methods that take null for a type argument without `?` and then return what they were given; Hamcrest's
    // `assertThat(actual, matcher)`, whose actual value is the one that `is(nullValue())` tests.
    private static final Set<String> NULL_ARGUMENT_ALLOWED = Set.of("java.util.Optional.orElse",
            "java.util.Map.getOrDefault", "org.hamcrest.MatcherAssert.assertThat", "org.junit.Assert.assertThat");
    // Factories that throw on null elements.
    private static final Set<String> NULL_REJECTING_FACTORIES = Set.of("java.util.List.of", "java.util.List.copyOf",
            "java.util.Set.of", "java.util.Set.copyOf", "java.util.Map.of", "java.util.Map.copyOf", "java.util.Map.entry");
    // JDK methods that throw on a null argument, by the class of the receiver ("new" for a constructor),
    // and those that throw only on a null first argument, the key. See docs/decisions.md.
    private static final Set<String> NULL_REJECTING = Set.of("java.lang.String.contains", "java.lang.String.concat",
            "java.lang.String.startsWith", "java.lang.String.endsWith", "java.lang.String.compareTo",
            "java.lang.String.compareToIgnoreCase", "java.lang.String.indexOf", "java.lang.String.lastIndexOf",
            "java.lang.String.replace", "java.lang.String.replaceAll", "java.lang.String.replaceFirst",
            "java.lang.String.split", "java.lang.String.matches", "java.lang.String.contentEquals",
            "java.lang.String.join", "java.lang.String.new", "java.lang.StringBuilder.new", "java.lang.StringBuffer.new",
            "java.lang.CharSequence.compare", "java.lang.Integer.compareTo", "java.lang.Long.compareTo",
            "java.lang.Double.compareTo", "java.lang.Boolean.compareTo", "java.lang.Character.compareTo",
            "java.util.TreeSet.add", "java.util.TreeSet.contains", "java.util.TreeSet.remove", "java.util.TreeSet.ceiling",
            "java.util.TreeSet.floor", "java.util.TreeSet.higher", "java.util.TreeSet.lower",
            "java.util.concurrent.ConcurrentHashMap.put", "java.util.concurrent.ConcurrentHashMap.putIfAbsent",
            "java.util.concurrent.ConcurrentHashMap.replace", "java.util.concurrent.ConcurrentHashMap.containsValue",
            "java.util.ArrayDeque.add", "java.util.ArrayDeque.addFirst", "java.util.ArrayDeque.addLast",
            "java.util.ArrayDeque.offer", "java.util.ArrayDeque.offerFirst", "java.util.ArrayDeque.offerLast",
            "java.util.ArrayDeque.push", "java.lang.StringBuilder.indexOf", "java.lang.StringBuilder.lastIndexOf",
            "java.lang.StringBuffer.indexOf", "java.lang.StringBuffer.lastIndexOf", "java.util.PriorityQueue.add",
            "java.util.PriorityQueue.offer", "java.util.concurrent.PriorityBlockingQueue.add",
            "java.util.concurrent.PriorityBlockingQueue.offer", "java.util.concurrent.PriorityBlockingQueue.put",
            "java.util.concurrent.ConcurrentLinkedQueue.add", "java.util.concurrent.ConcurrentLinkedQueue.offer",
            "java.util.concurrent.ConcurrentLinkedDeque.add", "java.util.concurrent.ConcurrentLinkedDeque.offer",
            "java.util.concurrent.ConcurrentLinkedDeque.push", "java.util.concurrent.ConcurrentLinkedDeque.addFirst",
            "java.util.concurrent.ConcurrentLinkedDeque.addLast", "java.util.concurrent.LinkedBlockingQueue.add",
            "java.util.concurrent.LinkedBlockingQueue.offer", "java.util.concurrent.LinkedBlockingQueue.put",
            "java.util.concurrent.ArrayBlockingQueue.add", "java.util.concurrent.ArrayBlockingQueue.offer",
            "java.util.concurrent.ArrayBlockingQueue.put", "java.util.concurrent.LinkedBlockingDeque.add",
            "java.util.concurrent.LinkedBlockingDeque.offer", "java.util.concurrent.LinkedBlockingDeque.put",
            "java.util.concurrent.LinkedBlockingDeque.push", "java.util.concurrent.ConcurrentSkipListSet.add",
            "java.util.concurrent.ConcurrentSkipListSet.contains", "java.util.concurrent.ConcurrentSkipListSet.remove",
            "java.util.concurrent.ConcurrentSkipListMap.put", "java.util.concurrent.ConcurrentSkipListMap.putIfAbsent",
            "java.util.concurrent.ConcurrentSkipListMap.replace", "java.util.concurrent.ConcurrentSkipListMap.containsValue",
            "java.util.Hashtable.put", "java.util.Hashtable.putIfAbsent", "java.util.Hashtable.replace",
            "java.util.Hashtable.contains", "java.util.Hashtable.containsValue", "java.util.Properties.setProperty",
            "java.util.Properties.put", "java.util.regex.Pattern.compile", "java.util.regex.Pattern.matches",
            "java.nio.file.Path.of", "java.nio.file.Paths.get", "java.lang.String.format", "java.util.Optional.of");
    private static final Set<String> NULL_REJECTING_KEY = Set.of("java.util.TreeMap.get", "java.util.TreeMap.containsKey",
            "java.util.TreeMap.remove", "java.util.TreeMap.put", "java.util.TreeMap.putIfAbsent",
            "java.util.TreeMap.ceilingKey", "java.util.TreeMap.floorKey", "java.util.TreeMap.higherKey",
            "java.util.TreeMap.lowerKey", "java.util.TreeMap.ceilingEntry", "java.util.TreeMap.floorEntry",
            "java.util.TreeMap.higherEntry", "java.util.TreeMap.lowerEntry", "java.util.concurrent.ConcurrentHashMap.get",
            "java.util.concurrent.ConcurrentHashMap.containsKey", "java.util.concurrent.ConcurrentHashMap.remove",
            "java.util.concurrent.ConcurrentHashMap.getOrDefault", "java.util.concurrent.ConcurrentSkipListMap.get",
            "java.util.concurrent.ConcurrentSkipListMap.containsKey", "java.util.concurrent.ConcurrentSkipListMap.remove",
            "java.util.concurrent.ConcurrentSkipListMap.getOrDefault", "java.util.Hashtable.get",
            "java.util.Hashtable.containsKey", "java.util.Hashtable.remove", "java.util.Properties.getProperty",
            "java.util.Properties.get", "java.util.Properties.containsKey", "java.util.Properties.remove");
    // What the collections of `List.of` and the like throw on when asked about null.
    private static final Set<String> IMMUTABLE_QUERIES = Set.of("contains", "indexOf", "lastIndexOf", "containsKey",
            "containsValue", "get");

    /**
     * Why a value may be null, ordered so that merging two paths keeps the larger one. NullAway sees
     * {@code DECLARED} values itself, so where it checks a use, only the other kinds are reported here.
     * {@code ABSENT} is the result of a JDK method that returns null when it has no value, such as `Queue.poll`.
     * {@code UNANNOTATED} is a value from Java code without nullness annotations in a local written with `?`.
     * {@code OPEN} is a value of a type parameter without a bound, `T`, which stands for nullable types as well.
     */
    private enum Origin { NONE, HIDDEN, OPEN, UNANNOTATED, ABSENT, PLATFORM, DECLARED }

    /**
     * Which parts of a value may be null: the value itself and, by position, its type arguments. javac
     * drops the `?` of type arguments when it infers types, so they are followed by hand. In strict
     * mode a part is also from Java when Java code without nullness annotations wrote its type.
     */
    private record Shape(boolean nullable, boolean fromJava, List<Shape> args,
                         Map<TypeElement, List<Shape>> owners) {
        Shape {
            owners = Map.copyOf(owners);
            if (!owners.isEmpty()) { args = List.of(); }
        }

        Shape(boolean nullable, boolean fromJava, List<Shape> args) {
            this(nullable, fromJava, args, Map.of());
        }

        Shape withRoot(boolean nullable, boolean fromJava) {
            return new Shape(nullable, fromJava, args, owners);
        }

        Shape view(TypeElement owner) {
            return new Shape(false, owners.getOrDefault(owner, List.of()));
        }

        boolean hasOwners() {
            return !owners.isEmpty() || args.stream().anyMatch(Shape::hasOwners);
        }

        private Map<TypeElement, List<Shape>> mergedOwners(Shape other, java.util.function.BinaryOperator<Shape> merge) {
            if (owners.isEmpty() && other.owners.isEmpty()) { return Map.of(); }
            Map<TypeElement, List<Shape>> joined = new HashMap<>();
            Set<TypeElement> keys = new HashSet<>(owners.keySet());
            keys.addAll(other.owners.keySet());
            for (TypeElement owner : keys) { joined.put(owner, merge.apply(view(owner), other.view(owner)).args()); }
            return joined;
        }

        Shape mapChildren(java.util.function.UnaryOperator<Shape> map) {
            Map<TypeElement, List<Shape>> changed = new HashMap<>();
            owners.forEach((owner, parts) -> changed.put(owner, parts.stream().map(map).toList()));
            return new Shape(nullable, fromJava, args.stream().map(map).toList(), changed);
        }

        static final Shape NONE = new Shape(false, List.of());
        // A type variable that may stand for anything, nullable or not.
        static final Shape ANY = new Shape(true, List.of());

        Shape(boolean nullable, List<Shape> args) {
            this(nullable, false, args);
        }

        Shape arg(int index) {
            return index < args.size() ? args.get(index) : NONE;
        }

        Shape nonNull() {
            return withRoot(false, false);
        }

        Shape withArg(int index, Shape arg) {
            // A positional update has no owner in an intersection; type-directed callers update its views.
            if (!owners.isEmpty()) { return this; }
            List<Shape> changed = new ArrayList<>(args);
            while (changed.size() <= index) {
                changed.add(NONE);
            }
            changed.set(index, arg);
            return new Shape(nullable, fromJava, changed);
        }

        Shape or(Shape other) {
            List<Shape> merged = new ArrayList<>();
            for (int i = 0; i < Math.max(args.size(), other.args.size()); i++) {
                merged.add(arg(i).or(other.arg(i)));
            }
            return new Shape(nullable || other.nullable, fromJava || other.fromJava, merged, mergedOwners(other, Shape::or));
        }

        /** Positions that both expressions can still infer from a target. */
        Shape and(Shape other) {
            if (this == ANY) { return other; }
            if (other == ANY) { return this; }
            List<Shape> common = new ArrayList<>();
            for (int i = 0; i < Math.max(args.size(), other.args.size()); i++) {
                common.add(arg(i).and(other.arg(i)));
            }
            return new Shape(nullable && other.nullable, false, common, mergedOwners(other, Shape::and));
        }

        /** Keep nullable requirements only where the value's type is already fixed. */
        Shape fixedParts(Shape inferred) {
            if (inferred == ANY) { return NONE; }
            List<Shape> fixed = new ArrayList<>();
            for (int i = 0; i < args.size(); i++) {
                fixed.add(arg(i).fixedParts(inferred.arg(i)));
            }
            return new Shape(nullable && !inferred.nullable, fromJava, fixed, mergedOwners(inferred, Shape::fixedParts));
        }

        /** Apply only qualifiers newly recovered from binary annotations, retaining modeled positions elsewhere. */
        Shape restoredQualifiers(Shape before, Shape after) {
            List<Shape> changed = new ArrayList<>();
            for (int i = 0; i < Math.max(args.size(), Math.max(before.args.size(), after.args.size())); i++) {
                changed.add(arg(i).restoredQualifiers(before.arg(i), after.arg(i)));
            }
            boolean restored = before.nullable != after.nullable || before.fromJava != after.fromJava;
            Map<TypeElement, List<Shape>> recovered = new HashMap<>();
            Set<TypeElement> keys = new HashSet<>(owners.keySet());
            keys.addAll(before.owners.keySet());
            keys.addAll(after.owners.keySet());
            for (TypeElement owner : keys) {
                recovered.put(owner, view(owner).restoredQualifiers(before.view(owner), after.view(owner)).args());
            }
            return new Shape(restored ? after.nullable : nullable, restored ? after.fromJava : fromJava, changed, recovered);
        }

        /** Whether a type argument that has no `?` in the declared shape may be null in this one. */
        boolean losesQuestionMark(Shape declared) {
            for (int i = 0; i < declared.args.size(); i++) {
                if (!declared.arg(i).nullable && arg(i).nullable || arg(i).losesQuestionMark(declared.arg(i))) {
                    return true;
                }
            }
            for (TypeElement owner : declared.owners.keySet()) {
                if (view(owner).losesQuestionMark(declared.view(owner))) { return true; }
            }
            return false;
        }

        /** Whether a type argument that has `?` in the declared shape has none in this one. */
        boolean lacksQuestionMark(Shape declared) {
            return lacksQuestionMark(declared, false);
        }

        /** Unknown Java parts may be stored where nullable parts are admitted. */
        boolean lacksQuestionMark(Shape declared, boolean javaMayBeNull) {
            for (int i = 0; i < declared.args.size(); i++) {
                if (declared.arg(i).nullable && !arg(i).nullable && !(javaMayBeNull && arg(i).fromJava)
                        || arg(i).lacksQuestionMark(declared.arg(i), javaMayBeNull)) {
                    return true;
                }
            }
            for (TypeElement owner : declared.owners.keySet()) {
                if (view(owner).lacksQuestionMark(declared.view(owner), javaMayBeNull)) { return true; }
            }
            return false;
        }

        /** Whether a type argument that the declared shape gives without `?` is from Java in this one. */
        boolean losesJavaArgument(Shape declared) {
            for (int i = 0; i < declared.args.size(); i++) {
                Shape wanted = declared.arg(i);
                if (!wanted.nullable && !wanted.fromJava && arg(i).fromJava || arg(i).losesJavaArgument(wanted)) {
                    return true;
                }
            }
            for (TypeElement owner : declared.owners.keySet()) {
                if (view(owner).losesJavaArgument(declared.view(owner))) { return true; }
            }
            return false;
        }
    }

    private final Trees trees;
    private final Types types;
    private final Elements elements;
    private final boolean strict;
    // The packages, classes and members strict mode trusts as if they were annotated.
    private final List<String> trusted;
    // Null without access to javac internals.
    private final NullAwayReports nullAway;

    NullChecker(JavacTask task, boolean strict, List<String> trusted, NullAwayReports nullAway) {
        this.trees = Trees.instance(task);
        this.types = task.getTypes();
        this.elements = task.getElements();
        this.strict = strict;
        this.trusted = trusted;
        this.nullAway = nullAway;
    }

    /**
     * tree is where the message is placed; covered is the whole value it is about. source is the package of the Java code
     * without nullness annotations that a value comes from, and parameter the lambda parameter that holds it, as in
     * `ex: HttpExchange`; either may be null.
     */
    private record Report(String message, Tree tree, Tree covered, CompilationUnitTree unit, String source, String parameter) {
        Report(String message, Tree tree, Tree covered, CompilationUnitTree unit) {
            this(message, tree, covered, unit, null, null);
        }
    }

    // How many errors about values of one package a build needs before one of them says how to trust the package.
    private static final int UNTRUSTED_REPEATS = 3;

    // Error Prone skips its analysis once the compilation has errors, so these wait until every class is analyzed.
    private final List<Report> reports = new ArrayList<>();
    private record ProjectionKey(Tree tree, Element variable, int slot) {
        ProjectionKey(Tree tree, Element variable) { this(tree, variable, -1); }
    }
    private final Map<ProjectionKey, Report> projectionFailures = new HashMap<>();
    // A lambda that may give null for a type variable such as `R` of `Stream.map`, with the lambda: where the
    // value it is part of goes to a written type, the type arguments are checked there instead.
    private final Map<Report, TreePath> inferredResults = new IdentityHashMap<>();
    // Values whose type arguments were checked against a written type by what the code says of their `?`.
    private final Set<Tree> typedStores = Collections.newSetFromMap(new IdentityHashMap<>());

    void report() {
        reports.addAll(projectionFailures.values());
        if (nullAway != null) {
            nullAway.release();
        }
        List<Report> shown = reports.stream().filter(r -> !reportedByNullAway(r) && !storedWithType(inferredResults.get(r))).toList();
        Map<Report, String> notes = untrustedNotes(shown);
        shown.forEach(r -> trees.printMessage(Diagnostic.Kind.ERROR, r.message() + notes.getOrDefault(r, ""), r.tree(), r.unit()));
        reports.clear();
        projectionFailures.clear();
        inferredResults.clear();
    }

    /**
     * When the values of one package that strict mode does not trust give several errors in the build, the first of them
     * says how to trust the package or check a lambda parameter, instead of a `!!` at each of them.
     */
    private static Map<Report, String> untrustedNotes(List<Report> shown) {
        Map<String, List<Report>> bySource = new LinkedHashMap<>();
        for (Report r : shown) {
            if (r.source() != null) {
                bySource.computeIfAbsent(r.source(), k -> new ArrayList<>()).add(r);
            }
        }
        Map<Report, String> notes = new IdentityHashMap<>();
        bySource.forEach((source, found) -> {
            if (found.size() < UNTRUSTED_REPEATS) {
                return;
            }
            long files = found.stream().map(Report::unit).distinct().count();
            String parameter = found.stream().map(Report::parameter).filter(p -> p != null).findFirst().orElse(null);
            notes.put(found.getFirst(), "; " + found.size() + (files == 1 ? " errors of this file" : " errors in " + files
                    + " files") + " are about values from `" + source + "`, which strict mode does not trust: when its "
                    + "methods do not return null, trust the package with `trustedPackages` in the build or `--trust " + source + "`"
                    + (parameter == null ? "" : ", or write the type of the lambda parameter, as in `{ " + parameter + " -> ... }`"));
        });
        return notes;
    }

    /** Whether the value the lambda is part of, up to the statement or lambda around it, goes to a written type. */
    private boolean storedWithType(TreePath lambda) {
        if (lambda == null) {
            return false;
        }
        for (TreePath p = lambda.getParentPath(); p != null && p.getLeaf() instanceof ExpressionTree
                && !(p.getLeaf() instanceof LambdaExpressionTree); p = p.getParentPath()) {
            if (typedStores.contains(p.getLeaf())) {
                return true;
            }
        }
        return false;
    }

    /**
     * NullAway sees more than this checker assumes, such as `List<String?>` written out in a type. A
     * problem NullAway reports for a whole class or method starts on a line of its own.
     */
    private boolean reportedByNullAway(Report report) {
        if (nullAway == null) {
            return false;
        }
        CompilationUnitTree unit = report.unit();
        long start = start(unit, report.covered());
        long end = end(unit, report.covered());
        return nullAway.starts(unit.getSourceFile().toUri()).stream().map(p -> reportedTree(unit, p)).filter(t -> t != null)
                .anyMatch(t -> line(unit, start(unit, t)) == line(unit, start) && start(unit, t) <= end && start <= end(unit, t));
    }

    /**
     * The tree NullAway reported at a position: the largest one that starts there or else, for a
     * position such as the name of a variable, the smallest one around it.
     */
    private Tree reportedTree(CompilationUnitTree unit, long position) {
        Tree[] found = new Tree[2];
        new TreeScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null && start(unit, tree) == position && (found[0] == null || end(unit, tree) > end(unit, found[0]))) {
                    found[0] = tree;
                }
                if (tree != null && start(unit, tree) <= position && position <= end(unit, tree)
                        && (found[1] == null || end(unit, tree) - start(unit, tree) < end(unit, found[1]) - start(unit, found[1]))) {
                    found[1] = tree;
                }
                return super.scan(tree, unused);
            }
        }.scan(unit, null);
        return found[0] != null ? found[0] : found[1];
    }

    private long start(CompilationUnitTree unit, Tree tree) {
        return trees.getSourcePositions().getStartPosition(unit, tree);
    }

    private long end(CompilationUnitTree unit, Tree tree) {
        return Math.max(start(unit, tree), trees.getSourcePositions().getEndPosition(unit, tree));
    }

    private static long line(CompilationUnitTree unit, long position) {
        return position < 0 ? -1 : unit.getLineMap().getLineNumber(position);
    }

    @Override
    public void finished(TaskEvent event) {
        if (event.getKind() != TaskEvent.Kind.ANALYZE || event.getCompilationUnit() == null
                || !isGenerated(event.getCompilationUnit()) || event.getTypeElement() == null) {
            return;
        }
        TreePath path = trees.getPath(event.getTypeElement());
        if (path == null) {
            return;
        }
        Scanner scanner = new Scanner(event.getCompilationUnit());
        try {
            scanner.prepare(path);
            scanner.scan(path, null);
        } catch (RuntimeException e) {
            // Thrown on, it would end the compilation with a stack trace. Code that javac has already
            // reported is the usual cause, and then its errors say what to fix.
            if (nullAway == null || !nullAway.sawErrors()) {
                trees.printMessage(Diagnostic.Kind.ERROR, "the null checks of this file could not finish (" + e
                        + "); if the file has no other error, this is a bug of the compiler: please report it with the code",
                        path.getLeaf(), event.getCompilationUnit());
            }
        }
    }

    /** Generated files have their .axl line map next to them. */
    static boolean isGenerated(CompilationUnitTree unit) {
        return isGenerated(unit.getSourceFile());
    }

    private static boolean isGenerated(JavaFileObject source) {
        if (source == null || source.getKind() != JavaFileObject.Kind.SOURCE) { return false; }
        var uri = source.toUri();
        if (!"file".equals(uri.getScheme())) {
            return false;
        }
        Path java = Path.of(uri);
        String name = java.getFileName().toString();
        return name.endsWith(".java") && Files.exists(java.resolveSibling(name.substring(0, name.length() - 5) + ".axlmap"));
    }

    /**
     * A map of elements that counts its changes, so that the scanner can tell that it holds what it held without
     * comparing every entry; looking into its views counts as a change.
     */
    private static final class Flow<V> extends HashMap<Element, V> {

        private int changes;

        Flow() {}

        Flow(Map<Element, V> from) {
            super(from);
        }

        int changes() {
            return changes;
        }

        @Override
        public V put(Element key, V value) {
            changes++;
            return super.put(key, value);
        }

        @Override
        public void putAll(Map<? extends Element, ? extends V> map) {
            changes++;
            super.putAll(map);
        }

        @Override
        public V putIfAbsent(Element key, V value) {
            changes++;
            return super.putIfAbsent(key, value);
        }

        @Override
        public V remove(Object key) {
            changes++;
            return super.remove(key);
        }

        @Override
        public boolean remove(Object key, Object value) {
            changes++;
            return super.remove(key, value);
        }

        @Override
        public void clear() {
            changes++;
            super.clear();
        }

        @Override
        public V merge(Element key, V value, BiFunction<? super V, ? super V, ? extends V> remapping) {
            changes++;
            return super.merge(key, value, remapping);
        }

        @Override
        public V compute(Element key, BiFunction<? super Element, ? super V, ? extends V> remapping) {
            changes++;
            return super.compute(key, remapping);
        }

        @Override
        public V computeIfAbsent(Element key, Function<? super Element, ? extends V> mapping) {
            changes++;
            return super.computeIfAbsent(key, mapping);
        }

        @Override
        public V computeIfPresent(Element key, BiFunction<? super Element, ? super V, ? extends V> remapping) {
            changes++;
            return super.computeIfPresent(key, remapping);
        }

        @Override
        public V replace(Element key, V value) {
            changes++;
            return super.replace(key, value);
        }

        @Override
        public boolean replace(Element key, V oldValue, V newValue) {
            changes++;
            return super.replace(key, oldValue, newValue);
        }

        @Override
        public void replaceAll(BiFunction<? super Element, ? super V, ? extends V> function) {
            changes++;
            super.replaceAll(function);
        }

        @Override
        public Set<Element> keySet() {
            changes++;
            return super.keySet();
        }

        @Override
        public Collection<V> values() {
            changes++;
            return super.values();
        }

        @Override
        public Set<Map.Entry<Element, V>> entrySet() {
            changes++;
            return super.entrySet();
        }
    }

    /**
     * Locals have a symbol each. A property has the same symbol on every object, so a check of
     * `a.c.s` must remember the whole path. Copies share the immutable paths until another check.
     */
    private record State(Flow<Origin> locals, Set<List<Element>> properties) {

        State() {
            this(new Flow<>(), Set.of());
        }

        State(State source) {
            this(new Flow<>(source.locals), source.properties);
        }

        State withNonNullProperty(List<Element> path) {
            if (path.isEmpty() || properties.contains(path)) { return this; }
            Set<List<Element>> checked = new HashSet<>(properties);
            checked.add(path);
            return new State(locals, Set.copyOf(checked));
        }
    }

    private final class Scanner extends TreePathScanner<Void, Void> {

        private final CompilationUnitTree unit;
        private final TreePath unitPath;
        private final String source;
        // Values whose nullness is known at this point; locals that are absent are not null.
        private State state = new State();
        // Locals declared with `var`, whose nullness follows their value.
        private final Set<Element> inferredLocals = new HashSet<>();
        // The `var` locals among them whose first value is not null, which keeps them from taking null later.
        private final Set<Element> nonNullLocals = new HashSet<>();
        // The type arguments of `var` locals, lambda parameters and loop variables; their own nullness is in `state`.
        private final Flow<Shape> shapes = new Flow<>();
        // The lambda parameters that Java code without nullness annotations passes values to.
        private final Set<Element> javaParameters = new HashSet<>();
        // The original accessors for variables bound by record patterns such as `r instanceof Ok(var r$1)`.
        private record RecordPart(String name, boolean result) {}
        private final Map<Element, RecordPart> recordParts = new HashMap<>();
        // Off while a loop body is scanned only to see which values it leaves nullable.
        private boolean reporting = true;
        // Locals that are not `final` and assigned after their declaration.
        private final Set<Element> reassigned = new HashSet<>();
        // Locals whose written type has `?`; javac drops it from their element.
        private final Set<Element> nullableLocals = new HashSet<>();
        // The first value of each local, to name what `try` was applied to behind the translator's temporaries.
        private final Map<Element, ExpressionTree> initializers = new HashMap<>();
        // Frozen at declaration: loop inference may merge shapes before diagnostics are enabled.
        private final Map<Element, Shape> initialShapes = new HashMap<>();
        // Callback contracts at creation time, separate from the general value-flow shapes.
        private final Map<Element, Shape> callbackShapes = new HashMap<>();
        private final Map<Element, CallbackModel> callbackModels = new HashMap<>();

        private enum CallbackModel { NONE, NULL_ACCEPTING, STRICT_INPUT, EQUALITY, IDENTITY }
        // `val` locals that hold a collection of `List.of` and the like.
        private final Set<Element> immutableLocals = new HashSet<>();
        // Boxed numbers that a switch has tested: NullAway takes them as unboxed, so as not null, afterwards.
        private final Set<Element> switchedBoxes = new HashSet<>();
        // The origins and shapes of trees, valid while `state` and `shapes` hold what they held when
        // computed. Each nesting level asks for those of the levels below again, which takes
        // exponential time without them.
        private final Map<ExpressionTree, Origin> knownOrigins = new HashMap<>();
        private final Map<ExpressionTree, Shape> knownShapes = new HashMap<>();
        private State knownForState = new State();
        private Map<Element, Shape> knownForShapes = Map.of();
        // `state` and `shapes` as they were, by identity and number of changes, when they last equalled those.
        private State verifiedState;
        private int verifiedStateChanges = -1;
        private int verifiedShapesChanges = -1;
        private int computing;
        // The lambdas whose result `lambdaResult` is working out.
        private final Set<Tree> enteredLambdas = Collections.newSetFromMap(new IdentityHashMap<>());
        // Paths are stable for this ANALYZE event. The same tree can occur more than once in javac's AST.
        private final Map<Tree, TreePath> paths = new IdentityHashMap<>();
        private final Map<Element, TreePath> declarations = new IdentityHashMap<>();
        // A block may narrow a parameter or return a local. Save the value at each return while that flow is available.
        private final Map<LambdaExpressionTree, BlockResults> blockResults = new IdentityHashMap<>();
        private final Map<Element, Set<ExpressionTree>> inferredAssignments = new HashMap<>();

        Scanner(CompilationUnitTree unit) {
            this.unit = unit;
            this.unitPath = new TreePath(unit);
            try {
                this.source = unit.getSourceFile().getCharContent(true).toString();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private TreePath pathOf(Tree tree) {
            TreePath path = paths.get(tree);
            return path != null ? path : TreePath.getPath(unit, tree);
        }

        private TreePath declarationPath(Element element) {
            return declarations.computeIfAbsent(element, key -> {
                Tree tree = trees.getTree(key);
                if (tree == null) { return null; }
                // Other classes and files may declare members used by this class.
                TreePath path = paths.get(tree);
                return path != null ? path : trees.getPath(key);
            });
        }

        /** Find reassignments and index paths in one traversal, keeping the first path as TreePath.getPath does. */
        void prepare(TreePath type) {
            new TreeScanner<Void, TreePath>() {
                @Override
                public Void scan(Tree tree, TreePath parent) {
                    if (tree == null) { return null; }
                    TreePath path = new TreePath(parent, tree);
                    paths.putIfAbsent(tree, path);
                    return super.scan(tree, path);
                }

                @Override
                public Void visitAssignment(AssignmentTree assignment, TreePath path) {
                    addReassigned(assignment.getVariable());
                    return super.visitAssignment(assignment, path);
                }

                @Override
                public Void visitCompoundAssignment(CompoundAssignmentTree assignment, TreePath path) {
                    addReassigned(assignment.getVariable());
                    return super.visitCompoundAssignment(assignment, path);
                }
            }.scan(type.getLeaf(), type.getParentPath());
        }

        /** A `final` local is assigned once, also when its declaration has no value. */
        private void addReassigned(ExpressionTree variable) {
            Element element = element(variable);
            if (element != null && element.getKind() == ElementKind.LOCAL_VARIABLE
                    && !element.getModifiers().contains(Modifier.FINAL)) {
                reassigned.add(element);
            }
        }

        @Override
        public Void visitVariable(VariableTree variable, Void unused) {
            super.visitVariable(variable, unused);
            Element element = trees.getElement(getCurrentPath());
            ExpressionTree init = variable.getInitializer();
            if (element != null && element.getKind() == ElementKind.LOCAL_VARIABLE && annotatedNullable(variable.getType())) {
                nullableLocals.add(element);
            }
            if (element == null || init == null) {
                return null;
            }
            if (element.getKind() == ElementKind.LOCAL_VARIABLE) {
                initializers.put(element, init);
            }
            if (element.getKind() == ElementKind.LOCAL_VARIABLE && element.getModifiers().contains(Modifier.FINAL)
                    && immutable(init)) {
                immutableLocals.add(element);
            }
            // `use (val r = open()) { ... }` becomes `try (var r = open())`, whose resource may be null like any `var`.
            if ((element.getKind() == ElementKind.LOCAL_VARIABLE || element.getKind() == ElementKind.RESOURCE_VARIABLE)
                    && isVar(variable)) {
                inferredLocals.add(element);
                state.locals.put(element, origin(init));
                if (origin(init) == Origin.NONE) {
                    nonNullLocals.add(element);
                }
                shapes.put(element, shape(init).nonNull());
                initialShapes.putIfAbsent(element, frozenCallableShape(init, new HashSet<>()));
                if (!reassigned.contains(element) && declaredBound(element.asType()) instanceof DeclaredType functional
                        && functional.asElement() instanceof TypeElement iface && elements.isFunctionalInterface(iface)) {
                    Shape recovered = callbackValueShape(init, false);
                    callbackShapes.put(element, shapeAs(recovered, declaredBound(typeOf(init)), iface).nonNull());
                }
            } else if (element.getKind() == ElementKind.LOCAL_VARIABLE) {
                store(init, element);
                checkTypeArguments(init, element.asType(), Map.of(), "`" + element.getSimpleName() + "`");
                checkCallbackStore(init, element.asType());
            } else if (element.getKind() == ElementKind.FIELD) {
                checkProperty(init, element);
            }
            if (element.getKind() == ElementKind.LOCAL_VARIABLE && !reassigned.contains(element)
                    && declaredBound(element.asType()) instanceof DeclaredType functional
                    && functional.asElement() instanceof TypeElement iface && elements.isFunctionalInterface(iface)) {
                callbackModels.put(element, callbackModel(init));
            }
            return null;
        }

        @Override
        public Void visitAssignment(AssignmentTree assignment, Void unused) {
            super.visitAssignment(assignment, unused);
            Element target = element(assignment.getVariable());
            if (target == null) {
                return null;
            }
            if (target instanceof VariableElement field && field.getKind() == ElementKind.FIELD) {
                if (fieldRootOrigin(field) == Origin.NONE) {
                    reportValue(assignment.getExpression(), assignment.getExpression(), false,
                            ", but Java field `" + field.getSimpleName() + "` requires a non-null value");
                }
                checkArrayFieldAssignment(field, assignment.getVariable(), assignment.getExpression());
            }
            if (inferredLocals.contains(target) && initialShapes.containsKey(target)) {
                checkFrozenAssignment(assignment.getExpression(), target);
            }
            if (inferredLocals.contains(target) && target.asType().getKind().isPrimitive()) {
                checkUnboxing(assignment.getExpression(), true);
            } else if (nonNullLocals.contains(target)) {
                storeInInferred(assignment.getExpression(), target);
            } else if (inferredLocals.contains(target)) {
                state.locals.put(target, origin(assignment.getExpression()));
                mergeInferredShape(assignment.getExpression(), target);
            } else if (target.getKind() == ElementKind.LOCAL_VARIABLE) {
                store(assignment.getExpression(), target);
                checkRaw(assignment.getExpression(), target.asType());
                checkCallbackStore(assignment.getExpression(), target.asType());
            } else if (isAxolotlCode(target)) {
                checkProperty(assignment.getExpression(), target);
            } else if (assignment.getVariable() instanceof MemberSelectTree select) {
                checkTypeArgumentField(select, target, assignment.getExpression());
            }
            return null;
        }

        /**
         * A top-level `val` without a written type gets the type javac infers, without the `?` of its
         * type arguments, so only the type arguments that Java gives are checked, as a written type.
         */
        private void checkProperty(ExpressionTree value, Element property) {
            checkCallbackStore(value, property.asType());
            String name = "`" + property.getSimpleName() + "`";
            checkValue(value, property.asType(), property, true, name + " is not nullable");
            checkJavaTypeArguments(value, property.asType(), Map.of(), name);
            checkRaw(value, property.asType());
            // `val xs: List<String?> = rows |> map { it.get("a") }`: javac infers the value without the `?` it has.
            if (property.asType() instanceof DeclaredType type && type.asElement() instanceof TypeElement element) {
                TypeMirror valueType = typeOf(value);
                if (fitsInferred(value, shapeAs(shapeOf(valueType, Map.of()), valueType, element, SupertypeView.JAVAC),
                        shapeAs(shape(value), valueType, element), shapeOf(type, Map.of()))) {
                    typedStores.add(value);
                }
            }
        }

        /**
         * `val s: List<String> = RawJ.raw()`: javac converts a raw type that Java code gives to any
         * type arguments with only a warning, and a value of another type fails later with a cast. A raw
         * `ArrayList()` in Axolotl code is reported where it is written.
         */
        private void checkRaw(ExpressionTree value, TypeMirror declared) {
            Element source = element(value);
            boolean fromJava = source != null && (source.getKind() == ElementKind.METHOD || source.getKind() == ElementKind.FIELD)
                    && !isAxolotlCode(source);
            if (!fromJava || !(typeOf(value) instanceof DeclaredType type) || !type.getTypeArguments().isEmpty()
                    || ((TypeElement) type.asElement()).getTypeParameters().isEmpty()
                    || !(declared instanceof DeclaredType wanted) || wanted.getTypeArguments().stream().allMatch(NullChecker::anything)) {
                return;
            }
            String raw = type.asElement().getSimpleName().toString();
            String message = describeRaw(value) + " has the raw type `" + raw + "`, so its type arguments may be anything, but "
                    + "it goes where `" + Messages.axlType(declared.toString()) + "` is expected; use Java code that gives `"
                    + raw + "` its type arguments";
            if (reporting) {
                reports.add(new Report(RAW_PREFIX + message, position(value), value, unit));
            }
        }

        private String describeRaw(ExpressionTree value) {
            ExpressionTree e = unwrap(value);
            if (e instanceof MethodInvocationTree) {
                return "the result of `" + name(e) + "`";
            }
            return e instanceof MemberSelectTree || e instanceof IdentifierTree ? "the value of `" + name(e) + "`" : "the value";
        }

        /** `var s = "x"` takes the type of its first value, which has no `?` when that value is not null. */
        private void storeInInferred(ExpressionTree value, Element local) {
            String name = local.getSimpleName().toString();
            String type = Messages.simpleNames(Messages.axlType(local.asType().toString()));
            report(value, origin(value), false, describe(value) + ", but `" + name + "` has the type of its first value, `"
                    + type + "`, which is not nullable; declare it `var " + name + ": " + type + "? = ...`");
            mergeInferredShape(value, local);
        }

        private void mergeInferredShape(ExpressionTree value, Element local) {
            inferredAssignments.computeIfAbsent(local, l -> new HashSet<>()).add(value);
            Shape given = shape(value).nonNull();
            Shape projected = projectConditionalShape(given, typeOf(value), local.asType(), new HashSet<>());
            if (projected == null && (given.hasOwners() || shapeOf(local.asType(), Map.of()).hasOwners()
                    || shapes.getOrDefault(local, Shape.NONE).hasOwners())) {
                report(value, Origin.HIDDEN, false,
                        "cannot preserve intersection nullability on this assignment; use a value with a concrete compatible layout");
                return;
            }
            shapes.merge(local, projected == null ? given : projected, Shape::or);
        }

        /** NullAway ignores the declared types of locals, so a store into a local without `?` is checked here. */
        private void store(ExpressionTree value, Element local) {
            TypeMirror type = local.asType();
            boolean nullable = PlatformValues.isNullable(local, type) || nullableLocals.contains(local) || openTypeVariable(type);
            if (type.getKind().isPrimitive()) {
                // NullAway checks unboxing, unlike stores.
                checkUnboxing(value, true);
            } else if (!nullable && report(value, origin(value), false,
                    describe(value) + ", but `" + local.getSimpleName() + "` is not nullable; " + FIX)) {
                state.locals.put(local, Origin.NONE);
            } else {
                state.locals.put(local, nullable ? storedOrigin(value, local) : Origin.NONE);
            }
        }

        /**
         * NullAway takes a value from Java code without nullness annotations as not null, also in a local written with `?`.
         * Such a local may be null because of its type, so strict mode has nothing to add there.
         */
        private Origin storedOrigin(ExpressionTree value, Element local) {
            Origin origin = origin(value);
            boolean written = nullableLocals.contains(local) || PlatformValues.isNullable(local, local.asType());
            return origin == Origin.NONE && fromUnannotated(value) || origin == Origin.PLATFORM && written ? Origin.UNANNOTATED : origin;
        }

        /** Whether the value may come from Java code without nullness annotations, also through `?:`, `if` or `when`. */
        private boolean fromUnannotated(ExpressionTree value) {
            ExpressionTree e = unwrap(value);
            if (e instanceof ConditionalExpressionTree c) {
                return fromUnannotated(c.getTrueExpression()) || fromUnannotated(c.getFalseExpression());
            }
            if (e instanceof SwitchExpressionTree tree) {
                return yielded(tree).stream().anyMatch(this::fromUnannotated);
            }
            if (e instanceof AssignmentTree assignment) {
                return fromUnannotated(assignment.getExpression());
            }
            if (elvisFallback(e) != null) {
                return fromUnannotated(elvisFallback(e));
            }
            Element element = element(e);
            boolean returnsWritten = e instanceof MethodInvocationTree call && element instanceof ExecutableElement method
                    && returnsWrittenTypeArgument(call, method);
            return PlatformValues.isPlatform(element, trusted) && !returnsWritten;
        }

        /** `b` of `a ?: b`, which becomes `Nulls.or(a, () -> b)`, or null. */
        private ExpressionTree elvisFallback(ExpressionTree e) {
            return e instanceof MethodInvocationTree call && call.getArguments().size() == 2
                    && element(call) instanceof ExecutableElement method && method.getSimpleName().contentEquals("or")
                    && isRuntime(method) && unwrap(call.getArguments().get(1)) instanceof LambdaExpressionTree fallback
                    && fallback.getBody() instanceof ExpressionTree body ? body : null;
        }

        /** `X` of `attempt X else e -> throw Y`, which becomes `Attempts.orThrow(() -> X, ...)`, or null for anything else. */
        private ExpressionTree thrownAttempt(ExpressionTree e) {
            return e instanceof MethodInvocationTree call && !call.getArguments().isEmpty()
                    && element(call) instanceof ExecutableElement method && method.getSimpleName().contentEquals("orThrow")
                    && isRuntime(method) && unwrap(call.getArguments().getFirst()) instanceof LambdaExpressionTree lambda
                    && lambda.getBody() instanceof ExpressionTree body ? body : null;
        }

        @Override
        public Void visitCompoundAssignment(CompoundAssignmentTree assignment, Void unused) {
            super.visitCompoundAssignment(assignment, unused);
            if (!isString(assignment.getVariable())) {
                checkUnboxing(assignment.getVariable(), true);
                checkUnboxing(assignment.getExpression(), true);
            } else {
                checkConcatenated(assignment, assignment.getExpression());
            }
            return null;
        }

        /**
         * Java writes a null in a string `+` as the text `null`, which is never what `"Hello, " + name` meant. A value of
         * a type variable is left alone: generic code that shows a value shows what it holds.
         */
        private void checkConcatenated(ExpressionTree concatenation, ExpressionTree operand) {
            Origin origin = origin(operand);
            if (origin == Origin.NONE || origin == Origin.OPEN || isPrimitive(operand)) {
                return;
            }
            String text = axlText(operand);
            String value = text != null && text.length() <= 60 ? text : "value";
            String defaulted = "(" + value + " ?: \"\")";
            String operator = "+";
            String fix = elvisFix(concatenation, operand);
            String kept = "String.valueOf(" + value + ")";
            if (concatenation instanceof CompoundAssignmentTree assignment) {
                String variable = axlText(assignment.getVariable());
                operator = "+=";
                fix = (variable != null ? variable : "text") + " += " + defaulted;
                kept = (variable != null ? variable : "text") + " += " + kept;
            } else if (fix == null && concatenation instanceof BinaryTree binary) {
                fix = binary.getLeftOperand() == operand ? defaulted + " + " + otherPart(binary.getRightOperand())
                        : otherPart(binary.getLeftOperand()) + " + " + defaulted;
            }
            String receiver = unwrap(operand) instanceof MethodInvocationTree call && call.getArguments().isEmpty()
                    && element(call) instanceof ExecutableElement method && isThrowable(method.getEnclosingElement())
                    && (method.getSimpleName().contentEquals("getMessage") || method.getSimpleName().contentEquals("getLocalizedMessage"))
                    && call.getMethodSelect() instanceof MemberSelectTree select ? axlText(select.getExpression()) : null;
            // The fix for `"Hello, " + name ?: "stranger"` keeps the fallback, which is not empty.
            String empty = fix.endsWith(defaulted) || fix.startsWith(defaulted) ? ", which writes nothing for null" : "";
            String advice = receiver != null && text != null
                    ? "write `" + fix + "`" + empty + ", or `" + receiver + ".toString()` in place of `"
                    + text + "`, which gives the class of the exception and its message when it has one"
                    : "give a default in parentheses, as in `" + fix + "`" + empty + ", or write `" + kept
                    + "`, which keeps the text `null`";
            report(operand, origin, false, describe(operand) + ", but `" + operator + "` would write it as the text `null`; " + advice);
        }

        // The parameter of the lambda that `?.` becomes while its body is written as .axl code, or null.
        private String safeCallParameter;

        /** The other side of a `+` in a suggested fix: a short literal or a name as written, `"..."` for anything else. */
        private String otherPart(ExpressionTree other) {
            ExpressionTree e = unwrap(other);
            String text = e instanceof LiteralTree || e instanceof IdentifierTree ? axlText(e) : null;
            return text != null && text.length() <= 24 ? text : "\"...\"";
        }

        /**
         * The value as the .axl code writes it, as in `item.id()`, `next(lines, 0)` or `result.value()`; null when the
         * generated code does not tell, as for the translator's temporaries, lambdas and `?.`.
         */
        private String axlText(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            if (e instanceof IdentifierTree identifier) {
                if (recordParts.containsKey(element(e))) {
                    return recordParts.get(element(e)).name();
                }
                if (identifier.getName().contentEquals(Objects.requireNonNullElse(safeCallParameter, ""))) {
                    return SAFE_CALL;
                }
                // `x$e1` holds the subject of `when (val x = ...)` and `x$1` a narrowed `x`.
                String name = identifier.getName().toString().replaceAll("\\$e?\\d+$", "");
                return name.isEmpty() || name.contains("$") ? null : name;
            }
            if (e instanceof LiteralTree) {
                return e.toString();
            }
            ExpressionTree tried = tried(e);
            if (tried != null) {
                String result = ((MethodInvocationTree) e).getArguments().getFirst() == tried ? axlText(tried) : null;
                return result == null ? null : result + ".value()";
            }
            if (e instanceof MemberSelectTree select) {
                String target = receiverText(select.getExpression());
                return target == null ? null : target + select.getIdentifier();
            }
            if (!(e instanceof MethodInvocationTree call) || !call.getTypeArguments().isEmpty()
                    || !(element(call) instanceof ExecutableElement method)) {
                return null;
            }
            if (isRuntime(method)) {
                // `Nulls.box(x)` only gives `x` a boxed type, and `Nulls.map(x, $n1 -> $n1.trim())` is `x?.trim()`.
                if (method.getSimpleName().contentEquals("map") && call.getArguments().size() == 2
                        && unwrap(call.getArguments().get(1)) instanceof LambdaExpressionTree lambda
                        && lambda.getParameters().size() == 1 && lambda.getBody() instanceof ExpressionTree body) {
                    String target = axlText(call.getArguments().getFirst());
                    String outer = safeCallParameter;
                    safeCallParameter = lambda.getParameters().getFirst().getName().toString();
                    String rest = axlText(body);
                    safeCallParameter = outer;
                    return target == null || rest == null || !rest.startsWith(SAFE_CALL + ".") || rest.indexOf(SAFE_CALL, 1) >= 0 ? null
                            : target + "?" + rest.substring(SAFE_CALL.length());
                }
                return method.getSimpleName().contentEquals("box") && call.getArguments().size() == 1
                        ? axlText(call.getArguments().getFirst()) : null;
            }
            String target = call.getMethodSelect() instanceof MemberSelectTree select
                    ? receiverText(select.getExpression()) : "";
            List<String> arguments = new ArrayList<>();
            for (ExpressionTree argument : call.getArguments()) {
                arguments.add(axlText(argument));
            }
            return target == null || arguments.contains(null) ? null
                    : target + method.getSimpleName() + "(" + String.join(", ", arguments) + ")";
        }

        /** `item.` before a member, `List.` for a class, nothing for `this`; null when the receiver cannot be written. */
        private String receiverText(ExpressionTree receiver) {
            ExpressionTree e = unwrap(receiver);
            if (e instanceof IdentifierTree identifier && identifier.getName().contentEquals("this")) {
                return "";
            }
            if (isTypeName(e)) {
                return element(e).getKind() == ElementKind.PACKAGE ? null : element(e).getSimpleName() + ".";
            }
            String text = axlText(e);
            return text == null ? null : text + ".";
        }

        /**
         * `"Hello, " + (name ?: "stranger")` for `"Hello, " + name ?: "stranger"`, where `?:` binds looser than `+` and
         * gets the concatenation, which is never null; null when the expressions are not that simple.
         */
        private String elvisFix(ExpressionTree concatenation, ExpressionTree operand) {
            TreePath parent = getCurrentPath().getParentPath();
            while (parent != null && parent.getLeaf() instanceof ParenthesizedTree) {
                parent = parent.getParentPath();
            }
            if (parent == null || !(parent.getLeaf() instanceof MethodInvocationTree call) || call.getArguments().isEmpty()
                    || unwrap(call.getArguments().getFirst()) != concatenation || elvisFallback(call) == null
                    || !(concatenation instanceof BinaryTree binary) || binary.getRightOperand() != operand) {
                return null;
            }
            ExpressionTree fallback = unwrap(elvisFallback(call));
            ExpressionTree left = unwrap(binary.getLeftOperand());
            boolean simple = Stream.of(left, unwrap(operand), fallback)
                    .allMatch(e -> e instanceof IdentifierTree || e instanceof LiteralTree);
            return simple ? left + " + (" + unwrap(operand) + " ?: " + fallback + ")" : null;
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree select, Void unused) {
            // A chain may read the result of a lambda in its receiver before any local stores it.
            super.visitMemberSelect(select, unused);
            ExpressionTree target = select.getExpression();
            Element targetElement = element(target);
            boolean isTypeOrPackage = targetElement != null
                    && (targetElement.getKind().isClass() || targetElement.getKind().isInterface()
                    || targetElement.getKind() == ElementKind.PACKAGE);
            if (!isTypeOrPackage && origin(target) == Origin.UNANNOTATED && writtenNullable(unwrap(target))) {
                // The words NullAway's report gets for a local written with `?`.
                String name = name(unwrap(target));
                report(select, Origin.UNANNOTATED, false, "value `" + name + "` may be null: use `?.`, `?:` or check `if ("
                        + name + " != null)`");
            } else if (!isTypeOrPackage) {
                reportValue(select, target, true, "");
            }
            return null;
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
            super.visitMethodInvocation(call, unused);
            if (!(element(call) instanceof ExecutableElement method)) {
                return null;
            }
            checkWrittenArguments(call, method);
            checkMapResult(call, method);
            if (isAxolotlCode(method)) {
                checkArguments(method, call.getArguments(), writtenMethodRoots(call, method));
                checkStoredCallbacks(method, call.getArguments());
            } else {
                checkPrimitiveArguments(method, call.getArguments());
                checkNullRejecting(call, method);
                checkFunctionArguments(call, method);
                checkExplicitCallbackResults(method, call.getArguments());
            }
            if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                ExpressionTree receiver = select.getExpression();
                if (method.getEnclosingElement() instanceof TypeElement owner) {
                    checkTypeArgumentParameters(receiverBindings(receiver, method), asSuper(typeOf(receiver), owner),
                            method, call.getArguments());
                }
                if (method.getSimpleName().contentEquals("sorted") && naturalOrder(call.getArguments()) && isStream(receiver)) {
                    reportElements(call, shape(receiver).arg(0), "`sorted` compares them");
                }
                String collection = method.getSimpleName().contentEquals("collect") && call.getArguments().size() == 1
                        && isStream(receiver) ? rejectingCollection(call.getArguments().getFirst()) : null;
                if (collection != null) {
                    reportElements(call, shape(receiver).arg(0), "`" + collection + "` does not take null");
                }
            } else if (method.getModifiers().contains(Modifier.STATIC)) {
                checkTypeArgumentParameters(Map.of(), null, method, call.getArguments());
                checkFactoryArguments(method, call.getArguments());
                if (method.getSimpleName().contentEquals("sort") && call.getArguments().size() == 1
                        && erasedName(method.getEnclosingElement().asType()).equals("java.util.Collections")) {
                    reportElements(call, elementShape(call.getArguments().getFirst()), "`sort` compares them");
                }
            }
            // `x!!` throws for null, so `x` is not null after it, as after a null check, also within the expression.
            if (isRequireNonNull(method) && call.getArguments().size() == 1) {
                markNonNull(call.getArguments().getFirst());
            }
            return null;
        }

        /**
         * In {@code $p1.add(Attempts.<T>mappedValue($t1))}, T describes the destination.
         * Older generated loops use an explicit type argument on unwrap instead.
         */
        private void checkMapResult(MethodInvocationTree call, ExecutableElement method) {
            if (call.getTypeArguments().size() != 1
                    || !(method.getSimpleName().contentEquals("mappedValue") || method.getSimpleName().contentEquals("unwrap"))
                    || call.getArguments().size() != 1 || !declaredIn(method, "axl.lang.Attempts")
                    || !(call.getArguments().getFirst() instanceof IdentifierTree result)
                    || !result.getName().toString().startsWith("$t")) {
                return;
            }
            TypeMirror source = declaredBound(typeOf(result));
            TypeElement resultClass = elements.getTypeElement("axl.lang.Result");
            Shape payload = shapeAs(shape(result).or(shapeOf(source, Map.of())), source, resultClass).arg(0);
            TypeMirror type = typeOf(call);
            DeclaredType producer = asSuper(source, resultClass);
            if (producer != null && producer.getTypeArguments().size() == 2) {
                TypeMirror value = producer.getTypeArguments().getFirst();
                payload = resultPart(payload, value, type, SupertypeView.MAPPED_VALUE);
                // Without NullAway javac 21 can lose @Nullable on the upper bound of
                // the capture of Result<?, E>. The temporary still has the wildcard.
                if (captured(value) && element(result) instanceof VariableElement local) {
                    DeclaredType declared = asSuper(declaredBound(local.asType()), resultClass);
                    if (declared != null && !declared.getTypeArguments().isEmpty()
                            && declared.getTypeArguments().getFirst() instanceof WildcardType wildcard
                            && wildcard.getExtendsBound() == null) {
                        payload = payload.withRoot(true, false);
                    }
                }
            }
            Shape written = shapeOf(call.getTypeArguments().getFirst()).or(shapeOf(type, Map.of()));
            Shape wanted = openWildcards(type, written);
            boolean losesNulls = payload.losesQuestionMark(wanted);
            if (payload.nullable() && !wanted.nullable()) {
                report(call, Origin.HIDDEN, false, Messages.NULLABLE_MAP_RESULT);
            } else if (losesNulls || payload.lacksQuestionMark(nullableRequirements(type, written), true)) {
                // NullAway can diagnose the argument of a fresh Ok directly on the previous line.
                ExpressionTree mapper = tried(call);
                Tree at = losesNulls && mapper instanceof NewClassTree ? mapper : call;
                report(at, Origin.HIDDEN, false, "`mapResult` changes the nullability of a nested type argument. "
                        + "Keep the same `?` annotations inside the list element type as in the successful value");
            } else if (payload.fromJava() && !wanted.nullable() || payload.losesJavaArgument(wanted)) {
                report(call, Origin.PLATFORM, false, "the successful value of `mapResult` comes from Java without nullness "
                        + "annotations and may contain null where the list requires a non-null value. "
                        + "Check the value in the mapper or annotate the Java type arguments");
            }
        }

        private void reportElements(MethodInvocationTree call, Shape elements, String problem) {
            Origin origin = elements.nullable() ? Origin.HIDDEN : elements.fromJava() ? Origin.PLATFORM : Origin.NONE;
            String may = origin == Origin.PLATFORM ? "the elements come from Java code without nullness annotations and may be null"
                    : "the elements may be null";
            report(call, origin, false, may + ", and " + problem + "; " + DROP_NULLS);
        }

        /** `Collectors.toCollection(TreeSet::new)`: the simple name of a created collection that rejects null, or null. */
        private String rejectingCollection(ExpressionTree collector) {
            if (!(unwrap(collector) instanceof MethodInvocationTree call) || call.getArguments().size() != 1
                    || !(element(call) instanceof ExecutableElement method)
                    || !method.getSimpleName().contentEquals("toCollection") || !declaredIn(method, "java.util.stream.Collectors")) {
                return null;
            }
            ExpressionTree supplier = unwrap(call.getArguments().getFirst());
            if (supplier instanceof LambdaExpressionTree lambda && lambda.getBody() instanceof ExpressionTree body) {
                supplier = unwrap(body);
            }
            Element created = supplier instanceof MemberReferenceTree || supplier instanceof NewClassTree ? element(supplier) : null;
            if (!(created instanceof ExecutableElement constructor) || constructor.getKind() != ElementKind.CONSTRUCTOR
                    || !(constructor.getEnclosingElement() instanceof TypeElement type)) {
                return null;
            }
            return NULL_REJECTING.contains(type.getQualifiedName() + ".add") ? type.getSimpleName().toString() : null;
        }

        @Override
        public Void visitNewClass(NewClassTree newClass, Void unused) {
            super.visitNewClass(newClass, unused);
            // A `new` of an interface or abstract class has no constructor, only javac's own error symbol.
            if (!(trees.getElement(getCurrentPath()) instanceof ExecutableElement constructor)
                    || !(constructor.getEnclosingElement() instanceof TypeElement created)) {
                return null;
            }
            if (isAxolotlCode(constructor)) {
                checkArguments(constructor, newClass.getArguments());
                checkStoredCallbacks(constructor, newClass.getArguments());
            } else {
                checkPrimitiveArguments(constructor, newClass.getArguments());
                checkNullRejecting(constructor, newClass.getArguments(),
                        rejectedCount(created.getQualifiedName() + ".new", constructor));
                checkExplicitCallbackResults(constructor, newClass.getArguments());
            }
            if (newClass.getIdentifier() instanceof ParameterizedTypeTree generic && !newClass.getArguments().isEmpty()
                    && typeOf(newClass) instanceof DeclaredType createdType) {
                if (!generic.getTypeArguments().isEmpty()) {
                    checkTypeArgumentParameters(typeBindings(created, shapeOf(generic)), createdType, constructor, newClass.getArguments());
                }
                Map<Element, Shape> fixed = constructorBindings(getCurrentPath(), created, generic, createdType);
                if (!fixed.isEmpty()) {
                    checkConstructorVariables(newClass, created, fixed, constructor, !generic.getTypeArguments().isEmpty());
                }
            }
            String owner = created.getQualifiedName().toString();
            if ((owner.equals("axl.lang.Ok") || owner.equals("axl.lang.Err")) && newClass.getArguments().size() == 1) {
                TypeMirror target = targetTypeArg(getCurrentPath(), owner.equals("axl.lang.Ok") ? 0 : 1);
                ExpressionTree value = newClass.getArguments().getFirst();
                if (target != null && !nullableAnnotated(target) && !passesOn(value, target)) {
                    reportValue(value, value, !resultOfLambda(getCurrentPath()), ", but the result type has no `?` there");
                }
            }
            return null;
        }

        /** Only closed arguments constrain a constructor call. A diamond can get them from its target. */
        private Map<Element, Shape> constructorBindings(TreePath path, TypeElement created, ParameterizedTypeTree generic,
                                                        DeclaredType createdType) {
            Map<Element, Shape> fixed = new HashMap<>();
            if (!generic.getTypeArguments().isEmpty()) {
                Map<Element, Shape> bindings = typeBindings(created, shapeOf(generic));
                for (TypeParameterElement variable : created.getTypeParameters()) {
                    TypeMirror argument = writtenType(created, createdType, (TypeVariable) variable.asType());
                    if (argument != null && closedWrittenType(argument)) { fixed.put(variable, bindings.get(variable)); }
                }
            } else if (!createdType.getTypeArguments().isEmpty()
                    && createdType.getTypeArguments().stream().allMatch(RawTypes::isObject)
                    && targetType(path) instanceof DeclaredType target) {
                RawTypes.objectArguments(types, created, target).forEach((variable, argument) ->
                        fixed.put(variable, shapeOf(argument, Map.of())));
            }
            return fixed;
        }

        /** A constructor's fixed class arguments constrain both a bare T and a container such as List<T>. */
        private void checkConstructorVariables(NewClassTree creation, TypeElement created, Map<Element, Shape> fixed,
                                               ExecutableElement constructor, boolean explicit) {
            List<? extends ExpressionTree> args = creation.getArguments();
            Set<Element> open = openTypeVariables(constructor).keySet();
            open.removeAll(fixed.keySet());
            for (int i = 0; i < args.size(); i++) {
                TypeMirror parameter = restoredElementParameterType(constructor, i, args);
                if (!dependsOnCallVariables(parameter, fixed.keySet()) || dependsOnCallVariables(parameter, open)) { continue; }
                Shape wanted = shapeOf(parameter, fixed);
                ExpressionTree value = args.get(i);
                // Report at the same expression as the existing diamond inference or written argument check.
                Tree at = explicit || isRuntime(constructor) ? value : creation;
                if (parameter instanceof TypeVariable variable && !wanted.nullable() && (!explicit || isNullMarked(constructor))) {
                    VariableElement slot = constructor.getParameters().get(Math.min(i, constructor.getParameters().size() - 1));
                    if (!PlatformValues.isNullable(slot, parameter)) {
                        reportValue(at, value, false, ", but the type argument for `" + variable.asElement().getSimpleName()
                                + "` in `" + created.getSimpleName() + "` does not accept null");
                    }
                }
                if (parameter instanceof DeclaredType declared) {
                    constructorInputs(value, false, new HashSet<>(), (arm, stored) ->
                            checkConstructorInput(arm, stored, at, created, declared, wanted, fixed.keySet()));
                }
            }
        }

        /** A constructor can keep either branch. Joining their shapes first would hide an unsafe write. */
        private void constructorInputs(ExpressionTree expression, boolean stored, Set<Element> seen,
                                       BiConsumer<ExpressionTree, Boolean> check) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree choice) {
                inBranch(choice.getCondition(), true, () -> {
                    constructorInputs(choice.getTrueExpression(), stored, seen, check);
                    return null;
                });
                inBranch(choice.getCondition(), false, () -> {
                    constructorInputs(choice.getFalseExpression(), stored, seen, check);
                    return null;
                });
            } else if (value instanceof SwitchExpressionTree choice) {
                yielded(choice).forEach(arm -> constructorInputs(arm, stored, seen, check));
            } else {
                // A when expression can be lifted into a final var before the constructor call.
                Element local = value instanceof IdentifierTree ? element(value) : null;
                if (inferredLocals.contains(local) && !reassigned.contains(local) && initializers.containsKey(local)) {
                    ExpressionTree init = unwrap(initializers.get(local));
                    if (init instanceof ConditionalExpressionTree || init instanceof SwitchExpressionTree || init instanceof IdentifierTree) {
                        if (seen.add(local)) { constructorInputs(init, true, seen, check); }
                        return;
                    }
                }
                check.accept(value, stored);
            }
        }

        private void checkConstructorInput(ExpressionTree value, boolean stored, Tree at, TypeElement created,
                                           DeclaredType parameter, Shape wanted, Set<Element> fixed) {
            if (!(parameter.asElement() instanceof TypeElement type)
                    || typeOf(value) == null || typeOf(value).getKind() == TypeKind.NULL) { return; }
            if (value instanceof LambdaExpressionTree || value instanceof MemberReferenceTree) {
                if (elements.isFunctionalInterface(type)) {
                    checkWrittenLambdaInputs(value, type, wanted);
                    if (dependsOnCallVariables(functionResult(parameter), fixed)) {
                        checkWrittenCallbackResult(value, parameter, wanted);
                    }
                }
                return;
            }
            Shape given = constructorInput(value, type);
            Shape required = nullableRequirements(parameter, wanted);
            if (given.losesQuestionMark(lowerWildcardValues(parameter, openWildcards(parameter, wanted)))) {
                report(at, Origin.HIDDEN, false, "a type argument of the value may be null, but `"
                        + created.getSimpleName() + "` needs a non-null type argument there; add `?` to the target type argument");
            } else if (given.lacksQuestionMark(required, true)
                    && (stored || given.lacksQuestionMark(required.fixedParts(inferredParts(value, type, 0)), true))) {
                report(at, Origin.HIDDEN, false, "`" + created.getSimpleName()
                        + "` could store null through this argument; keep the same type argument nullability");
            }
        }

        /** Keep the bounds of a constructor input before javac widens it to the formal parameter type. */
        private Shape constructorInput(ExpressionTree value, TypeElement target) {
            TypeMirror layout = declaredBound(typeOf(value));
            Shape result = shape(value).or(shapeOf(layout, Map.of()));
            if (layout instanceof DeclaredType type && type.asElement() instanceof TypeElement owner) {
                for (int i = 0; i < type.getTypeArguments().size(); i++) {
                    TypeMirror part = type.getTypeArguments().get(i);
                    if (nonNullAnnotated(part)) { continue; }
                    boolean capture = captured(part);
                    WildcardType wildcard = part instanceof WildcardType w ? w : capture ? ClassfileTypes.wildcard(part) : null;
                    boolean nullable = openTypeVariable(part);
                    // Without javac exports, an Object upper bound alone cannot rule out an unbounded wildcard.
                    boolean unbounded = wildcard != null ? wildcard.getExtendsBound() == null
                            : capture && RawTypes.isObject(((TypeVariable) part).getUpperBound());
                    if (unbounded && i < owner.getTypeParameters().size()) {
                        nullable |= !isNullMarked(owner) || ClassfileTypes.bounds(owner.getTypeParameters().get(i), types)
                                .stream().allMatch(NullChecker::nullableAnnotated);
                    }
                    if (nullable) { result = result.withArg(i, result.arg(i).withRoot(true, false)); }
                }
            }
            return shapeAs(result, layout, target);
        }

        @Override
        public Void visitReturn(ReturnTree ret, Void unused) {
            super.visitReturn(ret, unused);
            if (ret.getExpression() == null) {
                return null;
            }
            for (TreePath p = getCurrentPath().getParentPath(); p != null; p = p.getParentPath()) {
                if (p.getLeaf() instanceof LambdaExpressionTree lambda) {
                    if (blockResults.containsKey(lambda)) {
                        rememberReturn(blockResults.get(lambda), ret.getExpression(), null, new ReturnPath());
                    }
                    checkLambdaResult(p, ret.getExpression());
                    return null;
                }
                if (p.getLeaf() instanceof MethodTree && trees.getElement(p) instanceof ExecutableElement method) {
                    checkValue(ret.getExpression(), method.getReturnType(), method, true, "the function does not return null");
                    checkTypeArguments(ret.getExpression(), method.getReturnType(), Map.of(), "the result type");
                    return null;
                }
            }
            return null;
        }

        @Override
        public Void visitUnary(UnaryTree unary, Void unused) {
            super.visitUnary(unary, unused);
            checkUnboxing(unary.getExpression(), true);
            return null;
        }

        @Override
        public Void visitIf(IfTree ifTree, Void unused) {
            scan(ifTree.getCondition(), null);
            checkUnboxing(ifTree.getCondition(), true);
            State before = new State(state);
            narrow(ifTree.getCondition(), true);
            scan(ifTree.getThenStatement(), null);
            State afterThen = state;
            state = new State(before);
            narrow(ifTree.getCondition(), false);
            if (ifTree.getElseStatement() != null) {
                scan(ifTree.getElseStatement(), null);
            }
            State afterElse = state;
            // A branch that always leaves contributes nothing to what follows.
            if (exits(ifTree.getThenStatement())) {
                state = afterElse;
            } else if (ifTree.getElseStatement() != null && exits(ifTree.getElseStatement())) {
                state = afterThen;
            } else {
                state = merged(afterThen, afterElse);
            }
            return null;
        }

        @Override
        public Void visitSwitch(SwitchTree tree, Void unused) {
            return cases(tree.getExpression(), tree.getCases(), false);
        }

        @Override
        public Void visitSwitchExpression(SwitchExpressionTree tree, Void unused) {
            return cases(tree.getExpression(), tree.getCases(), isPrimitive(tree));
        }

        /**
         * Each branch starts from what was known before the switch; what follows may come from any of them.
         *
         * @param promoted whether the switch has a primitive type, so that Java unboxes what its branches give
         */
        private Void cases(ExpressionTree selector, List<? extends CaseTree> cases, boolean promoted) {
            scan(selector, null);
            // NullAway checks the selector, but not for values from Java code without annotations.
            if (!takesNull(cases)) {
                reportValue(selector, selector, true, ", but `when` needs a value to test");
            }
            State entry = new State(state);
            boolean hasDefault = cases.stream().anyMatch(c -> c.getLabels().stream().anyMatch(l -> l instanceof DefaultCaseLabelTree));
            State result = hasDefault ? null : entry;
            Element subject = narrowable(selector);
            if (subject != null && BOXES.contains(erasedName(typeOf(selector)))) {
                switchedBoxes.add(subject);
            }
            for (CaseTree branch : cases) {
                state = new State(entry);
                if (subject != null && !takesNull(List.of(branch))) {
                    // Null goes to the `case null` branch, or the switch throws before any branch.
                    markNonNull(selector);
                }
                for (CaseLabelTree label : branch.getLabels()) {
                    if (label instanceof PatternCaseLabelTree patternLabel
                            && patternLabel.getPattern() instanceof DeconstructionPatternTree pattern) {
                        bindRecordParts(selector, pattern);
                    }
                }
                scan(branch, null);
                if (promoted) {
                    yielded(branch).forEach(this::checkPromotedBranch);
                }
                boolean leaves = branch.getBody() instanceof StatementTree body && exits(body);
                if (!leaves) {
                    result = result == null ? state : merged(result, state);
                }
            }
            if (result == null && getCurrentPath().getLeaf() instanceof SwitchTree tree) {
                noFallThrough.add(tree);
            }
            state = result == null ? entry : result;
            return null;
        }

        private static boolean takesNull(List<? extends CaseTree> cases) {
            return cases.stream().flatMap(c -> c.getExpressions().stream())
                    .anyMatch(e -> e.getKind() == Tree.Kind.NULL_LITERAL);
        }

        // A switch or a loop may have no ordinary exit, just like an if whose branches both return.
        private final Set<StatementTree> noFallThrough = Collections.newSetFromMap(new IdentityHashMap<>());

        /** A statement after which control never continues. */
        private boolean exits(StatementTree statement) {
            if (statement instanceof LabeledStatementTree labeled) { return exits(labeled.getStatement()); }
            if (noFallThrough.contains(statement)) { return true; }
            if (statement instanceof BlockTree block) {
                List<? extends StatementTree> statements = block.getStatements();
                return !statements.isEmpty() && exits(statements.getLast());
            }
            if (statement instanceof IfTree ifTree) {
                return ifTree.getElseStatement() != null && exits(ifTree.getThenStatement()) && exits(ifTree.getElseStatement());
            }
            return statement instanceof ReturnTree || statement instanceof ThrowTree || statement instanceof BreakTree
                    || statement instanceof ContinueTree;
        }

        /** A jump leaves its branch but still contributes to the loop it names. */
        private static final class Jumps {
            State breaks;
            State continues;
        }

        private final Map<Tree, Jumps> loops = new IdentityHashMap<>();

        private Jumps target(Name label, boolean isBreak) {
            for (TreePath path = getCurrentPath().getParentPath(); path != null; path = path.getParentPath()) {
                Tree tree = path.getLeaf();
                if (label != null) {
                    if (tree instanceof LabeledStatementTree named && label.equals(named.getLabel())) {
                        return loops.get(named.getStatement());
                    }
                } else {
                    if (isBreak && tree instanceof SwitchTree) { return null; }
                    if (loops.containsKey(tree)) { return loops.get(tree); }
                }
            }
            return null;
        }

        @Override
        public Void visitBreak(BreakTree jump, Void unused) {
            Jumps loop = target(jump.getLabel(), true);
            if (loop != null) { loop.breaks = collect(loop.breaks, state); }
            return null;
        }

        @Override
        public Void visitContinue(ContinueTree jump, Void unused) {
            Jumps loop = target(jump.getLabel(), false);
            if (loop != null) { loop.continues = collect(loop.continues, state); }
            return null;
        }

        /** Snapshot the first path as the scanner can still write to its locals. */
        private State collect(State paths, State path) {
            return paths == null ? new State(path) : merged(paths, path);
        }

        @Override
        public Void visitWhileLoop(WhileLoopTree loop, Void unused) {
            loopBody(loop, loop.getCondition(), loop.getStatement(), List.of(), null);
            return null;
        }

        @Override
        public Void visitForLoop(ForLoopTree loop, Void unused) {
            scan(loop.getInitializer(), null);
            loopBody(loop, loop.getCondition(), loop.getStatement(), loop.getUpdate(), null);
            return null;
        }

        /** In a plain counting loop the first test can sometimes be decided from the two bounds. */
        private boolean startsCounting(ForLoopTree loop) {
            if (loop.getInitializer().size() != 1 || !(loop.getInitializer().getFirst() instanceof VariableTree counter)
                    || !(counter.getInitializer() instanceof LiteralTree start) || !(start.getValue() instanceof Number from)
                    || !(loop.getCondition() instanceof BinaryTree test)
                    || !(test.getRightOperand() instanceof LiteralTree end) || !(end.getValue() instanceof Number to)) {
                return false;
            }
            Element index = trees.getElement(new TreePath(getCurrentPath(), counter));
            if (index == null || !index.equals(element(test.getLeftOperand()))) { return false; }
            // Counting loops use int or long. Compare directly so a range spanning zero cannot overflow.
            return switch (test.getKind()) {
                case LESS_THAN -> from.longValue() < to.longValue();
                case LESS_THAN_EQUAL -> from.longValue() <= to.longValue();
                case GREATER_THAN_EQUAL -> from.longValue() >= to.longValue();
                default -> false;
            };
        }

        /** The generator uses do { ... } while (false) to split an if with a lifted operand. */
        @Override
        public Void visitDoWhileLoop(DoWhileLoopTree loop, Void unused) {
            Jumps jumps = new Jumps();
            loops.put(loop, jumps);
            scan(loop.getStatement(), null);
            loops.remove(loop);
            leaveLoop(loop, exits(loop.getStatement()) ? null : state, jumps.breaks);
            return null;
        }

        @Override
        public Void visitEnhancedForLoop(EnhancedForLoopTree loop, Void unused) {
            scan(loop.getExpression(), null);
            reportValue(loop.getExpression(), loop.getExpression(), true, ", but `for` needs something to go through",
                    "use `?:`, a null check or `!!`");
            Element variable = trees.getElement(new TreePath(getCurrentPath(), loop.getVariable()));
            Shape loopElements = elementShape(loop.getExpression());
            if (variable != null) {
                inferredLocals.add(variable);
                shapes.put(variable, loopElements.nonNull());
                initialShapes.putIfAbsent(variable, shapes.get(variable));
            }
            // NullAway sees the elements of an iterable whose type javac knows with its `?`.
            boolean seen = shapeAs(shapeOf(typeOf(loop.getExpression()), Map.of()), typeOf(loop.getExpression()),
                    elements.getTypeElement("java.lang.Iterable"), SupertypeView.JAVAC).arg(0).nullable();
            Origin elementOrigin = loopElements.nullable() ? (seen ? Origin.DECLARED : Origin.HIDDEN)
                    : loopElements.fromJava() ? Origin.PLATFORM : Origin.NONE;
            loopBody(loop, null, loop.getStatement(), List.of(), variable == null ? null : Map.entry(variable, elementOrigin));
            return null;
        }

        /**
         * Only fall-through and continue reach the next test, via the updates of a counting loop.
         * Check the condition and body with the stable entry state. An enclosing loop already
         * scanning without diagnostics can use the last pass directly.
         */
        private void loopBody(StatementTree loop, ExpressionTree condition, StatementTree body,
                              List<? extends StatementTree> updates, Map.Entry<Element, Origin> variable) {
            boolean forever = condition == null ? loop instanceof ForLoopTree
                    : unwrap(condition) instanceof LiteralTree literal && Boolean.TRUE.equals(literal.getValue());
            boolean nonEmpty = loop instanceof ForLoopTree count && startsCounting(count);
            State entry = state;
            boolean wasReporting = reporting;
            reporting = false;
            while (true) {
                state = new State(entry);
                if (condition != null) {
                    scan(condition, null);
                    checkUnboxing(condition, true);
                }
                State normal = forever ? null : new State(state);
                if (condition != null) { narrow(condition, true); }
                if (variable != null) { state.locals.put(variable.getKey(), variable.getValue()); }

                Jumps jumps = new Jumps();
                loops.put(loop, jumps);
                scan(body, null);
                loops.remove(loop);
                State back = jumps.continues;
                if (!exits(body)) { back = back == null ? state : merged(back, state); }
                if (back != null) {
                    state = back;
                    scan(updates, null);
                    if (!reporting) {
                        State next = merged(entry, state);
                        if (!next.equals(entry)) {
                            entry = next;
                            continue;
                        }
                    }
                }
                if (!reporting && wasReporting) {
                    reporting = true;
                    continue;
                }
                // If the first test succeeds, a later failed test can only follow a completed iteration.
                if (nonEmpty) { normal = back == null ? null : state; }
                // Only a failed test proves the negation of the condition. A break bypasses it.
                if (normal != null && condition != null) {
                    state = normal;
                    narrow(condition, false);
                    normal = state;
                }
                leaveLoop(loop, normal, jumps.breaks);
                return;
            }
        }

        private void leaveLoop(StatementTree loop, State normal, State breaks) {
            if (normal == null && breaks == null) {
                noFallThrough.add(loop);
            } else {
                state = breaks == null ? normal : normal == null ? breaks : merged(normal, breaks);
            }
        }

        @Override
        public Void visitBinary(BinaryTree binary, Void unused) {
            boolean and = binary.getKind() == Tree.Kind.CONDITIONAL_AND;
            if (!and && binary.getKind() != Tree.Kind.CONDITIONAL_OR) {
                super.visitBinary(binary, unused);
                boolean equality = binary.getKind() == Tree.Kind.EQUAL_TO || binary.getKind() == Tree.Kind.NOT_EQUAL_TO;
                boolean concatenation = isString(binary.getLeftOperand()) || isString(binary.getRightOperand());
                if (equality) {
                    // `==` unboxes only when the other side is a primitive.
                    if (isPrimitive(binary.getRightOperand())) {
                        checkComparedUnboxing(binary.getLeftOperand());
                    }
                    if (isPrimitive(binary.getLeftOperand())) {
                        checkComparedUnboxing(binary.getRightOperand());
                    }
                } else if (!concatenation) {
                    checkUnboxing(binary.getLeftOperand(), true);
                    checkUnboxing(binary.getRightOperand(), true);
                } else if (binary.getKind() == Tree.Kind.PLUS) {
                    checkConcatenated(binary, binary.getLeftOperand());
                    checkConcatenated(binary, binary.getRightOperand());
                }
                return null;
            }
            scan(binary.getLeftOperand(), null);
            checkUnboxing(binary.getLeftOperand(), true);
            State before = new State(state);
            narrow(binary.getLeftOperand(), and);
            scan(binary.getRightOperand(), null);
            checkUnboxing(binary.getRightOperand(), true);
            state = before;
            return null;
        }

        /** NullAway does not check what is thrown, and throwing null throws a NullPointerException. */
        @Override
        public Void visitThrow(ThrowTree tree, Void unused) {
            super.visitThrow(tree, unused);
            report(tree.getExpression(), origin(tree.getExpression()), false,
                    describe(tree.getExpression()) + ", but `throw` needs an exception; " + FIX);
            return null;
        }

        @Override
        public Void visitConditionalExpression(ConditionalExpressionTree conditional, Void unused) {
            scan(conditional.getCondition(), null);
            checkUnboxing(conditional.getCondition(), true);
            State before = new State(state);
            narrow(conditional.getCondition(), true);
            scan(conditional.getTrueExpression(), null);
            if (isPrimitive(conditional)) {
                checkPromotedBranch(conditional.getTrueExpression());
            }
            state = new State(before);
            narrow(conditional.getCondition(), false);
            scan(conditional.getFalseExpression(), null);
            if (isPrimitive(conditional)) {
                checkPromotedBranch(conditional.getFalseExpression());
            }
            state = before;
            checkConditionalCallableResults(conditional);
            if (declaredBound(typeOf(conditional)) instanceof DeclaredType functional && functional.asElement() instanceof TypeElement iface
                    && elements.isFunctionalInterface(iface)) {
                ExecutableType sam = (ExecutableType) types.asMemberOf(functional, functionalMethod(iface));
                ConditionalInputs expected = conditionalInputShapes(getCurrentPath(), functional);
                if (expected != null) {
                    conditionalStoredInputs(conditional, iface, sam.getParameterTypes(), expected);
                }
            }
            return null;
        }

        private record ConditionalCallableView(Shape shape, TypeMirror type) {}

        /** Nested callable inputs cannot acquire permission from only one conditional branch. */
        private void checkConditionalCallableResults(ConditionalExpressionTree conditional) {
            ExpressionTree left = conditional.getTrueExpression();
            ExpressionTree right = conditional.getFalseExpression();
            // The contextual callback checker owns lambda and method-reference parameter inference.
            if (callbackExpression(left) || callbackExpression(right)
                    || typeOf(left) == null || typeOf(right) == null
                    || typeOf(left).getKind() == TypeKind.NULL || typeOf(right).getKind() == TypeKind.NULL) { return; }
            TypeMirror common = declaredBound(typeOf(conditional));
            if (!(common instanceof DeclaredType) && !(common instanceof ArrayType)
                    && !(common instanceof IntersectionType)) { return; }
            List<ConditionalArm> leftArms = inBranch(conditional.getCondition(), true, () -> conditionalArms(left));
            List<ConditionalArm> rightArms = inBranch(conditional.getCondition(), false, () -> conditionalArms(right));
            if (leftArms == null || rightArms == null) { return; }
            boolean contextualRoot = common instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                    && elements.isFunctionalInterface(owner);
            List<? extends TypeMirror> views = common instanceof IntersectionType intersection ? intersection.getBounds() : List.of(common);
            for (TypeMirror view : views) {
                for (ConditionalArm leftArm : leftArms) {
                    for (ConditionalArm rightArm : rightArms) {
                        ConditionalCallableView supplied = conditionalCallableView(leftArm.expression(), leftArm.shape(), view, contextualRoot);
                        ConditionalCallableView required = conditionalCallableView(rightArm.expression(), rightArm.shape(), view, contextualRoot);
                        if (supplied == null || required == null) { continue; }
                        if (returnedCallableMismatch(supplied.shape(), supplied.type(), required.shape(), required.type(), new HashSet<>())
                                || returnedCallableMismatch(required.shape(), required.type(), supplied.shape(), supplied.type(), new HashSet<>())) {
                            report(conditional, Origin.HIDDEN, false,
                                    "the conditional values change nested callback input nullability; keep compatible callback input contracts");
                            return;
                        }
                    }
                }
            }
        }

        private record ConditionalArm(ExpressionTree expression, Shape shape) {}

        private List<ConditionalArm> conditionalArms(ExpressionTree expression) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree conditional) {
                List<ConditionalArm> left = inBranch(conditional.getCondition(), true, () -> conditionalArms(conditional.getTrueExpression()));
                List<ConditionalArm> right = inBranch(conditional.getCondition(), false, () -> conditionalArms(conditional.getFalseExpression()));
                if (left == null || right == null) { return null; }
                List<ConditionalArm> all = new ArrayList<>(left);
                all.addAll(right);
                return all;
            }
            if (typeOf(value) == null || typeOf(value).getKind() == TypeKind.NULL) { return List.of(); }
            Shape shape = conditionalBranchShape(value, new HashSet<>());
            return shape == null ? null : List.of(new ConditionalArm(value, shape));
        }

        /** Check every possible write before a conditional can merge input permissions. */
        private void checkFrozenAssignment(ExpressionTree value, Element target) {
            ExpressionTree expression = unwrap(value);
            if (expression instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                checkFrozenAssignment(call.getArguments().getFirst(), target);
                return;
            }
            if (expression instanceof ConditionalExpressionTree conditional) {
                inBranch(conditional.getCondition(), true, () -> { checkFrozenAssignment(conditional.getTrueExpression(), target); return null; });
                inBranch(conditional.getCondition(), false, () -> { checkFrozenAssignment(conditional.getFalseExpression(), target); return null; });
                return;
            }
            if (sameFrozenValue(value, target)) { return; }
            Shape initial = initialShapes.get(target);
            Shape assigned = frozenCallableShape(value, new HashSet<>());
            TypeMirror actual = typeOf(value);
            TypeMirror declared = target.asType();
            if (declared instanceof IntersectionType) {
                Shape projected = projectConditionalShape(intersectionCallableShape(value), actual, declared, new HashSet<>());
                if (projected == null) { projectionFailure(value, target); }
                else { assigned = projected.nonNull(); actual = declared; }
            }
            if (returnedCallableMismatch(assigned, actual, initial, declared, new HashSet<>())
                    || returnedCallableMismatch(initial, declared, assigned, actual, new HashSet<>())) {
                report(value, Origin.HIDDEN, false,
                        "the reassigned value changes callback input nullability inferred for `"
                        + target.getSimpleName() + "`; keep the same callback input contract");
            }
        }

        /** Identity assignments cannot change an input contract, including successful root assertions. */
        private boolean sameFrozenValue(ExpressionTree expression, Element target) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof IdentifierTree && target.equals(element(value))) { return true; }
            return value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && isRequireNonNull(method) && !call.getArguments().isEmpty()
                    && sameFrozenValue(call.getArguments().getFirst(), target);
        }

        /** Closed callback bounds belong to frozen input contracts, not mutable value shapes. */
        private Shape frozenCallableShape(ExpressionTree expression, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            if (typeOf(value) instanceof IntersectionType) { return intersectionCallableShape(value); }
            Shape given = shape(value).nonNull();
            Element local = element(value);
            if (value instanceof IdentifierTree && !reassigned.contains(local) && seen.add(local)
                    && initialShapes.containsKey(local)) { return initialShapes.get(local).nonNull(); }
            if (value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method) {
                if (isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                    return frozenCallableShape(call.getArguments().getFirst(), seen).nonNull();
                }
                return conditionalBoundContracts(call, method, given).nonNull();
            }
            if (value instanceof ConditionalExpressionTree conditional) {
                Shape left = inBranch(conditional.getCondition(), true,
                        () -> frozenCallableShape(conditional.getTrueExpression(), new HashSet<>(seen)));
                Shape right = inBranch(conditional.getCondition(), false,
                        () -> frozenCallableShape(conditional.getFalseExpression(), new HashSet<>(seen)));
                left = projectConditionalShape(left, typeOf(conditional.getTrueExpression()), typeOf(value), new HashSet<>());
                right = projectConditionalShape(right, typeOf(conditional.getFalseExpression()), typeOf(value), new HashSet<>());
                if (left != null && right != null) { return left.or(right).nonNull(); }
            }
            return given;
        }

        /** Frozen intersection callback contracts are separate from mutable value-shape recovery. */
        private Shape intersectionCallableShape(ExpressionTree expression) {
            return intersectionCallableShape(expression, new HashSet<>());
        }

        private Shape intersectionCallableShape(ExpressionTree expression, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            Element local = element(value);
            if (value instanceof IdentifierTree && !reassigned.contains(local) && initialShapes.containsKey(local)
                    && seen.add(local)) {
                if (local.asType() instanceof IntersectionType) { return initialShapes.get(local).nonNull(); }
                ExpressionTree initial = initializers.get(local);
                if (initial != null && typeOf(initial) != null
                        && types.isSameType(types.erasure(local.asType()), types.erasure(typeOf(initial)))) {
                    Shape restored = shape(value).restoredQualifiers(shape(initial), intersectionCallableShape(initial, seen));
                    return restored.nonNull();
                }
            }
            if (value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                return intersectionCallableShape(call.getArguments().getFirst(), seen).nonNull();
            }
            if (value instanceof ConditionalExpressionTree conditional && typeOf(value) instanceof IntersectionType) {
                Shape left = inBranch(conditional.getCondition(), true, () -> intersectionCallableShape(conditional.getTrueExpression(), new HashSet<>(seen)));
                Shape right = inBranch(conditional.getCondition(), false, () -> intersectionCallableShape(conditional.getFalseExpression(), new HashSet<>(seen)));
                left = projectConditionalShape(left, typeOf(conditional.getTrueExpression()), typeOf(value), new HashSet<>());
                right = projectConditionalShape(right, typeOf(conditional.getFalseExpression()), typeOf(value), new HashSet<>());
                if (left != null && right != null) { return left.or(right).nonNull(); }
                projectionFailure(value, null);
            }
            return callbackValueShape(expression, false).nonNull();
        }

        /** Recover stable inferred aliases without changing their declaration-time inference or layout. */
        private Shape conditionalBranchShape(ExpressionTree expression, Set<Element> seen) {
            Shape given = callbackValueShape(expression, false);
            ExpressionTree value = unwrap(expression);
            if (value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method) {
                given = conditionalBoundContracts(call, method, given);
            }
            Element local = element(value);
            if (!(value instanceof IdentifierTree) || !inferredLocals.contains(local) || !initializers.containsKey(local)) { return given; }
            // Erased callback qualifiers cannot establish every write to a mutable binary value.
            if (reassigned.contains(local) || !seen.add(local)) { return null; }
            ExpressionTree initial = initializers.get(local);
            TypeMirror initialType = typeOf(initial);
            TypeMirror aliasType = typeOf(value);
            if (initialType == null || aliasType == null
                    || !types.isSameType(types.erasure(initialType), types.erasure(aliasType))) { return given; }
            Shape before = shape(initial);
            Shape after = conditionalBranchShape(initial, seen);
            if (after == null) { return null; }
            Shape restored = given.restoredQualifiers(before, after);
            return restored.withRoot(given.nullable(), given.fromJava());
        }

        /** Closed method-variable bounds constrain comparison, independently of inferred result qualifiers. */
        private Shape conditionalBoundContracts(MethodInvocationTree call, ExecutableElement method, Shape given) {
            if (isRuntime(method) || method.getTypeParameters().isEmpty()) { return given; }
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            Map<Element, TypeMirror> layouts = new HashMap<>();
            TypeMirror returned = declarationPath(method) == null ? ClassfileTypes.returned(method, types) : method.getReturnType();
            inferredLayouts(returned, typeOf(call), variables, layouts);
            if (layouts.isEmpty()) { return given; }
            Map<Element, TypeMirror> knownLayouts = bindingLayouts(method, call.getArguments());
            knownLayouts.putAll(layouts);
            Map<Element, Shape> fixed = new HashMap<>();
            if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                fixed.putAll(receiverBindings(select.getExpression(), method));
                if (method.getEnclosingElement() instanceof TypeElement owner) {
                    inferredLayouts(owner.asType(), typeOf(select.getExpression()), new HashSet<>(owner.getTypeParameters()), knownLayouts);
                }
            }
            fixed.putAll(writtenMethodBindings(call, method));
            Map<Element, Shape> bound = bindings(fixed, method, call.getArguments(), true);
            Map<Element, Shape> contractInputs = new HashMap<>(bound);
            Map<Element, Shape> nullableValues = null;
            for (TypeParameterElement variable : method.getTypeParameters()) {
                List<? extends TypeMirror> limits = typeBounds(variable);
                if (bound.containsKey(variable) && limits.size() == 1 && nullableAnnotated(limits.getFirst())) {
                    // T can occur only inside F's bound, so ordinary result bindings may have cleared its root.
                    if (nullableValues == null) { nullableValues = bindings(fixed, method, call.getArguments(), true, true); }
                    contractInputs.put(variable, nullableValues.get(variable));
                }
            }
            Map<Element, Shape> contracts = new HashMap<>();
            for (TypeParameterElement variable : method.getTypeParameters()) {
                // Existing value/receiver/written bindings remain authoritative.
                if (bound.containsKey(variable)) { continue; }
                TypeMirror layout = closedBoundLayout(layouts.get(variable), knownLayouts,
                        Collections.newSetFromMap(new IdentityHashMap<>()));
                List<? extends TypeMirror> limits = typeBounds(variable);
                if (layout == null || limits.size() != 1) { continue; }
                TypeMirror limit = limits.getFirst();
                if (!(limit instanceof DeclaredType)) { continue; }
                TypeMirror nominal = closedBoundLayout(limit, knownLayouts,
                        Collections.newSetFromMap(new IdentityHashMap<>()));
                if (nominal == null) { continue; }
                // Reconstructed types supply positions only; qualifiers come from the original annotated bound.
                Shape required = nullableRequirements(limit, shapeOf(limit, contractInputs));
                Shape contract = projectConditionalShape(required, nominal, layout, new HashSet<>());
                if (contract != null) { contracts.put(variable, contract.nonNull()); }
            }
            return recoveredBoundContracts(returned, given, contracts);
        }

        /** Newly recovered variables have authoritative contracts, including non-null positions omitted by inference. */
        private Shape recoveredBoundContracts(TypeMirror template, Shape observed, Map<Element, Shape> contracts) {
            if (template instanceof TypeVariable variable) {
                Shape contract = contracts.get(variable.asElement());
                return contract == null ? observed : contract.withRoot(observed.nullable(), observed.fromJava());
            }
            if (template instanceof WildcardType wildcard) {
                TypeMirror limit = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
                return limit == null ? observed : recoveredBoundContracts(limit, observed, contracts);
            }
            Shape result = observed;
            List<? extends TypeMirror> parts = template instanceof DeclaredType declared ? declared.getTypeArguments()
                    : template instanceof ArrayType array ? List.of(array.getComponentType()) : List.of();
            for (int i = 0; i < parts.size(); i++) {
                Shape before = observed.arg(i);
                Shape after = recoveredBoundContracts(parts.get(i), before, contracts);
                if (after != before) { result = result.withArg(i, after); }
            }
            return result;
        }

        /** Substitute only known invocation layouts; an erased upper bound is not an inferred binding. */
        private TypeMirror closedBoundLayout(TypeMirror type, Map<Element, TypeMirror> layouts, Set<TypeMirror> path) {
            if (type == null || type.getKind() == TypeKind.ERROR || !path.add(type)) { return null; }
            try {
                if (type instanceof TypeVariable variable) {
                    return closedBoundLayout(layouts.get(variable.asElement()), layouts, path);
                }
                if (type instanceof IntersectionType intersection) {
                    // Public Types cannot reconstruct an intersection with substituted bounds.
                    for (TypeMirror bound : intersection.getBounds()) {
                        TypeMirror closed = closedBoundLayout(bound, layouts, path);
                        if (closed == null || !types.isSameType(bound, closed)) { return null; }
                    }
                    return type;
                }
                if (type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                    List<TypeMirror> arguments = new ArrayList<>();
                    for (TypeMirror argument : declared.getTypeArguments()) {
                        TypeMirror closed = closedBoundLayout(argument, layouts, path);
                        if (closed == null) { return null; }
                        arguments.add(closed);
                    }
                    TypeMirror enclosing = declared.getEnclosingType();
                    if (enclosing.getKind() == TypeKind.NONE) {
                        return types.getDeclaredType(owner, arguments.toArray(TypeMirror[]::new));
                    }
                    TypeMirror closedOwner = closedBoundLayout(enclosing, layouts, path);
                    return closedOwner instanceof DeclaredType parent
                            ? types.getDeclaredType(parent, owner, arguments.toArray(TypeMirror[]::new)) : null;
                }
                if (type instanceof ArrayType array) {
                    TypeMirror component = closedBoundLayout(array.getComponentType(), layouts, path);
                    return component == null ? null : types.getArrayType(component);
                }
                if (type instanceof WildcardType wildcard) {
                    TypeMirror upper = wildcard.getExtendsBound() == null ? null
                            : closedBoundLayout(wildcard.getExtendsBound(), layouts, path);
                    TypeMirror lower = wildcard.getSuperBound() == null ? null
                            : closedBoundLayout(wildcard.getSuperBound(), layouts, path);
                    if (wildcard.getExtendsBound() != null && upper == null || wildcard.getSuperBound() != null && lower == null) {
                        return null;
                    }
                    return types.getWildcardType(upper, lower);
                }
                return type.getKind().isPrimitive() ? type : null;
            } catch (IllegalArgumentException unsupported) {
                return null;
            } finally {
                path.remove(type);
            }
        }

        private ConditionalCallableView conditionalCallableView(ExpressionTree value, Shape shape, TypeMirror common, boolean contextualRoot) {
            TypeMirror actual = declaredBound(typeOf(value));
            if (common instanceof ArrayType) { return new ConditionalCallableView(shape, actual); }
            if (!(common instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement owner)) { return null; }
            DeclaredType viewed = asSuper(actual, owner);
            if (viewed == null) { return null; }
            Shape projected = shapeAs(shape, actual, owner);
            projected = projected.withRoot(shape.nullable(), shape.fromJava());
            if (!contextualRoot || !elements.isFunctionalInterface(owner)) { return new ConditionalCallableView(projected, viewed); }
            // Root SAM inputs retain their existing contextual rules; inspect only callable results here.
            ExecutableElement sam = functionalMethod(owner);
            ExecutableType supplied = (ExecutableType) types.asMemberOf(viewed, sam);
            TypeMirror returned = declarationPath(sam) == null ? ClassfileTypes.returned(sam, types) : sam.getReturnType();
            Shape result = shapeOf(returned, callableMemberBindings(owner, projected, sam));
            return new ConditionalCallableView(result, supplied.getReturnType());
        }

        /** Result promises on unmarked Java APIs do not specify callback input contracts. */
        private void checkExplicitCallbackResults(ExecutableElement method, List<? extends ExpressionTree> arguments) {
            if (isNullMarked(method) || isRuntime(method)) { return; }
            for (int i = 0; i < arguments.size(); i++) {
                TypeMirror parameter = restoredElementParameterType(method, i, arguments);
                if (parameter instanceof DeclaredType formal && formal.asElement() instanceof TypeElement iface
                        && elements.isFunctionalInterface(iface) && explicitCallbackResultRoot(formal, iface)) {
                    checkCallbackResultRoot(arguments.get(i), formal, shapeOf(formal, Map.of()));
                }
            }
        }

        /** Fixed functional values must satisfy the same joint call constraints as callback expressions. */
        private void checkStoredCallbacks(ExecutableElement method, List<? extends ExpressionTree> arguments) {
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            if (method.getEnclosingElement() instanceof TypeElement owner) { variables.addAll(owner.getTypeParameters()); }
            Map<Element, List<ExpressionTree>> producers = new LinkedHashMap<>();
            for (int i = 0; i < arguments.size(); i++) {
                TypeMirror parameter = restoredElementParameterType(method, i, arguments);
                if (!(parameter instanceof DeclaredType formal) || !(formal.asElement() instanceof TypeElement iface)
                        || !elements.isFunctionalInterface(iface)) { continue; }
                ExecutableType sam = (ExecutableType) types.asMemberOf(formal, functionalMethod(iface));
                if (dependsOnCallVariables(sam.getReturnType(), variables)
                        || sam.getParameterTypes().stream().anyMatch(input -> dependsOnCallVariables(input, variables))) {
                    checkStoredCallback(unwrap(arguments.get(i)));
                    if (arguments.size() > 1 && sam.getReturnType() instanceof TypeVariable result
                            && variables.contains(result.asElement())) {
                        producers.computeIfAbsent(result.asElement(), key -> new ArrayList<>()).add(arguments.get(i));
                    }
                } else if (isAxolotlCode(method) && (!openFunctionalInput(formal, Map.of()) || checkedLowerBoundCallback(formal, arguments.get(i)))) {
                    checkConcreteCallbackInputs(arguments.get(i), formal);
                }
            }
            // Only after visiting the arguments can we consult each block's returns without recursing into a sibling.
            for (var group : producers.entrySet()) {
                if (group.getValue().size() < 2) { continue; }
                TypeMirror layout = bindingLayouts(method, arguments).get(group.getKey());
                ConditionalCallbackResult joined = null;
                for (ExpressionTree argument : group.getValue()) {
                    ConditionalCallbackResult result = conditionalCallbackResult(argument, layout, null);
                    if (result == null) { continue; }
                    joined = joined == null ? result : joinCallbackResults(argument, joined, result, null);
                    if (joined == null) { break; }
                }
            }
        }

        private TypeMirror callbackInputBound(TypeMirror type) {
            return type instanceof WildcardType wildcard && wildcard.getSuperBound() != null ? wildcard.getSuperBound() : type;
        }

        private boolean concreteCallbackType(TypeMirror type) {
            if (type instanceof TypeVariable || type instanceof WildcardType) { return false; }
            if (type instanceof DeclaredType declared) { return declared.getTypeArguments().stream().allMatch(this::concreteCallbackType); }
            return !(type instanceof ArrayType array) || concreteCallbackType(array.getComponentType());
        }

        /** Only direct, concrete lower-bound invocation contracts enter the additional wildcard path. */
        private boolean lowerBoundCallback(TypeMirror type) {
            if (!(type instanceof DeclaredType functional) || !(functional.asElement() instanceof TypeElement iface)
                    || !elements.isFunctionalInterface(iface)) { return false; }
            ExecutableType sam = (ExecutableType) types.asMemberOf(functional, functionalMethod(iface));
            return concreteCallbackType(sam.getReturnType())
                    && sam.getParameterTypes().stream().anyMatch(input -> input instanceof WildcardType wildcard && wildcard.getSuperBound() != null)
                    && sam.getParameterTypes().stream().allMatch(input -> concreteCallbackType(callbackInputBound(input)));
        }

        /** Factory behavior is separate from the invariant type arguments of the callback object. */
        private CallbackModel callbackModel(ExpressionTree expression) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof IdentifierTree) { return callbackModels.getOrDefault(element(value), CallbackModel.NONE); }
            if (value instanceof ConditionalExpressionTree condition) {
                CallbackModel left = callbackModel(condition.getTrueExpression());
                return left == callbackModel(condition.getFalseExpression()) ? left : CallbackModel.NONE;
            }
            if (value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method) {
                if (isRequireNonNull(method) && !call.getArguments().isEmpty()) { return callbackModel(call.getArguments().getFirst()); }
                String owner = ((TypeElement) method.getEnclosingElement()).getQualifiedName().toString();
                String name = method.getSimpleName().toString();
                if (owner.equals("java.util.Comparator") && (name.equals("nullsFirst") || name.equals("nullsLast"))) {
                    return CallbackModel.NULL_ACCEPTING;
                }
                if ((owner.equals("java.util.Comparator") && (name.equals("naturalOrder") || name.equals("reverseOrder"))
                        || owner.equals("java.util.Collections") && name.equals("reverseOrder")) && call.getArguments().isEmpty()) {
                    return CallbackModel.STRICT_INPUT;
                }
                if (owner.equals("java.util.function.Predicate") && name.equals("not") && call.getArguments().size() == 1
                        && callbackModel(call.getArguments().getFirst()) == CallbackModel.EQUALITY) { return CallbackModel.EQUALITY; }
                if (call.getMethodSelect() instanceof MemberSelectTree select) {
                    CallbackModel receiver = callbackModel(select.getExpression());
                    if (owner.equals("java.util.function.Predicate") && name.equals("negate") && receiver == CallbackModel.EQUALITY) {
                        return receiver;
                    }
                    if (owner.equals("java.util.Comparator") && name.equals("reversed") && (receiver == CallbackModel.NULL_ACCEPTING || receiver == CallbackModel.STRICT_INPUT)) {
                        return receiver;
                    }
                }
                if (owner.equals("java.util.Collections") && name.equals("reverseOrder") && call.getArguments().size() == 1) {
                    CallbackModel input = callbackModel(call.getArguments().getFirst());
                    if (input == CallbackModel.NULL_ACCEPTING || input == CallbackModel.STRICT_INPUT) { return input; }
                }
                if (owner.equals("java.util.function.Predicate") && name.equals("isEqual")) { return CallbackModel.EQUALITY; }
                if ((owner.equals("java.util.function.Function") || owner.equals("java.util.function.UnaryOperator")) && name.equals("identity")) { return CallbackModel.IDENTITY; }
            }
            return CallbackModel.NONE;
        }

        /** Direct callback factories can prove their own input contract, not the contents of a container. */
        private Shape directCallbackBoundShape(ExpressionTree expression, Shape observed) {
            ExpressionTree value = unwrap(expression);
            if (!(value instanceof MethodInvocationTree call) || !(element(call) instanceof ExecutableElement method)) {
                return observed;
            }
            if (isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                ExpressionTree input = call.getArguments().getFirst();
                Shape before = callbackValueShape(input);
                Shape recovered = directCallbackBoundShape(input, before);
                if (recovered == before) { return observed; }
                Shape projected = projectConditionalShape(recovered, typeOf(input), typeOf(value), new HashSet<>());
                return projected == null ? observed : projected.withRoot(observed.nullable(), observed.fromJava());
            }
            TypeMirror returned = declarationPath(method) == null ? ClassfileTypes.returned(method, types) : method.getReturnType();
            if (!(returned instanceof TypeVariable variable) || !method.getTypeParameters().contains(variable.asElement())) {
                return observed;
            }
            List<? extends TypeMirror> bounds = typeBounds((TypeParameterElement) variable.asElement());
            if (bounds.size() != 1 || !(bounds.getFirst() instanceof DeclaredType functional)
                    || !(functional.asElement() instanceof TypeElement iface)
                    || !elements.isFunctionalInterface(iface)) { return observed; }
            ExecutableElement descriptor = functionalMethod(iface);
            ExecutableType sam = (ExecutableType) types.asMemberOf(functional, descriptor);
            TypeMirror resultTemplate = declarationPath(descriptor) == null
                    ? ClassfileTypes.returned(descriptor, types) : descriptor.getReturnType();
            Shape result = shapeOf(resultTemplate, callableMemberBindings(iface, shapeOf(functional, Map.of()), descriptor));
            // An unmarked factory can still write a complete scalar result contract. Do not
            // infer that promise from a bare result, raw generic type or different SAM owner.
            boolean explicitScalarResult = nonGenericTopLevelType(sam.getReturnType())
                    && explicitCallbackResultRoot(functional, iface)
                    && sam.getParameterTypes().stream().allMatch(input ->
                            (nullableAnnotated(input) || nonNullAnnotated(input))
                            && (input instanceof TypeVariable || nonGenericTopLevelType(input)))
                    && declaredBound(typeOf(call)) instanceof DeclaredType actual
                    && actual.asElement().equals(iface);
            // Result variables and higher-order callbacks need their own proof; input evidence alone
            // must not turn a conservative rejection into an unchecked returned callback.
            if ((!isNullMarked(method) && !explicitScalarResult) || containsResultVariable(sam.getReturnType())
                    || containsFunctionalType(sam.getReturnType()) || nullableCallbackResult(result)
                    || sam.getParameterTypes().stream().anyMatch(t -> containsBoundFunctionalType(t, new HashSet<>()))) {
                return observed;
            }
            return conditionalBoundContracts(call, method, observed);
        }

        private boolean nonGenericTopLevelType(TypeMirror type) {
            return type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                    && owner.getTypeParameters().isEmpty() && declared.getTypeArguments().isEmpty()
                    && !(declared.getEnclosingType() instanceof DeclaredType);
        }

        /** A restored bound may disprove a reference result root contract without granting input permission. */
        private boolean nullableFactoryCallbackResult(ExpressionTree expression, TypeElement iface, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                return inBranch(condition.getCondition(), true, () -> nullableFactoryCallbackResult(condition.getTrueExpression(), iface, new HashSet<>(seen)))
                        || inBranch(condition.getCondition(), false, () -> nullableFactoryCallbackResult(condition.getFalseExpression(), iface, new HashSet<>(seen)));
            }
            Element symbol = element(value);
            if (value instanceof IdentifierTree && inferredLocals.contains(symbol) && initializers.containsKey(symbol)
                    && !reassigned.contains(symbol) && seen.add(symbol)) {
                ExpressionTree init = initializers.get(symbol);
                return types.isSameType(types.erasure(typeOf(value)), types.erasure(typeOf(init)))
                        && nullableFactoryCallbackResult(init, iface, seen);
            }
            if (!(value instanceof MethodInvocationTree call) || !(symbol instanceof ExecutableElement method)) { return false; }
            if (isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                return nullableFactoryCallbackResult(call.getArguments().getFirst(), iface, seen);
            }
            TypeMirror returned = declarationPath(method) == null ? ClassfileTypes.returned(method, types) : method.getReturnType();
            if (!(returned instanceof TypeVariable variable) || !method.getTypeParameters().contains(variable.asElement())) { return false; }
            List<? extends TypeMirror> bounds = typeBounds((TypeParameterElement) variable.asElement());
            if (bounds.size() != 1 || !(bounds.getFirst() instanceof DeclaredType bound)
                    || !(bound.asElement() instanceof TypeElement owner) || !elements.isFunctionalInterface(owner)
                    || asSuper(bound, iface) == null) { return false; }
            ExecutableType descriptor = (ExecutableType) types.asMemberOf(bound, functionalMethod(owner));
            if (descriptor.getReturnType() instanceof TypeVariable) {
                return nullableOpenFactoryResult(call, method, variable, bound, owner, iface);
            }
            if (!referenceCallbackResult(descriptor.getReturnType())) { return false; }
            // Existing argument, receiver and written bindings remain authoritative. NONE identity
            // distinguishes absent evidence from a recovered contract with no nullable positions.
            Shape recovered = conditionalBoundContracts(call, method, Shape.NONE);
            if (recovered == Shape.NONE) {
                return nullableOpenFactoryResult(call, method, variable, bound, owner, iface);
            }
            Shape viewed = shapeAs(recovered, declaredBound(typeOf(call)), iface);
            ExecutableElement target = functionalMethod(iface);
            TypeMirror result = declarationPath(target) == null ? ClassfileTypes.returned(target, types) : target.getReturnType();
            return shapeOf(result, callableMemberBindings(iface, viewed, target)).nullable();
        }

        /** Written nullable result roots do not require closing unrelated method variables. */
        private boolean nullableOpenFactoryResult(MethodInvocationTree call, ExecutableElement method,
                TypeVariable variable, DeclaredType bound, TypeElement owner, TypeElement iface) {
            if (isRuntime(method) || !(declaredBound(typeOf(call)) instanceof DeclaredType actual)
                    || !actual.asElement().equals(owner)) { return false; }
            Map<Element, Shape> fixed = new HashMap<>();
            if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                fixed.putAll(receiverBindings(select.getExpression(), method));
            }
            fixed.putAll(writtenMethodBindings(call, method));
            if (bindings(fixed, method, call.getArguments(), true).containsKey(variable.asElement())) { return false; }
            Shape contract = nullableRequirements(bound, shapeOf(bound, Map.of()));
            ExecutableElement descriptor = functionalMethod(owner);
            TypeMirror result = declarationPath(descriptor) == null
                    ? ClassfileTypes.returned(descriptor, types) : descriptor.getReturnType();
            if (!shapeOf(result, callableMemberBindings(owner, contract, descriptor)).nullable()) { return false; }
            Shape viewed = shapeAs(contract, bound, iface);
            ExecutableElement target = functionalMethod(iface);
            TypeMirror targetResult = declarationPath(target) == null
                    ? ClassfileTypes.returned(target, types) : target.getReturnType();
            return shapeOf(targetResult, callableMemberBindings(iface, viewed, target)).nullable();
        }

        private boolean referenceCallbackResult(TypeMirror type) {
            return type instanceof DeclaredType || type instanceof ArrayType;
        }

        private boolean nullableCallbackResult(Shape result) {
            return result.nullable() || result.fromJava()
                    || result.args().stream().anyMatch(this::nullableCallbackResult)
                    || result.owners().values().stream().flatMap(List::stream).anyMatch(this::nullableCallbackResult);
        }

        private boolean containsBoundFunctionalType(TypeMirror type, Set<Element> seen) {
            if (type instanceof TypeVariable variable) {
                return !seen.add(variable.asElement()) || containsBoundFunctionalType(variable.getUpperBound(), seen);
            }
            if (type instanceof ArrayType array) { return containsBoundFunctionalType(array.getComponentType(), seen); }
            if (type instanceof WildcardType wildcard) {
                return containsBoundFunctionalType(wildcard.getExtendsBound(), new HashSet<>(seen))
                        || containsBoundFunctionalType(wildcard.getSuperBound(), new HashSet<>(seen));
            }
            if (type instanceof IntersectionType intersection) {
                return intersection.getBounds().stream().anyMatch(t -> containsBoundFunctionalType(t, new HashSet<>(seen)));
            }
            return type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                    && (elements.isFunctionalInterface(owner)
                    || declared.getTypeArguments().stream().anyMatch(t -> containsBoundFunctionalType(t, new HashSet<>(seen))));
        }

        /** Validate callback input contracts at a typed store without changing its value shape. */
        private void checkCallbackStore(ExpressionTree expression, TypeMirror target) {
            if (!(target instanceof DeclaredType formal) || !(formal.asElement() instanceof TypeElement owner)
                    || !elements.isFunctionalInterface(owner)) { return; }
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                inBranch(condition.getCondition(), true, () -> { checkCallbackStore(condition.getTrueExpression(), target); return null; });
                inBranch(condition.getCondition(), false, () -> { checkCallbackStore(condition.getFalseExpression(), target); return null; });
                return;
            }
            // A declared generic SAM return has contextual argument inference. Keep that path;
            // a method-owned F result instead supplies the independent bound proof above.
            if (contextualCallbackInput(value, owner, new HashSet<>())) { return; }
            checkConcreteCallbackInputs(value, formal, shapeOf(formal, Map.of()));
        }

        private boolean contextualCallbackInput(ExpressionTree expression, TypeElement iface, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            Element symbol = element(value);
            if (value instanceof IdentifierTree && initializers.containsKey(symbol)
                    && !reassigned.contains(symbol) && seen.add(symbol)) {
                return contextualCallbackInput(initializers.get(symbol), iface, seen);
            }
            if (!(value instanceof MethodInvocationTree call) || !(symbol instanceof ExecutableElement method)) { return false; }
            if (isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                return contextualCallbackInput(call.getArguments().getFirst(), iface, seen);
            }
            TypeMirror returned = declarationPath(method) == null ? ClassfileTypes.returned(method, types) : method.getReturnType();
            if (!(returned instanceof DeclaredType)) { return false; }
            DeclaredType viewed = asSuper(returned, iface);
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            return viewed != null && ((ExecutableType) types.asMemberOf(viewed, functionalMethod(iface)))
                    .getParameterTypes().stream().anyMatch(input -> dependsOnCallVariables(input, variables));
        }

        private boolean explicitCallbackResultRoot(DeclaredType formal, TypeElement iface) {
            ExecutableElement descriptor = functionalMethod(iface);
            TypeMirror result = declarationPath(descriptor) == null
                    ? ClassfileTypes.returned(descriptor, types) : descriptor.getReturnType();
            return nonNullAnnotated(result) || nonNullCallbackArgument(formal, iface);
        }

        /** Validate only a promised result root; unmarked Java inputs keep their existing rules. */
        private boolean checkCallbackResultRoot(ExpressionTree expression, DeclaredType formal, Shape formalShape) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                boolean yes = inBranch(condition.getCondition(), true,
                        () -> checkCallbackResultRoot(condition.getTrueExpression(), formal, formalShape));
                boolean no = inBranch(condition.getCondition(), false,
                        () -> checkCallbackResultRoot(condition.getFalseExpression(), formal, formalShape));
                return yes || no;
            }
            if (callbackExpression(value) || !(formal.asElement() instanceof TypeElement iface)) { return false; }
            ExecutableElement descriptor = functionalMethod(iface);
            ExecutableType expectedSam = (ExecutableType) types.asMemberOf(formal, descriptor);
            TypeMirror declaredResult = declarationPath(descriptor) == null
                    ? ClassfileTypes.returned(descriptor, types) : descriptor.getReturnType();
            Shape expectedResult = shapeOf(declaredResult, callableMemberBindings(iface, formalShape, descriptor));
            // Explicit non-null R and upper bounds constrain the result; inference alone does not.
            TypeMirror layout = expectedSam.getReturnType();
            boolean explicitOpenResult = (layout instanceof TypeVariable
                    || layout instanceof WildcardType wildcard && wildcard.getExtendsBound() != null)
                    && explicitCallbackResultRoot(formal, iface);
            if ((referenceCallbackResult(layout) || explicitOpenResult)
                    && !expectedResult.nullable() && !expectedResult.fromJava()
                    && nullableFactoryCallbackResult(value, iface, new HashSet<>())) {
                report(value, Origin.HIDDEN, false, "the stored callback may return null, but the consumer requires a non-null result; "
                        + "keep a nullable callback result or handle it before this boundary");
                return true;
            }
            return false;
        }

        /** A concrete consumer may call with null; an unknown Java input is no proof of acceptance. */
        private void checkConcreteCallbackInputs(ExpressionTree expression, DeclaredType formal) {
            checkConcreteCallbackInputs(expression, formal, shapeOf(formal, Map.of()));
        }

        private void checkConcreteCallbackInputs(ExpressionTree expression, DeclaredType formal, Shape formalShape) {
            checkConcreteCallbackInputs(expression, formal, formalShape, true);
        }

        private void checkConcreteCallbackInputs(ExpressionTree expression, DeclaredType formal, Shape formalShape,
                                                 boolean knownResultContract) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                inBranch(condition.getCondition(), true, () -> { checkConcreteCallbackInputs(condition.getTrueExpression(), formal, formalShape, knownResultContract); return null; });
                inBranch(condition.getCondition(), false, () -> { checkConcreteCallbackInputs(condition.getFalseExpression(), formal, formalShape, knownResultContract); return null; });
                return;
            }
            if (callbackExpression(value) || !(declaredBound(typeOf(value)) instanceof DeclaredType functional)
                    || !(formal.asElement() instanceof TypeElement iface)) { return; }
            DeclaredType viewed = asSuper(functional, iface);
            if (viewed == null) { return; }
            ExecutableType expectedSam = (ExecutableType) types.asMemberOf(formal, functionalMethod(iface));
            ExecutableType actualSam = (ExecutableType) types.asMemberOf(viewed, functionalMethod(iface));
            Shape observed = callbackValueShape(value);
            Shape functionShape = shapeAs(directCallbackBoundShape(value, observed), functional, iface);
            List<Shape> given = parameterShapes(iface.asType(), typeBindings(iface, functionShape));
            Map<Element, Shape> expectedBindings = typeBindings(iface, formalShape);
            ExecutableType expectedTemplate = (ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface));
            List<Shape> required = parameterShapes(iface.asType(), expectedBindings);
            CallbackModel model = callbackModel(value);
            for (int i = 0; i < required.size() && i < given.size(); i++) {
                TypeMirror layout = callbackInputBound(expectedSam.getParameterTypes().get(i));
                if (layout instanceof WildcardType || captured(layout)) { continue; }
                Shape actual = given.get(i);
                Shape wanted = required.get(i);
                boolean acceptsNull = model != CallbackModel.STRICT_INPUT && (actual.nullable() || model != CallbackModel.NONE);
                // Inputs are contravariant: view the consumer's value as the callback's accepted supertype.
                TypeMirror accepted = declaredBound(callbackInputBound(actualSam.getParameterTypes().get(i)));
                if (accepted instanceof DeclaredType target && target.asElement() instanceof TypeElement owner) {
                    if (asSuper(declaredBound(layout), owner) != null) {
                        Shape projected = shapeAs(wanted, declaredBound(layout), owner);
                        wanted = projected.withRoot(wanted.nullable(), wanted.fromJava());
                    } else if (target.getTypeArguments().isEmpty()
                            && types.isSubtype(types.erasure(layout), types.erasure(accepted))) {
                        wanted = new Shape(wanted.nullable(), wanted.fromJava(), List.of());
                    }
                }
                if (model == CallbackModel.IDENTITY || model == CallbackModel.EQUALITY) { actual = wanted; }
                Shape returned = shapeOf(expectedTemplate.getReturnType(), expectedBindings);
                Shape identityInput = required.get(i);
                if (declaredBound(expectedSam.getReturnType()) instanceof DeclaredType target
                        && target.asElement() instanceof TypeElement owner
                        && asSuper(declaredBound(layout), owner) != null) {
                    Shape projected = shapeAs(identityInput, declaredBound(layout), owner);
                    identityInput = projected.withRoot(identityInput.nullable(), identityInput.fromJava());
                }
                boolean identityResult = model == CallbackModel.IDENTITY
                        && (identityInput.nullable() && !returned.nullable()
                        || identityInput.losesQuestionMark(returned) || identityInput.lacksQuestionMark(returned)
                        || identityInput.losesJavaArgument(returned));
                if (required.get(i).nullable() && !acceptsNull || identityResult
                        || actual.losesQuestionMark(wanted) || actual.lacksQuestionMark(wanted)
                        || actual.losesJavaArgument(wanted)) {
                    report(value, Origin.HIDDEN, false, "the stored callback cannot accept the consumer's input nullability; "
                            + "keep compatible callback input types");
                    return;
                }
            }
            if (knownResultContract && checkCallbackResultRoot(value, formal, formalShape)) { return; }
            if (genericCallbackResult(value, iface, new HashSet<>())) { return; }
            ExecutableType template = (ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface));
            Shape result = shapeOf(template.getReturnType(), typeBindings(iface, functionShape));
            Shape wantedResult = shapeOf(expectedTemplate.getReturnType(), expectedBindings);
            if (returnedCallableMismatch(result, actualSam.getReturnType(), wantedResult, expectedSam.getReturnType(), new HashSet<>())) {
                report(value, Origin.HIDDEN, false, "the stored callback returns a callable with incompatible input nullability; "
                        + "keep compatible returned callback contracts");
            }
        }

        /** Inferred mirrors can erase qualifiers from a factory's generic result bound. */
        private boolean genericCallbackResult(ExpressionTree expression, TypeElement iface, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            Element symbol = element(value);
            if (value instanceof ConditionalExpressionTree condition) {
                return genericCallbackResult(condition.getTrueExpression(), iface, new HashSet<>(seen))
                        || genericCallbackResult(condition.getFalseExpression(), iface, new HashSet<>(seen));
            }
            if (value instanceof IdentifierTree && initializers.containsKey(symbol)) {
                if (reassigned.contains(symbol) || !seen.add(symbol)) { return true; }
                return genericCallbackResult(initializers.get(symbol), iface, seen);
            }
            TypeMirror declared = null;
            if (value instanceof MethodInvocationTree call && symbol instanceof ExecutableElement factory) {
                if ((isRequireNonNull(factory) || isRuntime(factory) && factory.getSimpleName().contentEquals("box"))
                        && !call.getArguments().isEmpty()) {
                    return genericCallbackResult(call.getArguments().getFirst(), iface, seen);
                }
                declared = declarationPath(factory) == null ? ClassfileTypes.returned(factory, types) : factory.getReturnType();
            } else if (value instanceof NewClassTree && symbol instanceof ExecutableElement constructor) {
                declared = constructor.getEnclosingElement().asType();
            } else if (symbol instanceof VariableElement variable) {
                declared = variable.asType();
            }
            DeclaredType returned = asSuper(declaredBound(declared), iface);
            return returned != null && containsResultVariable(((ExecutableType) types.asMemberOf(returned, functionalMethod(iface))).getReturnType());
        }

        private boolean containsResultVariable(TypeMirror type) {
            if (type instanceof TypeVariable) { return true; }
            if (type instanceof DeclaredType declared) { return declared.getTypeArguments().stream().anyMatch(this::containsResultVariable); }
            if (type instanceof WildcardType wildcard) {
                return containsResultVariable(wildcard.getExtendsBound()) || containsResultVariable(wildcard.getSuperBound());
            }
            return type instanceof ArrayType array && containsResultVariable(array.getComponentType());
        }

        private TypeMirror resultUpperBound(TypeMirror type) {
            return type instanceof WildcardType wildcard ? wildcard.getExtendsBound() : declaredBound(type);
        }

        private Map<Element, Shape> callableMemberBindings(TypeElement iface, Shape shape, ExecutableElement sam) {
            TypeElement owner = (TypeElement) sam.getEnclosingElement();
            return typeBindings(owner, shapeAs(shape, iface.asType(), owner));
        }

        private boolean sameQualifierParts(Shape left, Shape right) {
            return !left.losesQuestionMark(right) && !left.lacksQuestionMark(right)
                    && !left.losesJavaArgument(right) && !right.losesJavaArgument(left);
        }

        /** Returned callable values keep their input contract, including callable supertypes of data. */
        private boolean returnedCallableMismatch(Shape given, TypeMirror actual, Shape wanted, TypeMirror expected, Set<String> seen) {
            // Generic-result bounds keep their existing path until their binary qualifiers are restored.
            if (expected instanceof TypeVariable || actual instanceof TypeVariable) { return false; }
            actual = resultUpperBound(actual);
            expected = resultUpperBound(expected);
            if (actual == null || expected == null) { return false; }
            if (expected instanceof IntersectionType intersection) {
                for (TypeMirror bound : intersection.getBounds()) {
                    if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                            && returnedCallableMismatch(given, actual, shapeAs(wanted, expected, owner), bound, new HashSet<>(seen))) { return true; }
                }
                return false;
            }
            if (actual instanceof ArrayType valueArray && expected instanceof ArrayType targetArray) {
                return returnedCallableMismatch(given.arg(0), valueArray.getComponentType(), wanted.arg(0), targetArray.getComponentType(), seen);
            }
            if (!(expected instanceof DeclaredType target) || !(target.asElement() instanceof TypeElement owner)) { return false; }
            DeclaredType value = asSuper(actual, owner);
            if (value == null) { return false; }
            Shape projected = shapeAs(given, actual, owner);
            given = projected.withRoot(given.nullable(), given.fromJava());
            Set<String> path = new HashSet<>(seen);
            String key = value + " -> " + target + " " + given + " " + wanted;
            if (!path.add(key)) { return false; }
            if (elements.isFunctionalInterface(owner)) {
                ExecutableElement sam = functionalMethod(owner);
                ExecutableType supplied = (ExecutableType) types.asMemberOf(value, sam);
                ExecutableType required = (ExecutableType) types.asMemberOf(target, sam);
                Map<Element, Shape> acceptedBindings = callableMemberBindings(owner, given, sam);
                Map<Element, Shape> requiredBindings = callableMemberBindings(owner, wanted, sam);
                for (int i = 0; i < sam.getParameters().size(); i++) {
                    TypeMirror parameter = declarationPath(sam) == null ? ClassfileTypes.parameter(sam, i, types) : sam.getParameters().get(i).asType();
                    Shape accepted = shapeOf(parameter, acceptedBindings);
                    Shape requiredInput = shapeOf(parameter, requiredBindings);
                    if (requiredInput.nullable() && !accepted.nullable()) { return true; }
                    TypeMirror acceptedType = declaredBound(callbackInputBound(supplied.getParameterTypes().get(i)));
                    TypeMirror requiredType = declaredBound(callbackInputBound(required.getParameterTypes().get(i)));
                    if (acceptedType instanceof DeclaredType acceptedOwner && acceptedOwner.asElement() instanceof TypeElement parent
                            && asSuper(requiredType, parent) != null) {
                        Shape viewed = shapeAs(requiredInput, requiredType, parent);
                        requiredInput = viewed.withRoot(requiredInput.nullable(), requiredInput.fromJava());
                    }
                    if (accepted.losesQuestionMark(requiredInput) || accepted.lacksQuestionMark(requiredInput)
                            || accepted.losesJavaArgument(requiredInput)) { return true; }
                }
                if (sameQualifierParts(given, wanted)) { return false; }
                TypeMirror returned = declarationPath(sam) == null ? ClassfileTypes.returned(sam, types) : sam.getReturnType();
                Shape result = shapeOf(returned, acceptedBindings);
                Shape expectedResult = shapeOf(returned, requiredBindings);
                // Generic SAM returns can grow without repeating an instantiated type (Loop<List<T>>).
                // Inspect each view's inputs, but unfold each SAM owner only once on a result path.
                if (path.add("returned:" + owner.getQualifiedName())
                        && returnedCallableMismatch(result, supplied.getReturnType(), expectedResult, required.getReturnType(), path)) { return true; }
            }
            if (sameQualifierParts(given, wanted)) { return false; }
            List<? extends TypeMirror> parts = target.getTypeArguments();
            for (int i = 0; i < parts.size() && i < value.getTypeArguments().size(); i++) {
                if (returnedCallableMismatch(given.arg(i), value.getTypeArguments().get(i), wanted.arg(i), parts.get(i), path)) { return true; }
            }
            // A concrete callback class can expose its invocation contract through a functional supertype.
            if (!elements.isFunctionalInterface(owner) && path.add("super:" + owner.getQualifiedName())) {
                for (TypeMirror parent : types.directSupertypes(target)) {
                    if (!(parent instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement above)) { continue; }
                    Shape parentShape = shapeAs(wanted, target, above);
                    if (returnedCallableMismatch(given, value, parentShape, parent, path)) { return true; }
                }
            }
            return false;
        }

        private boolean dependsOnCallVariables(TypeMirror type, Set<Element> variables) {
            if (type instanceof TypeVariable variable) { return variables.contains(variable.asElement()); }
            if (type instanceof DeclaredType declared) {
                return declared.getTypeArguments().stream().anyMatch(argument -> dependsOnCallVariables(argument, variables));
            }
            if (type instanceof WildcardType wildcard) {
                return dependsOnCallVariables(wildcard.getExtendsBound(), variables)
                        || dependsOnCallVariables(wildcard.getSuperBound(), variables);
            }
            return type instanceof ArrayType array && dependsOnCallVariables(array.getComponentType(), variables);
        }

        private void checkStoredCallback(ExpressionTree value) {
            if (value instanceof ConditionalExpressionTree condition) {
                checkStoredCallback(unwrap(condition.getTrueExpression()));
                checkStoredCallback(unwrap(condition.getFalseExpression()));
                return;
            }
            if (callbackExpression(value) || !(declaredBound(typeOf(value)) instanceof DeclaredType functional)
                    || !(functional.asElement() instanceof TypeElement iface) || !elements.isFunctionalInterface(iface)) { return; }
            TreePath path = pathOf(value);
            ExecutableType sam = (ExecutableType) types.asMemberOf(functional, functionalMethod(iface));
            // The conditional visitor checks inputs jointly; direct values also need that check.
            TreePath enclosing = path.getParentPath();
            while (enclosing.getLeaf() instanceof ParenthesizedTree) { enclosing = enclosing.getParentPath(); }
            if (!(enclosing.getLeaf() instanceof ConditionalExpressionTree)) {
                ConditionalInputs expected = conditionalInputShapes(path, functional);
                if (expected != null) { conditionalStoredInputs(value, iface, sam.getParameterTypes(), expected); }
            }
            Shape result = shapeOf(((ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface))).getReturnType(),
                    typeBindings(iface, callbackValueShape(value)));
            checkCallbackResultConstraint(path, value, sam.getReturnType(), result, Shape.NONE, true);
        }

        /** Stored callbacks keep fixed input qualifiers even when javac infers a common conditional type. */
        private record ConditionalInputs(Shape required, Shape allowed) {}

        private ConditionalInputs conditionalInputShapes(TreePath expression, DeclaredType functional) {
            TypeMirror target = targetType(expression);
            if (target != null) {
                if (openFunctionalInput(target, Map.of())) { return null; }
                Shape fixed = new Shape(false, parameterShapes(target, Map.of()));
                return new ConditionalInputs(fixed, fixed);
            }
            TreePath child = expression;
            TreePath parent = child.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree) { child = parent; parent = parent.getParentPath(); }
            ExecutableElement method = null;
            List<? extends ExpressionTree> args = List.of();
            TypeMirror returned = null;
            if (parent.getLeaf() instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement callee) {
                method = callee;
                args = call.getArguments();
                returned = callee.getReturnType();
            } else if (parent.getLeaf() instanceof NewClassTree created && element(created) instanceof ExecutableElement constructor) {
                method = constructor;
                args = created.getArguments();
                returned = constructor.getEnclosingElement().asType();
            }
            TypeMirror wanted = method == null ? null : targetType(parent);
            int slot = args.indexOf(child.getLeaf());
            if (slot >= 0 && isAxolotlCode(method)) {
                Map<Element, Shape> bound = new HashMap<>();
                if (parent.getLeaf() instanceof MethodInvocationTree call && call.getMethodSelect() instanceof MemberSelectTree select
                        && !isTypeName(select.getExpression())) { bound.putAll(receiverBindings(select.getExpression(), method)); }
                TypeMirror parameter = elementParameterType(method, slot, args);
                Set<Element> variables = new HashSet<>(method.getTypeParameters());
                if (method.getEnclosingElement() instanceof TypeElement owner) { variables.addAll(owner.getTypeParameters()); }
                Map<Element, TypeMirror> canonical = new HashMap<>();
                if (parameter instanceof DeclaredType formal && formal.asElement() instanceof TypeElement iface
                        && elements.isFunctionalInterface(iface)) {
                    ExecutableType declaredSam = (ExecutableType) types.asMemberOf(formal, functionalMethod(iface));
                    ExecutableType actualSam = (ExecutableType) types.asMemberOf(functional, functionalMethod(iface));
                    for (int i = 0; i < declaredSam.getParameterTypes().size(); i++) {
                        inferredLayouts(declaredSam.getParameterTypes().get(i), actualSam.getParameterTypes().get(i), variables, canonical);
                    }
                }
                for (int i = 0; i < args.size(); i++) {
                    ExpressionTree argument = unwrap(args.get(i));
                    if (i == slot || callbackExpression(argument)
                            || declaredBound(typeOf(argument)) instanceof DeclaredType callback
                            && callback.asElement() instanceof TypeElement owner && elements.isFunctionalInterface(owner)) { continue; }
                    TypeMirror input = elementParameterType(method, i, args);
                    if (input == null) { continue; }
                    Shape value = valueShape(argument);
                    Shape given = callbackValueShape(argument).withRoot(value.nullable(), value.fromJava());
                    BindingShapes values = new BindingShapes(bindingLayouts(method, args));
                    values.source = argument;
                    Map<Element, TypeMirror> local = new HashMap<>();
                    bind(input, given, typeOf(argument), values);
                    inferredLayouts(input, typeOf(argument), variables, local);
                    values.forEach((variable, part) -> {
                        TypeMirror valueLayout = values.observed.getOrDefault(variable, local.get(variable));
                        if (canonical.get(variable) instanceof IntersectionType && valueLayout != null) {
                            Shape projected = projectConditionalShape(part, valueLayout, canonical.get(variable), new HashSet<>());
                            if (projected == null) { projectionFailure(argument, variable); }
                            else { part = projected; }
                        } else if (canonical.get(variable) instanceof DeclaredType targetLayout
                                && targetLayout.asElement() instanceof TypeElement owner && valueLayout != null) {
                            Shape projected = shapeAs(part, declaredBound(valueLayout), owner);
                            part = projected.withRoot(part.nullable(), part.fromJava());
                        }
                        bound.merge(variable, part, Shape::or);
                    });
                }
                Map<Element, Shape> contextual = new HashMap<>();
                TypeMirror template = returned;
                if (returned instanceof DeclaredType && wanted instanceof DeclaredType wantedType
                        && wantedType.asElement() instanceof TypeElement owner) {
                    template = asSuper(returned, owner);
                }
                if (template != null && wanted != null) {
                    Shape context = shapeOf(wanted, Map.of());
                    // A nullable result root permits a non-null value; it does not require a nullable instantiation.
                    if (template instanceof TypeVariable variable) {
                        Shape prior = bound.getOrDefault(variable.asElement(), Shape.NONE);
                        context = context.withRoot(prior.nullable(), prior.fromJava());
                    }
                    bind(template, context, wanted, contextual);
                }
                Map<Element, TypeMirror> layouts = new HashMap<>();
                if (template != null && wanted != null) { inferredLayouts(template, wanted, variables, layouts); }
                if (openFunctionalInput(parameter, layouts)) { return null; }
                bound.putAll(contextual);
                List<Shape> required = parameterShapes(parameter, bound).stream().map(this::callbackInputRequirement).toList();
                List<Shape> available = new ArrayList<>();
                for (int i = 0; i < required.size(); i++) {
                    available.add(inferredCallbackInputParts((ExpressionTree) expression.getLeaf(), i, contextual.keySet()));
                }
                Shape fixed = new Shape(false, required);
                return new ConditionalInputs(fixed, fixed.or(new Shape(false, available)));
            }
            List<Shape> passed = passedShapes(expression);
            Shape fixed = new Shape(false, passed.isEmpty() ? parameterShapes(functional, Map.of()) : passed);
            return new ConditionalInputs(fixed, fixed);
        }

        /** An unknown Java value may be null, so a fixed callback must admit null at that position. */
        private Shape callbackInputRequirement(Shape shape) {
            return shape.mapChildren(this::callbackInputRequirement)
                    .withRoot(shape.nullable() || shape.fromJava(), shape.fromJava());
        }

        private boolean openFunctionalInput(TypeMirror type, Map<Element, TypeMirror> layouts) {
            if (!(type instanceof DeclaredType functional) || !(functional.asElement() instanceof TypeElement iface)
                    || !elements.isFunctionalInterface(iface)) { return false; }
            ExecutableType sam = (ExecutableType) types.asMemberOf(functional, functionalMethod(iface));
            return sam.getParameterTypes().stream().anyMatch(input -> {
                TypeMirror resolved = input instanceof TypeVariable variable ? layouts.getOrDefault(variable.asElement(), input) : input;
                return resolved instanceof WildcardType || captured(resolved);
            });
        }

        private Shape conditionalStoredInputs(ExpressionTree expression, TypeElement iface,
                                              List<? extends TypeMirror> inputs, ConditionalInputs expected) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                Shape left = conditionalStoredInputs(condition.getTrueExpression(), iface, inputs, expected);
                Shape right = conditionalStoredInputs(condition.getFalseExpression(), iface, inputs, expected);
                if (left == null) { return right; }
                if (right == null) { return left; }
                if (left.losesQuestionMark(right) || right.losesQuestionMark(left)
                        || left.losesJavaArgument(right) || right.losesJavaArgument(left)) {
                    report(value, Origin.HIDDEN, false, "the conditional callbacks change fixed input type-argument nullability; "
                            + "keep compatible callback input types");
                }
                return left.or(right);
            }
            if (value instanceof LambdaExpressionTree || value instanceof MemberReferenceTree
                    || !(declaredBound(typeOf(value)) instanceof DeclaredType functional)) { return null; }
            DeclaredType viewed = asSuper(functional, iface);
            if (viewed == null) { return null; }
            ExecutableType sam = (ExecutableType) types.asMemberOf(viewed, functionalMethod(iface));
            Shape functionShape = shapeAs(callbackValueShape(value), functional, iface);
            List<Shape> given = parameterShapes(iface.asType(), typeBindings(iface, functionShape));
            if (given.size() != inputs.size()) { return null; }
            List<Shape> projected = new ArrayList<>();
            for (int i = 0; i < inputs.size(); i++) {
                TypeMirror layout = inputs.get(i);
                if (layout instanceof WildcardType || captured(layout)) { return null; }
                Shape part = given.get(i);
                if (declaredBound(layout) instanceof DeclaredType target && target.asElement() instanceof TypeElement owner) {
                    TypeMirror actual = declaredBound(sam.getParameterTypes().get(i));
                    if (asSuper(actual, owner) == null) { return null; }
                    Shape seen = shapeAs(part, actual, owner);
                    part = seen.withRoot(part.nullable(), part.fromJava());
                }
                projected.add(part);
            }
            Shape actual = new Shape(false, projected);
            if (actual.losesQuestionMark(expected.allowed()) || actual.lacksQuestionMark(expected.required())
                    || actual.losesJavaArgument(expected.allowed())) {
                report(value, Origin.HIDDEN, false, "the stored callback changes fixed input nullability; "
                        + "keep compatible callback input types");
            }
            return actual;
        }

        /**
         * `c ? anInteger : aLong` has the type `long`: when the branches are numbers of different types,
         * or a boxed and a primitive one, Java unboxes them all. So does a switch that goes where a
         * primitive is expected. NullAway does not look into the branches.
         */
        private void checkPromotedBranch(ExpressionTree branch) {
            if (BOXES.contains(erasedName(typeOf(branch)))) {
                reportValue(branch, branch, false, ", but the `if` or `when` has a primitive type, so it is used as "
                        + "a number or boolean here");
            }
        }

        @Override
        public Void visitLambdaExpression(LambdaExpressionTree lambda, Void unused) {
            State before = new State(state);
            Tree result = lambda.getBody() instanceof ExpressionTree expression ? unwrap(expression) : lambda.getBody();
            if (result instanceof BlockTree || result instanceof ConditionalExpressionTree || result instanceof SwitchExpressionTree) {
                TypeMirror target = observedCallbackResult(getCurrentPath(), result instanceof BlockTree);
                if (target != null) { blockResults.put(lambda, new BlockResults(functionResult(typeOf(lambda)), target)); }
            }
            enterLambda(getCurrentPath());
            super.visitLambdaExpression(lambda, unused);
            if (lambda.getBody() instanceof ExpressionTree body) {
                if (blockResults.containsKey(lambda)) { rememberReturn(blockResults.get(lambda), body, null, new ReturnPath()); }
                checkLambdaResult(getCurrentPath(), body);
            }
            state = before;
            return null;
        }

        /** Inherited interfaces can bind a result variable declared on a parent functional interface. */
        private TypeMirror samResult(TypeMirror type) {
            if (!(type instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement iface)
                    || !elements.isFunctionalInterface(iface)) { return null; }
            ExecutableElement sam = functionalMethod(iface);
            return sam == null ? null : ((ExecutableType) types.asMemberOf(declared, sam)).getReturnType();
        }

        /** A stream mapper infers a result alone. Other producers sharing R are checked together after the call. */
        private TypeMirror observedCallbackResult(TreePath lambda, boolean block) {
            TreePath child = lambda;
            TreePath parent = child.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree) {
                child = parent;
                parent = parent.getParentPath();
            }
            List<? extends ExpressionTree> args;
            if (parent.getLeaf() instanceof MethodInvocationTree call) { args = call.getArguments(); }
            else if (parent.getLeaf() instanceof NewClassTree creation) { args = creation.getArguments(); }
            else { return null; }
            if (!(trees.getElement(parent) instanceof ExecutableElement method)) { return null; }
            if (args.size() > 1 && isAxolotlCode(method)) {
                int index = args.indexOf(child.getLeaf());
                if (index < 0 || !(samResult(elementParameterType(method, index, args)) instanceof TypeVariable result)) {
                    return null;
                }
                for (int i = 0; i < args.size(); i++) {
                    if (i != index && samResult(elementParameterType(method, i, args)) instanceof TypeVariable other
                            && other.asElement().equals(result.asElement())) { return result; }
                }
                return null;
            }
            if (!block || args.size() != 1 || method.getParameters().size() != 1) { return null; }
            String name = method.getSimpleName().toString();
            boolean mapper = declaredIn(method, "java.util.stream.Stream") && (name.equals("map") || name.equals("flatMap"))
                    || declaredIn(method, "axl.lang.Nulls") && PIPE_MAPS.contains(name);
            return mapper ? functionResult(method.getParameters().getFirst().asType()) : null;
        }

        private record BlockValue(Shape value, Shape allowed) {}

        private record BlockResults(TypeMirror layout, TypeMirror target, Map<ExpressionTree, BlockValue> sources) {
            BlockResults(TypeMirror layout, TypeMirror target) { this(layout, target, new LinkedHashMap<>()); }
        }

        // A return can reach one call along many paths. Its receiver and arguments use the call's
        // own layout, so check those once. A forwarded value must still be checked in each output layout.
        private record ReturnPath(Set<Element> aliases, Set<ExpressionTree> inputsChecked) {
            ReturnPath() { this(new HashSet<>(), Collections.newSetFromMap(new IdentityHashMap<>())); }
            ReturnPath nested() { return new ReturnPath(new HashSet<>(), inputsChecked); }
        }

        /** Align returns with the functional result type before joining, as a subtype may reorder type arguments. */
        private void rememberReturn(BlockResults block, ExpressionTree result, Shape alias, ReturnPath path) {
            TypeMirror layout = block.layout();
            if (layout == null) { return; }
            ExpressionTree value = unwrap(result);
            if (value instanceof ConditionalExpressionTree condition) {
                inBranch(condition.getCondition(), true, () -> {
                    rememberReturn(block, condition.getTrueExpression(), alias, path);
                    return null;
                });
                inBranch(condition.getCondition(), false, () -> {
                    rememberReturn(block, condition.getFalseExpression(), alias, path);
                    return null;
                });
                return;
            }
            if (value instanceof SwitchExpressionTree sw) {
                yielded(sw).forEach(arm -> rememberReturn(block, arm, alias, path));
                return;
            }
            // A local's root can be narrowed at return. Its nested permissions must hold for each stored value.
            Element local = value instanceof IdentifierTree ? element(value) : null;
            ExpressionTree init = inferredLocals.contains(local) ? initializers.get(local) : null;
            if (init != null) {
                if (!path.aliases().add(local)) { return; }
                Shape root = alias == null ? valueShape(value) : alias;
                // A fresh arm can adapt to the local's own type, never to a wider type inferred at return.
                Shape localShape = inferredAssignments.containsKey(local) ? Shape.NONE
                        : projectConditionalShape(shape(value), typeOf(value), layout, new HashSet<>());
                Shape stored = (localShape == null ? Shape.NONE : localShape).withRoot(root.nullable(), root.fromJava());
                rememberReturn(block, init, stored, path);
                for (ExpressionTree assigned : inferredAssignments.getOrDefault(local, Set.of())) {
                    rememberReturn(block, assigned, stored, path);
                }
                return;
            }
            rememberSource(block, result, alias, path);
        }

        private void rememberSource(BlockResults block, ExpressionTree result, Shape alias, ReturnPath path) {
            TypeMirror layout = block.layout();
            ExpressionTree value = unwrap(result);
            Shape given = alias == null ? valueShape(result) : shape(result).withRoot(alias.nullable(), alias.fromJava());
            Shape projected = projectConditionalShape(given, typeOf(result), layout, new HashSet<>());
            if (projected == null && (given.hasOwners() || shapeOf(layout, Map.of()).hasOwners())) {
                projectionFailure(result, null);
                return;
            }
            BlockValue source = new BlockValue(projected == null ? given : projected, alias == null ? Shape.ANY : alias);
            if (element(value) instanceof ExecutableElement method && (isRequireNonNull(method)
                    || Shape.NONE.lacksQuestionMark(nullableRequirements(block.target(), source.value())))) {
                Shape forwarded = alias == null ? fullyInferred(layout).withRoot(given.nullable(), given.fromJava()) : alias;
                checkMappedCall(block, value, method, forwarded, path);
            }
            block.sources().merge(result, source, (a, b) ->
                    new BlockValue(a.value().or(b.value()), a.allowed().and(b.allowed())));
        }

        /** Follow only the type variables shared with the result. A concrete result has its own contract. */
        private void checkMappedCall(BlockResults block, ExpressionTree value, ExecutableElement method,
                                     Shape forwarded, ReturnPath path) {
            if (!(method.getEnclosingElement() instanceof TypeElement owner)) { return; }
            TypeMirror returned = value instanceof NewClassTree ? owner.asType() : method.getReturnType();
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            variables.addAll(owner.getTypeParameters());
            variables.removeIf(variable -> !dependsOnCallVariables(returned, Set.of(variable)));
            if (variables.isEmpty()) { return; }
            boolean checkInputs = path.inputsChecked().add(value);
            if (checkInputs && value instanceof MethodInvocationTree call && call.getMethodSelect() instanceof MemberSelectTree select
                    && !isTypeName(select.getExpression()) && !Collections.disjoint(variables, owner.getTypeParameters())
                    && Shape.NONE.lacksQuestionMark(shape(select.getExpression()))) {
                BlockResults receiver = new BlockResults(typeOf(select.getExpression()), null);
                rememberReturn(receiver, select.getExpression(), null, path.nested());
                mappedBlock(receiver, false);
            }
            List<? extends ExpressionTree> args = value instanceof MethodInvocationTree call ? call.getArguments()
                    : value instanceof NewClassTree created ? created.getArguments() : List.of();
            List<BlockResults> inputs = new ArrayList<>();
            for (int i = 0; i < args.size() && !method.getParameters().isEmpty(); i++) {
                TypeMirror formal = elementParameterType(method, i, args);
                if (!dependsOnCallVariables(formal, variables)) { continue; }
                // A call like requireNonNull(T) may forward its argument. Keep the call's root
                // (in particular a successful assertion), but check every nested source.
                if (types.isSameType(formal, returned)) {
                    rememberReturn(block, args.get(i), forwarded, path);
                } else if (checkInputs) {
                    rememberInput(inputs, method, args, i, formal, path);
                }
            }
            inputs.forEach(group -> mappedBlock(group, false));
            ExpressionTree fallback = elvisFallback(value);
            if (fallback != null) { rememberReturn(block, fallback, forwarded, path); }
        }

        /** Puts what the parameters of a lambda get into `state` and `shapes`. */
        private void enterLambda(TreePath path) {
            LambdaExpressionTree lambda = (LambdaExpressionTree) path.getLeaf();
            List<Shape> passed = passedShapes(path);
            List<Shape> declared = parameterShapes(trees.getTypeMirror(path), Map.of());
            for (int i = 0; i < lambda.getParameters().size(); i++) {
                Element element = trees.getElement(new TreePath(path, lambda.getParameters().get(i)));
                if (element == null) {
                    continue;
                }
                boolean fromJava = strict && passedToJava(path, i);
                inferredLocals.add(element);
                Shape fromCall = i < passed.size() ? passed.get(i) : Shape.NONE;
                Shape fromType = i < declared.size() ? declared.get(i) : Shape.NONE;
                shapes.put(element, fromCall.or(fromType).nonNull());
                // NullAway sees the `?` of a parameter written with its type, not that of the type argument it comes
                // from; the function of `a?.b` gets `a` only when it is not null.
                boolean written = annotatedNullable(lambda.getParameters().get(i).getType()) || afterSafeCall(path);
                boolean guarded = afterSafeCall(path) && !annotatedNullable(lambda.getParameters().get(i).getType());
                // `{ s: String -> ... }` checks its parameter on entry, as a public function does.
                boolean checked = writtenType(lambda.getParameters().get(i)) && !written;
                state.locals.put(element, element.asType().getKind().isPrimitive() || guarded ? Origin.NONE
                        : fromType.nullable() && written ? Origin.DECLARED : fromType.nullable() || fromCall.nullable() ? Origin.HIDDEN
                        : openTypeVariable(element.asType()) && !afterSafeCall(path) ? Origin.OPEN
                        : (fromJava || fromCall.fromJava()) && !checked ? Origin.PLATFORM : Origin.NONE);
                if (state.locals.get(element) == Origin.PLATFORM) {
                    javaParameters.add(element);
                }
            }
        }

        /** `(String s) -> ...`: a lambda parameter written with its type, which javac does not have to infer. */
        private boolean writtenType(VariableTree parameter) {
            long start = start(unit, parameter);
            long end = end(unit, parameter);
            return start >= 0 && end <= source.length()
                    && !parameter.getName().contentEquals(source.substring((int) start, (int) end).strip());
        }

        /**
         * What a lambda with an expression body gives, with what its parameters get; null while it is
         * being worked out, as the parameters of a pipe's `map` ask for the shape of the call around it.
         */
        private Shape lambdaResult(LambdaExpressionTree lambda, ExpressionTree body) {
            return lambdaResult(lambda, body, false);
        }

        private Shape lambdaResult(LambdaExpressionTree lambda, ExpressionTree body, boolean restoreNestedQualifiers) {
            TreePath path = pathOf(lambda);
            if (path == null || !enteredLambdas.add(lambda)) {
                return null;
            }
            State before = state;
            state = new State(before);
            try {
                enterLambda(path);
                Shape given = valueShape(body);
                if (restoreNestedQualifiers) {
                    given = callbackValueShape(body).withRoot(given.nullable(), given.fromJava());
                }
                return origin(body) == Origin.PLATFORM ? given.withRoot(false, true) : given;
            } finally {
                state = before;
                enteredLambdas.remove(lambda);
            }
        }

        @Override
        public Void visitMemberReference(MemberReferenceTree reference, Void unused) {
            super.visitMemberReference(reference, unused);
            if (element(reference) instanceof ExecutableElement method) {
                checkReference(reference, method);
            }
            return null;
        }

        /**
         * A method reference gets what a lambda in its place would get as parameters, and must return
         * what it would return. Reports the first problem.
         */
        private void checkReference(MemberReferenceTree reference, ExecutableElement method) {
            TypeMirror target = targetType(getCurrentPath());
            if (target == null) { target = trees.getTypeMirror(getCurrentPath()); }
            if (!(target instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) {
                return;
            }
            ExecutableElement sam = functionalMethod(iface);
            ReferenceTypes referenceTypes = referenceTypes(reference, method);
            List<Origin> given = referenceArguments(declared, sam);
            List<? extends TypeMirror> passed = ((ExecutableType) types.asMemberOf(declared, sam)).getParameterTypes();
            boolean unbound = method.getKind() == ElementKind.METHOD && !method.getModifiers().contains(Modifier.STATIC)
                    && isTypeName(reference.getQualifierExpression());
            // Above ten elements List::of and Set::of use one E... parameter for every callback input.
            boolean factoryVarargs = method.isVarArgs() && rejectsNullElements(method);
            for (int i = 0; i < given.size(); i++) {
                int index = unbound ? i - 1 : i;
                int slot = factoryVarargs ? Math.min(index, method.getParameters().size() - 1) : index;
                if (index >= 0 && referenceTypes != null) {
                    TypeMirror parameter = referenceParameter(method, index, passed.subList(unbound ? 1 : 0, passed.size()));
                    if (parameter != null && (shapeOf(parameter, referenceTypes.bindings()).nullable()
                            || parameter instanceof TypeVariable variable && nullableBound(variable))
                            && rejectedCount(reference, method) <= slot) { continue; }
                }
                boolean wrong = unbound && i == 0 ? checkReferenceReceiver(reference, given.get(i), passed.get(i), isNullMarked(iface))
                        : slot < method.getParameters().size()
                        && checkReferenceParameter(reference, method, slot, given.get(i), isNullMarked(iface));
                if (wrong) {
                    return;
                }
            }
            TypeMirror returned = ((ExecutableType) types.asMemberOf(declared, sam)).getReturnType();
            boolean absent = PlatformValues.returnsNullByContract(method);
            if (returned.getKind() == TypeKind.VOID || returned.getKind().isPrimitive()
                    || !absent && !PlatformValues.isNullable(method, method.getReturnType())
                    || resultMayBeNull(getCurrentPath(), iface, sam, returned)) {
                checkReferenceStructure(reference, method, referenceTypes);
                return;
            }
            report(reference, absent ? Origin.ABSENT : Origin.DECLARED, isNullMarked(iface), "`" + reference + "` may return null, but `"
                    + iface.getSimpleName() + "." + sam.getSimpleName() + "` returns `" + typeName(returned)
                    + "` here; use a lambda with `?:`");
        }

        /** The referenced declaration and the functional descriptor share inferred variables. */
        private record ReferenceTypes(TypeMirror layout, Shape result, Shape inferred,
                                      Map<Element, Shape> bindings, Map<Element, TypeMirror> layouts,
                                      Set<Element> variables, ExecutableType descriptor, List<Shape> arguments) {}

        private TypeMirror referenceParameter(ExecutableElement method, int index, List<? extends TypeMirror> inputs) {
            if (method.getParameters().isEmpty()) { return null; }
            int last = method.getParameters().size() - 1;
            if (index > last && !method.isVarArgs()) { return null; }
            int slot = Math.min(index, last);
            TypeMirror parameter = declarationPath(method) == null ? ClassfileTypes.parameter(method, slot, types)
                    : method.getParameters().get(slot).asType();
            if (method.isVarArgs() && index >= last && parameter instanceof ArrayType array
                    && (index >= inputs.size() || inputs.get(index).getKind() != TypeKind.ARRAY)) {
                return array.getComponentType();
            }
            return parameter;
        }

        private ReferenceTypes referenceTypes(MemberReferenceTree reference, ExecutableElement method) {
            TreePath path = pathOf(reference);
            TypeMirror context = path == null ? null : targetType(path);
            TypeMirror target = context != null ? context : typeOf(reference);
            if (!(target instanceof DeclaredType functional) || !(functional.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) { return null; }
            ExecutableType descriptor = (ExecutableType) types.asMemberOf(functional, functionalMethod(iface));
            boolean constructor = method.getKind() == ElementKind.CONSTRUCTOR;
            boolean unbound = !constructor && !method.getModifiers().contains(Modifier.STATIC)
                    && isTypeName(reference.getQualifierExpression());
            List<? extends TypeMirror> inputs = descriptor.getParameterTypes();
            List<Shape> passed = path == null ? List.of() : passedShapes(path);
            List<Shape> written = parameterShapes(functional, Map.of());
            List<Shape> arguments = new ArrayList<>();
            for (int i = 0; i < inputs.size(); i++) {
                arguments.add(context == null && i < passed.size() ? passed.get(i)
                        : shapeOf(inputs.get(i), Map.of()).or(i < written.size() ? written.get(i) : Shape.NONE));
            }
            TypeElement owner = (TypeElement) method.getEnclosingElement();
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            Map<Element, Shape> bound = new HashMap<>();
            Map<Element, Shape> inferred = new HashMap<>();
            Map<Element, TypeMirror> layouts = new HashMap<>();
            if (constructor && reference.getQualifierExpression() instanceof IdentifierTree) {
                variables.addAll(owner.getTypeParameters());
            } else if (!method.getModifiers().contains(Modifier.STATIC)) {
                TypeMirror receiver = unbound && !descriptor.getParameterTypes().isEmpty()
                        ? descriptor.getParameterTypes().getFirst() : typeOf(reference.getQualifierExpression());
                Shape receiverShape = unbound && !arguments.isEmpty() ? arguments.getFirst() : shape(reference.getQualifierExpression());
                bound.putAll(typeBindings(owner, shapeAs(receiverShape, receiver, owner)));
                Shape receiverParts = unbound && context == null ? inferredCallbackInputParts(reference, 0) : Shape.NONE;
                inferred.putAll(typeBindings(owner, shapeAs(receiverParts, receiver, owner)));
                inferredLayouts(owner.asType(), receiver, new HashSet<>(owner.getTypeParameters()), layouts);
            }
            TypeMirror returned = constructor ? owner.asType() : declarationPath(method) == null
                    ? ClassfileTypes.returned(method, types) : method.getReturnType();
            inferredLayouts(returned, descriptor.getReturnType(), variables, layouts);
            for (int i = unbound ? 1 : 0; i < inputs.size(); i++) {
                TypeMirror parameter = referenceParameter(method, i - (unbound ? 1 : 0), inputs.subList(unbound ? 1 : 0, inputs.size()));
                if (parameter == null) { continue; }
                BindingShapes matched = new BindingShapes(layouts);
                matched.source = reference;
                matched.sourceSlot = i;
                bind(parameter, arguments.get(i), inputs.get(i), matched);
                matched.forEach((variable, value) -> { if (variables.contains(variable)) { bound.merge(variable, value, Shape::or); } });
                Shape parts = inferredCallbackInputParts(reference, i);
                if (parameter instanceof DeclaredType declared && declared.asElement() instanceof TypeElement type) {
                    parts = shapeAs(parts, inputs.get(i), type);
                }
                bindInferredParts(parameter, parts, true, variables, inferred);
                inferredLayouts(parameter, inputs.get(i), variables, layouts);
            }
            for (Element variable : variables) {
                inferenceLimit((TypeParameterElement) variable, variables, layouts, inferred);
                if (!bound.containsKey(variable)) {
                    List<? extends TypeMirror> bounds = typeBounds((TypeParameterElement) variable);
                    TypeMirror upper = bounds.size() == 1 ? bounds.getFirst() : ((TypeVariable) variable.asType()).getUpperBound();
                    bound.put(variable, nullableRequirements(upper, shapeOf(upper, bound)).nonNull());
                }
            }
            if (context != null) {
                Map<Element, Shape> constrained = new HashMap<>();
                bindInferredParts(returned, shapeOf(descriptor.getReturnType(), Map.of()), true, variables, constrained);
                constrained.forEach((variable, parts) -> inferred.merge(variable, parts, Shape::and));
            }
            TypeMirror layout = returned instanceof TypeVariable variable
                    ? layouts.getOrDefault(variable.asElement(), declaredBound(returned)) : returned;
            Shape result = declaredShape(method, returned, bound);
            if (strict && PlatformValues.isPlatform(method, trusted, elements)) {
                result = result.withRoot(result.nullable(), true);
            }
            return new ReferenceTypes(layout, result, shapeOf(returned, inferred),
                    bound, layouts, variables, descriptor, arguments);
        }

        private void checkReferenceStructure(MemberReferenceTree reference, ExecutableElement method, ReferenceTypes view) {
            if (view == null) { return; }
            boolean unbound = method.getKind() == ElementKind.METHOD && !method.getModifiers().contains(Modifier.STATIC)
                    && isTypeName(reference.getQualifierExpression());
            List<? extends TypeMirror> inputs = view.descriptor().getParameterTypes();
            for (int i = unbound ? 1 : 0; i < inputs.size(); i++) {
                TypeMirror parameter = referenceParameter(method, i - (unbound ? 1 : 0), inputs.subList(unbound ? 1 : 0, inputs.size()));
                if (parameter == null) { continue; }
                Shape actual = view.arguments().get(i);
                Shape wanted = shapeOf(parameter, view.bindings());
                if (parameter instanceof DeclaredType type && type.asElement() instanceof TypeElement owner) {
                    actual = shapeAs(actual, inputs.get(i), owner);
                }
                // Unmarked Java roots follow the null contracts above, rather than its unannotated mirrors.
                boolean checkedRoot = isAxolotlCode(method) || parameter.getKind().isPrimitive()
                        || parameter instanceof TypeVariable || nonNullAnnotated(parameter);
                if (checkedRoot && actual.nullable() && !wanted.nullable()
                        || actual.losesQuestionMark(openWildcards(parameter, wanted))
                        || actual.lacksQuestionMark(nullableRequirements(parameter, wanted), true)) {
                    referenceMismatch(reference); return;
                }
            }
            for (Element element : view.variables()) {
                TypeParameterElement variable = (TypeParameterElement) element;
                Shape actual = view.bindings().getOrDefault(variable, Shape.NONE);
                for (TypeMirror bound : typeBounds(variable)) {
                    Shape wanted = shapeOf(bound, view.bindings());
                    boolean nullable = wanted.nullable() || !isNullMarked(variable.getEnclosingElement()) && !nonNullAnnotated(bound);
                    Shape seen = actual;
                    if (bound instanceof DeclaredType type && type.asElement() instanceof TypeElement owner) {
                        seen = shapeAs(actual, view.layouts().getOrDefault(variable, declaredBound(variable.asType())), owner);
                    }
                    if (actual.nullable() && !nullable || seen.losesQuestionMark(openWildcards(bound, wanted))
                            || seen.lacksQuestionMark(nullableRequirements(bound, wanted), true)) {
                        referenceMismatch(reference); return;
                    }
                }
            }
            TypeMirror result = lambdaResultType(pathOf(reference));
            if (result == null) {
                checkCallbackResultConstraint(pathOf(reference), reference, view.layout(), view.result(), view.inferred(), true);
                return;
            }
            if (result.getKind() == TypeKind.VOID || result.getKind().isPrimitive()) { return; }
            Shape actual = view.result();
            Shape inferred = view.inferred();
            if (result instanceof DeclaredType type && type.asElement() instanceof TypeElement owner) {
                actual = shapeAs(actual, view.layout(), owner);
                inferred = shapeAs(inferred, view.layout(), owner);
            }
            Shape wanted = shapeOf(result, Map.of());
            if (actual.nullable() && !wanted.nullable()
                    || actual.losesQuestionMark(openWildcards(result, wanted))
                    || actual.lacksQuestionMark(nullableRequirements(result, wanted).fixedParts(inferred), true)) {
                referenceMismatch(reference);
            } else if (view.result().fromJava() && !wanted.nullable()) {
                report(reference, Origin.PLATFORM, false, "`" + reference
                        + "` returns a value from Java code without nullness annotations, but the method reference result has no `?`; "
                        + "declare a nullable result or use a lambda that checks it");
            } else {
                checkJavaTypeArguments(reference, actual, openWildcards(result, wanted), "the result type of the method reference");
            }
        }

        private void referenceMismatch(MemberReferenceTree reference) {
            report(reference, Origin.HIDDEN, false, "the method reference changes type-argument nullability; "
                    + "keep the parameter and result nullability or use a lambda that constructs the declared type");
        }

        /** Why each value a method reference is called with may be null, as for the parameters of a lambda. */
        private List<Origin> referenceArguments(DeclaredType target, ExecutableElement sam) {
            List<Shape> passed = passedShapes(getCurrentPath());
            List<Shape> written = parameterShapes(target, Map.of());
            List<? extends TypeMirror> parameterTypes = ((ExecutableType) types.asMemberOf(target, sam)).getParameterTypes();
            List<Origin> origins = new ArrayList<>();
            for (int i = 0; i < sam.getParameters().size(); i++) {
                boolean fromJava = strict && passedToJava(getCurrentPath(), i);
                Shape fromCall = i < passed.size() ? passed.get(i) : Shape.NONE;
                Shape fromType = i < written.size() ? written.get(i) : Shape.NONE;
                // An IntBinaryOperator or a ToIntFunction gets numbers: null cannot arrive.
                origins.add(parameterTypes.get(i).getKind().isPrimitive() ? Origin.NONE
                        : fromCall.nullable() ? Origin.HIDDEN : fromType.nullable() ? Origin.DECLARED
                        : openTypeVariable(parameterTypes.get(i)) && !afterSafeCall(getCurrentPath()) ? Origin.OPEN
                        : fromJava || fromCall.fromJava() ? Origin.PLATFORM : Origin.NONE);
            }
            return origins;
        }

        private boolean checkReferenceReceiver(MemberReferenceTree reference, Origin origin, TypeMirror receiver,
                                               boolean nullAwayChecks) {
            String problem = origin == Origin.PLATFORM
                    ? "Java code without nullness annotations may call `" + reference + "` on null; pass a lambda that checks for null"
                    : origin == Origin.OPEN ? "`" + reference + "` is called on values of type `" + openName(receiver) + "`, which stands for "
                    + "any type, nullable ones too; use a lambda with `?.`, `?:`, a null check or `!!`"
                    + (captured(receiver) ? "" : ", or `" + receiver + " : Object` on the declaration to rule null out")
                    : "`" + reference + "` is called on values that may be null; use a lambda with `?.`, or drop the nulls first";
            return report(reference, origin, nullAwayChecks, problem);
        }

        /**
         * The parameters of Axolotl code say whether they accept null; those of a JDK method whose type is
         * a type argument of the receiver, such as `add` of `ys::add`, follow that type argument. A
         * primitive parameter unboxes what it gets.
         */
        private boolean checkReferenceParameter(MemberReferenceTree reference, ExecutableElement method, int index,
                                                Origin origin, boolean nullAwayChecks) {
            String rejects = referenceRejects(reference, method, index);
            if (rejects == null) {
                return false;
            }
            boolean declaredParameter = isAxolotlCode(method) && !method.getParameters().get(index).asType().getKind().isPrimitive();
            String gets = origin == Origin.PLATFORM
                    ? "Java code without nullness annotations may pass null to `" + calledName(method) + "`"
                    : "`" + reference + "` may get null";
            return report(reference, origin, nullAwayChecks && declaredParameter,
                    gets + ", but " + rejects + "; pass a lambda that checks for null");
        }

        /** Why a parameter of the method a reference stands for does not take null, or null when it does. */
        private String referenceRejects(MemberReferenceTree reference, ExecutableElement method, int index) {
            VariableElement param = method.getParameters().get(index);
            if (param.asType().getKind().isPrimitive()) {
                return "`" + calledName(method) + "` uses it as a number or boolean";
            }
            if (isAxolotlCode(method)) {
                return PlatformValues.isNullable(param, param.asType()) ? null
                        : "the parameter `" + param.getSimpleName() + "` does not accept null";
            }
            if (index < rejectedCount(reference, method)) {
                return "`" + calledName(method) + "` does not take null";
            }
            if (takesWrittenTypeArgument(reference, method, param)) {
                return "`" + calledName(method) + "` takes a type argument written without `?` here";
            }
            return null;
        }

        /** `"abc"::contains` and `TreeMap::get`, as the calls they stand for. */
        private int rejectedCount(MemberReferenceTree reference, ExecutableElement method) {
            ExpressionTree qualifier = reference.getQualifierExpression();
            String name = method.getKind() == ElementKind.CONSTRUCTOR ? "new" : method.getSimpleName().toString();
            if (!isTypeName(qualifier) && immutable(qualifier) && IMMUTABLE_QUERIES.contains(name)) {
                return 1;
            }
            // Calls check the elements in checkFactoryArguments. A reference has only the callback inputs.
            if (rejectsNullElements(method)) {
                return method.getParameters().size();
            }
            return rejectedCount(erasedName(typeOf(qualifier)) + "." + name, method);
        }

        // Static factories are not inherited from List, Set or Map. Subtypes may declare their own.
        private static boolean rejectsNullElements(ExecutableElement method) {
            return method.getEnclosingElement() instanceof TypeElement owner
                    && NULL_REJECTING_FACTORIES.contains(owner.getQualifiedName() + "." + method.getSimpleName());
        }

        private static String calledName(ExecutableElement method) {
            return method.getKind() == ElementKind.CONSTRUCTOR ? method.getEnclosingElement().getSimpleName().toString()
                    : method.getSimpleName().toString();
        }

        /** `ys::add` on an `ArrayList<String>`: the parameter is a type variable that the receiver gives without `?`. */
        private boolean takesWrittenTypeArgument(MemberReferenceTree reference, ExecutableElement method, VariableElement param) {
            ExpressionTree receiver = reference.getQualifierExpression();
            if (!(param.asType() instanceof TypeVariable variable) || nullableAnnotated(variable) || isTypeName(receiver)
                    || !(method.getEnclosingElement() instanceof TypeElement owner) || isNullMarked(owner)
                    || isOneOf(method, NULL_ARGUMENT_ALLOWED)) {
                return false;
            }
            Shape wanted = writtenBindings(owner, asSuper(typeOf(receiver), owner), receiverBindings(receiver, method))
                    .getOrDefault(variable.asElement(), Shape.ANY);
            return !wanted.nullable();
        }

        /**
         * `xs.forEach(c)` with `c: Consumer<String>` on a `List<String?>`: a function value gets what a
         * lambda in its place would get, but NullAway trusts the JDK's generic types.
         */
        private void checkFunctionArguments(MethodInvocationTree call, ExecutableElement method) {
            List<? extends ExpressionTree> args = call.getArguments();
            Map<Element, Shape> fixed = call.getMethodSelect() instanceof MemberSelectTree select
                    && !isTypeName(select.getExpression()) ? receiverBindings(select.getExpression(), method) : Map.of();
            Map<Element, Shape> bound = bindings(fixed, method, args, false);
            for (int i = 0; i < args.size() && !method.getParameters().isEmpty(); i++) {
                ExpressionTree arg = args.get(i);
                // javac infers the type arguments of other values, such as `Function.identity()`, from the call.
                if (!(unwrap(arg) instanceof IdentifierTree) && !(unwrap(arg) instanceof MemberSelectTree)) {
                    continue;
                }
                List<Shape> passed = parameterShapes(parameterType(method, i, args.size()), bound);
                List<Shape> accepted = acceptedShapes(arg);
                boolean rejects = false;
                for (int j = 0; j < Math.min(passed.size(), accepted.size()); j++) {
                    rejects |= passed.get(j).nullable() && !accepted.get(j).nullable();
                }
                if (rejects) {
                    String type = Messages.axlType(typeOf(arg).toString());
                    report(arg, Origin.HIDDEN, false, "`" + calledName(method) + "` may pass null to `" + arg
                            + "`, but it has the type `" + type + "`; add `?` to its type argument or " + DROP_NULLS);
                }
            }
        }

        /** What the parameters of a function value accept, by the type arguments of its value. */
        private List<Shape> acceptedShapes(ExpressionTree function) {
            if (!(typeOf(function) instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) {
                return List.of();
            }
            Map<Element, Shape> own = typeBindings(iface, shapeAs(shape(function), declared, iface));
            ExecutableType sam = (ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface));
            return sam.getParameterTypes().stream().map(p -> p.getKind().isPrimitive() ? Shape.ANY : shapeOf(p, own)).toList();
        }

        /** What may be null in the parameters that the call a lambda or method reference is passed to gives it. */
        private List<Shape> passedShapes(TreePath function) {
            TreePath parent = function.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree condition
                    && condition.getCondition() != function.getLeaf()) {
                function = parent;
                parent = parent.getParentPath();
            }
            List<? extends ExpressionTree> args;
            Map<Element, Shape> fixed;
            if (parent.getLeaf() instanceof MethodInvocationTree call) {
                args = call.getArguments();
                fixed = call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())
                        && trees.getElement(parent) instanceof ExecutableElement method
                        ? receiverBindings(select.getExpression(), method) : Map.of();
            } else if (parent.getLeaf() instanceof NewClassTree newClass) {
                args = newClass.getArguments();
                fixed = Map.of();
            } else {
                return List.of();
            }
            if (!(trees.getElement(parent) instanceof ExecutableElement callee)) {
                return List.of();
            }
            if (parent.getLeaf() instanceof MethodInvocationTree call && !isRuntime(callee)) {
                fixed = new HashMap<>(fixed);
                fixed.putAll(writtenMethodBindings(call, callee));
            }
            // The input of a wrapped map or flatMap lambda comes from the enclosing stream.
            if (PIPE_MAPS.contains(callee.getSimpleName().toString()) && declaredIn(callee, "axl.lang.Nulls")) {
                return passedShapes(parent);
            }
            for (int i = 0; i < args.size(); i++) {
                if (unwrap(args.get(i)) == unwrap((ExpressionTree) function.getLeaf())) {
                    TypeMirror parameter = callbackParameter(callee, i, elementParameterType(callee, i, args));
                    return parameterShapes(parameter, bindings(fixed, callee, args, false, true));
                }
            }
            return List.of();
        }

        // javac 21 can omit both bounds' qualifiers in Function<? super @Nullable T, ? extends @Nullable R>.
        // Read the same binary contract for the callback's inputs and result.
        private TypeMirror callbackParameter(ExecutableElement method, int index, TypeMirror raw) {
            if (raw == null || !isNullMarked(method) || declarationPath(method) != null) { return raw; }
            int fixed = method.getParameters().size() - (method.isVarArgs() ? 1 : 0);
            if (index < fixed) { return ClassfileTypes.parameter(method, index, types); }
            // A lambda in the varargs tail gets the callback type of one array element.
            if (method.isVarArgs() && raw instanceof DeclaredType
                    && ClassfileTypes.parameter(method, fixed, types) instanceof ArrayType array) {
                return array.getComponentType();
            }
            return raw;
        }

        /** The parameters of the single method of a functional interface type. */
        private List<Shape> parameterShapes(TypeMirror type, Map<Element, Shape> bindings) {
            if (!(type instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) {
                return List.of();
            }
            Map<Element, Shape> own = new HashMap<>();
            for (int i = 0; i < iface.getTypeParameters().size() && i < declared.getTypeArguments().size(); i++) {
                own.put(iface.getTypeParameters().get(i), shapeOf(declared.getTypeArguments().get(i), bindings));
            }
            ExecutableType sam = (ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface));
            return sam.getParameterTypes().stream().map(p -> shapeOf(p, own)).toList();
        }

        /** `a?.m()` becomes `Nulls.map(a, $n1 -> $n1.m())`, whose function only gets `a` when it is not null. */
        private boolean afterSafeCall(TreePath function) {
            TreePath parent = function.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree) {
                parent = parent.getParentPath();
            }
            return parent.getLeaf() instanceof MethodInvocationTree && trees.getElement(parent) instanceof ExecutableElement callee
                    && callee.getSimpleName().contentEquals("map") && declaredIn(callee, "axl.lang.Nulls");
        }

        /**
         * Whether Java code without nullness annotations may call a lambda or method reference with null as the
         * parameter at the index. The functional interface's method decides when it says its parameter is not
         * null, with an annotation or in a `@NullMarked` scope; otherwise the method the function is passed to
         * decides, which gives the interface its type arguments in a `@NullMarked` scope or is trusted. A type written
         * in Axolotl states its nullness: a function kept in a `val`, `var` or property, returned by a function or
         * passed to a function or constructor of Axolotl code gets what the type arguments say. One kept in a Java
         * field of an interface type that is not trusted, such as a JDK one, may reach any Java code.
         */
        private boolean passedToJava(TreePath function, int index) {
            TreePath parent = function.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree) {
                parent = parent.getParentPath();
            }
            TypeMirror type = trees.getTypeMirror(function);
            ExecutableElement sam = type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement iface
                    ? functionalMethod(iface) : null;
            if (sam != null && index < sam.getParameters().size() && nonNullParameter(sam.getParameters().get(index))) {
                return false;
            }
            boolean javaType = type instanceof DeclaredType declared && !PlatformValues.trustedType(declared.asElement(), trusted, elements);
            if (parent.getLeaf() instanceof MethodInvocationTree || parent.getLeaf() instanceof NewClassTree) {
                Element method = trees.getElement(parent);
                // A method that does not exist, as Kotlin's `xs.any({ ... })`, has an error of its own.
                if (!(method instanceof ExecutableElement) || trees.getTypeMirror(parent) == null
                        || trees.getTypeMirror(parent).getKind() == TypeKind.ERROR) {
                    return false;
                }
                if (declaredIn(method, "java.util.Optional") && OPTIONAL_COMBINATORS.contains(method.getSimpleName().toString())
                        || collectionCallback(method)) {
                    return false;
                }
                if (isAxolotlCode(method) && generated(method)) {
                    return false;
                }
                return !PlatformValues.trustedCallee(method, trusted, elements)
                        || method instanceof ExecutableElement callee && isOneOf(callee, NULL_PASSING);
            }
            if (parent.getLeaf() instanceof VariableTree || parent.getLeaf() instanceof ReturnTree && returnedByFunction(parent)) {
                return false;
            }
            if (parent.getLeaf() instanceof AssignmentTree assignment
                    && trees.getElement(new TreePath(parent, assignment.getVariable())) instanceof VariableElement variable) {
                return javaType && variable.getKind() == ElementKind.FIELD && !generated(variable.getEnclosingElement());
            }
            return javaType;
        }

        /** A `return` of a function rather than of a lambda, whose result type the function's signature writes. */
        private boolean returnedByFunction(TreePath returned) {
            for (TreePath path = returned.getParentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof LambdaExpressionTree) {
                    return false;
                }
                if (path.getLeaf() instanceof MethodTree) {
                    return true;
                }
            }
            return false;
        }

        /** A declaration of the generated code of this build, written in Axolotl. */
        private boolean generated(Element element) {
            // javac can discard a nested declaration's tree after generating an earlier file.
            return isGenerated(elements.getFileObjectOf(element));
        }

        /** `counts.forEach({ key, value -> ... })` on a JDK map or collection, see COLLECTION_CALLBACKS. */
        private boolean collectionCallback(Element method) {
            if (method == null || !COLLECTION_CALLBACKS.contains(method.getSimpleName().toString())
                    || !(method.getEnclosingElement() instanceof TypeElement owner) || !PlatformValues.isJdk(owner)) {
                return false;
            }
            return asSuper(owner.asType(), elements.getTypeElement("java.lang.Iterable")) != null
                    || asSuper(owner.asType(), elements.getTypeElement("java.util.Map")) != null;
        }

        /** What a lambda returns must fit the result of its functional interface. */
        private void checkLambdaResult(TreePath lambda, ExpressionTree result) {
            if (!(trees.getTypeMirror(lambda) instanceof DeclaredType target)
                    || !(target.asElement() instanceof TypeElement iface)
                    || iface.getQualifiedName().contentEquals("axl.lang.Nulls.Fallback")) {
                // `a ?: b` has the nullness of `b`, which the uses of the whole expression check.
                return;
            }
            ExecutableElement method = functionalMethod(iface);
            if (method == null) {
                return;
            }
            TypeMirror returned = ((ExecutableType) types.asMemberOf(target, method)).getReturnType();
            String name = "`" + iface.getSimpleName() + "." + method.getSimpleName() + "`";
            if (returned.getKind() == TypeKind.VOID) {
                return;
            }
            if (returned.getKind().isPrimitive()) {
                checkUnboxing(result, false);
                return;
            }
            TypeMirror written = lambdaResultType(lambda);
            if (written != null) {
                checkTypeArguments(result, written, Map.of(), "the result type of the lambda");
                checkLambdaInvariance(result, written, callbackWitness(lambda) != null);
            } else {
                TypeMirror layout = declaredBound(typeOf(result));
                Shape given = callbackValueShape(result);
                Shape available = layout instanceof DeclaredType type && type.asElement() instanceof TypeElement owner
                        ? inferredParts(result, owner, 0) : Shape.NONE;
                checkCallbackResultConstraint(lambda, result, layout, given, available, false);
            }
            Origin origin = origin(result);
            if (origin == Origin.NONE || passesOn(result, returned) || written != null && nullableAnnotated(written)
                    || resultMayBeNull(lambda, iface, method, returned)) {
                return;
            }
            TreePath parent = lambda.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree) {
                parent = parent.getParentPath();
            }
            boolean attemptInLambda = parent.getLeaf() instanceof MethodInvocationTree
                    && trees.getElement(parent) instanceof ExecutableElement callee
                    && callee.getSimpleName().contentEquals("attempt") && isRuntime(callee) && resultOfLambda(parent);
            if (attemptInLambda) {
                report(result, origin, false, describe(result) + ", but the result type has no `?` there; " + FIX);
                return;
            }
            boolean attemptError = parent.getLeaf() instanceof MethodInvocationTree call
                    && trees.getElement(parent) instanceof ExecutableElement callee
                    && callee.getSimpleName().contentEquals("attempt") && isRuntime(callee)
                    && call.getArguments().indexOf(lambda.getLeaf()) == 1;
            if (attemptError) {
                // The `else` gives the error of the `Result`; a written error type says whether it may be null.
                if (!Boolean.TRUE.equals(targetTypeArgNullable(parent, 1))) {
                    report(result, origin, false, attemptErrorNullable(result, parent));
                }
                return;
            }
            boolean attemptValue = parent.getLeaf() instanceof MethodInvocationTree call
                    && trees.getElement(parent) instanceof ExecutableElement callee
                    && callee.getSimpleName().contentEquals("attempt") && isRuntime(callee)
                    && call.getArguments().indexOf(lambda.getLeaf()) == 0;
            if (attemptValue && trees.getTypeMirror(parent) instanceof DeclaredType resultType
                    && resultType.getTypeArguments().size() == 2) {
                // The lambda and its interface are the expansion's: the message is about `attempt` and its `Result`.
                String type = Messages.axlType(resultType.toString());
                String value = Messages.axlType(resultType.getTypeArguments().getFirst().toString());
                String error = Messages.axlType(resultType.getTypeArguments().getLast().toString());
                reportValue(result, result, isNullMarked(iface), ", but the value of `attempt` becomes the `Ok` of `" + type
                        + "`, which does not hold null", "add `!!` (a null then becomes an `Err`) or write `Result<" + value
                        + "?, " + error + ">`");
                return;
            }
            int before = reports.size();
            // `Nulls.nonNull` wraps the lambda of a pipe's `map` whose elements go where null is not allowed.
            String wanted = iface.getQualifiedName().contentEquals("axl.lang.Nulls.NonNullFunction")
                    ? "the elements of `map` are `" + typeName(returned) + "` here" : name + " returns `" + typeName(returned) + "` here";
            reportValue(result, result, isNullMarked(iface), ", but the lambda must not return null: " + wanted);
            if (parent.getLeaf() instanceof MethodInvocationTree call
                    && trees.getElement(parent) instanceof ExecutableElement callee) {
                int index = call.getArguments().indexOf(lambda.getLeaf());
                TypeMirror param = index < 0 ? null : parameterType(callee, index, call.getArguments().size());
                if (param != null && inferredVariable(callee, functionResult(param))) {
                    for (Report r : reports.subList(before, reports.size())) {
                        inferredResults.put(r, lambda);
                    }
                }
            }
        }

        /** `else e -> null` of an `attempt`: the error of the `Result` may be null, but its type is not written with `?`. */
        private String attemptErrorNullable(ExpressionTree result, TreePath attempt) {
            TypeMirror type = trees.getTypeMirror(attempt);
            String value = type instanceof DeclaredType declared && declared.getTypeArguments().size() == 2
                    ? typeName(declared.getTypeArguments().getFirst()).replace("?", "") : "T";
            boolean literal = unwrap(result).getKind() == Tree.Kind.NULL_LITERAL;
            String error = literal ? "Exception" : typeName(typeOf(result)).replace("?", "");
            String written = "write the error type with `?`, as in `Result<" + value + ", " + error + "?>`";
            if (literal) {
                return "the `else` of `attempt` gives the error of the `Result` and cannot be `null`; give it the exception, "
                        + "`else e -> e`, or " + written;
            }
            return describe(result) + ", but the `else` of `attempt` gives the error of the `Result`, which cannot be null; "
                    + "give a fallback with `?:`, or " + written;
        }

        private boolean resultMayBeNull(TreePath lambda, TypeElement iface, ExecutableElement method, TypeMirror returned) {
            // `Nulls.nullable` and `Nulls.asGiven`, for a pipe's `map` that may give null: javac 21 does not read the
            // `@Nullable R` of its method from the class file.
            if (PlatformValues.isNullable(method, returned)
                    || iface.getQualifiedName().contentEquals("axl.lang.Nulls.NullableFunction")) {
                return true;
            }
            TreePath parent = lambda.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree) {
                parent = parent.getParentPath();
            }
            ExecutableElement callee = parent.getLeaf() instanceof MethodInvocationTree
                    && trees.getElement(parent) instanceof ExecutableElement e ? e : null;
            TreePath child = lambda;
            TreePath writtenParent = child.getParentPath();
            while (writtenParent.getLeaf() instanceof ParenthesizedTree || writtenParent.getLeaf() instanceof ConditionalExpressionTree condition
                    && condition.getCondition() != child.getLeaf()) {
                child = writtenParent;
                writtenParent = writtenParent.getParentPath();
            }
            if (writtenParent.getLeaf() instanceof NewClassTree call && element(call) instanceof ExecutableElement constructor
                    && call.getIdentifier() instanceof ParameterizedTypeTree generic && typeOf(call) instanceof DeclaredType type
                    && constructor.getEnclosingElement() instanceof TypeElement created) {
                int index = call.getArguments().indexOf(child.getLeaf());
                if (index >= 0) {
                    TypeMirror parameter = restoredElementParameterType(constructor, index, call.getArguments());
                    TypeMirror result = functionResult(parameter);
                    Map<Element, Shape> fixed = constructorBindings(writtenParent, created, generic, type);
                    if (dependsOnCallVariables(result, fixed.keySet()) && shapeOf(result, fixed).nullable()) { return true; }
                }
            }
            if (writtenParent.getLeaf() instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement writtenCallee
                    && !isRuntime(writtenCallee)) {
                Map<Element, Shape> fixed = new HashMap<>(writtenMethodBindings(call, writtenCallee));
                int index = call.getArguments().indexOf(child.getLeaf());
                if (!fixed.isEmpty() && index >= 0 && !writtenCallee.getParameters().isEmpty()) {
                    if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                        fixed.putAll(receiverBindings(select.getExpression(), writtenCallee));
                    }
                    int slot = Math.min(index, writtenCallee.getParameters().size() - 1);
                    TypeMirror parameter = declarationPath(writtenCallee) == null ? ClassfileTypes.parameter(writtenCallee, slot, types)
                            : writtenCallee.getParameters().get(slot).asType();
                    if (writtenCallee.isVarArgs() && index >= writtenCallee.getParameters().size() - 1 && parameter instanceof ArrayType array) {
                        parameter = array.getComponentType();
                    }
                    TypeMirror result = functionResult(parameter);
                    if (result != null && shapeOf(result, fixed).nullable()) { return true; }
                }
            }
            if (isNullMarked(iface)) {
                if (!(method.getReturnType() instanceof TypeVariable variable) || !nullableBound(variable)) {
                    return false;
                }
                // `attempt`: the result type of the enclosing function says whether the value may be null.
                if (callee != null && callee.getSimpleName().contentEquals("attempt") && isRuntime(callee)) {
                    int index = ((MethodInvocationTree) parent.getLeaf()).getArguments().indexOf(lambda.getLeaf());
                    return !Boolean.FALSE.equals(targetTypeArgNullable(parent, index));
                }
                return true;
            }
            if (callee == null) {
                return false;
            }
            if (isOneOf(callee, NULL_RESULT_ALLOWED)) {
                return true;
            }
            if (isOneOf(callee, NULL_VALUE_ALLOWED)
                    && ((MethodInvocationTree) parent.getLeaf()).getMethodSelect() instanceof MemberSelectTree select) {
                ExpressionTree receiver = select.getExpression();
                return shapeAs(shape(receiver), typeOf(receiver), elements.getTypeElement("java.util.Map")).arg(1).nullable();
            }
            List<? extends ExpressionTree> args = ((MethodInvocationTree) parent.getLeaf()).getArguments();
            int index = args.indexOf(child.getLeaf());
            if (!isNullMarked(callee) || index < 0) {
                return false;
            }
            // A null-marked method such as `Nulls.map` says in its parameter type whether the result may be null.
            TypeMirror declared = callbackParameter(callee, index, elementParameterType(callee, index, args));
            if (declared instanceof DeclaredType parameter && method.getReturnType() instanceof TypeVariable variable) {
                int position = iface.getTypeParameters().indexOf((TypeParameterElement) variable.asElement());
                if (position >= 0 && position < parameter.getTypeArguments().size()) {
                    TypeMirror argument = parameter.getTypeArguments().get(position);
                    return nullableAnnotated(argument)
                            || argument instanceof WildcardType wildcard && wildcard.getExtendsBound() != null
                            && nullableAnnotated(wildcard.getExtendsBound());
                }
            }
            return false;
        }

        /** Whether the method is one of the given `Type.method` names or overrides one. */
        private boolean isOneOf(ExecutableElement callee, Set<String> methods) {
            TypeMirror owner = types.erasure(callee.getEnclosingElement().asType());
            for (String allowed : methods) {
                int dot = allowed.lastIndexOf('.');
                TypeElement type = elements.getTypeElement(allowed.substring(0, dot));
                if (type != null && callee.getSimpleName().contentEquals(allowed.substring(dot + 1))
                        && types.isSubtype(owner, types.erasure(type.asType()))) {
                    return true;
                }
            }
            return false;
        }

        /**
         * `Ok(x)` and `attempt` take the nullness of their type arguments from where the value goes: the
         * result type of the function it is returned from, or the written type of a local. Null when unknown.
         */
        private Boolean targetTypeArgNullable(TreePath expression, int index) {
            TypeMirror argument = targetTypeArg(expression, index);
            return argument == null ? null : nullableAnnotated(argument);
        }

        private TypeMirror targetTypeArg(TreePath expression, int index) {
            TypeMirror target = targetType(expression);
            if (target instanceof DeclaredType declared && index < declared.getTypeArguments().size()) {
                return declared.getTypeArguments().get(index);
            }
            return null;
        }

        /** An explicit runtime identity witness retains the callback contract across conditional inference. */
        private TypeMirror callbackWitness(TreePath expression) {
            TreePath child = expression;
            TreePath parent = child.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree condition
                    && condition.getCondition() != child.getLeaf()) {
                child = parent;
                parent = parent.getParentPath();
            }
            if (parent.getLeaf() instanceof MethodInvocationTree call && call.getArguments().size() == 1
                    && call.getTypeArguments().size() == 1 && element(call) instanceof ExecutableElement method
                    && declaredIn(method, "axl.lang.Nulls") && method.getSimpleName().contentEquals("box")) {
                return trees.getTypeMirror(new TreePath(parent, call.getTypeArguments().getFirst()));
            }
            return null;
        }

        /** A type written at a declaration, assignment, return, cast or concrete checked call parameter. */
        private TypeMirror targetType(TreePath expression) {
            TreePath child = expression;
            TreePath parent = expression.getParentPath();
            // A branch of an `if` value goes where the whole value goes.
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree c
                    && c.getCondition() != child.getLeaf()) {
                child = parent;
                parent = parent.getParentPath();
            }
            TypeMirror target = null;
            if (parent.getLeaf() instanceof ReturnTree) {
                for (TreePath p = parent.getParentPath(); p != null && target == null; p = p.getParentPath()) {
                    if (p.getLeaf() instanceof LambdaExpressionTree) {
                        target = lambdaResultType(p);
                        if (target == null) {
                            return null;
                        }
                    } else if (p.getLeaf() instanceof MethodTree && trees.getElement(p) instanceof ExecutableElement method) {
                        target = method.getReturnType();
                    }
                }
            } else if (parent.getLeaf() instanceof LambdaExpressionTree) {
                target = lambdaResultType(parent);
            } else if (parent.getLeaf() instanceof AssignmentTree assignment) {
                target = typeOf(assignment.getVariable());
            } else if (parent.getLeaf() instanceof TypeCastTree cast) {
                target = trees.getTypeMirror(new TreePath(parent, cast.getType()));
            } else if (parent.getLeaf() instanceof VariableTree variable && !isVar(variable)) {
                Element element = trees.getElement(parent);
                target = element == null ? null : element.asType();
            } else if (parent.getLeaf() instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method) {
                TypeMirror witness = callbackWitness(child);
                target = witness != null ? witness : concreteParameterType(child, method, call.getArguments());
            } else if (parent.getLeaf() instanceof NewClassTree created && element(created) instanceof ExecutableElement constructor) {
                target = concreteParameterType(child, constructor, created.getArguments());
            }
            return target;
        }

        private TypeMirror concreteParameterType(TreePath argument, ExecutableElement method, List<? extends ExpressionTree> args) {
            if (!generated(method) && !isNullMarked(method)) {
                return null;
            }
            int index = args.indexOf(argument.getLeaf());
            TypeMirror target = index < 0 ? null : parameterType(method, index, args.size());
            if (target != null && declarationPath(method) == null) {
                int parameter = Math.min(index, method.getParameters().size() - 1);
                target = ClassfileTypes.parameter(method, parameter, types);
            }
            TypeMirror actual = trees.getTypeMirror(argument);
            if (method.isVarArgs() && index >= method.getParameters().size() - 1
                    && target instanceof ArrayType array && actual != null && actual.getKind() != TypeKind.ARRAY) {
                target = array.getComponentType();
            }
            return concreteTypeArguments(target) ? target : null;
        }

        /**
         * A value of `T` where `T` itself is expected: whatever `T` stands for, nullable or not, the value is one.
         * A null or a value of another type still needs to be ruled out.
         */
        private boolean passesOn(ExpressionTree value, TypeMirror target) {
            return target != null && openTypeVariable(target) && origin(value) == Origin.OPEN
                    && types.isSameType(typeOf(value), target);
        }

        /** NullAway checks `Ok(x)` against the result type of a function, but not of a lambda. */
        private boolean resultOfLambda(TreePath expression) {
            TreePath parent = expression.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree) {
                parent = parent.getParentPath();
            }
            if (parent.getLeaf() instanceof LambdaExpressionTree) {
                return true;
            }
            for (TreePath p = parent; parent.getLeaf() instanceof ReturnTree && p != null; p = p.getParentPath()) {
                if (p.getLeaf() instanceof LambdaExpressionTree) {
                    return true;
                }
                if (p.getLeaf() instanceof MethodTree) {
                    return false;
                }
            }
            return false;
        }

        /**
         * The result of a callback whose functional type is explicit at its declaration, return or use.
         * Unresolved generic call parameters stay unknown rather than fixing their inference here.
         */
        private TypeMirror lambdaResultType(TreePath lambda) {
            TypeMirror target = targetType(lambda);
            if (!(target instanceof DeclaredType type) || !(type.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) {
                return null;
            }
            ExecutableElement sam = functionalMethod(iface);
            TypeMirror returned = ((ExecutableType) types.asMemberOf(type, sam)).getReturnType();
            TypeMirror template = ((ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), sam)).getReturnType();
            if (template instanceof TypeVariable variable) {
                int index = iface.getTypeParameters().indexOf(variable.asElement());
                if (index >= 0 && index < type.getTypeArguments().size()
                        && type.getTypeArguments().get(index) instanceof WildcardType wildcard && wildcard.getExtendsBound() != null) {
                    return wildcard.getExtendsBound();
                }
            }
            return returned;
        }

        /** Recover declared binary qualifiers through stable inferred callback names and assertions. */
        private Shape callbackValueShape(ExpressionTree value) {
            return callbackValueShape(value, true);
        }

        private Shape callbackValueShape(ExpressionTree value, boolean legacyRuntime) {
            Shape given = shape(value);
            TypeMirror type = typeOf(value);
            if (type instanceof TypeVariable) {
                given = given.or(shapeOf(declaredBound(type), Map.of()));
            }
            ExpressionTree expression = unwrap(value);
            Element local = element(expression);
            if (expression instanceof ConditionalExpressionTree condition
                    && declaredBound(type) instanceof DeclaredType functional
                    && functional.asElement() instanceof TypeElement iface && elements.isFunctionalInterface(iface)) {
                Shape left = inBranch(condition.getCondition(), true, () -> callbackValueShape(condition.getTrueExpression(), false));
                Shape right = inBranch(condition.getCondition(), false, () -> callbackValueShape(condition.getFalseExpression(), false));
                left = shapeAs(left, declaredBound(typeOf(condition.getTrueExpression())), iface);
                right = shapeAs(right, declaredBound(typeOf(condition.getFalseExpression())), iface);
                return left.or(right).withRoot(given.nullable(), given.fromJava());
            }
            if (expression instanceof IdentifierTree && callbackShapes.containsKey(local)) {
                return callbackShapes.get(local).withRoot(given.nullable(), given.fromJava());
            }
            if (expression instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method) {
                if (isRequireNonNull(method) && !call.getArguments().isEmpty()
                        && declaredBound(type) instanceof DeclaredType functional
                        && functional.asElement() instanceof TypeElement iface && elements.isFunctionalInterface(iface)) {
                    ExpressionTree input = call.getArguments().getFirst();
                    TypeMirror inputType = declaredBound(typeOf(input));
                    if (!(inputType instanceof DeclaredType) || asSuper(inputType, iface) == null) { return given.nonNull(); }
                    Shape recovered = callbackValueShape(input, false);
                    Shape projected = shapeAs(recovered, inputType, iface);
                    return projected.withRoot(false, false);
                }
                // New alias/assertion traversal keeps runtime models; the established direct path is unchanged.
                if (declarationPath(method) == null && (legacyRuntime || !isRuntime(method))) {
                    Map<Element, Shape> fixed = new HashMap<>();
                    if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                        fixed.putAll(receiverBindings(select.getExpression(), method));
                    }
                    List<? extends TypeParameterElement> parameters = method.getTypeParameters();
                    Map<Element, Shape> closed = writtenMethodBindings(call, method);
                    if (!isRuntime(method) && closed.size() == parameters.size()) {
                        fixed.putAll(closed);
                    } else if (isRuntime(method)) {
                        for (int i = 0; i < Math.min(parameters.size(), call.getTypeArguments().size()); i++) {
                            fixed.put(parameters.get(i), shapeOf(call.getTypeArguments().get(i)));
                        }
                    }
                    Map<Element, Shape> bound = bindings(fixed, method, call.getArguments(), true);
                    Shape declared = shapeOf(method.getReturnType(), bound);
                    Shape restored = shapeOf(ClassfileTypes.returned(method, types), bound);
                    given = given.restoredQualifiers(declared, restored);
                }
            }
            return given;
        }

        private record CallbackResultConstraint(TypeMirror layout, Shape required, Shape allowed) {}

        /** Value arguments can fix a callback result even while other callee variables remain unresolved. */
        private CallbackResultConstraint callbackResultConstraint(TreePath function) {
            TreePath child = function;
            TreePath parent = child.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree condition
                    && condition.getCondition() != child.getLeaf()) {
                child = parent;
                parent = parent.getParentPath();
            }
            ExecutableElement method;
            List<? extends ExpressionTree> args;
            if (parent.getLeaf() instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement callee) {
                method = callee;
                args = call.getArguments();
            } else if (parent.getLeaf() instanceof NewClassTree created && element(created) instanceof ExecutableElement constructor) {
                method = constructor;
                args = created.getArguments();
            } else { return null; }
            if (!isAxolotlCode(method) || !(declaredBound(trees.getTypeMirror(function)) instanceof DeclaredType actual)) { return null; }
            int position = args.indexOf(child.getLeaf());
            if (position < 0 || method.getParameters().isEmpty()) { return null; }
            int slot = Math.min(position, method.getParameters().size() - 1);
            TypeMirror parameter = declarationPath(method) == null ? ClassfileTypes.parameter(method, slot, types)
                    : method.getParameters().get(slot).asType();
            if (method.isVarArgs() && position >= method.getParameters().size() - 1 && parameter instanceof ArrayType array) {
                parameter = array.getComponentType();
            }
            if (!(parameter instanceof DeclaredType formal) || !(formal.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) { return null; }
            ExecutableElement sam = functionalMethod(iface);
            ExecutableType template = (ExecutableType) types.asMemberOf(formal, sam);
            ExecutableType descriptor = (ExecutableType) types.asMemberOf(actual, sam);
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            if (method.getEnclosingElement() instanceof TypeElement owner) { variables.addAll(owner.getTypeParameters()); }
            Map<Element, Shape> data = new HashMap<>();
            Map<Element, Shape> available = new HashMap<>();
            Map<Element, TypeMirror> layouts = new HashMap<>();
            if (parent.getLeaf() instanceof MethodInvocationTree call) {
                fixedReceiverParts(call, method, available, layouts);
            }
            data.putAll(available);
            inferredLayouts(template.getReturnType(), descriptor.getReturnType(), variables, layouts);
            for (int i = 0; i < template.getParameterTypes().size(); i++) {
                inferredLayouts(template.getParameterTypes().get(i), descriptor.getParameterTypes().get(i), variables, layouts);
            }
            for (int i = 0; i < args.size(); i++) {
                ExpressionTree argument = unwrap(args.get(i));
                if (callbackExpression(argument) || declaredBound(typeOf(argument)) instanceof DeclaredType callback
                        && callback.asElement() instanceof TypeElement owner && elements.isFunctionalInterface(owner)) { continue; }
                TypeMirror input = elementParameterType(method, i, args);
                TypeMirror layout = declaredBound(typeOf(argument));
                if (input == null || layout == null) { continue; }
                TypeMirror view = input instanceof DeclaredType ? input : layout;
                Shape parts = view instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                        ? inferredParts(argument, owner, 0) : Shape.NONE;
                BindingShapes values = new BindingShapes(bindingLayouts(method, args));
                values.source = argument;
                Map<Element, Shape> positions = new HashMap<>();
                Map<Element, TypeMirror> inputLayouts = new HashMap<>();
                bind(input, valueShape(argument), typeOf(argument), values);
                bindInferredParts(input, parts, true, variables, positions);
                inferredLayouts(input, typeOf(argument), variables, inputLayouts);
                for (Element variable : values.keySet()) {
                    Shape value = values.get(variable);
                    Shape open = positions.getOrDefault(variable, Shape.NONE);
                    TypeMirror valueLayout = values.observed.getOrDefault(variable, inputLayouts.get(variable));
                    if (layouts.get(variable) instanceof IntersectionType && valueLayout != null) {
                        Shape projected = projectConditionalShape(value, valueLayout, layouts.get(variable), new HashSet<>());
                        Shape projectedOpen = projectConditionalShape(open, inputLayouts.get(variable), layouts.get(variable), new HashSet<>());
                        if (projected == null) { projectionFailure(argument, variable); }
                        else { value = projected; }
                        open = projectedOpen == null ? Shape.NONE : projectedOpen;
                    } else if (layouts.get(variable) instanceof DeclaredType target && target.asElement() instanceof TypeElement owner
                            && inputLayouts.get(variable) != null) {
                        value = shapeAs(value, declaredBound(valueLayout), owner);
                        open = shapeAs(open, declaredBound(inputLayouts.get(variable)), owner);
                    }
                    data.merge(variable, value, Shape::or);
                    available.merge(variable, open, Shape::and);
                }
                inputLayouts.forEach(layouts::putIfAbsent);
            }
            variables.forEach(variable -> inferenceLimit((TypeParameterElement) variable, variables, layouts, available));
            if (parent.getLeaf() instanceof MethodInvocationTree call && !isRuntime(method)) {
                Map<Element, Shape> written = writtenMethodBindings(call, method);
                data.putAll(written);
                available.putAll(written);
            }
            TypeMirror result = template.getReturnType();
            Shape written = shapeOf(result, data);
            Shape open = shapeOf(result, available);
            Shape allowed = openWildcards(result, written.or(open));
            return new CallbackResultConstraint(descriptor.getReturnType(), nullableRequirements(result, written), allowed);
        }

        private void checkCallbackResultConstraint(TreePath function, ExpressionTree value, TypeMirror layout,
                                                   Shape given, Shape available, boolean checkRoot) {
            CallbackResultConstraint constraint = callbackResultConstraint(function);
            if (constraint == null) { return; }
            if (checkRoot && given.nullable() && !constraint.allowed().nullable() && !constraint.allowed().fromJava()) {
                report(value, Origin.HIDDEN, false, "the callback result may be null, but its result type does not allow null; " + FIX);
                return;
            }
            if (checkRoot && given.fromJava() && !constraint.allowed().nullable() && !constraint.allowed().fromJava()) {
                report(value, Origin.PLATFORM, false, "the callback result comes from Java without nullness annotations; "
                        + "use a nullable result or a lambda that checks it");
                return;
            }
            if (declaredBound(constraint.layout()) instanceof IntersectionType) {
                Shape projected = projectConditionalShape(given, declaredBound(layout), constraint.layout(), new HashSet<>());
                Shape inferred = projectConditionalShape(available, declaredBound(layout), constraint.layout(), new HashSet<>());
                if (projected == null) {
                    report(value, Origin.HIDDEN, false, "cannot establish the callback's required intersection contract");
                    return;
                }
                given = projected;
                available = inferred == null ? Shape.NONE : inferred;
            } else {
                if (!(declaredBound(constraint.layout()) instanceof DeclaredType target)
                        || !(target.asElement() instanceof TypeElement owner)) { return; }
                given = shapeAs(given, declaredBound(layout), owner);
                available = shapeAs(available, declaredBound(layout), owner);
            }
            if (given.losesQuestionMark(constraint.allowed())
                    || given.lacksQuestionMark(constraint.required().fixedParts(available), true)) {
                report(value, Origin.HIDDEN, false, "the callback result changes nested type-argument nullability fixed by another argument; "
                        + "keep the same nullability or construct the declared result type explicitly");
            } else {
                checkJavaTypeArguments(value, given, constraint.allowed(), "the callback result");
            }
        }

        /** An unresolved call type variable must still be inferred jointly with its callback. */
        private static boolean concreteTypeArguments(TypeMirror type) {
            if (type instanceof TypeVariable) {
                return false;
            }
            if (type instanceof DeclaredType declared) {
                return declared.getTypeArguments().stream().allMatch(argument -> concreteTypeArguments(argument));
            }
            if (type instanceof WildcardType wildcard) {
                return concreteTypeArguments(wildcard.getExtendsBound()) && concreteTypeArguments(wildcard.getSuperBound());
            }
            return !(type instanceof ArrayType array) || concreteTypeArguments(array.getComponentType());
        }

        /** A fixed container cannot acquire nullable invariant arguments through a callback return. */
        private void checkLambdaInvariance(ExpressionTree value, TypeMirror declared, boolean witnessed) {
            ExpressionTree inner = unwrap(value);
            if (inner instanceof ConditionalExpressionTree condition) {
                checkLambdaInvariance(condition.getTrueExpression(), declared, witnessed);
                checkLambdaInvariance(condition.getFalseExpression(), declared, witnessed);
                return;
            }
            if (inner instanceof LambdaExpressionTree || inner instanceof MemberReferenceTree
                    || inner.getKind() == Tree.Kind.NULL_LITERAL
                    || !(declared instanceof DeclaredType type) || !(type.asElement() instanceof TypeElement owner)) {
                return;
            }
            TypeMirror layout = declaredBound(typeOf(value));
            Shape given = shapeAs(shape(value).or(shapeOf(layout, Map.of())), layout, owner);
            Shape wanted = shapeOf(declared, Map.of());
            if (witnessed && wildcardFree(declared) && given.losesQuestionMark(wanted)) {
                if (typedStores.add(value)) {
                    report(value, Origin.HIDDEN, false, "the lambda result loses nested type-argument nullability; "
                            + "keep the declared callback result type");
                }
                return;
            }
            Shape requirements = nullableRequirements(declared, wanted);
            if (!given.lacksQuestionMark(requirements, true)) {
                return;
            }
            requirements = requirements.fixedParts(inferredParts(value, owner, 0));
            if (given.lacksQuestionMark(requirements, true)) {
                typedStores.add(value);
                report(value, Origin.HIDDEN, false, "the lambda result changes nested type-argument nullability; "
                        + "keep the same nullability or construct the declared result type explicitly");
            }
        }

        /** Wildcard variance keeps its existing checks; the additional lambda loss check needs an exact contract. */
        private boolean wildcardFree(TypeMirror type) {
            if (type instanceof WildcardType || captured(type)) { return false; }
            if (type instanceof DeclaredType declared) {
                return declared.getTypeArguments().stream().allMatch(this::wildcardFree);
            }
            return !(type instanceof ArrayType array) || wildcardFree(array.getComponentType());
        }

        /** Mark only generic positions that this expression can still infer from its context. */
        private Shape inferredParts(ExpressionTree value, TypeElement target, int depth) {
            if (depth > 100) {
                return Shape.NONE;
            }
            ExpressionTree inner = unwrap(value);
            if (inner instanceof ConditionalExpressionTree condition) {
                if (unwrap(condition.getTrueExpression()).getKind() == Tree.Kind.NULL_LITERAL) {
                    return inferredParts(condition.getFalseExpression(), target, depth + 1);
                }
                if (unwrap(condition.getFalseExpression()).getKind() == Tree.Kind.NULL_LITERAL) {
                    return inferredParts(condition.getTrueExpression(), target, depth + 1);
                }
                return inferredParts(condition.getTrueExpression(), target, depth + 1)
                        .and(inferredParts(condition.getFalseExpression(), target, depth + 1));
            }
            if (inner instanceof LambdaExpressionTree lambda) {
                return inferredLambdaParts(lambda, target, depth + 1);
            }
            if (inner instanceof MemberReferenceTree reference && element(reference) instanceof ExecutableElement method
                    && typeOf(reference) instanceof DeclaredType functional
                    && functional.asElement() instanceof TypeElement iface && functionalMethod(iface) != null) {
                ReferenceTypes view = referenceTypes(reference, method);
                if (view == null) { return Shape.NONE; }
                ExecutableType template = (ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface));
                Map<Element, Shape> inferred = new HashMap<>();
                Set<Element> variables = new HashSet<>(iface.getTypeParameters());
                for (int i = 0; i < template.getParameterTypes().size(); i++) {
                    bindInferredParts(template.getParameterTypes().get(i), inferredCallbackInputParts(reference, i), false, variables, inferred);
                }
                bindInferredParts(template.getReturnType(), view.inferred(), true, variables, inferred);
                return shapeAs(shapeOf(iface.asType(), inferred), iface.asType(), target);
            }
            Element candidate = inner instanceof IdentifierTree ? element(inner) : null;
            TreePath parameter = candidate instanceof VariableElement ? declarationPath(candidate) : null;
            if (parameter != null && parameter.getLeaf() instanceof VariableTree variable
                    && parameter.getParentPath().getLeaf() instanceof LambdaExpressionTree
                    && !writtenType(variable) && targetType(parameter.getParentPath()) == null) {
                LambdaExpressionTree lambda = (LambdaExpressionTree) parameter.getParentPath().getLeaf();
                int index = lambda.getParameters().indexOf(variable);
                TypeMirror layout = declaredBound(typeOf(value));
                return shapeAs(inferredCallbackInputParts(lambda, index), layout, target);
            }
            ExecutableElement method;
            List<? extends ExpressionTree> args;
            TypeMirror returned;
            Set<Element> variables = new HashSet<>();
            if (inner instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement callee) {
                method = callee;
                args = call.getArguments();
                returned = declarationPath(method) == null ? ClassfileTypes.returned(method, types) : method.getReturnType();
            } else if (inner instanceof NewClassTree created && element(created) instanceof ExecutableElement constructor
                    && constructor.getEnclosingElement() instanceof TypeElement owner) {
                method = constructor;
                args = created.getArguments();
                returned = owner.asType();
                if (created.getIdentifier() instanceof ParameterizedTypeTree parameterized && parameterized.getTypeArguments().isEmpty()) {
                    variables.addAll(owner.getTypeParameters());
                }
            } else {
                return Shape.NONE;
            }
            variables.addAll(method.getTypeParameters());
            if (variables.isEmpty()) {
                return Shape.NONE;
            }
            Map<Element, Shape> inferred = new HashMap<>();
            Map<Element, TypeMirror> layouts = new HashMap<>();
            if (inner instanceof MethodInvocationTree call) {
                fixedReceiverParts(call, method, inferred, layouts);
            }
            for (int i = 0; i < args.size(); i++) {
                ExpressionTree argument = args.get(i);
                TypeMirror actual = declaredBound(typeOf(argument));
                if (actual == null || actual.getKind() == TypeKind.NULL) {
                    continue;
                }
                TypeMirror formal = parameterType(method, i, args.size());
                if (formal == null) {
                    continue;
                }
                if (method.isVarArgs() && i >= method.getParameters().size() - 1
                        && formal instanceof ArrayType array && actual.getKind() != TypeKind.ARRAY) {
                    formal = array.getComponentType();
                }
                TypeMirror view = formal instanceof DeclaredType ? formal : actual;
                Shape parts = view instanceof DeclaredType type && type.asElement() instanceof TypeElement owner
                        ? inferredParts(argument, owner, depth + 1) : Shape.NONE;
                bindInferredParts(formal, parts, true, variables, inferred);
            }
            inferredLayouts(returned, typeOf(value), variables, layouts);
            for (int i = 0; i < args.size(); i++) {
                TypeMirror formal = parameterType(method, i, args.size());
                if (formal != null) {
                    inferredLayouts(formal, typeOf(args.get(i)), variables, layouts);
                }
            }
            for (int pass = 0; pass < variables.size(); pass++) {
                for (Map.Entry<Element, TypeMirror> entry : new HashMap<>(layouts).entrySet()) {
                    if (entry.getKey() instanceof TypeParameterElement variable) {
                        for (TypeMirror bound : typeBounds(variable)) {
                            inferredLayouts(bound, entry.getValue(), variables, layouts);
                        }
                    }
                }
            }
            for (Element variable : variables) {
                inferenceLimit((TypeParameterElement) variable, variables, layouts, inferred);
            }
            Shape parts = shapeOf(returned, inferred);
            TypeMirror layout = returned instanceof TypeVariable ? declaredBound(typeOf(value)) : returned;
            if (parts == Shape.ANY) {
                parts = fullyInferred(layout);
            }
            return shapeAs(parts, layout, target);
        }

        /** Callback arguments keep their output inference; captures and explicitly typed inputs remain fixed. */
        private Shape inferredLambdaParts(LambdaExpressionTree lambda, TypeElement target, int depth) {
            if (!(typeOf(lambda) instanceof DeclaredType type) || !(type.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null) {
                return Shape.NONE;
            }
            ExecutableElement sam = functionalMethod(iface);
            ExecutableType template = (ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), sam);
            ExecutableType actual = (ExecutableType) types.asMemberOf(type, sam);
            Set<Element> variables = new HashSet<>(iface.getTypeParameters());
            Map<Element, Shape> inferred = new HashMap<>();
            TreePath path = pathOf(lambda);
            boolean joint = path != null && targetType(path) == null;
            for (int i = 0; i < lambda.getParameters().size() && i < template.getParameterTypes().size(); i++) {
                Shape parts = joint && !writtenType(lambda.getParameters().get(i))
                        ? inferredCallbackInputParts(lambda, i) : Shape.NONE;
                bindInferredParts(template.getParameterTypes().get(i), parts, false, variables, inferred);
            }
            List<ExpressionTree> results = new ArrayList<>();
            if (lambda.getBody() instanceof ExpressionTree body) {
                results.add(body);
            } else {
                new TreeScanner<Void, Void>() {
                    @Override public Void visitReturn(ReturnTree returned, Void unused) {
                        if (returned.getExpression() != null) { results.add(returned.getExpression()); }
                        return null;
                    }
                    @Override public Void visitLambdaExpression(LambdaExpressionTree nested, Void unused) { return null; }
                    @Override public Void visitClass(com.sun.source.tree.ClassTree nested, Void unused) { return null; }
                }.scan(lambda.getBody(), null);
            }
            TypeMirror returned = declaredBound(actual.getReturnType());
            for (ExpressionTree result : results) {
                Shape parts = unwrap(result).getKind() == Tree.Kind.NULL_LITERAL ? fullyInferred(returned)
                        : returned instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                        ? inferredParts(result, owner, depth + 1) : Shape.NONE;
                bindInferredParts(template.getReturnType(), parts, true, variables, inferred);
            }
            variables.forEach(variable -> inferred.putIfAbsent(variable, Shape.ANY));
            return shapeAs(shapeOf(iface.asType(), inferred), iface.asType(), target);
        }

        /** Only the callee's still-inferred variables can change an implicit callback input's qualifiers. */
        private Shape inferredCallbackInputParts(ExpressionTree callback, int index) {
            return inferredCallbackInputParts(callback, index, null);
        }

        private Shape inferredCallbackInputParts(ExpressionTree callback, int index, Set<Element> fixedByContext) {
            TreePath child = pathOf(callback);
            if (child == null || targetType(child) != null) { return Shape.NONE; }
            TreePath parent = child.getParentPath();
            while (parent.getLeaf() instanceof ParenthesizedTree || parent.getLeaf() instanceof ConditionalExpressionTree condition
                    && condition.getCondition() != child.getLeaf()) {
                child = parent;
                parent = parent.getParentPath();
            }
            ExecutableElement method;
            List<? extends ExpressionTree> args;
            Set<Element> variables = new HashSet<>();
            if (parent.getLeaf() instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement callee) {
                method = callee;
                args = call.getArguments();
            } else if (parent.getLeaf() instanceof NewClassTree created && element(created) instanceof ExecutableElement constructor
                    && constructor.getEnclosingElement() instanceof TypeElement owner) {
                method = constructor;
                args = created.getArguments();
                if (created.getIdentifier() instanceof ParameterizedTypeTree parameterized && parameterized.getTypeArguments().isEmpty()) {
                    variables.addAll(owner.getTypeParameters());
                }
            } else { return Shape.NONE; }
            // A pipe's mapper receives existing stream elements. Its wrapper cannot infer a wider input type.
            if (PIPE_MAPS.contains(method.getSimpleName().toString()) && declaredIn(method, "axl.lang.Nulls")) {
                return Shape.NONE;
            }
            int position = args.indexOf(child.getLeaf());
            if (position < 0) { return Shape.NONE; }
            TypeMirror parameter = elementParameterType(method, position, args);
            if (!(parameter instanceof DeclaredType functional) || !(functional.asElement() instanceof TypeElement iface)
                    || functionalMethod(iface) == null || !(typeOf(callback) instanceof DeclaredType actual)) {
                return Shape.NONE;
            }
            ExecutableElement sam = functionalMethod(iface);
            ExecutableType formalSam = (ExecutableType) types.asMemberOf(functional, sam);
            ExecutableType actualSam = (ExecutableType) types.asMemberOf(actual, sam);
            if (index < 0 || index >= formalSam.getParameterTypes().size() || index >= actualSam.getParameterTypes().size()) {
                return Shape.NONE;
            }
            variables.addAll(method.getTypeParameters());
            Map<Element, Shape> inferred = new HashMap<>();
            Map<Element, TypeMirror> layouts = new HashMap<>();
            if (parent.getLeaf() instanceof MethodInvocationTree call) {
                fixedReceiverParts(call, method, inferred, layouts);
            }
            Map<Element, Shape> callbackOutputs = new HashMap<>();
            for (int i = 0; i < args.size(); i++) {
                ExpressionTree argument = unwrap(args.get(i));
                if (i == position) { continue; }
                TypeMirror formal = elementParameterType(method, i, args);
                if (callbackExpression(argument)) {
                    if (declaredBound(formal) instanceof DeclaredType function && function.asElement() instanceof TypeElement owner
                            && functionalMethod(owner) != null) {
                        TypeMirror result = ((ExecutableType) types.asMemberOf(function, functionalMethod(owner))).getReturnType();
                        bindInferredParts(result, Shape.NONE, false, variables, callbackOutputs);
                    }
                    continue;
                }
                TypeMirror layout = declaredBound(typeOf(argument));
                if (formal == null || layout == null || layout.getKind() == TypeKind.NULL) { continue; }
                TypeMirror view = formal instanceof DeclaredType ? formal : layout;
                Shape parts = view instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner
                        ? inferredParts(argument, owner, 0) : Shape.NONE;
                bindInferredParts(formal, parts, true, variables, inferred);
                inferredLayouts(formal, layout, variables, layouts);
            }
            // A sibling producer is not a fresh value constraint; its output stays fixed until known from a value argument.
            callbackOutputs.keySet().forEach(variable -> inferred.putIfAbsent(variable, Shape.NONE));
            TypeMirror input = formalSam.getParameterTypes().get(index);
            inferredLayouts(input, actualSam.getParameterTypes().get(index), variables, layouts);
            for (Element variable : variables) {
                inferenceLimit((TypeParameterElement) variable, variables, layouts, inferred);
            }
            if (fixedByContext != null) {
                fixedByContext.forEach(variable -> inferred.put(variable, Shape.NONE));
                return shapeOf(input, inferred).fixedParts(nullableRequirements(input, shapeOf(input, Map.of())));
            }
            return shapeOf(input, inferred);
        }

        private boolean callbackExpression(ExpressionTree expression) {
            ExpressionTree value = unwrap(expression);
            return value instanceof LambdaExpressionTree || value instanceof MemberReferenceTree
                    || value instanceof ConditionalExpressionTree condition
                    && (callbackExpression(condition.getTrueExpression()) || callbackExpression(condition.getFalseExpression()));
        }

        private void fixedReceiverParts(MethodInvocationTree call, ExecutableElement method, Map<Element, Shape> inferred,
                                        Map<Element, TypeMirror> layouts) {
            if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())
                    && method.getEnclosingElement() instanceof TypeElement owner) {
                inferred.putAll(receiverBindings(select.getExpression(), method));
                inferredLayouts(owner.asType(), typeOf(select.getExpression()), new HashSet<>(owner.getTypeParameters()), layouts);
            }
        }

        private Shape fullyInferred(TypeMirror type) {
            if (type instanceof IntersectionType intersection) {
                Map<TypeElement, List<Shape>> owners = new HashMap<>();
                for (TypeMirror bound : intersection.getBounds()) {
                    if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                        owners.put(owner, fullyInferred(bound).args());
                    }
                }
                return new Shape(true, false, List.of(), owners);
            }
            if (type instanceof DeclaredType declared) {
                return new Shape(true, declared.getTypeArguments().stream().map(this::fullyInferred).toList());
            }
            if (type instanceof ArrayType array) {
                return new Shape(true, List.of(fullyInferred(array.getComponentType())));
            }
            return type != null && type.getKind().isPrimitive() ? Shape.NONE : Shape.ANY;
        }

        /** The inferred Java types provide the layout for unconstrained variables and their bounds. */
        private void inferredLayouts(TypeMirror formal, TypeMirror actual, Set<Element> variables, Map<Element, TypeMirror> layouts) {
            if (actual == null || actual.getKind() == TypeKind.NULL) { return; }
            if (formal instanceof TypeVariable variable && variables.contains(variable.asElement())) {
                if (actual.getKind().isPrimitive()) { actual = types.boxedClass((PrimitiveType) actual).asType(); }
                layouts.putIfAbsent(variable.asElement(), actual);
            } else if (formal instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                DeclaredType seen = asSuper(declaredBound(actual), owner);
                if (seen != null) {
                    for (int i = 0; i < declared.getTypeArguments().size() && i < seen.getTypeArguments().size(); i++) {
                        inferredLayouts(declared.getTypeArguments().get(i), seen.getTypeArguments().get(i), variables, layouts);
                    }
                }
            } else if (formal instanceof ArrayType array && actual instanceof ArrayType actualArray) {
                inferredLayouts(array.getComponentType(), actualArray.getComponentType(), variables, layouts);
            } else if (formal instanceof WildcardType wildcard) {
                TypeMirror bound = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
                if (bound != null) { inferredLayouts(bound, actual, variables, layouts); }
            }
        }

        private List<? extends TypeMirror> typeBounds(TypeParameterElement variable) {
            return ClassfileTypes.bounds(variable, types);
        }

        /** Argument inference cannot reopen positions fixed by an explicit type-variable bound. */
        private void inferenceLimit(TypeParameterElement variable, Set<Element> variables, Map<Element, TypeMirror> layouts,
                                    Map<Element, Shape> inferred) {
            Map<Element, Shape> limits = new HashMap<>(inferred);
            limits.remove(variable);
            Shape allowed = inferredDefault(variable, variables, layouts, limits, new HashSet<>());
            inferred.merge(variable, allowed, Shape::and);
        }

        /** Unconstrained structure is inferable, but an explicit bound fixes its nested qualifiers. */
        private Shape inferredDefault(TypeParameterElement variable, Set<Element> variables, Map<Element, TypeMirror> layouts,
                                      Map<Element, Shape> inferred, Set<Element> visiting) {
            if (inferred.containsKey(variable)) { return inferred.get(variable); }
            if (!visiting.add(variable)) { return Shape.ANY; }
            for (TypeMirror bound : typeBounds(variable)) {
                boundDefaults(bound, variables, layouts, inferred, visiting);
            }
            TypeMirror layout = declaredBound(layouts.getOrDefault(variable, variable.asType()));
            Shape allowed = fullyInferred(layout);
            // Comparable<T> constrains the self type without fixing its own nested arguments.
            Map<Element, Shape> recursive = new HashMap<>(inferred);
            recursive.put(variable, fullyInferred(layout).nonNull());
            for (TypeMirror bound : typeBounds(variable)) {
                Shape fixed = shapeOf(bound, recursive);
                TypeMirror view = bound instanceof TypeVariable v ? layouts.getOrDefault(v.asElement(), declaredBound(bound)) : bound;
                boolean root = fixed.nullable() || !isNullMarked(variable.getEnclosingElement()) && !nonNullAnnotated(bound);
                List<Shape> args = allowed.args();
                if (layout instanceof DeclaredType actual && actual.asElement() instanceof TypeElement owner
                        && view instanceof DeclaredType declared && declared.asElement() instanceof TypeElement parent
                        && !parent.getQualifiedName().contentEquals("java.lang.Object")) {
                    TypeMirror scheme = asSuper(owner.asType(), parent);
                    if (scheme != null) {
                        Map<Element, Shape> constrained = new HashMap<>();
                        bindInferredParts(scheme, fixed, false, new HashSet<>(owner.getTypeParameters()), constrained);
                        args = owner.getTypeParameters().stream().map(p -> constrained.getOrDefault(p, Shape.ANY)).toList();
                    }
                }
                allowed = allowed.and(new Shape(root, args));
            }
            visiting.remove(variable);
            inferred.put(variable, allowed);
            return allowed;
        }

        private void boundDefaults(TypeMirror type, Set<Element> variables, Map<Element, TypeMirror> layouts,
                                   Map<Element, Shape> inferred, Set<Element> visiting) {
            if (type instanceof TypeVariable variable && variables.contains(variable.asElement())) {
                inferredDefault((TypeParameterElement) variable.asElement(), variables, layouts, inferred, visiting);
            } else if (type instanceof DeclaredType declared) {
                declared.getTypeArguments().forEach(arg -> boundDefaults(arg, variables, layouts, inferred, visiting));
            } else if (type instanceof ArrayType array) {
                boundDefaults(array.getComponentType(), variables, layouts, inferred, visiting);
            } else if (type instanceof WildcardType wildcard) {
                TypeMirror bound = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
                if (bound != null) { boundDefaults(bound, variables, layouts, inferred, visiting); }
            }
        }

        /** Invariant argument positions constrain inference; bare T and ? extends T may widen T itself. */
        private void bindInferredParts(TypeMirror formal, Shape parts, boolean rootFree, Set<Element> variables,
                                       Map<Element, Shape> inferred) {
            if (formal instanceof TypeVariable variable && variables.contains(variable.asElement())) {
                Shape allowed = parts == Shape.ANY ? Shape.ANY : parts.withRoot(rootFree || parts.nullable(), false);
                inferred.merge(variable.asElement(), allowed, Shape::and);
            } else if (formal instanceof IntersectionType intersection) {
                for (TypeMirror bound : intersection.getBounds()) {
                    if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                        bindInferredParts(bound, parts.view(owner), false, variables, inferred);
                    }
                }
            } else if (formal instanceof DeclaredType type) {
                for (int i = 0; i < type.getTypeArguments().size(); i++) {
                    bindInferredParts(type.getTypeArguments().get(i), parts.arg(i), false, variables, inferred);
                }
            } else if (formal instanceof WildcardType wildcard) {
                if (wildcard.getExtendsBound() != null) {
                    bindInferredParts(wildcard.getExtendsBound(), parts, true, variables, inferred);
                } else if (wildcard.getSuperBound() != null) {
                    bindInferredParts(wildcard.getSuperBound(), parts, false, variables, inferred);
                }
            } else if (formal instanceof ArrayType array) {
                bindInferredParts(array.getComponentType(), parts.arg(0), false, variables, inferred);
            }
        }

        private Map<Element, Shape> writtenMethodBindings(MethodInvocationTree call, ExecutableElement method) {
            Map<Element, Shape> written = new HashMap<>();
            if (call.getTypeArguments().size() != method.getTypeParameters().size()) { return written; }
            for (Tree argument : call.getTypeArguments()) {
                // Open caller variables and wildcard witnesses retain the existing inference path.
                TypeMirror layout = trees.getTypeMirror(pathOf(argument));
                if (layout == null || layout.getKind() == TypeKind.ERROR) { return Map.of(); }
            }
            for (int i = 0; i < call.getTypeArguments().size(); i++) {
                Tree argument = call.getTypeArguments().get(i);
                if (closedWrittenType(trees.getTypeMirror(pathOf(argument)))) {
                    written.put(method.getTypeParameters().get(i), shapeOf(argument));
                }
            }
            return written;
        }

        private boolean closedWrittenType(TypeMirror type) {
            if (type instanceof TypeVariable || type instanceof WildcardType) { return false; }
            if (type instanceof DeclaredType declared) {
                if (declared.getTypeArguments().isEmpty() && declared.asElement() instanceof TypeElement owner
                        && !owner.getTypeParameters().isEmpty()) { return false; }
                return declared.getTypeArguments().stream().allMatch(this::closedWrittenType);
            }
            return !(type instanceof ArrayType array) || closedWrittenType(array.getComponentType());
        }

        /** A named witness root is known even when its nested arguments remain open. */
        private Map<Element, Shape> writtenMethodRoots(MethodInvocationTree call, ExecutableElement method) {
            Map<Element, Shape> roots = new HashMap<>();
            if (call.getTypeArguments().size() != method.getTypeParameters().size()) { return roots; }
            for (int i = 0; i < call.getTypeArguments().size(); i++) {
                Tree argument = call.getTypeArguments().get(i);
                TypeMirror type = trees.getTypeMirror(pathOf(argument));
                if (type == null || type.getKind() == TypeKind.ERROR) { return Map.of(); }
                roots.put(method.getTypeParameters().get(i), new Shape(annotatedNullable(argument) || openTypeVariable(type), List.of()));
            }
            return roots;
        }

        /** Written method arguments are constraints, not fresh inference variables. */
        private void checkWrittenArguments(MethodInvocationTree call, ExecutableElement method) {
            Map<Element, Shape> written = writtenMethodBindings(call, method);
            Map<Element, Shape> roots = writtenMethodRoots(call, method);
            if (roots.isEmpty() || isRuntime(method)
                    || !(typeOf(call.getMethodSelect()) instanceof ExecutableType invocation)) { return; }
            Map<Element, Shape> fixed = new HashMap<>();
            if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                fixed.putAll(receiverBindings(select.getExpression(), method));
            }
            Map<Element, Shape> rootContext = new HashMap<>(fixed);
            rootContext.putAll(roots);
            fixed.putAll(written);
            Set<Element> deferred = new HashSet<>(roots.keySet());
            deferred.removeAll(written.keySet());
            List<? extends ExpressionTree> args = call.getArguments();
            for (int i = 0; i < args.size() && !method.getParameters().isEmpty(); i++) {
                if (i >= method.getParameters().size() && !method.isVarArgs()) { break; }
                int slot = Math.min(i, method.getParameters().size() - 1);
                TypeMirror raw = declarationPath(method) == null ? ClassfileTypes.parameter(method, slot, types)
                        : method.getParameters().get(slot).asType();
                TypeMirror layout = invocation.getParameterTypes().get(slot);
                ExpressionTree arg = args.get(i);
                if (method.isVarArgs() && slot == method.getParameters().size() - 1
                        && (args.size() != method.getParameters().size() || typeOf(arg) == null
                        || !types.isAssignable(typeOf(arg), layout))) {
                    if (raw instanceof ArrayType array) { raw = array.getComponentType(); }
                    if (layout instanceof ArrayType array) { layout = array.getComponentType(); }
                }
                if (!dependsOnCallVariables(raw, roots.keySet())) { continue; }
                Shape wanted = shapeOf(raw, fixed);
                boolean rootNullable = shapeOf(raw, rootContext).nullable();
                if (i == 0 && (isRequireNonNull(method)
                        || declaredIn(method, "java.util.Objects") && (method.getSimpleName().contentEquals("requireNonNullElse")
                        || method.getSimpleName().contentEquals("requireNonNullElseGet"))
                        || isJdkOfNullable(method))) {
                    wanted = wanted.withRoot(true, wanted.fromJava());
                    rootNullable = true;
                }
                Shape arrayCopy = writtenArrayCopy(arg);
                Shape value = arrayCopy == null ? valueShape(arg) : arrayCopy;
                if (layout instanceof ArrayType && arrayCopy == null) {
                    value = writtenArrayQualifiers(arg, value, new HashSet<>());
                }
                boolean fixedRoot = raw instanceof TypeVariable || nonNullParameter(method.getParameters().get(slot));
                if (fixedRoot && !rootNullable && (value.nullable() || value.fromJava() || origin(arg) == Origin.OPEN)) {
                    report(arg, value.fromJava() ? Origin.PLATFORM : Origin.HIDDEN, false,
                            "the argument may be null, but the written method type argument does not allow null here; " + FIX);
                }
                if (dependsOnCallVariables(raw, deferred)) { continue; }
                if (layout instanceof DeclaredType formal && formal.asElement() instanceof TypeElement owner) {
                    if (elements.isFunctionalInterface(owner)) {
                        TypeMirror rawResult = functionResult(raw);
                        boolean knownResult = isNullMarked(method) || rawResult != null
                                && (nonNullAnnotated(rawResult) || dependsOnCallVariables(rawResult, written.keySet()));
                        checkConcreteCallbackInputs(arg, formal, wanted, knownResult);
                        checkWrittenLambdaInputs(arg, owner, wanted);
                        if (rawResult != null && dependsOnCallVariables(rawResult, written.keySet())) {
                            checkWrittenCallbackResult(arg, formal, wanted);
                        }
                    } else if (typeOf(arg) != null && typeOf(arg).getKind() != TypeKind.NULL) {
                        Shape given = shapeAs(value, typeOf(arg), owner);
                        Shape requirements = nullableRequirements(layout, wanted).fixedParts(inferredParts(arg, owner, 0));
                        if (given.losesQuestionMark(wanted) || given.lacksQuestionMark(requirements, true)
                                || given.losesJavaArgument(wanted)) {
                            report(arg, Origin.HIDDEN, false,
                                    "the argument changes nested nullability fixed by written method type arguments; keep the same type arguments");
                        }
                    }
                } else if (layout instanceof ArrayType && (value.losesQuestionMark(wanted)
                        || value.lacksQuestionMark(nullableRequirements(layout, wanted).fixedParts(arrayCopy == null ? Shape.NONE
                        : new Shape(false, List.of(new Shape(true, List.of())))), true)
                        || value.losesJavaArgument(wanted))) {
                    report(arg, Origin.HIDDEN, false,
                            "the array elements change nullability fixed by written method type arguments; keep the same element type");
                }
            }
        }

        /** A fresh array copied for a spread retains the collection's element qualifiers. */
        private Shape writtenArrayCopy(ExpressionTree expression) {
            ExpressionTree value = unwrap(expression);
            if (!(value instanceof MethodInvocationTree call) || !(typeOf(call) instanceof ArrayType)
                    || !(element(call) instanceof ExecutableElement method)) { return null; }
            ExpressionTree input;
            if (declaredIn(method, "axl.lang.Nulls") && (method.getSimpleName().contentEquals("spread")
                    || method.getSimpleName().contentEquals("arrayOf")) && !call.getArguments().isEmpty()) {
                input = call.getArguments().getFirst();
            } else {
                if (!(call.getMethodSelect() instanceof MemberSelectTree select) || !select.getIdentifier().contentEquals("toArray")
                        || !call.getArguments().isEmpty() && (call.getArguments().size() != 1
                        || !(unwrap(call.getArguments().getFirst()) instanceof NewArrayTree array)
                        || array.getDimensions().size() != 1 || !(unwrap(array.getDimensions().getFirst()) instanceof LiteralTree length)
                        || !(length.getValue() instanceof Number size) || size.intValue() != 0)) { return null; }
                input = select.getExpression();
                TypeElement collection = elements.getTypeElement("java.util.Collection");
                if (collection == null || !(method.getEnclosingElement() instanceof TypeElement owner)) { return null; }
                boolean contract = ElementFilter.methodsIn(collection.getEnclosedElements()).stream()
                        .filter(m -> m.getSimpleName().contentEquals("toArray") && m.getParameters().size() == call.getArguments().size())
                        .filter(m -> m.getParameters().isEmpty() || m.getParameters().getFirst().asType() instanceof ArrayType)
                        .anyMatch(m -> method.equals(m) || elements.overrides(method, m, owner));
                if (!contract) { return null; }
            }
            TypeElement collection = elements.getTypeElement("java.util.Collection");
            TypeMirror receiver = declaredBound(typeOf(input));
            if (collection == null || asSuper(receiver, collection) == null) { return null; }
            Shape restored = writtenArrayQualifiers(input, shape(input), new HashSet<>());
            Shape elements = shapeAs(restored, receiver, collection);
            DeclaredType view = asSuper(receiver, collection);
            Shape element = elements.arg(0);
            if (view.getTypeArguments().isEmpty()) {
                element = element.withRoot(false, true);
            } else if (openTypeVariable(view.getTypeArguments().getFirst())) {
                element = element.withRoot(true, element.fromJava());
            }
            return valueShape(expression).withArg(0, element);
        }

        /** Restore only array contents; this must not manufacture a non-null/platform root proof. */
        private Shape writtenArrayQualifiers(ExpressionTree expression, Shape given, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            Element local = element(value);
            if (value instanceof IdentifierTree && initializers.containsKey(local)) {
                if (reassigned.contains(local) || !seen.add(local)) { return given; }
                return writtenArrayQualifiers(initializers.get(local), given, seen);
            }
            if (value instanceof ConditionalExpressionTree condition) {
                return writtenArrayQualifiers(condition.getTrueExpression(), given, new HashSet<>(seen))
                        .or(writtenArrayQualifiers(condition.getFalseExpression(), given, new HashSet<>(seen)));
            }
            if (value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method) {
                if (isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                    return writtenArrayQualifiers(call.getArguments().getFirst(), given, seen);
                }
                if (declarationPath(method) == null) {
                    Map<Element, Shape> fixed = new HashMap<>(writtenMethodBindings(call, method));
                    if (call.getMethodSelect() instanceof MemberSelectTree select && !isTypeName(select.getExpression())) {
                        fixed.putAll(receiverBindings(select.getExpression(), method));
                    }
                    Map<Element, Shape> bound = bindings(fixed, method, call.getArguments(), true);
                    Shape restored = given.restoredQualifiers(shapeOf(method.getReturnType(), bound),
                            shapeOf(ClassfileTypes.returned(method, types), bound));
                    return restored.withRoot(given.nullable(), given.fromJava());
                }
            }
            return given;
        }

        private void checkWrittenCallbackResult(ExpressionTree expression, DeclaredType formal, Shape expected) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                checkWrittenCallbackResult(condition.getTrueExpression(), formal, expected);
                checkWrittenCallbackResult(condition.getFalseExpression(), formal, expected);
                return;
            }
            if (value instanceof LambdaExpressionTree || !(formal.asElement() instanceof TypeElement iface)) { return; }
            ExecutableElement sam = functionalMethod(iface);
            TypeMirror returned = declarationPath(sam) == null ? ClassfileTypes.returned(sam, types) : sam.getReturnType();
            Shape wanted = shapeOf(returned, callableMemberBindings(iface, expected, sam));
            if (wanted.nullable() || returned.getKind() == TypeKind.VOID || returned.getKind().isPrimitive()) { return; }
            Shape given;
            TypeMirror layout;
            boolean promised;
            if (value instanceof MemberReferenceTree reference && element(reference) instanceof ExecutableElement referenced) {
                ReferenceTypes view = referenceTypes(reference, referenced);
                if (view == null) { return; }
                given = view.result();
                // Class.cast returns null exactly when its input is null; an unannotated
                // JDK signature must not erase the input proof of a narrowing pipe.
                if (declaredIn(referenced, "java.lang.Class") && referenced.getSimpleName().contentEquals("cast")
                        && !isTypeName(reference.getQualifierExpression()) && view.arguments().size() == 1) {
                    Shape input = view.arguments().getFirst();
                    List<Shape> passed = passedShapes(pathOf(reference));
                    if (passed.size() == 1) { input = input.or(passed.getFirst()); }
                    boolean open = openTypeVariable(view.descriptor().getParameterTypes().getFirst());
                    given = given.withRoot(input.nullable() || open, input.fromJava());
                }
                layout = view.layout();
                if (layout instanceof TypeVariable variable) { layout = view.layouts().getOrDefault(variable.asElement(), layout); }
                TypeMirror declared = declarationPath(referenced) == null ? ClassfileTypes.returned(referenced, types) : referenced.getReturnType();
                promised = nonNullAnnotated(declared) || isRequireNonNull(referenced);
                if (layout instanceof TypeVariable variable && view.variables().contains(variable.asElement())) { return; }
            } else {
                TypeMirror actual = declaredBound(typeOf(value));
                DeclaredType viewed = asSuper(actual, iface);
                if (viewed == null) { return; }
                layout = ((ExecutableType) types.asMemberOf(viewed, sam)).getReturnType();
                Shape parts = shapeAs(callbackValueShape(value), actual, iface);
                given = shapeOf(returned, callableMemberBindings(iface, parts, sam));
                promised = nonNullCallbackResult(value, iface, new HashSet<>());
            }
            if (given.nullable() || given.fromJava() || openTypeVariable(layout) && !nonNullAnnotated(layout) && !promised) {
                report(value, given.fromJava() ? Origin.PLATFORM : Origin.HIDDEN, false,
                        "the callback may return null, but the written method result argument does not allow null; use a nullable result or check the callback result");
            }
        }

        private boolean nonNullCallbackResult(ExpressionTree expression, TypeElement iface, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            Element symbol = element(value);
            if (value instanceof IdentifierTree && initializers.containsKey(symbol)) {
                return !reassigned.contains(symbol) && seen.add(symbol) && nonNullCallbackResult(initializers.get(symbol), iface, seen);
            }
            if (value instanceof ConditionalExpressionTree condition) {
                return nonNullCallbackResult(condition.getTrueExpression(), iface, new HashSet<>(seen))
                        && nonNullCallbackResult(condition.getFalseExpression(), iface, new HashSet<>(seen));
            }
            if (declaredBound(typeOf(value)) instanceof DeclaredType actual && actual.asElement() instanceof TypeElement owner
                    && elements.isFunctionalInterface(owner)) {
                ExecutableElement method = functionalMethod(owner);
                TypeMirror result = declarationPath(method) == null ? ClassfileTypes.returned(method, types) : method.getReturnType();
                if (nonNullAnnotated(result) || nonNullCallbackArgument(actual, iface)) { return true; }
            }
            if (value instanceof MethodInvocationTree call && symbol instanceof ExecutableElement factory) {
                if (isRequireNonNull(factory) && !call.getArguments().isEmpty()) {
                    return nonNullCallbackResult(call.getArguments().getFirst(), iface, seen);
                }
                TypeMirror returned = declarationPath(factory) == null ? ClassfileTypes.returned(factory, types) : factory.getReturnType();
                return returned instanceof DeclaredType declared && nonNullCallbackArgument(declared, iface);
            }
            return false;
        }

        private boolean nonNullCallbackArgument(DeclaredType declared, TypeElement iface) {
            if (!declared.asElement().equals(iface)) { return false; }
            TypeMirror result = functionalMethod(iface).getReturnType();
            int index = result instanceof TypeVariable variable ? iface.getTypeParameters().indexOf(variable.asElement()) : -1;
            if (index < 0 || index >= declared.getTypeArguments().size()) { return false; }
            TypeMirror argument = declared.getTypeArguments().get(index);
            if (argument instanceof WildcardType wildcard) { argument = wildcard.getExtendsBound(); }
            return argument != null && nonNullAnnotated(argument);
        }

        private void checkWrittenLambdaInputs(ExpressionTree expression, TypeElement iface, Shape expected) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                checkWrittenLambdaInputs(condition.getTrueExpression(), iface, expected);
                checkWrittenLambdaInputs(condition.getFalseExpression(), iface, expected);
                return;
            }
            if (!(value instanceof LambdaExpressionTree lambda)) { return; }
            List<Shape> inputs = parameterShapes(iface.asType(), typeBindings(iface, expected));
            for (int i = 0; i < lambda.getParameters().size() && i < inputs.size(); i++) {
                VariableTree parameter = lambda.getParameters().get(i);
                TypeMirror parameterType = trees.getTypeMirror(pathOf(parameter));
                if (!writtenType(parameter) || parameterType == null || parameterType.getKind().isPrimitive()
                        || !concreteCallbackType(parameterType)) { continue; }
                Shape accepted = shapeOf(parameter.getType());
                Shape required = inputs.get(i);
                if (required.nullable() && !accepted.nullable() || accepted.losesQuestionMark(required)
                        || accepted.lacksQuestionMark(required) || accepted.losesJavaArgument(required)) {
                    report(parameter, Origin.HIDDEN, false,
                            "the lambda parameter cannot accept nullability fixed by written method type arguments");
                }
            }
        }

        private void checkArguments(ExecutableElement method, List<? extends ExpressionTree> args) {
            checkArguments(method, args, Map.of());
        }

        private void checkArguments(ExecutableElement method, List<? extends ExpressionTree> args, Map<Element, Shape> writtenRoots) {
            if (isEquals(method)) {
                // `a.equals(null)` is false, never an error; the JDK leaves the parameter unannotated.
                return;
            }
            List<? extends VariableElement> params = method.getParameters();
            int checkedCount = method.isVarArgs() ? params.size() - 1 : params.size();
            Map<Element, Shape> open = openTypeVariables(method);
            for (int i = 0; i < Math.min(checkedCount, args.size()); i++) {
                VariableElement param = params.get(i);
                TypeMirror type = restoredFixedParameterType(method, i, args.get(i));
                boolean nullableWitness = type instanceof TypeVariable variable && writtenRoots.containsKey(variable.asElement())
                        && shapeOf(type, writtenRoots).nullable() && !nonNullAnnotated(type)
                        && (nullableAnnotated(type) || variable.asElement() instanceof TypeParameterElement parameter
                        && !ClassfileTypes.bounds(parameter, types).isEmpty()
                        && ClassfileTypes.bounds(parameter, types).stream().allMatch(NullChecker::nullableAnnotated));
                if (!nullableWitness) {
                    boolean constrained = type instanceof TypeVariable variable && Shape.NONE.equals(open.get(variable.asElement()));
                    checkValue(args.get(i), type, param, !constrained, "the parameter `" + param.getSimpleName() + "` does not accept null");
                }
                // javac infers `Arrays.asList("a", null)` from the parameter, which drops the `?` NullAway would see.
                checkTypeArguments(args.get(i), type, open, "the parameter `" + param.getSimpleName() + "`");
            }
        }

        /** The type variables of a method and of the classes around it, before inferring type arguments. */
        private Map<Element, Shape> openTypeVariables(ExecutableElement method) {
            Map<Element, Shape> open = new HashMap<>();
            method.getTypeParameters().forEach(v -> open.put(v, variableShape(v)));
            for (Element e = method.getEnclosingElement(); e instanceof TypeElement type; e = type.getEnclosingElement()) {
                type.getTypeParameters().forEach(v -> open.put(v, variableShape(v)));
            }
            return open;
        }

        /** In `T extends @NonNull U`, even inferring a nullable U cannot make T nullable. */
        private Shape variableShape(TypeParameterElement variable) {
            if (variable.asType() instanceof TypeVariable type && type.getUpperBound() instanceof TypeVariable
                    && ClassfileTypes.bounds(variable, types).stream().anyMatch(NullChecker::nonNullAnnotated)) {
                return Shape.NONE;
            }
            return Shape.ANY;
        }

        /** A pipe's `sorted` without a comparator passes Comparator.naturalOrder(). */
        private static boolean naturalOrder(List<? extends ExpressionTree> args) {
            return args.isEmpty() || (args.size() == 1 && args.getFirst().toString().endsWith("Comparator.naturalOrder()"));
        }

        private static boolean isEquals(ExecutableElement method) {
            return method.getSimpleName().contentEquals("equals") && method.getParameters().size() == 1
                    && method.getParameters().getFirst().asType().toString().equals("java.lang.Object");
        }

        /** `Math.abs(x)` unboxes `x`. */
        private void checkPrimitiveArguments(ExecutableElement method, List<? extends ExpressionTree> args) {
            for (int i = 0; i < args.size() && !method.getParameters().isEmpty(); i++) {
                TypeMirror param = parameterType(method, i, args.size());
                if (param != null && param.getKind().isPrimitive()) {
                    checkUnboxing(args.get(i), true);
                }
            }
        }

        /**
         * `xs.add(x)` and `xs.addAll(ys)` on an `ArrayList<String>`, `Collections.addAll(xs, x)`: Java
         * says nothing about null there, but a type argument written without `?` promises values that
         * are not null, also inside the type arguments of what goes in.
         *
         * @param owner the type that declares the method, with the type arguments of the receiver, or
         *              null for a static method
         */
        private void checkTypeArgumentParameters(Map<Element, Shape> bindings, DeclaredType owner, ExecutableElement method,
                                                 List<? extends ExpressionTree> args) {
            if (!(method.getEnclosingElement() instanceof TypeElement type) || isNullMarked(type)
                    || isNullMarked(method) && checkedFunctionalArguments(method, args)
                    || isOneOf(method, NULL_ARGUMENT_ALLOWED) || method.getParameters().isEmpty()) {
                return;
            }
            Map<Element, Shape> written = writtenBindings(type, owner, bindings);
            Map<Element, TypeMirror> argumentLayouts = new HashMap<>();
            Set<Element> methodVariables = new HashSet<>(method.getTypeParameters());
            for (int i = 0; i < args.size(); i++) {
                TypeMirror param = elementParameterType(method, i, args);
                if (param != null && !(param instanceof TypeVariable)) {
                    inferredLayouts(param, typeOf(args.get(i)), methodVariables, argumentLayouts);
                }
            }
            Map<Element, Shape> fromArguments = new BindingShapes(argumentLayouts);
            for (int i = 0; i < args.size(); i++) {
                TypeMirror param = elementParameterType(method, i, args);
                if (param != null && !(param instanceof TypeVariable)) {
                    ((BindingShapes) fromArguments).source = args.get(i);
                    bindWritten(param, shape(args.get(i)), typeOf(args.get(i)), fromArguments);
                }
            }
            method.getTypeParameters().forEach(v -> written.put(v, fromArguments.getOrDefault(v, Shape.ANY)));
            String takes = "`" + calledName(method) + "` takes";
            for (int i = 0; i < args.size(); i++) {
                TypeMirror param = elementParameterType(method, i, args);
                if (param != null) {
                    TypeMirror seen = param instanceof TypeVariable variable ? argumentLayouts.get(variable.asElement())
                            : instantiatedParameterType(method, i, args);
                    checkTypeArgumentValue(args.get(i), param, written, type, owner, takes, isVisitorAccept(method), seen);
                }
            }
        }

        /** javac's call-site parameter layout retains nested class and method-variable instantiations. */
        private TypeMirror instantiatedParameterType(ExecutableElement method, int index, List<? extends ExpressionTree> args) {
            if (args.isEmpty()) { return null; }
            TreePath path = pathOf(args.getFirst());
            if (path != null) { path = path.getParentPath(); }
            while (path != null && path.getLeaf() instanceof ParenthesizedTree) { path = path.getParentPath(); }
            ExecutableType instantiated = null;
            if (path != null && path.getLeaf() instanceof MethodInvocationTree call && method.equals(element(call))
                    && typeOf(call.getMethodSelect()) instanceof ExecutableType executable) { instantiated = executable; }
            else if (path != null && path.getLeaf() instanceof NewClassTree call && method.equals(element(call))
                    && typeOf(call) instanceof DeclaredType created) { instantiated = (ExecutableType) types.asMemberOf(created, method); }
            if (instantiated == null || instantiated.getParameterTypes().isEmpty()) { return null; }
            int last = instantiated.getParameterTypes().size() - 1;
            TypeMirror parameter = instantiated.getParameterTypes().get(Math.min(index, last));
            return method.isVarArgs() && index >= last && parameter instanceof ArrayType array
                    && !(typeOf(args.get(index)) instanceof ArrayType) ? array.getComponentType() : parameter;
        }

        /** `box.value = x` on a `Box<String>` of Java, whose field `value` has the type `T`. */
        private void checkTypeArgumentField(MemberSelectTree target, Element field, ExpressionTree value) {
            ExpressionTree receiver = target.getExpression();
            if (isTypeName(receiver) || !(field.getEnclosingElement() instanceof TypeElement type) || isNullMarked(type)) {
                return;
            }
            DeclaredType owner = asSuper(typeOf(receiver), type);
            Map<Element, Shape> written = writtenBindings(type, owner, receiverBindings(receiver, field));
            TypeMirror instantiated = owner == null ? null : types.asMemberOf(owner, field);
            checkTypeArgumentValue(value, field.asType(), written, type, owner, "`" + field.getSimpleName() + "` holds", false, instantiated);
        }

        /** `accept(visitor, p)` of `TypeMirror`, `Element` and the like, which Java code calls with `null` for a `Void` visitor. */
        private boolean isVisitorAccept(ExecutableElement method) {
            return method.getSimpleName().contentEquals("accept") && method.getParameters().size() == 2;
        }

        /**
         * A value that goes where the type, or one of its type arguments, is a type argument written without `?`. The
         * declaring Java code has no nullness annotations, so its `?`, as in RestAssured's `body(path, Matcher<?>)`,
         * takes anything.
         */
        private void checkTypeArgumentValue(ExpressionTree value, TypeMirror type, Map<Element, Shape> written,
                                            TypeElement declaring, DeclaredType owner, String takes, boolean visitor) {
            checkTypeArgumentValue(value, type, written, declaring, owner, takes, visitor, null);
        }

        private void checkTypeArgumentValue(ExpressionTree value, TypeMirror type, Map<Element, Shape> written,
                                            TypeElement declaring, DeclaredType owner, String takes, boolean visitor, TypeMirror instantiated) {
            Shape wanted = openWildcards(type, shapeOf(type, written));
            if (type instanceof TypeVariable variable && !nullableAnnotated(variable) && !wanted.nullable()) {
                // `null` has no `?.` or `!!`; a visitor of Java code, whose `Void` has no `?` to add, has `visit(x)`.
                String fix = unwrap(value).getKind() != Tree.Kind.NULL_LITERAL ? "add `?` to the type argument or " + FIX
                        : visitor ? "add `?` to the `Void` of the visitor's supertype, or call `visitor.visit(x)`, which passes null itself"
                        : "add `?` to the type argument";
                report(value, origin(value), false, describe(value) + ", but " + takes
                        + " a type argument written without `?` here; " + fix);
            }
            TypeMirror seen = instantiated != null ? instantiated
                    : type instanceof TypeVariable variable ? writtenType(declaring, owner, variable) : type;
            if (wanted.hasOwners() && seen != null) {
                Shape given = projectConditionalShape(shape(value), typeOf(value), seen, new HashSet<>());
                if (given == null) {
                    report(value, Origin.HIDDEN, false, "cannot establish the intersection contract required by " + takes);
                } else if (given.losesQuestionMark(wanted)) {
                    report(value, Origin.HIDDEN, false, "a bound's type argument may be null, but " + takes + " a non-null argument there");
                } else { checkJavaTypeArguments(value, given, wanted, takes); }
                return;
            }
            if (!(unwrap(value) instanceof LambdaExpressionTree) && !(unwrap(value) instanceof MemberReferenceTree)
                    && seen instanceof DeclaredType declared && declared.asElement() instanceof TypeElement element
                    && shapeAs(shape(value), typeOf(value), element).losesQuestionMark(wanted)) {
                report(value, Origin.HIDDEN, false, "a type argument of the value has `?`, but " + takes
                        + " a type argument written without `?` there; add `?` to the type argument or " + DROP_NULLS);
            } else if (!(unwrap(value) instanceof LambdaExpressionTree) && seen instanceof DeclaredType declared
                    && declared.asElement() instanceof TypeElement element
                    && shapeAs(shape(value), typeOf(value), element).losesJavaArgument(wanted)) {
                report(value, Origin.PLATFORM, false, FROM_JAVA + takes + " a type argument written without `?` there; "
                        + (holdsElements(typeOf(value)) ? DROP_NULLS : TRUST_INSIDE));
            }
        }

        /** A collection, map, stream, iterator or array, whose nulls `filter` can drop. */
        private boolean holdsElements(TypeMirror type) {
            if (type == null || type.getKind() == TypeKind.ARRAY) {
                return type != null;
            }
            return Stream.of("java.lang.Iterable", "java.util.Map", "java.util.Iterator", "java.util.stream.BaseStream")
                    .map(elements::getTypeElement)
                    .anyMatch(t -> t != null && types.isSubtype(types.erasure(type), types.erasure(t.asType())));
        }

        /** The type variables of the owner that a type argument written without `?` gives; the others take anything. */
        private Map<Element, Shape> writtenBindings(TypeElement type, DeclaredType owner, Map<Element, Shape> bindings) {
            Map<Element, Shape> written = new HashMap<>();
            for (TypeParameterElement variable : type.getTypeParameters()) {
                TypeMirror argument = writtenType(type, owner, (TypeVariable) variable.asType());
                Shape bound = bindings.get(variable);
                written.put(variable, argument != null && bound != null ? bound : Shape.ANY);
            }
            return written;
        }

        /** The type argument of the owner for one of its type variables, when it is a class, or null. */
        private static TypeMirror writtenType(TypeElement type, DeclaredType owner, TypeVariable variable) {
            int position = type.getTypeParameters().indexOf((TypeParameterElement) variable.asElement());
            if (owner == null || position < 0 || position >= owner.getTypeArguments().size()) {
                return null;
            }
            TypeMirror argument = owner.getTypeArguments().get(position);
            return argument.getKind() == TypeKind.DECLARED || argument.getKind() == TypeKind.INTERSECTION ? argument : null;
        }

        /** `Collection<? super T>` given an `ArrayList<String>` says that `T` is not null; `? extends T` says nothing. */
        private void bindWritten(TypeMirror param, Shape arg, TypeMirror argType, Map<Element, Shape> bound) {
            if (param instanceof TypeVariable variable && argType != null
                    && (argType.getKind() == TypeKind.DECLARED || argType.getKind() == TypeKind.INTERSECTION)) {
                if (bound instanceof BindingShapes structured) { structured.bind(variable, arg, argType); }
                else { bound.merge(variable.asElement(), arg, Shape::or); }
            } else if (param instanceof WildcardType wildcard && wildcard.getSuperBound() != null) {
                bindWritten(wildcard.getSuperBound(), arg, argType, bound);
            } else if (param instanceof DeclaredType declared && declared.asElement() instanceof TypeElement type) {
                DeclaredType actual = asSuper(argType, type);
                Shape seen = shapeAs(arg, argType, type);
                List<? extends TypeMirror> params = declared.getTypeArguments();
                for (int i = 0; i < params.size(); i++) {
                    TypeMirror actualArg = actual != null && i < actual.getTypeArguments().size() ? actual.getTypeArguments().get(i) : null;
                    bindWritten(params.get(i), seen.arg(i), actualArg, bound);
                }
            }
        }

        /** The type of the parameter an argument goes to; one element passed to varargs goes to the element type. */
        private TypeMirror elementParameterType(ExecutableElement method, int index, List<? extends ExpressionTree> args) {
            TypeMirror type = parameterType(method, index, args.size());
            boolean element = method.isVarArgs() && index >= method.getParameters().size() - 1
                    && type instanceof ArrayType && !(typeOf(args.get(index)) instanceof ArrayType);
            return element ? ((ArrayType) type).getComponentType() : type;
        }

        private boolean containsFunctionalType(TypeMirror type) {
            if (type instanceof ArrayType array) { return containsFunctionalType(array.getComponentType()); }
            if (type instanceof WildcardType wildcard) {
                return containsFunctionalType(wildcard.getExtendsBound()) || containsFunctionalType(wildcard.getSuperBound());
            }
            return type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement iface
                    && (elements.isFunctionalInterface(iface) || declared.getTypeArguments().stream().anyMatch(this::containsFunctionalType));
        }

        private boolean deferredFunctionalParameter(TypeMirror type) {
            if (type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement iface
                    && elements.isFunctionalInterface(iface)) { return openFunctionalInput(type, Map.of()); }
            return containsFunctionalType(type);
        }

        private boolean unmarkedInputVariable(TypeMirror type) {
            if (type instanceof TypeVariable) { return !nullableAnnotated(type) && !nonNullAnnotated(type); }
            if (type instanceof DeclaredType declared) { return declared.getTypeArguments().stream().anyMatch(this::unmarkedInputVariable); }
            if (type instanceof WildcardType wildcard) {
                return unmarkedInputVariable(wildcard.getExtendsBound()) || unmarkedInputVariable(wildcard.getSuperBound());
            }
            return type instanceof ArrayType array && unmarkedInputVariable(array.getComponentType());
        }

        private boolean nestedGenericInput(TypeMirror type) {
            if (type instanceof DeclaredType declared) { return declared.getTypeArguments().stream().anyMatch(this::unmarkedInputVariable); }
            if (type instanceof ArrayType array) { return unmarkedInputVariable(array.getComponentType()); }
            return type instanceof WildcardType wildcard && (wildcard.getSuperBound() != null
                    ? nestedGenericInput(wildcard.getSuperBound()) : wildcard.getExtendsBound() != null
                    && nestedGenericInput(wildcard.getExtendsBound()));
        }

        /** Keep unproven Java inputs and unresolved nested generic input inference on their previous path. */
        private boolean unprovenGenericInput(ExpressionTree expression, TypeElement iface, Set<Element> seen) {
            ExpressionTree value = unwrap(expression);
            if (callbackModel(value) != CallbackModel.NONE) { return false; }
            if (value instanceof ConditionalExpressionTree condition) {
                return unprovenGenericInput(condition.getTrueExpression(), iface, new HashSet<>(seen))
                        || unprovenGenericInput(condition.getFalseExpression(), iface, new HashSet<>(seen));
            }
            Element local = element(value);
            if (value instanceof IdentifierTree && initializers.containsKey(local)) {
                if (reassigned.contains(local) || !seen.add(local)) { return true; }
                return unprovenGenericInput(initializers.get(local), iface, seen);
            }
            if (local instanceof VariableElement field && field.getKind() == ElementKind.FIELD) {
                DeclaredType returned = asSuper(declaredBound(field.asType()), iface);
                if (returned == null) { return false; }
                ExecutableType sam = (ExecutableType) types.asMemberOf(returned, functionalMethod(iface));
                return sam.getParameterTypes().stream().anyMatch(this::nestedGenericInput)
                        || declarationPath(field) == null && !isNullMarked(field)
                        && sam.getParameterTypes().stream().anyMatch(this::unmarkedInputVariable);
            }
            if (value instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement factory) {
                if ((isRequireNonNull(factory) || isRuntime(factory) && factory.getSimpleName().contentEquals("box"))
                        && call.getArguments().size() >= 1) {
                    return unprovenGenericInput(call.getArguments().getFirst(), iface, seen);
                }
                if (isRuntime(factory)) { return false; }
                TypeMirror declared = declarationPath(factory) == null ? ClassfileTypes.returned(factory, types) : factory.getReturnType();
                DeclaredType returned = asSuper(declaredBound(declared), iface);
                if (returned == null) { return false; }
                ExecutableType sam = (ExecutableType) types.asMemberOf(returned, functionalMethod(iface));
                return sam.getParameterTypes().stream().anyMatch(this::nestedGenericInput)
                        || declarationPath(factory) == null && !isNullMarked(factory)
                        && sam.getParameterTypes().stream().anyMatch(this::unmarkedInputVariable);
            }
            return false;
        }

        private boolean checkedLowerBoundCallback(TypeMirror type, ExpressionTree value) {
            return lowerBoundCallback(type) && type instanceof DeclaredType functional
                    && !unprovenGenericInput(value, (TypeElement) functional.asElement(), new HashSet<>());
        }

        private boolean checkedFunctionalArguments(ExecutableElement method, List<? extends ExpressionTree> args) {
            for (int i = 0; i < args.size(); i++) {
                TypeMirror raw = elementParameterType(method, i, args);
                if (deferredFunctionalParameter(raw) && !checkedLowerBoundCallback(restoredElementParameterType(method, i, args), args.get(i))) { return false; }
            }
            return true;
        }

        private TypeMirror restoredFixedParameterType(ExecutableElement method, int slot, ExpressionTree value) {
            TypeMirror raw = method.getParameters().get(slot).asType();
            if (declarationPath(method) != null) { return raw; }
            TypeMirror restored = ClassfileTypes.parameter(method, slot, types);
            // Unsupported functional containers/bounds must not lose an existing rejection.
            return deferredFunctionalParameter(restored) && !checkedLowerBoundCallback(restored, value) ? raw : restored;
        }

        /** Preserve binary input annotations without changing the general call-inference path. */
        private TypeMirror restoredElementParameterType(ExecutableElement method, int index, List<? extends ExpressionTree> args) {
            if (declarationPath(method) != null || method.getParameters().isEmpty()
                    || index >= method.getParameters().size() && !method.isVarArgs()) {
                return elementParameterType(method, index, args);
            }
            int slot = Math.min(index, method.getParameters().size() - 1);
            TypeMirror type = ClassfileTypes.parameter(method, slot, types);
            if (method.isVarArgs() && index >= method.getParameters().size() - 1
                    && type instanceof ArrayType array && !(typeOf(args.get(index)) instanceof ArrayType)) {
                type = array.getComponentType();
            }
            return deferredFunctionalParameter(type) && !checkedLowerBoundCallback(type, args.get(index)) ? elementParameterType(method, index, args) : type;
        }

        /** `"abc".concat(x)`, `TreeMap.get(x)` and `List.of("a").contains(x)` throw on null. */
        private void checkNullRejecting(MethodInvocationTree call, ExecutableElement method) {
            ExpressionTree receiver = call.getMethodSelect() instanceof MemberSelectTree select
                    && !isTypeName(select.getExpression()) ? select.getExpression() : null;
            TypeMirror type = receiver != null ? typeOf(receiver) : method.getEnclosingElement().asType();
            int checked = rejectedCount(erasedName(type) + "." + method.getSimpleName(), method);
            if (receiver != null && immutable(receiver) && IMMUTABLE_QUERIES.contains(method.getSimpleName().toString())) {
                checked = 1;
            }
            checkNullRejecting(method, call.getArguments(), checked);
        }

        private boolean immutable(ExpressionTree collection) {
            if (unwrap(collection) instanceof IdentifierTree) {
                return immutableLocals.contains(element(collection));
            }
            return unwrap(collection) instanceof MethodInvocationTree factory
                    && element(factory) instanceof ExecutableElement created && rejectsNullElements(created);
        }

        private static int rejectedCount(String name, ExecutableElement method) {
            if (NULL_REJECTING.contains(name)) {
                return method.isVarArgs() ? method.getParameters().size() - 1 : method.getParameters().size();
            }
            return NULL_REJECTING_KEY.contains(name) ? 1 : 0;
        }

        private void checkNullRejecting(ExecutableElement method, List<? extends ExpressionTree> args, int checked) {
            for (int i = 0; i < Math.min(checked, args.size()); i++) {
                TypeMirror param = method.getParameters().get(i).asType();
                // `String.format(null, ...)` formats without a locale.
                if (!param.getKind().isPrimitive() && !erasedName(param).equals("java.util.Locale")) {
                    reportValue(args.get(i), args.get(i), false, ", but `" + calledName(method) + "` does not take null");
                }
            }
        }

        /** All arguments for one formal, e.g. both E in List.of(E, E), can reach the same slot. */
        private void rememberInput(List<BlockResults> inputs, ExecutableElement method, List<? extends ExpressionTree> args,
                                   int i, TypeMirror formal, ReturnPath path) {
            BlockResults group = inputs.stream().filter(g -> types.isSameType(g.target(), formal)).findFirst().orElse(null);
            if (group == null) {
                TypeMirror layout = instantiatedParameterType(method, i, args);
                group = new BlockResults(layout == null ? typeOf(args.get(i)) : layout, formal);
                inputs.add(group);
            }
            ExpressionTree arg = args.get(i);
            if (group.layout() != null && unwrap(arg) instanceof IdentifierTree && !Shape.NONE.lacksQuestionMark(shape(arg))) {
                // A named value with fixed nested types can be diagnosed at the call site.
                rememberSource(group, arg, null, path.nested());
            } else {
                rememberReturn(group, arg, null, path.nested());
            }
        }

        /** `List.of(a, null)` throws. */
        private void checkFactoryArguments(ExecutableElement method, List<? extends ExpressionTree> args) {
            if (!rejectsNullElements(method)) {
                return;
            }
            boolean nested = false;
            for (int i = 0; i < args.size(); i++) {
                ExpressionTree arg = args.get(i);
                TypeMirror param = parameterType(method, i, args.size());
                Map<Element, Shape> bound = new HashMap<>();
                Shape given = valueShape(arg);
                nested |= param instanceof TypeVariable && Shape.NONE.lacksQuestionMark(given);
                bind(param, given, typeOf(arg), bound);
                boolean fromJava = method.getTypeParameters().stream().anyMatch(v -> bound.containsKey(v) && bound.get(v).fromJava());
                // In strict mode a value from Java code without nullness annotations may be null too.
                boolean platform = param instanceof TypeVariable && origin(arg) == Origin.PLATFORM;
                if (method.getTypeParameters().stream().noneMatch(v -> bound.containsKey(v) && bound.get(v).nullable())
                        && (param instanceof TypeVariable || !fromJava) && !platform) {
                    continue;
                }
                if (param instanceof TypeVariable) {
                    report(arg, origin(arg), false, describe(arg) + ", but `" + method.getSimpleName()
                            + "` does not take null; " + FIX);
                } else {
                    String may = fromJava ? "come from Java code without nullness annotations and may be null" : "may be null";
                    report(arg, fromJava ? Origin.PLATFORM : Origin.HIDDEN, false, "the elements of the value " + may
                            + ", but `" + method.getSimpleName() + "` does not take null elements; " + DROP_NULLS);
                }
            }
            // The collection can expose a mutable element from another argument or another branch.
            if (nested) {
                List<BlockResults> groups = new ArrayList<>();
                ReturnPath path = new ReturnPath();
                for (int i = 0; i < args.size(); i++) {
                    TypeMirror formal = elementParameterType(method, i, args);
                    if (formal instanceof TypeVariable) { rememberInput(groups, method, args, i, formal, path); }
                }
                groups.forEach(group -> mappedBlock(group, false));
            }
        }

        /** `val ys: List<String> = xs` where the elements of `xs` may be null. */
        private void checkTypeArguments(ExpressionTree value, TypeMirror declared, Map<Element, Shape> bindings,
                                        String target) {
            if (!(declared instanceof DeclaredType type) || !(type.asElement() instanceof TypeElement element)) {
                return;
            }
            checkRaw(value, declared);
            // Result construction is checked against its target. Payload access must still follow
            // nested nullable arguments, which javac may have dropped while inferring the Result.
            if (element(value) != null && isRuntime(element(value)) && elvisFallback(unwrap(value)) == null
                    && !(element(value) instanceof ExecutableElement method
                    && (isRequireNonNull(method) || resultPayload(method)))) {
                return;
            }
            Shape declaredShape = shapeOf(declared, bindings);
            Shape trusted = openWildcards(declared, declaredShape);
            Shape wanted = lowerWildcardValues(declared, trusted);
            Shape requirements = nullableRequirements(declared, declaredShape);
            TypeMirror valueType = typeOf(value);
            // NullAway compares the types javac knows itself.
            Shape inferred = shapeAs(shapeOf(valueType, Map.of()), valueType, element, SupertypeView.JAVAC);
            Shape valueParts = elements.isFunctionalInterface(element) ? callbackValueShape(value) : shape(value);
            Shape followed = shapeAs(valueParts, valueType, element);
            boolean propagated = false;
            if (unwrap(value) instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && propagatesError(method) && call.getArguments().size() == 1
                    && element.getQualifiedName().contentEquals("axl.lang.Result")) {
                propagated = true;
                followed = propagatedShape(call.getArguments().getFirst(), type, wanted, followed);
                // E itself may widen to nullable; nested invariant arguments still have to match.
                requirements = requirements.withArg(1, requirements.arg(1).nonNull());
            }
            boolean fits = fitsInferred(value, inferred, followed, requirements);
            boolean invariantError = propagated && followed.lacksQuestionMark(requirements, true);
            if (fits || followed.losesQuestionMark(wanted) || invariantError) {
                typedStores.add(value);
            }
            if (followed.losesQuestionMark(wanted)) {
                report(value, Origin.HIDDEN, false, "a type argument of the value has `?`, but " + target
                        + " has none there; add `?` to the type argument of " + target + " or drop the nulls first");
            } else if (invariantError) {
                report(value, Origin.HIDDEN, false, "the error propagated by `try` changes nested type-argument nullability; "
                        + "keep the same nullability or construct the declared error type explicitly");
            } else {
                checkJavaTypeArguments(value, followed, trusted, target);
            }
        }

        /** Payload views and error forwarding retain the Result's nested type arguments. */
        private static boolean resultPayload(ExecutableElement method) {
            return declaredIn(method, "axl.lang.Attempts")
                    && (method.getSimpleName().contentEquals("unwrap") || method.getSimpleName().contentEquals("unwrapError")
                    || method.getSimpleName().contentEquals("propagate"));
        }

        private static boolean propagatesError(ExecutableElement method) {
            return declaredIn(method, "axl.lang.Attempts") && method.getSimpleName().contentEquals("propagate");
        }

        /** Err forwards only E; its new successful type is chosen freely by the caller. */
        private Shape propagatedShape(ExpressionTree source, DeclaredType target, Shape wanted, Shape fallback) {
            TypeElement result = (TypeElement) target.asElement();
            TypeMirror sourceType = declaredBound(typeOf(source));
            DeclaredType givenType = asSuper(sourceType, result);
            if (givenType == null || givenType.getTypeArguments().size() != 2 || target.getTypeArguments().size() != 2) {
                return fallback.withArg(0, wanted.arg(0));
            }
            Shape given = shapeAs(shape(source).or(shapeOf(sourceType, Map.of())), sourceType, result);
            Shape error = resultPart(given.arg(1), givenType.getTypeArguments().get(1),
                    target.getTypeArguments().get(1), SupertypeView.DECLARED);
            return new Shape(false, List.of(wanted.arg(0), error));
        }

        /** A mapped value or propagated error may acquire or reorder type arguments in a supertype. */
        private Shape resultPart(Shape part, TypeMirror from, TypeMirror to, SupertypeView view) {
            Set<Element> seen = new HashSet<>();
            while (from instanceof TypeVariable variable && !types.isSameType(from, to) && seen.add(variable.asElement())) {
                from = variable.getUpperBound();
                part = part.or(shapeOf(from, Map.of()));
            }
            if (from instanceof DeclaredType && to instanceof DeclaredType declared) {
                Shape mapped = shapeAs(part, from, (TypeElement) declared.asElement(), view);
                return mapped.withRoot(part.nullable(), part.fromJava());
            }
            return part;
        }

        /** A bounded type variable can expose a Result or an error supertype. */
        private static TypeMirror declaredBound(TypeMirror type) {
            Set<Element> seen = new HashSet<>();
            while (type instanceof TypeVariable variable && seen.add(variable.asElement())) {
                type = variable.getUpperBound();
            }
            return type;
        }

        /**
         * Whether the value has the `?` of the written type arguments that javac infers it without; NullAway's
         * error for the value is then dropped.
         */
        private boolean fitsInferred(ExpressionTree value, Shape inferred, Shape followed, Shape wanted) {
            boolean fits = inferred.lacksQuestionMark(wanted) && !followed.lacksQuestionMark(wanted);
            if (fits && nullAway != null) {
                nullAway.inferred(value);
            }
            return fits;
        }

        /** Strict mode: `val l: List<String> = J.list()!!` would make the elements that Java gives trusted. */
        private void checkJavaTypeArguments(ExpressionTree value, TypeMirror declared, Map<Element, Shape> bindings,
                                            String target) {
            if (declared instanceof DeclaredType type && type.asElement() instanceof TypeElement element) {
                checkJavaTypeArguments(value, shapeAs(shape(value), typeOf(value), element),
                        openWildcards(declared, shapeOf(declared, bindings)), target);
            }
        }

        private void checkJavaTypeArguments(ExpressionTree value, Shape given, Shape wanted, String target) {
            if (given.losesJavaArgument(wanted)) {
                report(value, Origin.PLATFORM, false, FROM_JAVA + target + " has no `?` there; add `?` to the type argument of "
                        + target + " or " + (holdsElements(typeOf(value)) ? DROP_NULLS : TRUST_INSIDE));
            }
        }

        /** Declarations of Axolotl code and of null-marked Java, but not Axolotl's runtime. */
        private boolean isAxolotlCode(Element element) {
            return !isRuntime(element) && isNullMarked(element);
        }

        private void checkValue(ExpressionTree value, TypeMirror type, Element declaration, boolean nullAwayChecks, String why) {
            if (type.getKind().isPrimitive()) {
                checkUnboxing(value, nullAwayChecks);
            } else if (type.getKind() != TypeKind.VOID && !PlatformValues.isNullable(declaration, type) && (!openTypeVariable(type) || nonNullAnnotated(type))) {
                reportValue(value, value, nullAwayChecks, ", but " + why);
            }
        }

        private void checkUnboxing(ExpressionTree value, boolean nullAwayChecks) {
            TypeMirror type = typeOf(value);
            if (unwrap(value) instanceof SwitchExpressionTree tree) {
                // A switch of a primitive type had its branches checked where they were scanned.
                if (!isPrimitive(tree)) {
                    yielded(tree).forEach(branch -> checkUnboxing(branch, false));
                }
            } else if (type != null && BOXES.contains(erasedName(type))) {
                reportValue(value, value, nullAwayChecks, ", but is used as a number or boolean here");
            }
        }

        /** `m.get("a") == 1`, which Java unboxes, as language.md says: the advice is the same as for two boxed numbers. */
        private void checkComparedUnboxing(ExpressionTree value) {
            TypeMirror type = typeOf(value);
            if (unwrap(value) instanceof SwitchExpressionTree || type == null || !BOXES.contains(erasedName(type))) {
                checkUnboxing(value, true);
            } else {
                reportValue(value, value, true, ", but `==` would compare it as a number", ErrorProneMessages.NULLABLE_EQUALITY);
            }
        }

        /** The values the branches of a switch expression give, without those of switches nested in them. */
        private List<ExpressionTree> yielded(SwitchExpressionTree tree) {
            return tree.getCases().stream().flatMap(c -> yielded(c).stream()).toList();
        }

        private List<ExpressionTree> yielded(CaseTree branch) {
            List<ExpressionTree> values = new ArrayList<>();
            if (branch.getBody() instanceof ExpressionTree value) {
                values.add(value);
            } else if (branch.getBody() != null) {
                new TreeScanner<Void, Void>() {
                    @Override
                    public Void visitYield(YieldTree yield, Void unused) {
                        values.add(yield.getValue());
                        return null;
                    }

                    @Override
                    public Void visitSwitchExpression(SwitchExpressionTree nested, Void unused) {
                        return null;
                    }

                    @Override
                    public Void visitLambdaExpression(LambdaExpressionTree lambda, Void unused) {
                        return null;
                    }
                }.scan(branch.getBody(), null);
            }
            return values;
        }

        /**
         * A check narrows a local, a parameter or a `val` property, also `a.b` when each step is a `val`
         * and `a` is not assigned again, and `a.b()` of a data class field. The element of `xs.get(0)` stands for
         * every call, not for this one.
         */
        private Element narrowable(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            if (!(e instanceof IdentifierTree) && !(e instanceof MemberSelectTree) && !(e instanceof MethodInvocationTree)) {
                return null;
            }
            Element element = element(e);
            boolean field = element instanceof VariableElement || e instanceof MethodInvocationTree;
            return field && stable(e) ? element : null;
        }

        private void markNonNull(ExpressionTree checked) {
            Element element = narrowable(checked);
            if (element == null) {
                return;
            }
            if (element.getKind().isField() || element instanceof ExecutableElement) {
                state = state.withNonNullProperty(propertyPath(checked, element));
            } else {
                state.locals.put(element, Origin.NONE);
            }
        }

        /** The symbols from the property back to its root. `s` and `this.s` name the same property. */
        private List<Element> propertyPath(ExpressionTree access, Element property) {
            List<Element> path = new ArrayList<>();
            path.add(pathSymbol(property));
            while (selected(access) instanceof MemberSelectTree select
                    && !property.getModifiers().contains(Modifier.STATIC)) {
                access = unwrap(select.getExpression());
                if (access instanceof IdentifierTree id && id.getName().contentEquals("this")) { break; }
                property = element(access);
                if (property == null) { return List.of(); }
                path.add(pathSymbol(property));
            }
            return List.copyOf(path);
        }

        /**
         * In a data class `s` reads a field and `this.s` calls its accessor. Axolotl does not allow a
         * user-written accessor in its place, so both name the same value.
         */
        private static Element pathSymbol(Element element) {
            if (element.getKind() == ElementKind.FIELD && element.getEnclosingElement() instanceof TypeElement owner
                    && owner.getKind() == ElementKind.RECORD) {
                for (var component : owner.getRecordComponents()) {
                    if (component.getSimpleName().equals(element.getSimpleName()) && component.getAccessor() != null) {
                        return component.getAccessor();
                    }
                }
            }
            return element;
        }

        /** `a.b` of `a.b` or of the call `a.b()`. */
        private static ExpressionTree selected(ExpressionTree access) {
            ExpressionTree e = unwrap(access);
            return e instanceof MethodInvocationTree call ? call.getMethodSelect() : e;
        }

        /**
         * A `var` property or the result of a call declared with `?`. NullAway narrows them after a null
         * check, although a call in between may change them, so where it checks a use they are checked here.
         */
        private boolean mayChange(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            if (e instanceof MethodInvocationTree call && element(e) instanceof ExecutableElement method) {
                // `a?.b` and `a ?: b` call the runtime afresh each time.
                return !isRuntime(method) && PlatformValues.isNullable(method, method.getReturnType())
                        && !(isRecordAccessor(method) && call.getMethodSelect() instanceof MemberSelectTree select
                        && stableReceiver(select.getExpression()));
            }
            Element element = element(e);
            return element != null && element.getKind() == ElementKind.FIELD && !stable(e);
        }

        /** `p.age()` of a data class reads a `val` property. */
        private static boolean isRecordAccessor(ExecutableElement method) {
            return method.getEnclosingElement() instanceof TypeElement owner && owner.getKind() == ElementKind.RECORD
                    && ElementFilter.recordComponentsIn(owner.getEnclosedElements()).stream()
                    .anyMatch(c -> method.equals(c.getAccessor()));
        }

        /**
         * A local, a parameter, `this`, a class, or a `val` property of one, also a data class field read through its
         * accessor: what no call can change.
         */
        private boolean stable(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            Element element = element(e);
            if (e instanceof MethodInvocationTree call) {
                return element instanceof ExecutableElement method && isRecordAccessor(method)
                        && call.getMethodSelect() instanceof MemberSelectTree select && stableReceiver(select.getExpression());
            }
            // Two allocations share a constructor symbol, even when they create different objects.
            if (element == null || !(e instanceof IdentifierTree || e instanceof MemberSelectTree)) {
                return false;
            }
            if (element.getKind() != ElementKind.FIELD) {
                return true;
            }
            return element.getModifiers().contains(Modifier.FINAL)
                    && (!(e instanceof MemberSelectTree select) || stableReceiver(select.getExpression()));
        }

        /** `a` of `a.p` or `a.p()`, or else the expression itself. */
        private static ExpressionTree receiver(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            ExpressionTree select = e instanceof MethodInvocationTree call ? call.getMethodSelect() : e;
            return select instanceof MemberSelectTree member ? member.getExpression() : e;
        }

        /** `a` of `a.p`: a local assigned again may hold another object after `a.p` was checked. */
        private boolean stableReceiver(ExpressionTree receiver) {
            return stable(receiver) && !reassigned.contains(element(receiver));
        }

        @Override
        public Void visitMethod(MethodTree method, Void unused) {
            checkOverride(method);
            // What one function checked says nothing about another.
            State outer = state;
            state = new State();
            super.visitMethod(method, unused);
            state = outer;
            return null;
        }

        /**
         * `ex: Exception` for the `@Nullable Exception ex` of `HandlerInterceptor.afterCompletion`, which Spring passes
         * null to, and `-> String?` for a result that null-marked code declares not null, which its callers count on.
         * NullAway reports the same in Java's words, and not in a file with other errors.
         */
        private void checkOverride(MethodTree tree) {
            if (!(trees.getElement(getCurrentPath()) instanceof ExecutableElement method) || method.getKind() != ElementKind.METHOD
                    || !(method.getEnclosingElement() instanceof TypeElement owner)) {
                return;
            }
            boolean found = false;
            for (ExecutableElement inherited : NullAwayReports.overridden(method, owner, elements, types)) {
                String declaring = inherited.getEnclosingElement().getSimpleName().toString();
                List<? extends TypeMirror> inheritedTypes = ((ExecutableType) inherited.asType()).getParameterTypes();
                for (int i = 0; i < method.getParameters().size() && i < inherited.getParameters().size(); i++) {
                    VariableElement own = method.getParameters().get(i);
                    VariableElement given = inherited.getParameters().get(i);
                    boolean nullable = PlatformValues.isNullable(given, given.asType())
                            || PlatformValues.hasAnnotation(inheritedTypes.get(i).getAnnotationMirrors(), "Nullable");
                    if (nullable && !own.asType().getKind().isPrimitive() && !PlatformValues.isNullable(own, own.asType())) {
                        found |= overrideProblem(tree.getParameters().get(i), "the parameter `" + own.getSimpleName() + "` of `"
                                + method.getSimpleName() + "` may be null in `" + declaring + "`; declare it `" + own.getSimpleName()
                                + ": " + Messages.axlType(own.asType().toString()) + "?`");
                    }
                }
                TypeMirror result = inherited.getReturnType();
                if (PlatformValues.isNullable(method, method.getReturnType()) && PlatformValues.trusted(inherited)
                        && (result.getKind() == TypeKind.DECLARED || result.getKind() == TypeKind.ARRAY)
                        && !PlatformValues.isNullable(inherited, result)) {
                    String type = Messages.axlType(method.getReturnType().toString()).replaceFirst("\\?$", "");
                    found |= overrideProblem(tree, "the result of `" + method.getSimpleName() + "` is not null in `" + declaring
                            + "`; declare it `-> " + type + "` and return a value that is not null");
                }
            }
            if (found && nullAway != null) {
                nullAway.overrideChecked(unit.getSourceFile().toUri(), start(unit, tree), end(unit, tree));
            }
        }

        /** Reports one problem of an override at a parameter or the method, though it overrides several methods. */
        private boolean overrideProblem(Tree at, String message) {
            if (reporting && reports.stream().noneMatch(r -> r.tree() == at && r.unit() == unit)) {
                reports.add(new Report(PREFIX + message, at, at, unit));
            }
            return true;
        }

        /** Marks the values known to be non-null where the condition has the given value. */
        private void narrow(ExpressionTree condition, boolean when) {
            ExpressionTree c = unwrap(condition);
            if (c instanceof BinaryTree b && (b.getKind() == Tree.Kind.NOT_EQUAL_TO || b.getKind() == Tree.Kind.EQUAL_TO)) {
                ExpressionTree other = isNullLiteral(b.getLeftOperand()) ? b.getRightOperand()
                        : isNullLiteral(b.getRightOperand()) ? b.getLeftOperand() : null;
                boolean nonNullWhenTrue = b.getKind() == Tree.Kind.NOT_EQUAL_TO;
                if (other != null && nonNullWhenTrue == when) {
                    markNonNull(other);
                }
            } else if (c instanceof MethodInvocationTree call && call.getArguments().size() == 1
                    && element(call) instanceof ExecutableElement method && isObjectsNonNull(method)) {
                if (when == method.getSimpleName().contentEquals("nonNull")) {
                    markNonNull(call.getArguments().getFirst());
                }
            } else if (c instanceof BinaryTree b && b.getKind() == Tree.Kind.CONDITIONAL_AND && when) {
                narrow(b.getLeftOperand(), true);
                narrow(b.getRightOperand(), true);
            } else if (c instanceof BinaryTree b && b.getKind() == Tree.Kind.CONDITIONAL_OR && !when) {
                narrow(b.getLeftOperand(), false);
                narrow(b.getRightOperand(), false);
            } else if (c.getKind() == Tree.Kind.LOGICAL_COMPLEMENT) {
                narrow(((UnaryTree) c).getExpression(), !when);
            } else if (c instanceof InstanceOfTree test && when && test.getPattern() instanceof DeconstructionPatternTree pattern) {
                bindRecordParts(test.getExpression(), pattern);
            }
        }

        /**
         * `r is Ok` becomes `r instanceof Ok(var r$1)`, and `r.value()` then reads `r$1`. A matching
         * record can hold null. Match its declared supertype against the subject to recover the type
         * arguments javac inferred without their qualifiers, then apply them to each accessor in turn.
         */
        private void bindRecordParts(ExpressionTree matched, DeconstructionPatternTree pattern) {
            if (!(element(pattern.getDeconstructor()) instanceof TypeElement record)
                    || record.getRecordComponents().size() != pattern.getNestedPatterns().size()) {
                return;
            }
            Map<Element, Shape> bound = new HashMap<>();
            TypeMirror subject = declaredBound(typeOf(matched));
            if (subject instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                bind(asSuper(record.asType(), owner), shape(matched).or(shapeOf(subject, Map.of())), subject, bound);
            }
            for (int i = 0; i < record.getRecordComponents().size(); i++) {
                if (!(pattern.getNestedPatterns().get(i) instanceof BindingPatternTree binding)) { continue; }
                Element variable = trees.getElement(new TreePath(new TreePath(unitPath, binding), binding.getVariable()));
                ExecutableElement accessor = record.getRecordComponents().get(i).getAccessor();
                if (variable == null || accessor == null) { continue; }
                TypeMirror returned = declarationPath(accessor) == null
                        ? ClassfileTypes.returned(accessor, types) : accessor.getReturnType();
                Shape part = declaredShape(accessor, returned, bound);
                shapes.put(variable, part.nonNull());
                if (unwrap(matched) instanceof IdentifierTree || unwrap(matched) instanceof MemberSelectTree) {
                    String name = name(unwrap(matched)) + "." + accessor.getSimpleName() + "()";
                    recordParts.put(variable, new RecordPart(name, isRuntime(record)));
                }
                if (part.nullable() || PlatformValues.isNullable(accessor, returned)) {
                    state.locals.put(variable, Origin.HIDDEN);
                } else if (part.fromJava() || strict && !nonNullAnnotated(returned)
                        && PlatformValues.isPlatform(accessor, trusted, elements)) {
                    state.locals.put(variable, Origin.PLATFORM);
                }
            }
        }

        private State merged(State a, State b) {
            Flow<Origin> result = new Flow<>();
            Set<Element> keys = new HashSet<>(a.locals.keySet());
            keys.addAll(b.locals.keySet());
            for (Element key : keys) {
                Origin x = a.locals.containsKey(key) ? a.locals.get(key) : unknownOrigin(key);
                Origin y = b.locals.containsKey(key) ? b.locals.get(key) : unknownOrigin(key);
                result.put(key, x.compareTo(y) >= 0 ? x : y);
            }
            // A path checked on just one side must regain its type at the use, including type arguments.
            if (a.properties.equals(b.properties)) { return new State(result, a.properties); }
            Set<List<Element>> common = new HashSet<>(a.properties);
            common.retainAll(b.properties);
            return new State(result, Set.copyOf(common));
        }

        /** Nullness of a value that no assignment or check has told anything about. */
        private Origin unknownOrigin(Element element) {
            if (element.getKind() == ElementKind.LOCAL_VARIABLE || element.getKind() == ElementKind.EXCEPTION_PARAMETER) {
                return Origin.NONE;
            }
            if (element.getKind() == ElementKind.PARAMETER) {
                return PlatformValues.isNullable(element, element.asType()) ? Origin.DECLARED
                        : openTypeVariable(element.asType()) ? Origin.OPEN : Origin.NONE;
            }
            TypeMirror type = element instanceof ExecutableElement method ? method.getReturnType() : element.asType();
            if (type.getKind().isPrimitive() || type.getKind() == TypeKind.VOID) {
                return Origin.NONE;
            }
            if (PlatformValues.isNullable(element, type)) {
                return Origin.DECLARED;
            }
            // A call is typed where it is made, see callOrigin.
            if (!(element instanceof ExecutableElement) && openTypeVariable(type)) {
                return Origin.OPEN;
            }
            return strict && PlatformValues.isPlatform(element, trusted, elements) ? Origin.PLATFORM : Origin.NONE;
        }

        /** Preserve explicit component promises and known constructor-bound class arguments. */
        private void checkArrayFieldAssignment(VariableElement field, ExpressionTree destination, ExpressionTree value) {
            if (!(field.asType() instanceof ArrayType) || !(typeOf(value) instanceof ArrayType)) { return; }
            TypeMirror target = declarationPath(field) == null ? ClassfileTypes.field(field, types) : field.asType();
            boolean marked = markedArrayComponents(field);
            Shape given = shape(value);
            Shape unknown = strict ? arrayFieldUnknowns(value, new HashSet<>()) : Shape.NONE;
            while (target instanceof ArrayType array) {
                target = array.getComponentType();
                given = given.arg(0);
                unknown = unknown.arg(0);
                if (!target.getKind().isPrimitive() && !nullableAnnotated(target)
                        && (nonNullAnnotated(target) || marked && (target instanceof DeclaredType || target instanceof ArrayType)
                            || target instanceof TypeVariable variable
                            && constructorArrayArgument(field, destination, variable))) {
                    if (given.nullable()) {
                        report(value, Origin.HIDDEN, false,
                                "an array element may be null, but Java field `" + field.getSimpleName()
                                + "` requires a non-null element at this array level");
                        return;
                    }
                    if (unknown.fromJava()) {
                        report(value, Origin.PLATFORM, false,
                                "an array element comes from Java code without nullness annotations, but Java field `"
                                + field.getSimpleName() + "` requires a non-null element at this array level");
                        return;
                    }
                }
            }
        }

        /** Negative evidence used only for array writes, never as a read or callback permission. */
        private Shape arrayFieldUnknowns(ExpressionTree expression, Set<Element> seen) {
            ExpressionTree value = expression;
            while (value instanceof ParenthesizedTree parenthesized) { value = parenthesized.getExpression(); }
            if (value instanceof MethodInvocationTree call && element(call.getMethodSelect()) instanceof ExecutableElement method
                    && isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                return arrayFieldUnknowns(call.getArguments().getFirst(), seen);
            }
            ExpressionTree identity = arrayIdentityInput(value, seen);
            if (identity != null) { return arrayFieldUnknowns(identity, seen); }
            if (!(value instanceof IdentifierTree) && !(value instanceof MemberSelectTree)) { return Shape.NONE; }
            Element source = element(value);
            if (value instanceof IdentifierTree && inferredLocals.contains(source) && !reassigned.contains(source)
                    && initializers.containsKey(source) && seen.add(source)) {
                return arrayFieldUnknowns(initializers.get(source), seen);
            }
            if (!(source instanceof VariableElement field) || field.getKind() != ElementKind.FIELD
                    || !(field.asType() instanceof ArrayType)
                    || !PlatformValues.untrustedArrayComponents(field, trusted, elements)) { return Shape.NONE; }
            TypeMirror declared = declarationPath(field) == null ? ClassfileTypes.field(field, types) : field.asType();
            return arrayComponentUnknowns(declared, markedArrayComponents(field)).nonNull();
        }

        /** Only these exact runtime operations preserve the array reference without validating elements. */
        private ExpressionTree arrayIdentityInput(ExpressionTree expression, Set<Element> seen) {
            if (!(expression instanceof MethodInvocationTree call) || !(typeOf(call) instanceof ArrayType)
                    || !(element(call.getMethodSelect()) instanceof ExecutableElement method)) { return null; }
            if (declaredIn(method, "axl.lang.Nulls") && method.getSimpleName().contentEquals("box")
                    && call.getArguments().size() == 1 && typeOf(call.getArguments().getFirst()) instanceof ArrayType) {
                return call.getArguments().getFirst();
            }
            if (!method.getSimpleName().contentEquals("value") || !call.getArguments().isEmpty()
                    || !(call.getMethodSelect() instanceof MemberSelectTree select)) { return null; }
            String factoryName = declaredIn(method, "axl.lang.Nulls.Typed") ? "typed"
                    : declaredIn(method, "axl.lang.Nulls.Inferred") ? "inferred" : null;
            return factoryName == null ? null : arrayWrapperInput(select.getExpression(), factoryName, seen);
        }

        /** Inferred, unreassigned wrapper aliases retain the exact factory's array reference. */
        private ExpressionTree arrayWrapperInput(ExpressionTree expression, String factoryName, Set<Element> seen) {
            ExpressionTree receiver = expression;
            while (receiver instanceof ParenthesizedTree parenthesized) { receiver = parenthesized.getExpression(); }
            if (receiver instanceof MethodInvocationTree call && !call.getArguments().isEmpty()
                    && element(call.getMethodSelect()) instanceof ExecutableElement method && isRequireNonNull(method)) {
                return arrayWrapperInput(call.getArguments().getFirst(), factoryName, seen);
            }
            if (receiver instanceof IdentifierTree) {
                Element local = element(receiver);
                if (inferredLocals.contains(local) && !reassigned.contains(local)
                        && initializers.containsKey(local) && seen.add(local)) {
                    return arrayWrapperInput(initializers.get(local), factoryName, seen);
                }
            }
            if (receiver instanceof MethodInvocationTree factory && factory.getArguments().size() == 1
                    && element(factory.getMethodSelect()) instanceof ExecutableElement creator
                    && declaredIn(creator, "axl.lang.Nulls") && creator.getSimpleName().contentEquals(factoryName)
                    && typeOf(factory.getArguments().getFirst()) instanceof ArrayType) {
                return factory.getArguments().getFirst();
            }
            return null;
        }

        private static Shape arrayComponentUnknowns(TypeMirror type, boolean marked) {
            boolean concrete = type instanceof DeclaredType || type instanceof ArrayType;
            boolean unknown = concrete && !marked && !nullableAnnotated(type) && !nonNullAnnotated(type);
            List<Shape> children = type instanceof ArrayType array
                    ? List.of(arrayComponentUnknowns(array.getComponentType(), marked)) : List.of();
            return new Shape(false, unknown, children);
        }

        /** JSpecify defaults stop at Kotlin top-level metadata unless a nearer explicit scope wins. */
        private static boolean markedArrayComponents(VariableElement field) {
            for (Element declaration = field.getEnclosingElement(); declaration != null; declaration = declaration.getEnclosingElement()) {
                boolean marked = scopeAnnotation(declaration, "org.jspecify.annotations.NullMarked");
                boolean unmarked = scopeAnnotation(declaration, "org.jspecify.annotations.NullUnmarked");
                if (marked != unmarked) { return marked; }
                if (declaration instanceof TypeElement type
                        && type.getNestingKind() == javax.lang.model.element.NestingKind.TOP_LEVEL
                        && scopeAnnotation(type, "kotlin.Metadata")) { return false; }
            }
            return false;
        }

        private static boolean scopeAnnotation(Element declaration, String name) {
            return declaration.getAnnotationMirrors().stream().anyMatch(annotation ->
                    annotation.getAnnotationType().asElement() instanceof TypeElement type && type.getQualifiedName().contentEquals(name));
        }

        /** A bare class T takes a non-null promise only from an explicit constructor type argument. */
        private boolean constructorArrayArgument(VariableElement field, ExpressionTree destination, TypeVariable variable) {
            if (!(destination instanceof MemberSelectTree select)
                    || !(variable.asElement() instanceof TypeParameterElement parameter)
                    || !(parameter.getGenericElement() instanceof TypeElement owner)
                    || !owner.equals(field.getEnclosingElement())) { return false; }
            int index = owner.getTypeParameters().indexOf(parameter);
            return index >= 0 && constructorArrayArgument(select.getExpression(), owner, index, new HashSet<>());
        }

        private boolean constructorArrayArgument(ExpressionTree expression, TypeElement owner, int index, Set<Element> seen) {
            ExpressionTree receiver = expression;
            while (receiver instanceof ParenthesizedTree parenthesized) { receiver = parenthesized.getExpression(); }
            // Every alias/assertion must retain the closed view: a raw intermediate
            // cannot lend its earlier constructor argument to a later typed view.
            if (!(typeOf(receiver) instanceof DeclaredType actual) || !actual.asElement().equals(owner)
                    || index >= actual.getTypeArguments().size()
                    || !(actual.getTypeArguments().get(index) instanceof DeclaredType argument)
                    || nullableAnnotated(argument)) { return false; }
            Shape observed = shapeAs(shape(receiver), typeOf(receiver), owner).arg(index);
            if (observed.nullable() || observed.fromJava()) { return false; }
            if (receiver instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && isRequireNonNull(method) && !call.getArguments().isEmpty()) {
                return constructorArrayArgument(call.getArguments().getFirst(), owner, index, seen);
            }
            Element local = element(receiver);
            if (receiver instanceof IdentifierTree && inferredLocals.contains(local) && !reassigned.contains(local)
                    && initializers.containsKey(local) && seen.add(local)) {
                return constructorArrayArgument(initializers.get(local), owner, index, seen);
            }
            return receiver instanceof NewClassTree created
                    && created.getIdentifier() instanceof ParameterizedTypeTree written
                    && index < written.getTypeArguments().size()
                    && !annotatedNullable(written.getTypeArguments().get(index));
        }

        /** Field root contracts do not grant permissions to the field's nested types. */
        private Origin fieldRootOrigin(VariableElement field) {
            TypeMirror raw = field.asType();
            if (raw.getKind().isPrimitive()) { return null; }
            TypeMirror declared = declarationPath(field) == null ? ClassfileTypes.field(field, types) : raw;
            if (PlatformValues.isNullable(field, declared)) {
                return PlatformValues.isNullable(field, raw) ? Origin.DECLARED : Origin.HIDDEN;
            }
            return nonNullAnnotated(declared) ? Origin.NONE : null;
        }

        /** Other field layouts keep their existing checks until child provenance is established. */
        private boolean scalarFieldRoot(TypeMirror type) {
            TypeMirror layout = declaredBound(type);
            if (layout instanceof ArrayType array && array.getComponentType().getKind().isPrimitive()) { return true; }
            return nonGenericTopLevelType(layout) && !containsFunctionalType(layout)
                    && scalarFieldHierarchy((DeclaredType) layout, (DeclaredType) layout, new HashSet<>());
        }

        private boolean scalarFieldHierarchy(DeclaredType type, DeclaredType self, Set<Element> seen) {
            TypeElement owner = (TypeElement) type.asElement();
            if (!owner.getTypeParameters().isEmpty()) {
                return owner.getQualifiedName().contentEquals("java.lang.Comparable")
                        && type.getTypeArguments().size() == 1
                        && types.isSameType(types.erasure(type.getTypeArguments().getFirst()), types.erasure(self));
            }
            if (!seen.add(owner)) { return true; }
            for (TypeMirror parent : types.directSupertypes(type)) {
                if (!(parent instanceof DeclaredType declared) || !scalarFieldHierarchy(declared, self, seen)) { return false; }
            }
            return true;
        }

        private Origin origin(ExpressionTree expression) {
            return known(knownOrigins, expression, this::computeOrigin);
        }

        /**
         * A computed value of a tree. While one is computed, `state` changes only for the branches of
         * a conditional, whose trees are always computed with that change.
         */
        private <T> T known(Map<ExpressionTree, T> known, ExpressionTree expression, Function<ExpressionTree, T> compute) {
            if (computing == 0 && !unchanged()) {
                knownOrigins.clear();
                knownShapes.clear();
                knownForState = new State(state);
                knownForShapes = new HashMap<>(shapes);
                remember();
            }
            T value = known.get(expression);
            if (value == null) {
                computing++;
                try {
                    value = compute.apply(expression);
                } finally {
                    computing--;
                }
                known.put(expression, value);
            }
            return value;
        }

        /** Whether `state` and `shapes` hold what they held when the known values were computed. */
        private boolean unchanged() {
            if (state == verifiedState && state.locals.changes() == verifiedStateChanges
                    && shapes.changes() == verifiedShapesChanges) {
                return true;
            }
            if (!state.equals(knownForState) || !shapes.equals(knownForShapes)) {
                return false;
            }
            remember();
            return true;
        }

        private void remember() {
            verifiedState = state;
            verifiedStateChanges = state.locals.changes();
            verifiedShapesChanges = shapes.changes();
        }

        private Origin computeOrigin(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            if (e.getKind() == Tree.Kind.NULL_LITERAL) {
                return Origin.DECLARED;
            }
            if (e instanceof ConditionalExpressionTree c) {
                Origin whenTrue = inBranch(c.getCondition(), true, () -> origin(c.getTrueExpression()));
                Origin whenFalse = inBranch(c.getCondition(), false, () -> origin(c.getFalseExpression()));
                return whenTrue.compareTo(whenFalse) >= 0 ? whenTrue : whenFalse;
            }
            if (e instanceof AssignmentTree assignment) {
                return origin(assignment.getExpression());
            }
            if (e instanceof SwitchExpressionTree tree) {
                return yielded(tree).stream().map(this::origin).max(Origin::compareTo).orElse(Origin.NONE);
            }
            if (!(e instanceof MethodInvocationTree) && !(e instanceof MemberSelectTree) && !(e instanceof IdentifierTree)) {
                return Origin.NONE;
            }
            Element element = element(e);
            if (element == null || element.getKind().isClass() || element.getKind().isInterface()
                    || element.getKind() == ElementKind.PACKAGE) {
                return Origin.NONE;
            }
            Origin local = state.locals.get(element);
            if (local != null) {
                return local;
            }
            if (!state.properties.isEmpty() && (element.getKind().isField()
                    || element instanceof ExecutableElement method && isRecordAccessor(method))
                    && state.properties.contains(propertyPath(e, element))) {
                return Origin.NONE;
            }
            if (e instanceof MethodInvocationTree call && element instanceof ExecutableElement method) {
                return callOrigin(call, method);
            }
            if (element instanceof VariableElement field && field.getKind() == ElementKind.FIELD) {
                Origin root = fieldRootOrigin(field);
                if (root != null && (root != Origin.NONE || scalarFieldRoot(typeOf(e)))) { return root; }
            }
            Origin declared = unknownOrigin(element);
            if (declared == Origin.NONE && openTypeVariable(typeOf(e))) {
                return Origin.OPEN;
            }
            if (declared == Origin.NONE && shape(e).fromJava()) {
                return Origin.PLATFORM;
            }
            return declared == Origin.NONE && (nullableAnnotated(typeOf(e)) || shape(e).nullable()) ? Origin.HIDDEN : declared;
        }

        /** A value computed with what the condition says in one branch of `c ? a : b`. */
        private <T> T inBranch(ExpressionTree condition, boolean when, Supplier<T> value) {
            State before = state;
            state = new State(before);
            narrow(condition, when);
            try {
                return value.get();
            } finally {
                state = before;
            }
        }

        private Origin callOrigin(MethodInvocationTree call, ExecutableElement method) {
            // A successful assertion clears the root; callShape retains the nested qualifiers.
            if (isRequireNonNull(method)) {
                return Origin.NONE;
            }
            if (elvisFallback(call) != null) {
                return origin(elvisFallback(call));
            }
            // `attempt X else e -> throw Y` gives the value of `X` as it is; NullAway sees what it sees of `X`.
            ExpressionTree attempted = thrownAttempt(call);
            if (attempted != null && origin(attempted) != Origin.NONE && origin(attempted) != Origin.DECLARED) {
                return origin(attempted);
            }
            if (PlatformValues.returnsNullByContract(method)) {
                return Origin.ABSENT;
            }
            // Generated protobuf code is trusted as the build's own, but this accessor gives a null default back.
            if (strict && PlatformValues.protobufMapDefault(method) && origin(call.getArguments().getLast()) != Origin.NONE) {
                return Origin.HIDDEN;
            }
            // Java 21 can omit METHOD_RETURN annotations from the public mirror. Honor only
            // the restored root here; callback child permissions keep their separate checks.
            TypeMirror rawReturn = method.getReturnType();
            TypeMirror returned = declarationPath(method) == null
                    ? ClassfileTypes.returned(method, types) : rawReturn;
            if (!returned.getKind().isPrimitive() && returned.getKind() != TypeKind.VOID) {
                if (PlatformValues.isNullable(method, returned)) {
                    // A qualifier absent from the public mirror needs the supplemental check.
                    return PlatformValues.isNullable(method, rawReturn) ? Origin.DECLARED : Origin.HIDDEN;
                }
                if (nonNullAnnotated(returned)) { return Origin.NONE; }
            }
            Origin declared = unknownOrigin(method);
            if (declared == Origin.PLATFORM && PlatformValues.returnsDefault(method) && !call.getArguments().isEmpty()) {
                // `getProperty("k", "d")` gives the default when the property is missing; NullAway does not know that.
                return origin(call.getArguments().getLast()) == Origin.NONE ? Origin.NONE : Origin.HIDDEN;
            }
            if (declared == Origin.PLATFORM && returnsWrittenTypeArgument(call, method)) {
                // `List<String>.get` returns what went in, and a type argument without `?` holds no nulls.
                declared = Origin.NONE;
            }
            if (declared != Origin.NONE) {
                return declared;
            }
            // A fluent step gives the builder back, also where its self type is the `?` of `ManagedChannelBuilder<?>`.
            if (PlatformValues.fluent(method)) {
                return Origin.NONE;
            }
            // javac types the call with the type argument, `String` for `Box<String>.value()`, and with `T` inside generic code.
            if (openTypeVariable(typeOf(call))) {
                return Origin.OPEN;
            }
            if (shape(call).fromJava()) {
                return Origin.PLATFORM;
            }
            if (isOneOf(method, NULL_ARGUMENT_ALLOWED) && !call.getArguments().isEmpty()) {
                Origin given = origin(call.getArguments().getLast());
                if (given != Origin.NONE) {
                    return given;
                }
            }
            if (!shape(call).nullable()) {
                return Origin.NONE;
            }
            return nullAwaySees(call, method) ? Origin.DECLARED : Origin.HIDDEN;
        }

        private boolean returnsWrittenTypeArgument(MethodInvocationTree call, ExecutableElement method) {
            if (!(method.getReturnType() instanceof TypeVariable variable)
                    || !(method.getEnclosingElement() instanceof TypeElement owner)
                    || !(call.getMethodSelect() instanceof MemberSelectTree select) || isTypeName(select.getExpression())) {
                return false;
            }
            int position = owner.getTypeParameters().indexOf((TypeParameterElement) variable.asElement());
            DeclaredType seen = asSuper(typeOf(select.getExpression()), owner);
            // A JDK collection returns what went in; other Java classes may return null, as an unset field. A type
            // variable there, `Class<T>.cast`, gives what the variable gives: see Origin.OPEN. An unknown type has
            // an error of its own.
            return PlatformValues.isJdk(owner) && position >= 0 && seen != null && position < seen.getTypeArguments().size()
                    && (seen.getTypeArguments().get(position).getKind() == TypeKind.DECLARED
                    || seen.getTypeArguments().get(position).getKind() == TypeKind.TYPEVAR
                    || seen.getTypeArguments().get(position).getKind() == TypeKind.ERROR
                    || seen.getTypeArguments().get(position).getKind() == TypeKind.WILDCARD && holdsNoNull(select.getExpression()));
        }

        /** A trusted enumeration, also through a stable local holding it, whose elements are never null. */
        private boolean holdsNoNull(ExpressionTree value) {
            ExpressionTree e = unwrap(value);
            Element local = e instanceof IdentifierTree ? element(e) : null;
            if (local != null && local.getKind() == ElementKind.LOCAL_VARIABLE && !reassigned.contains(local)
                    && initializers.containsKey(local)) {
                e = unwrap(initializers.get(local));
            }
            return e instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && PlatformValues.neverNullElements(method);
        }

        /** NullAway infers the type arguments of a null-marked method from the types javac knows. */
        private boolean nullAwaySees(MethodInvocationTree call, ExecutableElement method) {
            if (!isNullMarked(method)) {
                return false;
            }
            Map<Element, Shape> bound = new HashMap<>();
            List<? extends ExpressionTree> args = call.getArguments();
            for (int i = 0; i < args.size(); i++) {
                TypeMirror type = typeOf(args.get(i));
                bind(parameterType(method, i, args.size()), shapeOf(type, Map.of()), type, bound);
            }
            return shapeOf(method.getReturnType(), bound).nullable();
        }

        /** What may be null in the type arguments of a value, and in the value itself where a type argument makes it so. */
        private Shape shape(ExpressionTree expression) {
            return known(knownShapes, expression, this::computeShape);
        }

        private Shape computeShape(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            Shape known = shapeOf(typeOf(e), Map.of());
            Element element = element(e);
            if (element instanceof VariableElement field && field.getKind() == ElementKind.FIELD
                    && field.asType() instanceof ArrayType && declarationPath(field) == null) {
                // Restore only negative evidence on ARRAY paths. A non-null root or a
                // callback/container child's permissions still need their existing proof.
                known = known.or(arrayNullableRequirements(ClassfileTypes.field(field, types)).nonNull());
            }
            if (e instanceof ConditionalExpressionTree c) {
                Shape left = inBranch(c.getCondition(), true, () -> shape(c.getTrueExpression()));
                Shape right = inBranch(c.getCondition(), false, () -> shape(c.getFalseExpression()));
                Shape projectedLeft = projectConditionalShape(left, typeOf(c.getTrueExpression()), typeOf(c), new HashSet<>());
                Shape projectedRight = projectConditionalShape(right, typeOf(c.getFalseExpression()), typeOf(c), new HashSet<>());
                if (projectedLeft == null || projectedRight == null) {
                    if (known.hasOwners()) {
                        projectionFailure(c, null);
                        return known;
                    }
                    return known.or(left).or(right);
                }
                projectionFailures.remove(new ProjectionKey(c, null));
                return known.or(projectedLeft).or(projectedRight);
            }
            if (e instanceof AssignmentTree assignment) {
                Shape given = shape(assignment.getExpression());
                Shape projected = projectConditionalShape(given, typeOf(assignment.getExpression()), typeOf(assignment), new HashSet<>());
                if (projected == null && known.hasOwners()) {
                    projectionFailure(assignment, null);
                    return known;
                }
                projectionFailures.remove(new ProjectionKey(assignment, null));
                return known.or(projected == null ? given : projected);
            }
            if (e instanceof NewClassTree newClass && element instanceof ExecutableElement constructor) {
                return known.or(newShape(newClass, constructor));
            }
            if (e instanceof MethodInvocationTree call && element instanceof ExecutableElement method) {
                return known.or(callShape(call, method));
            }
            if (e instanceof IdentifierTree) {
                // The nullness of a variable itself depends on where it is read, as `origin` knows.
                return shapes.containsKey(element) ? known.nonNull().or(shapes.get(element)) : known.nonNull();
            }
            if (e instanceof MemberSelectTree select && element instanceof VariableElement field && !isTypeName(select.getExpression())) {
                return known.or(declaredShape(field, field.asType(), receiverBindings(select.getExpression(), field)));
            }
            return known;
        }

        /** Align producer slots with the conditional's nominal layout before joining their qualifiers. */
        private Shape projectConditionalShape(Shape shape, TypeMirror actual, TypeMirror target, Set<Element> variables) {
            if (actual == null || target == null) { return null; }
            if (actual.getKind().isPrimitive() && !target.getKind().isPrimitive()) {
                actual = types.boxedClass((PrimitiveType) actual).asType();
            }
            if (actual.getKind() == TypeKind.NULL) { return new Shape(shape.nullable(), shape.fromJava(), List.of()); }
            if (target instanceof IntersectionType intersection) {
                if (shape == Shape.ANY) { return null; }
                Map<TypeElement, List<Shape>> owners = new HashMap<>();
                for (TypeMirror bound : intersection.getBounds()) {
                    if (!(bound instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement owner)) { return null; }
                    Shape projected = projectConditionalShape(shape, actual, bound, new HashSet<>(variables));
                    if (projected == null) { return null; }
                    owners.put(owner, projected.args());
                }
                return new Shape(shape.nullable(), shape.fromJava(), List.of(), owners);
            }
            if (actual == target || types.isSameType(actual, target)) { return shape; }
            // An open inference variable is not a concrete positional value shape.
            if (shape == Shape.ANY) { return null; }
            if (actual instanceof TypeVariable variable) {
                if (!variables.add(variable.asElement())) { return null; }
                actual = variable.getUpperBound();
            }
            if (target instanceof TypeVariable variable) {
                if (!variables.add(variable.asElement())) { return null; }
                target = variable.getUpperBound();
            }
            if (actual instanceof WildcardType wildcard) {
                actual = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
                if (actual == null) { actual = elements.getTypeElement("java.lang.Object").asType(); }
            }
            if (target instanceof WildcardType wildcard) {
                target = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
                if (target == null) { target = elements.getTypeElement("java.lang.Object").asType(); }
            }
            if (actual instanceof TypeVariable || target instanceof TypeVariable || target instanceof IntersectionType
                    || actual instanceof WildcardType || target instanceof WildcardType) {
                return projectConditionalShape(shape, actual, target, variables);
            }
            if (actual instanceof ArrayType array && target instanceof ArrayType wanted) {
                Shape part = projectConditionalShape(shape.arg(0), array.getComponentType(), wanted.getComponentType(), variables);
                return part == null ? null : new Shape(shape.nullable(), shape.fromJava(), List.of(part));
            }
            if (!(target instanceof DeclaredType wanted) || !(wanted.asElement() instanceof TypeElement owner)) {
                return actual.getKind().isPrimitive() && target.getKind().isPrimitive() ? shape : null;
            }
            if (actual instanceof ArrayType && wanted.getTypeArguments().isEmpty() && types.isAssignable(actual, target)) {
                return new Shape(shape.nullable(), shape.fromJava(), List.of());
            }
            DeclaredType viewed = asSuper(actual, owner);
            if (viewed == null) { return null; }
            List<? extends TypeMirror> from = shapeArguments(viewed);
            List<? extends TypeMirror> to = shapeArguments(wanted);
            if (from.size() != to.size()) { return null; }
            Shape aligned = shapeAs(shape, actual, owner);
            List<Shape> parts = new ArrayList<>();
            for (int i = 0; i < to.size(); i++) {
                Shape part = projectConditionalShape(aligned.arg(i), from.get(i), to.get(i), new HashSet<>(variables));
                if (part == null) { return null; }
                parts.add(part);
            }
            return new Shape(shape.nullable(), shape.fromJava(), parts);
        }

        /** The shape of a value with its own nullness as far as `?` goes. */
        private Shape valueShape(ExpressionTree expression) {
            Origin origin = origin(expression);
            Shape shape = shape(expression);
            boolean nullable = origin == Origin.HIDDEN || origin == Origin.UNANNOTATED || origin == Origin.ABSENT
                    || origin == Origin.DECLARED;
            if (origin == Origin.PLATFORM) { return shape.withRoot(false, true); }
            return nullable ? shape.withRoot(true, false) : shape.nonNull();
        }

        private Shape callShape(MethodInvocationTree call, ExecutableElement method) {
            ExpressionTree receiver = call.getMethodSelect() instanceof MemberSelectTree select
                    && !isTypeName(select.getExpression()) ? select.getExpression() : null;
            List<? extends ExpressionTree> args = call.getArguments();
            if (isRequireNonNull(method) && !args.isEmpty()) {
                return shape(args.getFirst()).nonNull();
            }
            if (method.getSimpleName().contentEquals("or") && isRuntime(method) && args.size() == 2
                    && typeOf(call) instanceof DeclaredType resultType && !resultType.getTypeArguments().isEmpty()
                    && resultType.asElement() instanceof TypeElement resultClass) {
                // A generated type witness chooses the common Java type, not the nullness of its elements.
                // Follow both alternatives as that type, including ArrayList<T> seen as List<T>.
                Shape left = shapeAs(shape(args.getFirst()), typeOf(args.getFirst()), resultClass).nonNull();
                ExpressionTree right = elvisFallback(call);
                if (right == null && !(unwrap(args.get(1)) instanceof LambdaExpressionTree)) {
                    right = args.get(1);
                }
                return right == null ? left : left.or(shapeAs(shape(right), typeOf(right), resultClass));
            }
            if (receiver != null && isStream(receiver) && method.getSimpleName().contentEquals("collect")
                    && args.size() == 1 && collectsElements(args.getFirst())) {
                return new Shape(false, List.of(shape(receiver).arg(0)));
            }
            Map<Element, Shape> fixed = new HashMap<>(receiver == null ? Map.of() : receiverBindings(receiver, method));
            List<? extends Tree> written = call.getTypeArguments();
            Map<Element, Shape> closed = writtenMethodBindings(call, method);
            if (!isRuntime(method) && closed.size() == method.getTypeParameters().size()) {
                fixed.putAll(closed);
            } else if (isRuntime(method)) {
                for (int i = 0; i < written.size() && i < method.getTypeParameters().size(); i++) {
                    fixed.put(method.getTypeParameters().get(i), shapeOf(written.get(i)));
                }
            }
            TypeMirror returned = method.getReturnType();
            // Callback input permissions keep their separate contract path, including nested callbacks.
            if (declarationPath(method) == null && !containsFunctionalType(returned)) {
                returned = ClassfileTypes.returned(method, types);
            }
            Shape result = declaredShape(method, returned, bindings(fixed, method, args, true));
            // Optional.map turns a null result into an empty Optional. A list it holds can still contain nulls.
            if (isJdkOfNullable(method)
                    || method.getSimpleName().contentEquals("map") && declaredIn(method, "java.util.Optional")
                    || receiver != null && filtersNulls(call, method)) {
                result = result.withArg(0, result.arg(0).nonNull());
            }
            // `Nulls.asGiven` lets a pipe's `map` give null; the elements are nullable only where its lambda gives null.
            if (method.getSimpleName().contentEquals("asGiven") && declaredIn(method, "axl.lang.Nulls") && args.size() == 1
                    && unwrap(args.getFirst()) instanceof LambdaExpressionTree lambda
                    && lambda.getBody() instanceof ExpressionTree body) {
                Shape given = lambdaResult(lambda, body);
                if (given != null) {
                    result = result.withArg(1, given);
                }
            }
            return result;
        }

        /**
         * The shape of the type of a member. In strict mode the type arguments that Java code without
         * annotations wrote are from Java; the JDK does not put nulls into the collections it returns.
         */
        private Shape declaredShape(Element member, TypeMirror type, Map<Element, Shape> bindings) {
            return strict && PlatformValues.isPlatform(member, trusted, elements) && !PlatformValues.isJdk(member)
                    ? shapeFromJava(type, bindings) : shapeOf(type, bindings);
        }

        /** `Collectors.toList()` and the like keep the elements of the stream. */
        private boolean collectsElements(ExpressionTree collector) {
            return unwrap(collector) instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && declaredIn(method, "java.util.stream.Collectors")
                    && Set.of("toList", "toSet", "toUnmodifiableList", "toUnmodifiableSet").contains(method.getSimpleName().toString());
        }

        /** `ArrayList<String?>()` says what its type arguments are; `ArrayList<>(xs)` takes them from the arguments. */
        private Shape newShape(NewClassTree newClass, ExecutableElement constructor) {
            if (newClass.getIdentifier() instanceof ParameterizedTypeTree generic && !generic.getTypeArguments().isEmpty()) {
                return shapeOf(generic).nonNull();
            }
            if (!(constructor.getEnclosingElement() instanceof TypeElement owner)) {
                return Shape.NONE;
            }
            return shapeOf(owner.asType(), bindings(Map.of(), constructor, newClass.getArguments(), true)).nonNull();
        }

        /** The type arguments of the receiver as those of the type that declares the member. */
        private Map<Element, Shape> receiverBindings(ExpressionTree receiver, Element member) {
            if (!(member.getEnclosingElement() instanceof TypeElement owner)) {
                return Map.of();
            }
            return typeBindings(owner, shapeAs(shape(receiver), typeOf(receiver), owner));
        }

        /**
         * The type variables of a call: the fixed ones come from the receiver or the written type
         * arguments, the others from the arguments. A lambda gives what it returns.
         */
        private void projectionFailure(ExpressionTree value, Element variable) {
            projectionFailure(value, variable, -1);
        }

        private void projectionFailure(ExpressionTree value, Element variable, int slot) {
            if (value != null) {
                projectionFailures.put(new ProjectionKey(value, variable, slot), new Report(PREFIX
                        + "cannot establish this intersection nullability layout; use a concrete compatible value",
                        position(value), value, unit));
            }
        }

        /** Contributions to one inferred variable must share a nominal layout before their shapes merge. */
        private final class BindingShapes extends HashMap<Element, Shape> {
            private final Map<Element, TypeMirror> layouts;
            private final Map<Element, TypeMirror> observed = new HashMap<>();
            private final Set<Element> aligned = new HashSet<>();
            private ExpressionTree source;
            private int sourceSlot = -1;

            BindingShapes(Map<Element, TypeMirror> layouts) { this.layouts = new HashMap<>(layouts); }

            void bind(TypeVariable variable, Shape value, TypeMirror actual) {
                Element key = variable.asElement();
                TypeMirror target = layouts.get(key);
                TypeMirror previousType = observed.get(key);
                if (target == null) {
                    target = previousType == null ? actual : previousType;
                    if (previousType != null && actual != null && !types.isSameType(previousType, actual)) {
                        if (types.isAssignable(previousType, actual)) { target = actual; }
                        else if (!types.isAssignable(actual, previousType)) { target = variable.getUpperBound(); }
                    }
                }
                boolean structured = value.hasOwners() || getOrDefault(key, Shape.NONE).hasOwners()
                        || target != null && shapeOf(declaredBound(target), Map.of()).hasOwners() || aligned.contains(key);
                if (structured && target != null && actual != null) {
                    Shape incoming = projectConditionalShape(value, actual, target, new HashSet<>());
                    Shape previous = get(key);
                    if (previous != null && previousType != null) {
                        previous = projectConditionalShape(previous, previousType, target, new HashSet<>());
                    }
                    if (incoming == null || containsKey(key) && previous == null) {
                        projectionFailure(source, key, sourceSlot);
                        return;
                    }
                    if (source != null) { projectionFailures.remove(new ProjectionKey(source, key, sourceSlot)); }
                    if (previous != null) { put(key, previous); }
                    value = incoming;
                    observed.put(key, target);
                    aligned.add(key);
                } else if (actual != null) { observed.putIfAbsent(key, actual); }
                merge(key, value, Shape::or);
            }
        }

        private Map<Element, TypeMirror> bindingLayouts(ExecutableElement method, List<? extends ExpressionTree> args) {
            Map<Element, TypeMirror> layouts = new HashMap<>();
            Set<Element> variables = new HashSet<>(method.getTypeParameters());
            if (method.getEnclosingElement() instanceof TypeElement owner) { variables.addAll(owner.getTypeParameters()); }
            TreePath path = args.isEmpty() ? getCurrentPath() : pathOf(args.getFirst());
            if (!args.isEmpty() && path != null) { path = path.getParentPath(); }
            while (path != null && path.getLeaf() instanceof ParenthesizedTree) { path = path.getParentPath(); }
            ExecutableType instantiated = null;
            if (path != null && path.getLeaf() instanceof MethodInvocationTree call && method.equals(element(call))) {
                inferredLayouts(method.getReturnType(), typeOf(call), variables, layouts);
                if (typeOf(call.getMethodSelect()) instanceof ExecutableType executable) { instantiated = executable; }
            } else if (path != null && path.getLeaf() instanceof NewClassTree call && method.equals(element(call))
                    && typeOf(call) instanceof DeclaredType created) {
                instantiated = (ExecutableType) types.asMemberOf(created, method);
            }
            if (instantiated != null) {
                for (int i = 0; i < method.getParameters().size() && i < instantiated.getParameterTypes().size(); i++) {
                    inferredLayouts(method.getParameters().get(i).asType(), instantiated.getParameterTypes().get(i), variables, layouts);
                }
            }
            layouts.entrySet().removeIf(e -> e.getValue() instanceof TypeVariable v && variables.contains(v.asElement())
                    && !shapeOf(declaredBound(v), Map.of()).hasOwners());
            List<Map<Element, TypeMirror>> arguments = new ArrayList<>();
            for (int i = 0; i < args.size(); i++) {
                TypeMirror parameter = elementParameterType(method, i, args);
                if (parameter == null) { continue; }
                Map<Element, TypeMirror> found = new HashMap<>();
                inferredLayouts(parameter, typeOf(args.get(i)), variables, found);
                arguments.add(found);
            }
            for (Map<Element, TypeMirror> found : arguments) {
                found.forEach((variable, layout) -> {
                    if (shapeOf(declaredBound(layout), Map.of()).hasOwners()) { layouts.putIfAbsent(variable, layout); }
                });
            }
            arguments.forEach(found -> found.forEach(layouts::putIfAbsent));
            return layouts;
        }

        private Map<Element, Shape> bindings(Map<Element, Shape> fixed, ExecutableElement method,
                                             List<? extends ExpressionTree> args, boolean withLambdas) {
            return bindings(fixed, method, args, withLambdas, false);
        }

        private Map<Element, Shape> bindings(Map<Element, Shape> fixed, ExecutableElement method,
                                             List<? extends ExpressionTree> args, boolean withLambdas, boolean keepNullableRoots) {
            BindingShapes bound = new BindingShapes(bindingLayouts(method, args));
            for (int i = 0; i < args.size() && !method.getParameters().isEmpty(); i++) {
                TypeMirror param = elementParameterType(method, i, args);
                // When inferring callback inputs, a nullable value passed to @Nullable T does not make T nullable.
                if (keepNullableRoots && !withLambdas && param instanceof TypeVariable) {
                    param = callbackParameter(method, i, param);
                }
                ExpressionTree arg = unwrap(args.get(i));
                bound.source = arg;
                if (arg instanceof LambdaExpressionTree lambda) {
                    if (withLambdas) { bindResult(method, param, lambda, bound); }
                } else if (arg instanceof MemberReferenceTree reference) {
                    if (withLambdas && element(reference) instanceof ExecutableElement referenced) {
                        ReferenceTypes view = referenceTypes(reference, referenced);
                        TypeMirror result = functionResult(param);
                        if (view != null && result != null) { bind(result, view.result(), view.layout(), bound); }
                    }
                } else {
                    boolean joined = withLambdas && arg instanceof ConditionalExpressionTree
                            && conditionalCallbackBindings(arg, param, functionResult(typeOf(arg)), method, bound);
                    if (!joined) { bind(param, valueShape(arg), typeOf(arg), bound); }
                }
            }
            // Java code says nothing about null: `<T> T f(T)` may return anything, but what goes into a
            // container comes out of it.
            for (TypeParameterElement variable : method.getTypeParameters()) {
                Shape shape = bound.get(variable);
                if (!keepNullableRoots && shape != null && shape.nullable() && !isRuntime(method) && !isTypeArgumentOf(method.getReturnType(), variable)) {
                    bound.put(variable, shape.nonNull());
                }
            }
            bound.putAll(fixed);
            return bound;
        }

        private record ConditionalCallbackResult(Shape value, Shape inferred) {}

        /** Join callback results only where fixed nested qualifiers agree or a fresh position can adapt. */
        private ConditionalCallbackResult joinCallbackResults(ExpressionTree value, ConditionalCallbackResult left,
                                                               ConditionalCallbackResult right, TypeMirror template) {
            // In Stream.flatMap each branch can produce its own Stream<? extends R>. Only the
            // elements are copied out. Their nested mutable arguments must still agree.
            Shape leftRequired = nullableRequirements(template, left.value());
            Shape rightRequired = nullableRequirements(template, right.value());
            if (leftRequired.losesQuestionMark(right.value().or(right.inferred()))
                    || rightRequired.losesQuestionMark(left.value().or(left.inferred()))
                    || leftRequired.losesJavaArgument(right.value().or(right.inferred()))
                    || rightRequired.losesJavaArgument(left.value().or(left.inferred()))) {
                report(value, Origin.HIDDEN, false, "the callbacks return values with incompatible nested nullability; "
                        + "keep compatible result types or construct an independent copy");
                return null;
            }
            return new ConditionalCallbackResult(left.value().or(right.value()), left.inferred().and(right.inferred()));
        }

        private ConditionalCallbackResult conditionalCallbackResult(ExpressionTree expression, TypeMirror layout, TypeMirror template) {
            ExpressionTree value = unwrap(expression);
            if (value instanceof ConditionalExpressionTree condition) {
                ConditionalCallbackResult left = conditionalCallbackResult(condition.getTrueExpression(), layout, template);
                ConditionalCallbackResult right = conditionalCallbackResult(condition.getFalseExpression(), layout, template);
                if (left == null || right == null) { return null; }
                return joinCallbackResults(value, left, right, template);
            }
            if (layout == null) { return null; }
            Shape given;
            Shape inferred;
            TypeMirror returned;
            if (value instanceof MemberReferenceTree reference && element(reference) instanceof ExecutableElement method) {
                ReferenceTypes view = referenceTypes(reference, method);
                if (view == null) { return null; }
                given = view.result();
                inferred = view.inferred();
                returned = view.layout();
            } else if (value instanceof LambdaExpressionTree lambda && blockResults.containsKey(lambda)) {
                BlockResults observations = blockResults.get(lambda);
                returned = observations.layout();
                ConditionalCallbackResult block = mappedBlock(observations, true);
                if (block == null) { return null; }
                given = block.value();
                inferred = block.inferred();
            } else if (value instanceof LambdaExpressionTree lambda && lambda.getBody() instanceof ExpressionTree body) {
                given = lambdaResult(lambda, body, true);
                if (given == null) { return null; }
                returned = declaredBound(typeOf(body));
                inferred = returned instanceof DeclaredType type && type.asElement() instanceof TypeElement owner
                        ? inferredParts(body, owner, 0) : Shape.NONE;
            } else if (typeOf(value) instanceof DeclaredType functional && functional.asElement() instanceof TypeElement iface
                    && functionalMethod(iface) != null) {
                returned = samResult(functional);
                if (returned == null) { return null; }
                given = shapeOf(((ExecutableType) types.asMemberOf((DeclaredType) iface.asType(), functionalMethod(iface))).getReturnType(),
                    typeBindings(iface, callbackValueShape(value)));
                inferred = Shape.NONE;
            } else { return null; }
            if (declaredBound(layout) instanceof IntersectionType) {
                Shape projected = projectConditionalShape(given, declaredBound(returned), layout, new HashSet<>());
                Shape parts = projectConditionalShape(inferred, declaredBound(returned), layout, new HashSet<>());
                if (projected == null) { projectionFailure(value, null); return null; }
                given = projected;
                inferred = parts == null ? Shape.NONE : parts;
            } else if (declaredBound(layout) instanceof DeclaredType target && target.asElement() instanceof TypeElement owner) {
                if (asSuper(declaredBound(returned), owner) == null) { return null; }
                Shape projected = shapeAs(given, declaredBound(returned), owner);
                given = projected.withRoot(given.nullable(), given.fromJava());
                inferred = shapeAs(inferred, declaredBound(returned), owner);
            }
            return new ConditionalCallbackResult(given, inferred);
        }

        private boolean conditionalCallbackBindings(ExpressionTree expression, TypeMirror parameter, TypeMirror layout,
                                                    ExecutableElement method, Map<Element, Shape> bindings) {
            TypeMirror result = functionResult(parameter);
            if (result == null) { return false; }
            boolean flatMap = declaredIn(method, "java.util.stream.Stream") && method.getSimpleName().contentEquals("flatMap");
            ConditionalCallbackResult joined = conditionalCallbackResult(expression, layout, flatMap ? result : null);
            if (joined == null) { return false; }
            // javac captures the mapper's result as a variable bounded by Stream<? extends R>.
            bind(result, joined.value(), flatMap ? declaredBound(layout) : layout, bindings);
            return true;
        }

        private void bindResult(ExecutableElement method, TypeMirror param, LambdaExpressionTree lambda, Map<Element, Shape> bound) {
            TypeMirror target = functionResult(param);
            if (target == null) {
                return;
            }
            // Elsewhere the lambda must not return null, which `checkLambdaResult` reports.
            boolean mayReturnNull = target instanceof TypeVariable variable && nullableBound(variable)
                    || inferredVariable(method, target);
            if (!(lambda.getBody() instanceof ExpressionTree body)) {
                ConditionalCallbackResult block = mappedBlock(blockResults.get(lambda), false);
                if (block != null) {
                    bind(target, mayReturnNull ? block.value() : block.value().nonNull(), functionResult(typeOf(lambda)), bound);
                }
                return;
            }
            Shape given = mayReturnNull ? valueShape(body) : shape(body).nonNull();
            // The value of `attempt` is what `X` gives, which in strict mode may be a value from Java.
            if (mayReturnNull && isRuntime(method) && (declaredIn(method, "axl.lang.Result") || declaredIn(method, "axl.lang.Attempts")) && origin(body) == Origin.PLATFORM) {
                given = given.withRoot(given.nullable(), true);
            }
            bind(target, given, typeOf(body), bound);
        }

        /** A list from one return must not gain permission to store null from a different return. */
        private ConditionalCallbackResult mappedBlock(BlockResults block, boolean infer) {
            // A tracked block that only throws has no fixed slots. The other arm still constrains the result.
            if (block == null || !infer && block.sources().isEmpty()) { return null; }
            Map<ExpressionTree, BlockValue> results = block.sources();
            Shape joined = results.values().stream().map(BlockValue::value).reduce(Shape.NONE, Shape::or);
            Shape required = nullableRequirements(block.target(), joined);
            Shape inferred = Shape.ANY;
            TypeMirror layout = declaredBound(block.layout());
            for (var entry : results.entrySet()) {
                ExpressionTree result = entry.getKey();
                Shape value = entry.getValue().value();
                if (isNullLiteral(result) || !infer && !value.lacksQuestionMark(required, true)) { continue; }
                Shape open = layout instanceof DeclaredType type && type.asElement() instanceof TypeElement owner
                        ? inferredParts(result, owner, 0).and(entry.getValue().allowed()) : Shape.NONE;
                if (value.lacksQuestionMark(required.fixedParts(open), true)) {
                    report(result, Origin.HIDDEN, false, "values inferred for one type parameter have incompatible nested nullability; "
                            + "keep the same nullability or construct an independent copy");
                }
                inferred = inferred.and(open);
            }
            // A return of null or a non-returning block contributes no fixed type arguments.
            if (infer && inferred == Shape.ANY) { inferred = fullyInferred(layout); }
            return new ConditionalCallbackResult(joined, inferred);
        }

        /** The type argument a functional interface type gives the result of its method: `? extends R` of `Function<T, ? extends R>`. */
        private TypeMirror functionResult(TypeMirror param) {
            // View Function.apply through Child<A, B> : Function<A, B> to resolve its result to Child.B.
            if (!(param instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement iface)
                    || !(samResult(iface.asType()) instanceof TypeVariable result)) { return null; }
            int position = iface.getTypeParameters().indexOf(result.asElement());
            return position >= 0 && position < declared.getTypeArguments().size() ? declared.getTypeArguments().get(position) : null;
        }

        /**
         * `R` of `Stream.map`: a type variable of a method of Java code without nullness annotations that the
         * method's result holds as a type argument. javac infers it without `?`, but a lambda may give null for it,
         * which then goes on in the type arguments of the result, as into `List<String?>`.
         */
        private boolean inferredVariable(ExecutableElement method, TypeMirror target) {
            TypeMirror inner = target instanceof WildcardType wildcard && wildcard.getExtendsBound() != null
                    ? wildcard.getExtendsBound() : target;
            return !isNullMarked(method) && inner instanceof TypeVariable variable
                    && variable.asElement() instanceof TypeParameterElement parameter
                    && parameter.getGenericElement().equals(method) && isTypeArgumentOf(method.getReturnType(), parameter);
        }

        /** Matches a parameter type against the shape of an argument of the given type. */
        private void bind(TypeMirror param, Shape arg, TypeMirror argType, Map<Element, Shape> bound) {
            if (param instanceof TypeVariable variable) {
                Shape value = nullableAnnotated(param) ? arg.nonNull() : arg;
                if (bound instanceof BindingShapes structured) { structured.bind(variable, value, argType); }
                else { bound.merge(variable.asElement(), value, Shape::or); }
            } else if (param instanceof WildcardType wildcard) {
                TypeMirror limit = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
                if (limit != null) {
                    bind(limit, arg, argType, bound);
                }
            } else if (param instanceof DeclaredType declared && declared.asElement() instanceof TypeElement type) {
                DeclaredType actual = asSuper(argType, type);
                Shape seen = shapeAs(arg, argType, type);
                List<? extends TypeMirror> params = shapeArguments(declared);
                List<? extends TypeMirror> parts = actual != null ? shapeArguments(actual) : List.of();
                for (int i = 0; i < params.size(); i++) {
                    TypeMirror actualArg = i < parts.size() ? parts.get(i) : null;
                    bind(params.get(i), seen.arg(i), actualArg, bound);
                }
            } else if (param instanceof ArrayType array && argType instanceof ArrayType actual) {
                bind(array.getComponentType(), arg.arg(0), actual.getComponentType(), bound);
            }
        }

        private Shape elementShape(ExpressionTree iterable) {
            if (typeOf(iterable) instanceof ArrayType) {
                return shape(iterable).arg(0);
            }
            return shapeAs(shape(iterable), typeOf(iterable), elements.getTypeElement("java.lang.Iterable")).arg(0);
        }

        /** `filter { it != null }` and `filter(Objects::nonNull)` leave only values that are not null. */
        private boolean filtersNulls(MethodInvocationTree call, ExecutableElement method) {
            if (!method.getSimpleName().contentEquals("filter") || call.getArguments().size() != 1) {
                return false;
            }
            if (unwrap(call.getArguments().getFirst()) instanceof MemberReferenceTree reference) {
                return element(reference) instanceof ExecutableElement predicate && isObjectsNonNull(predicate)
                        && predicate.getSimpleName().contentEquals("nonNull");
            }
            if (!(unwrap(call.getArguments().getFirst()) instanceof LambdaExpressionTree lambda)
                    || lambda.getParameters().size() != 1 || !(lambda.getBody() instanceof ExpressionTree body)) {
                return false;
            }
            Element param = trees.getElement(new TreePath(new TreePath(unitPath, lambda), lambda.getParameters().getFirst()));
            State before = new State(state);
            state.locals.put(param, Origin.DECLARED);
            narrow(body, true);
            boolean checked = state.locals.get(param) == Origin.NONE;
            state = before;
            return checked;
        }

        private boolean isStream(ExpressionTree e) {
            return erasedName(typeOf(e)).equals("java.util.stream.Stream");
        }

        /** Where a value that may be null came from. */
        private String describe(ExpressionTree expression) {
            ExpressionTree e = unwrap(expression);
            if (e instanceof MethodInvocationTree call && call.getArguments().size() == 1
                    && element(call) instanceof ExecutableElement method && method.getSimpleName().contentEquals("box")
                    && isRuntime(method)) {
                // `Nulls.box(x)` only gives `x` a boxed type.
                return describe(call.getArguments().getFirst());
            }
            if (thrownAttempt(e) != null && origin(thrownAttempt(e)) != Origin.NONE) {
                return describe(thrownAttempt(e));
            }
            Origin origin = origin(e);
            if (e.getKind() == Tree.Kind.NULL_LITERAL) {
                return "the value is `null`";
            }
            if (e instanceof IdentifierTree && recordParts.containsKey(element(e))) {
                RecordPart field = recordParts.get(element(e));
                String part = field.name();
                String name = "`" + part + "` may be null";
                if (origin == Origin.PLATFORM && !field.result()) {
                    return name + ": the record component comes from Java code without nullness annotations";
                }
                return origin == Origin.PLATFORM ? name + ": the " + (part.endsWith(".value()") ? "value" : "error")
                        + " of the `Result` comes from Java code without nullness annotations" : name;
            }
            if (e instanceof IdentifierTree identifier) {
                // `x$e1` holds the subject of `when (val x = ...)` and `x$1` a narrowed `x`.
                String plain = identifier.getName().toString().replaceAll("\\$e?\\d+$", "");
                String name = plain.isEmpty() ? "the subject of this `when` may be null" : "`" + plain + "` may be null";
                return switch (origin) {
                    case PLATFORM -> name + ": it holds a value from Java code without nullness annotations";
                    case UNANNOTATED -> writtenNullable(e) ? name : name + ": it holds a value from Java code without nullness annotations";
                    case HIDDEN -> givesDefault(initializers.get(element(e)))
                            ? name + ": it holds a default, the last argument of a call, which may be null"
                            : name + ": it holds a value of a type argument written with `?`";
                    case OPEN -> name + ": `" + openName(typeOf(e)) + "` stands for any type, nullable ones too";
                    case ABSENT -> name + ": it holds the result of a JDK method that returns null when there is no value";
                    default -> name;
                };
            }
            if (e instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && method.getSimpleName().contentEquals("map") && isRuntime(method)) {
                return "the value of `?.` may be null";
            }
            if (e instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && method.getSimpleName().contentEquals("or") && isRuntime(method)) {
                return origin == Origin.PLATFORM ? "the value of `?:` may be null, since its fallback comes from Java "
                        + "code without nullness annotations" : "the value of `?:` may be null, since its fallback may be null";
            }
            ExpressionTree tried = tried(e);
            if (tried != null) {
                // `r.value()` after `if (r is Err) { return }` becomes `Attempts.unwrap(r)`; `try r` unwraps a temporary.
                boolean value = ((MethodInvocationTree) e).getArguments().getFirst() == tried
                        && (tried instanceof IdentifierTree id && !id.getName().toString().startsWith("$")
                        || tried instanceof MemberSelectTree);
                String name = (value ? "`" + name(tried) + ".value()`" : triedName(tried)) + " may be null";
                return switch (origin) {
                    case PLATFORM -> name + ": the value of the `Result` comes from Java code without nullness annotations";
                    case HIDDEN -> name + ": the value type of the `Result` is written with `?`";
                    default -> name;
                };
            }
            if (e instanceof ConditionalExpressionTree c) {
                // `if (useEnv) System.getenv("HOME") else "none"`: the branch that may be null.
                boolean first = inBranch(c.getCondition(), true, () -> origin(c.getTrueExpression())) != Origin.NONE;
                return first ? inBranch(c.getCondition(), true, () -> describe(c.getTrueExpression()))
                        : inBranch(c.getCondition(), false, () -> describe(c.getFalseExpression()));
            }
            if (e instanceof MethodInvocationTree || e instanceof MemberSelectTree) {
                Element element = element(e);
                String name = element != null && element.getKind() == ElementKind.FIELD ? "the value of `" + name(e) + "`"
                        : element instanceof ExecutableElement method && isRecordAccessor(method)
                        ? "the value of `" + element.getSimpleName() + "`"
                        : interfaceValue(e, element) || element != null && isAxolotlCode(element) && interfaceMember(e, element)
                        ? "the value `" + element.getSimpleName() + "` of the interface"
                        : "the result of `" + name(e) + "`";
                if (origin == Origin.HIDDEN && givesDefault(e)) {
                    return name + " may be null: it gives its default, the last argument, which may be null";
                }
                return switch (origin) {
                    case PLATFORM -> name + " comes from Java code without nullness annotations and may be null";
                    case HIDDEN -> name + " may be null: its type is a type argument written with `?`";
                    case OPEN -> name + " may be null: its type `" + openName(typeOf(e)) + "` stands for any type, nullable ones too";
                    case ABSENT -> name + " may be null: " + (element != null && isThrowable(element.getEnclosingElement())
                            ? "an exception made without one has none" : "the JDK method returns null when there is no value");
                    default -> name + " may be null";
                };
            }
            return "the value may be null";
        }

        /** `getProperty("k", d)` and protobuf's `getTagsOrDefault("k", d)`, which give their last argument for a missing value. */
        private boolean givesDefault(ExpressionTree e) {
            return e instanceof MethodInvocationTree && element(e) instanceof ExecutableElement method
                    && (PlatformValues.returnsDefault(method) || PlatformValues.protobufMapDefault(method));
        }

        /** `getMessage` and `getCause`, which give null for `RuntimeException()`. */
        private boolean isThrowable(Element type) {
            TypeElement throwable = elements.getTypeElement("java.lang.Throwable");
            return type instanceof TypeElement t && throwable != null && types.isSubtype(t.asType(), throwable.asType());
        }

        /** `x.label` of an interface `val`, which Java reads as `x.label()`. */
        private static boolean interfaceMember(ExpressionTree e, Element element) {
            return e instanceof MethodInvocationTree call && call.getArguments().isEmpty()
                    && element.getModifiers().contains(javax.lang.model.element.Modifier.ABSTRACT)
                    && element.getEnclosingElement().getKind() == ElementKind.INTERFACE;
        }

        /** `label` read by a method of the interface that declares it: Java's `label()`, which each implementation gives. */
        private static boolean interfaceValue(ExpressionTree e, Element element) {
            return e instanceof MethodInvocationTree call && call.getArguments().isEmpty()
                    && call.getMethodSelect() instanceof IdentifierTree && element != null
                    && element.getModifiers().contains(javax.lang.model.element.Modifier.ABSTRACT)
                    && element.getEnclosingElement().getKind() == ElementKind.INTERFACE;
        }

        /**
         * A local or parameter written with `?`: it may be null because of its type, whatever value it holds, and
         * NullAway would say so if it did not take a value from Java code without nullness annotations as not null.
         */
        private boolean writtenNullable(ExpressionTree e) {
            Element element = element(e);
            return e instanceof IdentifierTree && element != null
                    && (nullableLocals.contains(element) || PlatformValues.isNullable(element, element.asType()));
        }

        /** Reports a value that may be null where a use needs one that is not; see `report`. */
        private boolean reportValue(Tree at, ExpressionTree value, boolean nullAwayChecks, String problem) {
            return reportValue(at, value, nullAwayChecks, problem, FIX);
        }

        private boolean reportValue(Tree at, ExpressionTree value, boolean nullAwayChecks, String problem, String fix) {
            Origin origin = origin(value);
            boolean checked = nullAwayChecks && !switchedBoxes.contains(narrowable(value));
            if (checked && origin == Origin.DECLARED && mayChange(value)) {
                String changing = !checkedForNull(value) ? (fix.equals(FIX) ? UNCHECKED_FIX : fix)
                        : reassigned.contains(element(receiver(value))) ? REASSIGNED_FIX : CHANGING_FIX;
                return report(at, origin, false, describe(value) + problem + "; " + changing);
            }
            String how = origin == Origin.OPEN && fix.equals(FIX) && !captured(typeOf(value))
                    ? fix + ", or `" + typeOf(value) + " : Object` on the declaration to rule null out" : fix;
            return report(at, origin, checked, describe(value) + problem + "; " + how);
        }

        /**
         * Whether a condition around the tree being checked, or an `if` before it in a block around it, compares
         * the value with null: only then is it worth saying that the check does not narrow it.
         */
        private boolean checkedForNull(ExpressionTree value) {
            String text = unwrap(value).toString();
            Tree child = null;
            for (TreePath path = getCurrentPath(); path != null && !(path.getLeaf() instanceof MethodTree);
                    child = path.getLeaf(), path = path.getParentPath()) {
                Tree condition = switch (path.getLeaf()) {
                    case IfTree statement -> statement.getCondition();
                    case ConditionalExpressionTree conditional -> conditional.getCondition();
                    case WhileLoopTree loop -> loop.getCondition();
                    case BinaryTree binary when binary.getKind() == Tree.Kind.CONDITIONAL_AND
                            || binary.getKind() == Tree.Kind.CONDITIONAL_OR -> binary.getLeftOperand();
                    default -> null;
                };
                if (condition != null && comparesWithNull(condition, text)) {
                    return true;
                }
                if (path.getLeaf() instanceof BlockTree block) {
                    for (StatementTree statement : block.getStatements()) {
                        if (statement == child) {
                            break;
                        }
                        if (statement instanceof IfTree check && comparesWithNull(check.getCondition(), text)) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        private static boolean comparesWithNull(Tree condition, String text) {
            Boolean found = new TreeScanner<Boolean, Void>() {
                @Override
                public Boolean visitBinary(BinaryTree binary, Void unused) {
                    boolean comparison = binary.getKind() == Tree.Kind.EQUAL_TO || binary.getKind() == Tree.Kind.NOT_EQUAL_TO;
                    if (comparison && (isNullWith(binary.getLeftOperand(), binary.getRightOperand(), text)
                            || isNullWith(binary.getRightOperand(), binary.getLeftOperand(), text))) {
                        return true;
                    }
                    return super.visitBinary(binary, unused);
                }

                @Override
                public Boolean reduce(Boolean a, Boolean b) {
                    return Boolean.TRUE.equals(a) || Boolean.TRUE.equals(b);
                }
            }.scan(condition, null);
            return Boolean.TRUE.equals(found);
        }

        private static boolean isNullWith(ExpressionTree literal, ExpressionTree other, String text) {
            return literal.getKind() == Tree.Kind.NULL_LITERAL && unwrap(other).toString().equals(text);
        }

        /** Reports unless NullAway reports the same problem; returns whether anything is wrong. */
        private boolean report(Tree tree, Origin origin, boolean nullAwayChecks, String message) {
            if (origin == Origin.NONE || nullAwayChecks && origin == Origin.DECLARED) {
                return false;
            }
            if (reporting) {
                String prefix = origin == Origin.PLATFORM ? STRICT_PREFIX : PREFIX;
                String unknown = origin == Origin.HIDDEN && tree instanceof ExpressionTree e ? triedUnknownType(e) : null;
                Tree at = position(tree);
                // One error for a value: `TreeMap<String, Int>.put` both rejects a null key and takes a type argument
                // without `?`, and the first says what to do.
                if (reports.stream().noneMatch(r -> r.tree() == at && r.unit() == unit)) {
                    // A dereference is reported at `a.b`, about `a`.
                    Tree value = tree instanceof MemberSelectTree select ? select.getExpression() : tree;
                    Element source = origin == Origin.PLATFORM && value instanceof ExpressionTree e ? javaSource(e, 0) : null;
                    String parameter = source != null && javaParameters.contains(source) ? source.getSimpleName() + ": "
                            + typeName(source.asType()) : null;
                    reports.add(new Report(prefix + (unknown != null ? unknown : message), at, tree, unit,
                            source == null ? null : javaPackage(source), parameter));
                }
            }
            return true;
        }

        /**
         * The member of Java code without nullness annotations that a value from Java comes from, or the lambda parameter
         * such code passes it to; null when it is not known.
         */
        private Element javaSource(ExpressionTree value, int depth) {
            ExpressionTree e = unwrap(value);
            Element element = element(e);
            if (depth > 8 || element == null) {
                return null;
            }
            if (thrownAttempt(e) != null) {
                return javaSource(thrownAttempt(e), depth + 1);
            }
            if (tried(e) != null) {
                return javaSource(tried(e), depth + 1);
            }
            if (e instanceof IdentifierTree && javaParameters.contains(element)) {
                return element;
            }
            if (e instanceof IdentifierTree && initializers.containsKey(element)) {
                return javaSource(initializers.get(element), depth + 1);
            }
            return (e instanceof MethodInvocationTree || e instanceof MemberSelectTree || e instanceof MemberReferenceTree)
                    && (element.getKind() == ElementKind.METHOD || element.getKind() == ElementKind.FIELD) && !isRuntime(element)
                    ? element : null;
        }

        /**
         * The package of a member, or of the type of a lambda parameter; null for the JDK's `java` packages and those that
         * JavaNullness describes, whose untrusted members do return null.
         */
        private String javaPackage(Element source) {
            Element owner = javaParameters.contains(source) ? types.asElement(source.asType()) : source;
            String name = owner == null ? "" : elements.getPackageOf(owner).getQualifiedName().toString();
            return name.isEmpty() || name.startsWith("java.") || JavaNullness.described(name) ? null : name;
        }

        /**
         * The `Result` that `try` was applied to: `try r` becomes `Attempts.unwrap($t1)` after
         * `final var $t1 = r`, and `Attempts.propagate($t1)` passes its error on. Null for anything else.
         */
        private ExpressionTree tried(ExpressionTree e) {
            if (!(unwrap(e) instanceof MethodInvocationTree call) || call.getArguments().size() != 1
                    || !(element(call) instanceof ExecutableElement method) || !isRuntime(method)
                    || !method.getSimpleName().contentEquals("unwrap") && !method.getSimpleName().contentEquals("mappedValue")
                    && !method.getSimpleName().contentEquals("propagate")) {
                return null;
            }
            ExpressionTree result = unwrap(call.getArguments().getFirst());
            Element temporary = result instanceof IdentifierTree id && id.getName().toString().startsWith("$") ? element(result) : null;
            return temporary != null && initializers.containsKey(temporary) ? unwrap(initializers.get(temporary)) : result;
        }

        /** `try r` for a named `Result`, `try f()` for one a call gives, or the `try` of an `attempt`. */
        private String triedName(ExpressionTree result) {
            if (result instanceof IdentifierTree || result instanceof MemberSelectTree) {
                return "`try " + name(result) + "`";
            }
            return isAttempt(result) ? "the `try` of this `attempt`" : "`try " + name(result) + "`";
        }

        private boolean isAttempt(ExpressionTree e) {
            return e instanceof MethodInvocationTree call && element(call) instanceof ExecutableElement method
                    && method.getSimpleName().contentEquals("attempt") && isRuntime(method);
        }

        /**
         * `try` on a `Result` whose value type javac could not name, as from `Constructor<*>.newInstance`:
         * the message says where the type was lost and how to write it, instead of talking about `?`.
         */
        private String triedUnknownType(ExpressionTree e) {
            ExpressionTree result = tried(e);
            // The mapper has its own diagnostic, even if its Result has a wildcard value.
            if (result == null || element(e).getSimpleName().contentEquals("mappedValue")
                    || !(typeOf(result) instanceof DeclaredType type) || type.getTypeArguments().isEmpty()
                    || !unknownType(type.getTypeArguments().getFirst())) {
                return null;
            }
            ExpressionTree source = result instanceof IdentifierTree id && element(id) != null
                    ? initializers.getOrDefault(element(id), result) : result;
            ExpressionTree body = isAttempt(source) && ((MethodInvocationTree) source).getArguments().getFirst() instanceof LambdaExpressionTree lambda
                    && lambda.getBody() instanceof ExpressionTree value ? unwrap(value) : null;
            String reason = "the `Result` holds a value of unknown type";
            if (body instanceof MethodInvocationTree call && call.getMethodSelect() instanceof MemberSelectTree select
                    && !isTypeName(select.getExpression())) {
                reason = "`" + select.getIdentifier() + "` on a `" + typeName(typeOf(select.getExpression())).replace("?", "*")
                        + "` gives an unknown type";
            } else if (body != null) {
                reason = "`" + name(body) + "` gives an unknown type";
            }
            String written = writtenType(type);
            String fix = result instanceof IdentifierTree id && initializers.containsKey(element(id))
                    ? "write the type: `val " + id.getName() + ": " + written + " = ...`"
                    : "write the type of the `Result`, as in `val r: " + written + " = ...`";
            return triedName(result) + " may be null: " + reason + "; " + fix;
        }

        /** The type as Axolotl would write it, with `Object` for a type argument javac could not name. */
        private static String writtenType(DeclaredType type) {
            List<String> args = new ArrayList<>();
            for (TypeMirror arg : type.getTypeArguments()) {
                TypeMirror bound = arg instanceof WildcardType wildcard ? wildcard.getExtendsBound()
                        : arg instanceof TypeVariable variable && unknownType(variable) ? variable.getUpperBound() : null;
                args.add(unknownType(arg) ? (bound == null || bound.toString().equals("java.lang.Object") ? "Object" : typeName(bound))
                        : typeName(arg));
            }
            return type.asElement().getSimpleName() + (args.isEmpty() ? "" : "<" + String.join(", ", args) + ">");
        }

        /** A wildcard, or the type variable javac makes of one, which it names `capture#1 of ?`. */
        private static boolean unknownType(TypeMirror type) {
            return type != null && (type.getKind() == TypeKind.WILDCARD
                    || type.getKind() == TypeKind.TYPEVAR && type.toString().startsWith("capture#"));
        }

        /**
         * Where the .axl column can be found: javac places a call at its parenthesis, and `a?.b` and
         * `a ?: b` become calls of Nulls named nowhere in the .axl line, so they are placed at `a`, and
         * so is `a!!`, which becomes `Objects.requireNonNull(a)`.
         */
        private Tree position(Tree tree) {
            Tree at = tree instanceof ExpressionTree e ? unwrap(e) : tree;
            while (at instanceof MethodInvocationTree call && !call.getArguments().isEmpty() && expandsOperator(call)) {
                at = unwrap(call.getArguments().getFirst());
            }
            return at instanceof MethodInvocationTree call ? call.getMethodSelect() : at;
        }

        private boolean expandsOperator(MethodInvocationTree call) {
            return call.getMethodSelect() instanceof MemberSelectTree select
                    && select.getExpression() instanceof IdentifierTree owner && owner.getName().contentEquals("Nulls")
                    || element(call) instanceof ExecutableElement method && isRequireNonNull(method);
        }

        /** `var x = ...`: javac keeps the declared type tree, so look at the source. */
        private boolean isVar(VariableTree variable) {
            if (variable.getType() == null) {
                return true;
            }
            long start = trees.getSourcePositions().getStartPosition(unit, variable.getType());
            return start < 0 || source.startsWith("var", (int) start);
        }

        private boolean isString(ExpressionTree e) {
            return erasedName(typeOf(e)).equals("java.lang.String");
        }

        private boolean isPrimitive(ExpressionTree e) {
            TypeMirror type = typeOf(e);
            return type != null && type.getKind().isPrimitive();
        }

        private boolean isTypeName(ExpressionTree e) {
            Element element = element(e);
            return element != null && (element.getKind().isClass() || element.getKind().isInterface()
                    || element.getKind() == ElementKind.PACKAGE);
        }

        private TypeMirror typeOf(ExpressionTree expression) {
            return trees.getTypeMirror(new TreePath(unitPath, expression));
        }

        private Element element(ExpressionTree expression) {
            return trees.getElement(new TreePath(unitPath, unwrap(expression)));
        }

        private String name(ExpressionTree e) {
            if (e instanceof MethodInvocationTree call) {
                ExpressionTree select = call.getMethodSelect();
                String method = select instanceof MemberSelectTree m ? m.getIdentifier().toString() : select.toString();
                // `getString("title")` tells apart the calls of a line such as `Book(rs.getString("title"), rs.getString("isbn"))`.
                boolean literals = !call.getArguments().isEmpty() && call.getArguments().stream()
                        .allMatch(a -> a instanceof LiteralTree literal && literal.getKind() != Tree.Kind.NULL_LITERAL);
                return method + (literals ? call.getArguments().stream().map(Object::toString)
                        .collect(Collectors.joining(", ", "(", ")")) : "()");
            }
            if (e instanceof MemberSelectTree select) {
                return select.getIdentifier().toString();
            }
            return e.toString();
        }
    }

    /** The single abstract method of a functional interface. */
    private ExecutableElement functionalMethod(TypeElement iface) {
        for (ExecutableElement method : ElementFilter.methodsIn(elements.getAllMembers(iface))) {
            if (method.getModifiers().contains(Modifier.ABSTRACT) && !isObjectMethod(method)) {
                return method;
            }
        }
        return null;
    }

    /** `?`, which a raw type fits. */
    static boolean anything(TypeMirror type) {
        return type instanceof WildcardType wildcard && wildcard.getExtendsBound() == null && wildcard.getSuperBound() == null;
    }

    private static boolean isObjectMethod(ExecutableElement method) {
        String name = method.getSimpleName().toString();
        int params = method.getParameters().size();
        return name.equals("equals") && params == 1 || (name.equals("hashCode") || name.equals("toString")) && params == 0;
    }

    /**
     * The type of the parameter an argument goes to; the extra arguments of varargs go to its elements.
     * Null when the method has no parameter for the argument: javac resolves a call it has already
     * reported, such as `Runnable({ -> ... })`, to a constructor without parameters.
     */
    private static TypeMirror parameterType(ExecutableElement method, int index, int argCount) {
        List<? extends VariableElement> params = method.getParameters();
        if (params.isEmpty() || index >= params.size() && !method.isVarArgs()) {
            return null;
        }
        TypeMirror type = params.get(Math.min(index, params.size() - 1)).asType();
        if (method.isVarArgs() && index >= params.size() - 1 && argCount != params.size() && type instanceof ArrayType array) {
            return array.getComponentType();
        }
        return type;
    }

    /** `List<T>` but not `T` or `List<List<T>>`. */
    private static boolean isTypeArgumentOf(TypeMirror type, TypeParameterElement variable) {
        if (!(type instanceof DeclaredType declared)) {
            return false;
        }
        for (TypeMirror arg : declared.getTypeArguments()) {
            TypeMirror inner = arg instanceof WildcardType wildcard && wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : arg;
            if (inner instanceof TypeVariable v && v.asElement().equals(variable)) {
                return true;
            }
        }
        return false;
    }

    private DeclaredType asSuper(TypeMirror type, TypeElement target) {
        return asSuper(types, type, target);
    }

    /** The supertype of the type that the target class declares, with its type arguments, or null. */
    static DeclaredType asSuper(Types types, TypeMirror type, TypeElement target) {
        if (type instanceof IntersectionType intersection) {
            for (TypeMirror bound : intersection.getBounds()) {
                DeclaredType found = asSuper(types, bound, target);
                if (found != null) { return found; }
            }
            return null;
        }
        if (!(type instanceof DeclaredType declared)) {
            return null;
        }
        if (declared.asElement().equals(target)) {
            return declared;
        }
        for (TypeMirror parent : types.directSupertypes(type)) {
            DeclaredType found = asSuper(types, parent, target);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private enum SupertypeView {
        JAVAC,         // First path through the raw declarations, for comparison with what NullAway sees.
        DECLARED,      // Include type annotations restored from each class file.
        MAPPED_VALUE   // Also check the provenance of type arguments introduced by a widening store.
    }

    /**
     * The shape of a value of the type seen as its supertype that the target class declares. The supertypes are read from the
     * declarations, not from {@code Types.directSupertypes}, which leaves out the `?` of a type argument written in an
     * {@code extends} clause, as in {@code class V : SimpleTypeVisitor8<String, Void?>()}.
     */
    private Shape shapeAs(Shape shape, TypeMirror type, TypeElement target) {
        return shapeAs(shape, type, target, SupertypeView.DECLARED);
    }

    private Shape shapeAs(Shape shape, TypeMirror type, TypeElement target, SupertypeView view) {
        if (type instanceof IntersectionType intersection) {
            Shape found = null;
            for (TypeMirror bound : intersection.getBounds()) {
                if (!(bound instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement owner)
                        || asSuper(bound, target) == null) { continue; }
                Shape own = shape.owners().containsKey(owner) ? shape.view(owner) : shapeOf(bound, Map.of());
                Shape projected = shapeAs(own, bound, target, view);
                found = found == null ? projected : found.or(projected);
            }
            return found == null ? Shape.NONE : found.withRoot(shape.nullable(), shape.fromJava());
        }
        if (!(type instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement element)) {
            return Shape.NONE;
        }
        Shape found = shapeUp(element, typeBindings(element, shape), target, new HashSet<>(), view);
        return found == null ? Shape.NONE : found.withRoot(shape.nullable(), false);
    }

    /** The type arguments of the target as the element declares them, with the shapes of its type variables; null if it is no supertype. */
    private Shape shapeUp(TypeElement element, Map<Element, Shape> bindings, TypeElement target, Set<Element> visited, SupertypeView view) {
        if (element.equals(target)) {
            return new Shape(false, shapeParameters(element).stream().map(v -> bindings.getOrDefault(v, Shape.NONE)).toList());
        }
        if (!visited.add(element)) {
            return null;
        }
        boolean restored = view != SupertypeView.JAVAC;
        List<? extends TypeMirror> parents;
        if (restored) {
            parents = ClassfileTypes.declarationSupertypes(element, types);
        } else {
            List<TypeMirror> raw = new ArrayList<>(element.getInterfaces());
            raw.addFirst(element.getSuperclass());
            parents = raw;
        }
        boolean unmarked = view == SupertypeView.MAPPED_VALUE && strict && !PlatformValues.isJdk(element)
                && !PlatformValues.trustedType(element, trusted, elements);
        Shape found = null;
        for (TypeMirror parent : parents) {
            if (!(parent instanceof DeclaredType declaredParent) || !(declaredParent.asElement() instanceof TypeElement above)) {
                continue;
            }
            Map<Element, Shape> next = new HashMap<>();
            List<? extends TypeParameterElement> aboveParams = shapeParameters(above);
            List<? extends TypeMirror> given = shapeArguments(declaredParent);
            for (int i = 0; i < aboveParams.size() && i < given.size(); i++) {
                TypeMirror argument = given.get(i);
                // An unmarked subclass can introduce a concrete type with no contract, as in
                // Names extends ArrayList<String>. A forwarded T keeps the caller's own contract.
                Shape part = unmarked ? shapeFromJava(argument, bindings) : shapeOf(argument, bindings);
                if (unmarked && !standsForVariable(argument) && !nonNullAnnotated(argument)) {
                    part = part.withRoot(part.nullable(), true);
                }
                next.put(aboveParams.get(i), part);
            }
            Shape branch = shapeUp(above, next, target, restored ? new HashSet<>(visited) : visited, view);
            if (branch != null) {
                if (!restored) { return branch; }
                found = found == null ? branch : found.or(branch);
            }
        }
        return found;
    }

    /**
     * An inner class can use its enclosing class's type variables in a supertype.
     * Keep its own slots first, then the enclosing slots, from the inside out.
     */
    private static List<? extends TypeMirror> shapeArguments(DeclaredType type) {
        if (!(type.getEnclosingType() instanceof DeclaredType outer)) { return type.getTypeArguments(); }
        List<TypeMirror> parts = new ArrayList<>(type.getTypeArguments());
        parts.addAll(shapeArguments(outer));
        return parts;
    }

    private static List<? extends TypeParameterElement> shapeParameters(TypeElement type) {
        if (!(type.asType() instanceof DeclaredType declared)
                || !(declared.getEnclosingType() instanceof DeclaredType outer)) { return type.getTypeParameters(); }
        List<TypeParameterElement> parts = new ArrayList<>(type.getTypeParameters());
        parts.addAll(shapeParameters((TypeElement) outer.asElement()));
        return parts;
    }

    private static Map<Element, Shape> typeBindings(TypeElement type, Shape shape) {
        Map<Element, Shape> bindings = new HashMap<>();
        List<? extends TypeParameterElement> params = shapeParameters(type);
        for (int i = 0; i < params.size(); i++) {
            bindings.put(params.get(i), shape.arg(i));
        }
        return bindings;
    }

    /** The shape of a type, with the given shapes for its type variables. */
    private static Shape shapeOf(TypeMirror type, Map<Element, Shape> bindings) {
        if (type instanceof IntersectionType intersection) {
            Map<TypeElement, List<Shape>> owners = new HashMap<>();
            for (TypeMirror bound : intersection.getBounds()) {
                if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                    owners.put(owner, shapeOf(bound, bindings).args());
                }
            }
            return new Shape(nullableAnnotated(type), false, List.of(), owners);
        }
        if (type instanceof TypeVariable variable) {
            Shape bound = bindings.getOrDefault(variable.asElement(), Shape.NONE);
            // JSpecify's `@NonNull T` is `T` without null, also where `T` stands for a type with `?`.
            return nullableAnnotated(type) ? bound.withRoot(true, false) : nonNullAnnotated(type) ? bound.nonNull() : bound;
        }
        if (type instanceof WildcardType wildcard) {
            TypeMirror limit = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
            Shape inner = limit == null ? Shape.NONE : shapeOf(limit, bindings);
            return nullableAnnotated(type) ? inner.withRoot(true, false) : inner;
        }
        List<Shape> args = new ArrayList<>();
        if (type instanceof DeclaredType declared) {
            shapeArguments(declared).forEach(a -> args.add(shapeOf(a, bindings)));
        } else if (type instanceof ArrayType array) {
            args.add(shapeOf(array.getComponentType(), bindings));
        }
        return new Shape(nullableAnnotated(type), args);
    }

    /** Explicit nullable array levels and leaf roots, without entering generic or callback children. */
    private static Shape arrayNullableRequirements(TypeMirror type) {
        if (type instanceof ArrayType array) {
            return new Shape(nullableAnnotated(type), List.of(arrayNullableRequirements(array.getComponentType())));
        }
        return new Shape(!type.getKind().isPrimitive() && nullableAnnotated(type), List.of());
    }

    /** Nullable upper wildcard bounds permit, rather than require, a nullable argument. */
    private static Shape nullableRequirements(TypeMirror type, Shape shape) {
        if (type instanceof IntersectionType intersection) {
            Map<TypeElement, List<Shape>> owners = new HashMap<>();
            for (TypeMirror bound : intersection.getBounds()) {
                if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                    owners.put(owner, nullableRequirements(bound, shape.view(owner)).args());
                }
            }
            return new Shape(shape.nullable(), shape.fromJava(), List.of(), owners);
        }
        if (type instanceof WildcardType wildcard) {
            if (wildcard.getSuperBound() != null) {
                return nullableRequirements(wildcard.getSuperBound(), shape);
            }
            return wildcard.getExtendsBound() == null ? Shape.NONE
                    : nullableRequirements(wildcard.getExtendsBound(), shape).nonNull();
        }
        if (type instanceof DeclaredType declared) {
            List<? extends TypeMirror> arguments = shapeArguments(declared);
            for (int i = 0; i < arguments.size(); i++) {
                shape = shape.withArg(i, nullableRequirements(arguments.get(i), shape.arg(i)));
            }
        } else if (type instanceof ArrayType array) {
            shape = shape.withArg(0, nullableRequirements(array.getComponentType(), shape.arg(0)));
        }
        return shape;
    }

    /** Lower wildcards permit a nullable supertype root without changing callback input inference. */
    private static Shape lowerWildcardValues(TypeMirror type, Shape shape) {
        if (type instanceof IntersectionType intersection) {
            Map<TypeElement, List<Shape>> owners = new HashMap<>();
            for (TypeMirror bound : intersection.getBounds()) {
                if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                    owners.put(owner, lowerWildcardValues(bound, shape.view(owner)).args());
                }
            }
            return new Shape(shape.nullable(), shape.fromJava(), List.of(), owners);
        }
        if (type instanceof WildcardType wildcard) {
            if (wildcard.getSuperBound() != null) {
                Shape bound = lowerWildcardValues(wildcard.getSuperBound(), shape);
                return bound.withRoot(true, bound.fromJava());
            }
            return wildcard.getExtendsBound() == null ? shape
                    : lowerWildcardValues(wildcard.getExtendsBound(), shape);
        }
        if (type instanceof DeclaredType declared) {
            List<? extends TypeMirror> arguments = shapeArguments(declared);
            for (int i = 0; i < arguments.size(); i++) {
                shape = shape.withArg(i, lowerWildcardValues(arguments.get(i), shape.arg(i)));
            }
        }
        return shape;
    }

    /** The shape with `?` for the type arguments of the type that are a wildcard without a bound, as `Matcher<?>` has. */
    private static Shape openWildcards(TypeMirror type, Shape shape) {
        if (type instanceof IntersectionType intersection) {
            Map<TypeElement, List<Shape>> owners = new HashMap<>();
            for (TypeMirror bound : intersection.getBounds()) {
                if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                    owners.put(owner, openWildcards(bound, shape.view(owner)).args());
                }
            }
            return new Shape(shape.nullable(), shape.fromJava(), List.of(), owners);
        }
        if (!(type instanceof DeclaredType declared)) {
            return shape;
        }
        Shape open = shape;
        List<? extends TypeMirror> arguments = shapeArguments(declared);
        for (int i = 0; i < arguments.size(); i++) {
            TypeMirror argument = arguments.get(i);
            open = argument instanceof WildcardType wildcard && wildcard.getExtendsBound() == null && wildcard.getSuperBound() == null
                    ? open.withArg(i, Shape.ANY) : open.withArg(i, openWildcards(argument, open.arg(i)));
        }
        return open;
    }

    /**
     * The shape of a type that Java code without nullness annotations wrote: its type arguments are
     * from Java, except where its type variables stand for the type arguments of the receiver.
     */
    private static Shape shapeFromJava(TypeMirror type, Map<Element, Shape> bindings) {
        if (type instanceof IntersectionType intersection) {
            Map<TypeElement, List<Shape>> owners = new HashMap<>();
            for (TypeMirror bound : intersection.getBounds()) {
                if (bound instanceof DeclaredType declared && declared.asElement() instanceof TypeElement owner) {
                    owners.put(owner, shapeFromJava(bound, bindings).args());
                }
            }
            return new Shape(nullableAnnotated(type), false, List.of(), owners);
        }
        if (type instanceof TypeVariable) {
            return shapeOf(type, bindings);
        }
        if (type instanceof WildcardType wildcard) {
            TypeMirror limit = wildcard.getExtendsBound() != null ? wildcard.getExtendsBound() : wildcard.getSuperBound();
            Shape inner = limit == null ? Shape.NONE : shapeFromJava(limit, bindings);
            return nullableAnnotated(type) ? inner.withRoot(true, inner.fromJava()) : inner;
        }
        List<? extends TypeMirror> parts = type instanceof DeclaredType declared ? shapeArguments(declared)
                : type instanceof ArrayType array ? List.of(array.getComponentType()) : List.of();
        List<Shape> args = new ArrayList<>();
        for (TypeMirror part : parts) {
            Shape inner = shapeFromJava(part, bindings);
            args.add(standsForVariable(part) ? inner : inner.withRoot(inner.nullable(), true));
        }
        return new Shape(nullableAnnotated(type), args);
    }

    private static boolean standsForVariable(TypeMirror type) {
        return type instanceof TypeVariable || type instanceof WildcardType wildcard
                && (wildcard.getExtendsBound() instanceof TypeVariable || wildcard.getSuperBound() instanceof TypeVariable);
    }

    /** The shape of a written type. */
    private static Shape shapeOf(Tree typeTree) {
        Tree tree = typeTree instanceof AnnotatedTypeTree annotated ? annotated.getUnderlyingType() : typeTree;
        List<Shape> args = new ArrayList<>();
        if (tree instanceof ParameterizedTypeTree generic) {
            generic.getTypeArguments().forEach(a -> args.add(shapeOf(a)));
        }
        return new Shape(annotatedNullable(typeTree), args);
    }

    private static boolean nullableBound(TypeVariable variable) {
        return nullableAnnotated(variable.getUpperBound());
    }

    private static boolean nullableAnnotated(TypeMirror type) {
        return type != null && PlatformValues.hasAnnotation(type.getAnnotationMirrors(), "Nullable");
    }

    private static boolean nonNullAnnotated(TypeMirror type) {
        return Stream.of("NonNull", "NotNull", "Nonnull").anyMatch(n -> PlatformValues.hasAnnotation(type.getAnnotationMirrors(), n));
    }

    /**
     * `@NonNull String`, or `String` in a `@NullMarked` scope; a type variable there takes what its type argument says.
     * So is a parameter of a functional interface that its library calls only with values, such as JDBI's `RowMapper`.
     */
    private static boolean nonNullParameter(VariableElement parameter) {
        TypeMirror type = parameter.asType();
        List<? extends AnnotationMirror> annotations = parameter.getAnnotationMirrors();
        if (nonNullAnnotated(type) || parameter.getEnclosingElement().getEnclosingElement() instanceof TypeElement iface
                && JavaNullness.calledWithValues(iface.getQualifiedName().toString())
                || Stream.of("NonNull", "NotNull", "Nonnull").anyMatch(n -> PlatformValues.hasAnnotation(annotations, n))) {
            return true;
        }
        return PlatformValues.nullMarked(parameter) && !(type instanceof TypeVariable) && !nullableAnnotated(type)
                && !PlatformValues.hasAnnotation(annotations, "Nullable");
    }

    /** `T` without a bound is `T extends @Nullable Object` in the generated code: it stands for `String?` as well as `String`. */
    /** The type `*` of a type argument written without a type: javac names its capture `capture#1 of ? extends ...`. */
    private static boolean captured(TypeMirror type) {
        return type instanceof TypeVariable && type.toString().startsWith("capture#");
    }

    private static String openName(TypeMirror type) {
        return captured(type) ? "*" : String.valueOf(type);
    }

    private static boolean openTypeVariable(TypeMirror type) {
        return type instanceof TypeVariable variable && nullableAnnotated(variable.getUpperBound());
    }

    /** javac loses type annotations inside method bodies when it infers types, but the trees keep them. */
    private static boolean annotatedNullable(Tree typeTree) {
        Tree tree = typeTree;
        while (tree instanceof ParameterizedTypeTree generic) {
            tree = generic.getType();
        }
        if (tree instanceof AnnotatedTypeTree annotated) {
            return annotated.getAnnotations().stream().anyMatch(NullChecker::isNullableAnnotation);
        }
        if (tree instanceof MemberSelectTree select && select.getExpression() instanceof AnnotatedTypeTree annotated) {
            return annotated.getAnnotations().stream().anyMatch(NullChecker::isNullableAnnotation);
        }
        return false;
    }

    private static boolean isNullableAnnotation(AnnotationTree annotation) {
        String name = annotation.getAnnotationType().toString();
        return name.equals("Nullable") || name.endsWith(".Nullable");
    }

    private static boolean isNullMarked(Element element) {
        return PlatformValues.nullMarked(element);
    }

    private boolean isRuntime(Element element) {
        return elements.getPackageOf(element).getQualifiedName().contentEquals("axl.lang");
    }

    /** `requireNonNull` or `Nulls.sure`, which the expansion of `!!` calls. */
    private static boolean isRequireNonNull(ExecutableElement method) {
        return method.getSimpleName().contentEquals("requireNonNull") && declaredIn(method, "java.util.Objects")
                || method.getSimpleName().contentEquals("sure") && declaredIn(method, "axl.lang.Nulls");
    }

    /** A null argument produces an empty Optional or Stream. Other factories can store the null. */
    private static boolean isJdkOfNullable(ExecutableElement method) {
        return method.getSimpleName().contentEquals("ofNullable")
                && (declaredIn(method, "java.util.Optional") || declaredIn(method, "java.util.stream.Stream"));
    }

    private static boolean isObjectsNonNull(ExecutableElement method) {
        return (method.getSimpleName().contentEquals("nonNull") || method.getSimpleName().contentEquals("isNull"))
                && declaredIn(method, "java.util.Objects");
    }

    /** javac gives an erroneous call or `new` a member of no class. */
    private static boolean declaredIn(Element member, String type) {
        return member.getEnclosingElement() instanceof TypeElement owner && owner.getQualifiedName().contentEquals(type);
    }

    private static String erasedName(TypeMirror type) {
        return type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement element
                ? element.getQualifiedName().toString() : "";
    }

    /** The type as Axolotl writes it, for messages. */
    private static String typeName(TypeMirror type) {
        String name = type.toString().replaceAll("@\\S+ ", "").replaceAll("\\b(?:[a-z]\\w*\\.)+([A-Z])", "$1");
        return name.replace("? extends Object", "*").replace("Integer", "Int").replace("Character", "Char");
    }

    private static ExpressionTree unwrap(ExpressionTree expression) {
        ExpressionTree e = expression;
        while (true) {
            if (e instanceof ParenthesizedTree p) {
                e = p.getExpression();
            } else if (e instanceof TypeCastTree cast) {
                e = cast.getExpression();
            } else if (typedValue(e) != null) {
                e = typedValue(e);
            } else {
                return e;
            }
        }
    }

    /**
     * `x` of `Nulls.typed(x).value()`, `Nulls.inferred(x).value()` or `Nulls.present(x).value()`, which
     * only give `x` a type of its own, or null. In strict mode a Java value in `x` may still be null.
     */
    private static ExpressionTree typedValue(ExpressionTree e) {
        if (e instanceof MethodInvocationTree value && value.getArguments().isEmpty()
                && value.getMethodSelect() instanceof MemberSelectTree select && select.getIdentifier().contentEquals("value")
                && select.getExpression() instanceof MethodInvocationTree typed && typed.getArguments().size() == 1
                && typed.getMethodSelect() instanceof MemberSelectTree typedSelect
                && TYPING_CALLS.contains(typedSelect.getIdentifier().toString())
                && typedSelect.getExpression() instanceof IdentifierTree nulls && nulls.getName().contentEquals("Nulls")) {
            return typed.getArguments().getFirst();
        }
        return null;
    }

    private static boolean isNullLiteral(ExpressionTree expression) {
        return unwrap(expression).getKind() == Tree.Kind.NULL_LITERAL;
    }
}

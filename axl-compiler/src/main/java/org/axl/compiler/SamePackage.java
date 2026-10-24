package org.axl.compiler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.parse.AxolotlLexer;

/**
 * The declarations of the other .axl files of a file's package, which the file names without an import, as Java names
 * the classes of its package: the types nested in the class of their file, its functions and its values. The file's own
 * declarations and its imports come first, and a type of the package hides one of java.lang, as in Java. A type or
 * value that two of those files declare needs an import that says which one is meant; functions of a name from several
 * files are overloads. The class of such a file is imported too where the file writes one of its types as
 * `Outer.Member`, so that this type is known as the imported `Outer` of another package is.
 */
public final class SamePackage {

    /** The file with an import of each declaration of its package that it names, and an error for each name it cannot tell. */
    public record Result(SourceFile file, List<AxlDiagnostic> diagnostics) {}

    // The classes the generated code names, which an import would hide.
    private static final Set<String> GENERATED_CODE_CLASSES = Set.of("Nulls", "Attempts", "Result", "Ok", "Err", "System", "Nullable",
            "NullMarked", "String", "Integer", "Long", "Double", "Boolean", "Object", "Exception");

    // The tokens before a name that is not a use of a declaration of the package: a member or a name being declared.
    private static final Set<Integer> NOT_USES = Set.of(AxolotlLexer.DOT, AxolotlLexer.SAFE_DOT, AxolotlLexer.COLONCOLON,
            AxolotlLexer.FN, AxolotlLexer.VAL, AxolotlLexer.VAR, AxolotlLexer.CLASS, AxolotlLexer.ENUM, AxolotlLexer.INTERFACE,
            AxolotlLexer.PACKAGE, AxolotlLexer.IMPORT);

    // Imports of the package are written before the code, on no line of the file.
    private static final Pos NOWHERE = new Pos(0, 0);

    private record Declared(SourceFile file, Decl decl) {

        /** The import that names it, or null for a type named as its file, which Java finds in the package itself. */
        String imported() {
            String owner = file.packageName() == null || file.packageName().isEmpty()
                    ? file.className() : file.packageName() + "." + file.className();
            boolean ownClass = kind(decl) == Import.Kind.TYPE && decl.name().equals(file.className());
            return ownClass ? null : owner + "." + decl.name();
        }

        String path() {
            String className = file.packageName() == null || file.packageName().isEmpty()
                    ? file.className() : file.packageName().replace('.', '/') + "/" + file.className();
            return className + ".axl";
        }
    }

    private SamePackage() {}

    public static Result withImports(SourceFile file, List<SourceFile> siblings, String text) {
        Map<String, Token> named = new HashMap<>();
        Map<String, Token> called = new HashMap<>();
        Map<String, Set<String>> qualified = new HashMap<>();
        uses(text, named, called, qualified);
        // A function is called, a value read, a type either: `Circle(1.0)` creates one.
        return imported(file, siblings, (kind, name) -> kind == Import.Kind.FN ? called.containsKey(name)
                : named.containsKey(name) || kind == Import.Kind.TYPE && called.containsKey(name),
                name -> firstUse(named.get(name), called.get(name)), qualified);
    }

    /** The file with an import of each declaration of its package that it may name, used or not, as completion offers them. */
    public static SourceFile withAllImports(SourceFile file, List<SourceFile> siblings) {
        return imported(file, siblings, (kind, name) -> true, null, null).file();
    }

    /**
     * firstUse: where the file first names a declaration, for the error when several files declare it; null for no errors.
     * qualified: for each name the code uses on its own, the names it reads after it with `.`; null for all of them.
     */
    private static Result imported(SourceFile file, List<SourceFile> siblings, BiPredicate<Import.Kind, String> used,
                                   Function<String, Token> firstUse, Map<String, Set<String>> qualified) {
        Map<String, List<Declared>> declared = new LinkedHashMap<>();
        for (SourceFile sibling : siblings) {
            if (!Objects.equals(packageOf(sibling), packageOf(file)) || sibling.className().equals(file.className())) {
                continue;
            }
            for (Decl decl : sibling.decls()) {
                Import.Kind kind = kind(decl);
                if (kind != null && !decl.isPrivate() && used.test(kind, decl.name())) {
                    declared.computeIfAbsent(kind + " " + decl.name(), k -> new ArrayList<>()).add(new Declared(sibling, decl));
                }
            }
        }
        List<Import> imports = new ArrayList<>(file.imports());
        List<AxlDiagnostic> diagnostics = new ArrayList<>();
        for (List<Declared> found : declared.values()) {
            Decl first = found.getFirst().decl();
            Import.Kind kind = kind(first);
            String name = first.name();
            if (hidden(file, kind, name)) {
                continue;
            }
            if (found.size() > 1 && kind != Import.Kind.FN) {
                // A value is left to javac, which finds whether the file reads it or a local of that name.
                if (kind == Import.Kind.TYPE && firstUse != null) {
                    diagnostics.add(ambiguous(file, firstUse.apply(name), found));
                }
                continue;
            }
            for (Declared d : found) {
                if (d.imported() != null) {
                    imports.add(new Import(NOWHERE, kind, d.imported()));
                }
            }
        }
        importClasses(file, siblings, qualified, imports);
        if (imports.size() == file.imports().size() && diagnostics.isEmpty()) {
            return new Result(file, diagnostics);
        }
        SourceFile result = new SourceFile(file.path(), file.className(), file.packagePos(), file.packageName(), imports,
                file.decls(), file.docs());
        return new Result(result, diagnostics);
    }

    /**
     * The import of the class of each file of the package, among the siblings, whose types the code writes as
     * `Outer.Member`: the first name of such a type is an imported one for everything that reads the type names.
     */
    private static void importClasses(SourceFile file, List<SourceFile> siblings, Map<String, Set<String>> qualified,
                                      List<Import> imports) {
        for (SourceFile sibling : siblings) {
            String outer = sibling.className();
            if (!Objects.equals(packageOf(sibling), packageOf(file)) || outer.equals(file.className())
                    || hidden(file, Import.Kind.TYPE, outer)
                    || imports.stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && i.simpleName().equals(outer))) {
                continue;
            }
            Set<String> after = qualified == null ? null : qualified.getOrDefault(outer, Set.of());
            if (sibling.decls().stream().anyMatch(d -> kind(d) == Import.Kind.TYPE && !d.isPrivate() && !d.name().equals(outer)
                    && (after == null || after.contains(d.name())))) {
                String packageName = packageOf(sibling);
                imports.add(new Import(NOWHERE, Import.Kind.TYPE, packageName.isEmpty() ? outer : packageName + "." + outer));
            }
        }
    }

    /** Whether the file declares the name itself, imports one of that name or names a class the generated code needs. */
    private static boolean hidden(SourceFile file, Import.Kind kind, String name) {
        if (kind == Import.Kind.TYPE && (name.equals(file.className()) || GENERATED_CODE_CLASSES.contains(name))) {
            return true;
        }
        boolean declared = file.decls().stream().anyMatch(d -> kind(d) == kind && d.name().equals(name));
        boolean imported = file.imports().stream().anyMatch(i -> i.kind() == kind && i.simpleName().equals(name));
        return declared || imported;
    }

    private static AxlDiagnostic ambiguous(SourceFile file, Token use, List<Declared> found) {
        List<String> paths = found.stream().map(Declared::path).toList();
        String where = String.join(", ", paths.subList(0, paths.size() - 1)) + " and " + paths.getLast();
        Declared first = found.getFirst();
        String qualified = first.imported() != null ? first.imported()
                : (first.file().packageName() == null || first.file().packageName().isEmpty() ? "" : first.file().packageName() + ".")
                + first.decl().name();
        return AxlDiagnostic.error(file.path(), use.getLine(), use.getCharPositionInLine() + 1, ErrorCode.DUPLICATE_NAME,
                "`" + first.decl().name() + "` is declared in " + where + "; import the one meant: `import " + qualified + "`");
    }

    private static Import.Kind kind(Decl decl) {
        return switch (decl) {
            case Decl.Function f -> Import.Kind.FN;
            case Decl.Value v -> Import.Kind.VAL;
            case Decl.DataClass d -> Import.Kind.TYPE;
            case Decl.ClassDecl c -> Import.Kind.TYPE;
            case Decl.EnumDecl e -> Import.Kind.TYPE;
            case Decl.Interface i -> Import.Kind.TYPE;
            default -> null;
        };
    }

    private static String packageOf(SourceFile file) {
        return file.packageName() == null ? "" : file.packageName();
    }

    private static Token firstUse(Token a, Token b) {
        return a == null ? b : b == null || a.getStartIndex() < b.getStartIndex() ? a : b;
    }

    /**
     * The names the code uses on their own, with where each is first written, as called with `(` and as named otherwise:
     * not a member after `.`, `?.` or `::`, nor a name being declared, which the keyword before it or the `:` of its type
     * after it tells. qualified gets, for each such name, the names that follow it after a `.`.
     */
    private static void uses(String text, Map<String, Token> named, Map<String, Token> called,
                             Map<String, Set<String>> qualified) {
        AxolotlLexer lexer = new AxolotlLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        List<Token> code = new ArrayList<>();
        for (Token t : lexer.getAllTokens()) {
            if (t.getChannel() == Token.DEFAULT_CHANNEL) {
                code.add(t);
            }
        }
        for (int i = 0; i < code.size(); i++) {
            Token t = code.get(i);
            int before = i == 0 ? Token.INVALID_TYPE : code.get(i - 1).getType();
            int after = i + 1 == code.size() ? Token.EOF : code.get(i + 1).getType();
            if (t.getType() == AxolotlLexer.IDENTIFIER && !NOT_USES.contains(before) && after != AxolotlLexer.COLON) {
                (after == AxolotlLexer.LPAREN ? called : named).putIfAbsent(t.getText(), t);
                if (after == AxolotlLexer.DOT && i + 2 < code.size() && code.get(i + 2).getType() == AxolotlLexer.IDENTIFIER) {
                    qualified.computeIfAbsent(t.getText(), k -> new HashSet<>()).add(code.get(i + 2).getText());
                }
            }
        }
    }
}

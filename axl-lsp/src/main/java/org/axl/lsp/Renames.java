package org.axl.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RenameFile;
import org.eclipse.lsp4j.ResourceOperation;
import org.eclipse.lsp4j.TextDocumentEdit;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;

/**
 * Rename: the uses that find references gives, with the file of a type named like it; a field of a data class renames
 * its withers too, and a parameter the labels that name it. Refused where the result could mean something else or break
 * code it does not change: a name Java code may use, a member that overrides a Java method, and a new name that is
 * already taken where the name is used.
 */
final class Renames {

    /**
     * What a rename changes: the name, its declarations, and the kind of declaration. written: the name at the cursor,
     * which for a wither, `withRoom`, is not the name of the field.
     */
    private record Target(Document document, Range range, String name, String written, Set<References.Place> declarations,
                          List<References.Member> hierarchy, Decl topLevel) {}

    private final Workspace workspace;
    private final References references;
    private boolean renamesFiles;

    Renames(Workspace workspace) {
        this.workspace = workspace;
        this.references = new References(workspace);
    }

    /** Whether the client applies a renaming of a file in a workspace edit. */
    void renamesFiles(boolean renamesFiles) {
        this.renamesFiles = renamesFiles;
    }

    /** The name at a position and its range; an error that says why when it cannot be renamed. */
    PrepareRenameResult prepare(String uri, int line, int character) {
        Target target = target(uri, line, character);
        return new PrepareRenameResult(target.range(), target.written());
    }

    WorkspaceEdit rename(String uri, int line, int character, String newName) {
        Target target = target(uri, line, character);
        if (newName.equals(target.written())) {
            return new WorkspaceEdit(Map.of());
        }
        checkName(newName);
        if (!target.written().equals(target.name())) {
            newName = fieldOfWither(target, newName);
        }
        References.Scan scan = references.scan(target.document().module, target.declarations(), target.name());
        checkKnown(target, scan.unknown());
        List<References.Use> uses = scan.uses();
        checkClashes(target, uses, newName);
        Map<String, List<TextEdit>> edits = new LinkedHashMap<>();
        for (References.Use use : uses) {
            String written = use.kind() == References.Kind.WITHER ? Decl.witherName(newName) : newName;
            String text = use.kind() == References.Kind.LINK ? written : Keywords.quoted(written);
            edits.computeIfAbsent(use.document().uri, u -> new ArrayList<>()).add(new TextEdit(use.range(), text));
        }
        Path file = fileToRename(target);
        if (file == null) {
            return new WorkspaceEdit(edits);
        }
        Path renamed = file.resolveSibling(newName + ".axl");
        if (Files.exists(renamed)) {
            throw refused("renaming `" + target.name() + "` renames its file too, and " + renamed.getFileName() + " exists already");
        }
        List<Either<TextDocumentEdit, ResourceOperation>> changes = new ArrayList<>();
        edits.forEach((u, list) -> changes.add(Either.forLeft(new TextDocumentEdit(new VersionedTextDocumentIdentifier(u, null), list))));
        changes.add(Either.forRight(new RenameFile(target.document().uri, renamed.toUri().toString())));
        return new WorkspaceEdit(changes);
    }

    private Target target(String uri, int line, int character) {
        Document current = workspace.document(uri);
        Document parsed = workspace.parsed(uri);
        int parsedLine = current == null || parsed == null ? -1 : current.sameLineIn(parsed, line);
        Token token = parsedLine < 0 ? null : parsed.tokenAt(parsedLine, character);
        if (token == null || token.getType() != AxolotlLexer.IDENTIFIER) {
            throw refused("put the cursor on a name to rename it");
        }
        String written = token.getText();
        References.Place place = references.target(current, parsed, line, character);
        if (place == null) {
            throw refused("the declaration of `" + written + "` is not found in the project's Axolotl files");
        }
        String file = place.file().getFileName().toString();
        if (file.endsWith(".java")) {
            throw refused("`" + written + "` is declared in Java code, in " + file + "; rename it there");
        }
        String declared = references.nameAt(place);
        // A wither is renamed with its field: `withRoom` names the field `room`.
        String name = declared != null && !declared.equals(written) && Decl.witherName(declared).equals(written)
                && references.dataClassField(place, declared) ? declared : written;
        if (!file.endsWith(".axl") || !name.equals(declared)) {
            throw refused("`" + name + "` is not declared by name in an Axolotl file; for the class of a file, rename the file");
        }
        List<References.Member> hierarchy = references.hierarchy(references.memberAt(place, name));
        Set<References.Place> declarations = references.related(place, hierarchy);
        Decl topLevel = hierarchy.isEmpty() ? topLevelAt(place) : null;
        Target target = new Target(workspace.load(place.file()), tokenRange(current, line, parsedLine, parsed, token), name, written,
                declarations, hierarchy, topLevel);
        if (!hierarchy.isEmpty()) {
            checkOverrides(target);
        }
        if (!hierarchy.isEmpty() || topLevel != null) {
            checkJavaUses(target);
        }
        if (fileToRename(target) != null && !renamesFiles) {
            throw refused("renaming `" + name + "` renames its file " + file + " too, which this editor cannot do");
        }
        return target;
    }

    /**
     * An unknown receiver or ambiguous call may be a use of the member, which a rename would leave unchanged and break.
     */
    private void checkKnown(Target target, List<References.Use> unknown) {
        if (unknown.isEmpty()) {
            return;
        }
        if (target.topLevel() instanceof Decl.Function || !target.hierarchy().isEmpty()) {
            for (References.Use use : unknown) {
                if (use.kind() == References.Kind.REFERENCE) {
                    throw refused("the target of the method reference at " + use.document().path.getFileName() + ":"
                            + (use.range().getStart().getLine() + 1) + " is not known");
                }
            }
        }
        if (target.hierarchy().isEmpty()) {
            return;
        }
        References.Use first = unknown.getFirst();
        if (first.kind() == References.Kind.AMBIGUOUS) {
            throw refused("the overload of `" + target.name() + "` at " + first.document().path.getFileName() + ":"
                    + (first.range().getStart().getLine() + 1) + " is not known");
        }
        throw refused("`" + target.name() + "` is also written at " + first.document().path.getFileName() + ":"
                + (first.range().getStart().getLine() + 1) + " after a value whose type is not known, which may be a use of this member"
                + (unknown.size() > 1 ? " (" + unknown.size() + " such places)" : ""));
    }

    private static Range tokenRange(Document current, int line, int parsedLine, Document parsed, Token token) {
        int start = parsed.utf16Column(parsedLine, token.getCharPositionInLine());
        int end = parsed.utf16Column(parsedLine, token.getCharPositionInLine() + token.getStopIndex() - token.getStartIndex() + 1);
        return new Range(new Position(line, start), new Position(line, end));
    }

    /** The top-level declaration whose name is at a place, or null. */
    private Decl topLevelAt(References.Place place) {
        Document current = workspace.load(place.file());
        Document parsed = workspace.parsed(current.uri) != null ? workspace.parsed(current.uri) : current;
        int line = current.sameLineIn(parsed, place.line());
        if (line < 0 || parsed.ast == null) {
            return null;
        }
        Pos pos = parsed.pos(line, place.character());
        return parsed.ast.decls().stream().filter(d -> d.namePos().equals(pos)).findFirst().orElse(null);
    }

    /** The file of a type named like its file, which is the class of the file. */
    private static Path fileToRename(Target target) {
        Decl type = target.topLevel();
        SourceFile ast = target.document().ast;
        return type != null && References.isType(type) && ast != null && type.name().equals(ast.className()) ? target.document().path : null;
    }

    /** The field a new name of a wither names: `place` for `withPlace`. */
    private static String fieldOfWither(Target target, String newName) {
        String field = newName.length() > 4 ? Character.toLowerCase(newName.charAt(4)) + newName.substring(5) : "";
        if (!newName.startsWith("with") || field.isEmpty() || !Decl.witherName(field).equals(newName)) {
            throw refused("`" + target.written() + "` is the wither of the field `" + target.name() + "`, which renaming it renames: "
                    + "give a name of `with` and the new name of the field, such as `withPlace`");
        }
        checkName(field);
        return field;
    }

    /** Java and Axolotl reserve some words; an Axolotl keyword is written in backticks, a `$` is not allowed in names. */
    private static void checkName(String name) {
        if (!SourceVersion.isIdentifier(name) || name.contains("$")) {
            throw refused("`" + name + "` is not a name: a name has letters, digits and `_`, and starts with a letter or `_`");
        }
        if (SourceVersion.isKeyword(name)) {
            throw refused("`" + name + "` is a word of Java, which the generated code cannot use as a name");
        }
    }

    /** A member that a Java supertype, or Object, also declares would stop overriding it. */
    private void checkOverrides(Target target) {
        for (References.Member member : target.hierarchy()) {
            String java = javaDeclaring(member, target.name());
            if (java != null) {
                throw refused("`" + target.name() + "` of `" + member.type().name() + "` overrides the member of `" + java
                        + "`, which renaming it would stop overriding");
            }
        }
    }

    /** The Java supertype of a member's type, or Object, that declares a member of a name; null if none does. */
    private String javaDeclaring(References.Member member, String name) {
        JavaModel java = workspace.javaModel(member.document().module);
        List<TypeElement> supertypes = new ArrayList<>(references.javaSupertypes(member));
        TypeElement object = java.type("java.lang.Object");
        if (object != null) {
            supertypes.add(object);
        }
        if (member.type() instanceof Decl.EnumDecl) {
            TypeElement enumeration = java.type("java.lang.Enum");
            if (enumeration != null) {
                supertypes.add(enumeration);
            }
        }
        for (TypeElement supertype : supertypes) {
            TypeElement declaring = java.declaring(supertype, name);
            if (declaring != null) {
                return declaring.getQualifiedName().toString();
            }
        }
        return null;
    }

    /**
     * A type, a top-level function or value, or a member that the Java sources of the modules may name: a Java file
     * that has the name and the name of the class that holds it.
     */
    private void checkJavaUses(Target target) {
        Set<String> owners = new LinkedHashSet<>();
        if (!target.hierarchy().isEmpty()) {
            target.hierarchy().forEach(m -> owners.add(m.type().name()));
        } else if (!References.isType(target.topLevel())) {
            owners.add(target.document().ast.className());
        }
        List<Pattern> names = new ArrayList<>(List.of(word(target.name())));
        if (target.declarations().stream().anyMatch(d -> references.dataClassField(d, target.name()))) {
            names.add(word(Decl.witherName(target.name())));
        }
        Set<Path> files = new LinkedHashSet<>();
        Set<Module> modules = new LinkedHashSet<>(List.of(target.document().module));
        modules.addAll(workspace.modulesWith(target.document().path));
        modules.forEach(m -> files.addAll(JavaSources.of(m)));
        for (Path file : files) {
            String source = workspace.text(file);
            String text = source == null ? null : JavaSources.codeAndLinks(source);
            if (text != null && names.stream().anyMatch(n -> n.matcher(text).find()) && (owners.isEmpty() || owners.stream().anyMatch(o -> word(o).matcher(text).find()))) {
                throw refused("`" + target.name() + "` may be used by Java code in " + file.getFileName()
                        + ", which rename does not change");
            }
        }
    }

    private static Pattern word(String name) {
        return Pattern.compile("(?<![\\w$])" + Pattern.quote(name) + "(?![\\w$])");
    }

    /** The new name must not mean something already where the name is used, nor take the place of another declaration. */
    private void checkClashes(Target target, List<References.Use> uses, String newName) {
        if (!target.hierarchy().isEmpty()) {
            for (References.Member member : target.hierarchy()) {
                if (References.memberPos(member.document(), member.type(), newName) != null) {
                    throw refused("`" + member.type().name() + "` has a member named `" + newName + "` already");
                }
                String java = javaDeclaring(member, newName);
                if (java != null) {
                    throw refused("`" + newName + "` is a member of `" + java + "`, which `" + member.type().name()
                            + "` would then override");
                }
            }
        } else if (target.topLevel() == null) {
            checkLocalClash(target, newName);
        } else {
            String pkg = target.document().packageName();
            Path sibling = target.document().path.resolveSibling(newName + ".axl");
            if (References.isType(target.topLevel()) && Files.exists(sibling)) {
                throw refused("the package " + (pkg.isEmpty() ? "" : "`" + pkg + "` ") + "has a file " + sibling.getFileName()
                        + ", whose class is named `" + newName + "`");
            }
        }
        for (References.Use use : uses) {
            Document current = use.document();
            Document parsed = workspace.parsed(current.uri) != null ? workspace.parsed(current.uri) : current;
            int line = current.sameLineIn(parsed, use.range().getStart().getLine());
            if (use.kind() != References.Kind.NAME || line < 0 || parsed.ast == null) {
                continue;
            }
            Pos pos = parsed.pos(line, use.range().getStart().getCharacter());
            if (Symbols.visibleAt(parsed.withPackage(), pos).stream().anyMatch(s -> s.name().equals(newName))) {
                throw taken(newName, current, use.range().getStart().getLine());
            }
        }
    }

    /** A local or parameter: a declaration of the new name anywhere in the declaration around it, also after the uses. */
    private void checkLocalClash(Target target, String newName) {
        Document current = target.document();
        Document parsed = workspace.parsed(current.uri) != null ? workspace.parsed(current.uri) : current;
        References.Place place = target.declarations().iterator().next();
        int line = current.sameLineIn(parsed, place.line());
        Decl enclosing = line < 0 || parsed.ast == null ? null : Symbols.enclosingDecl(parsed.ast, parsed.pos(line, place.character()));
        if (enclosing == null) {
            return;
        }
        for (Token token : parsed.tokens) {
            boolean member = Document.memberOperator(parsed.previous(token));
            if (token.getType() == AxolotlLexer.IDENTIFIER && token.getText().equals(newName) && !member
                    && Outline.within(parsed, enclosing, Document.start(token)) && !Labels.isLabel(parsed, token)) {
                int at = parsed.sameLineIn(current, token.getLine() - 1);
                throw taken(newName, current, at < 0 ? token.getLine() - 1 : at);
            }
        }
    }

    private static ResponseErrorException taken(String name, Document document, int line) {
        return refused("`" + name + "` is used already where the name is, at " + document.path.getFileName() + ":" + (line + 1));
    }

    private static ResponseErrorException refused(String message) {
        return new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, "Cannot rename: " + message, null));
    }
}

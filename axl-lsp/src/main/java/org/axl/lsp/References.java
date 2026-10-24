package org.axl.lsp;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.TypeElement;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;

/**
 * Find references: the uses of a declaration in the .axl files of the modules that see it, found by going to the
 * definition of every name spelled like it, and of the withers of a data class field. The members a type shares with the
 * types it implements or that implement it, such as an interface's `val name` and the `name` field of a data class, are
 * one declaration. Labels of arguments are uses of the parameters they name.
 */
final class References {

    /** A place in a file, as definitions give it. */
    record Place(Path file, int line, int character) {
        static Place of(Location location) {
            return new Place(Path.of(URI.create(location.getUri())), location.getRange().getStart().getLine(),
                    location.getRange().getStart().getCharacter());
        }
    }

    /** A use of a name: the document with its current text, the range of the name there, and how the name is written. */
    record Use(Document document, Range range, Kind kind) {
        Place place() {
            return new Place(document.path, range.getStart().getLine(), range.getStart().getCharacter());
        }
    }

    /**
     * How a use writes the name: as a name in scope, after a dot, as the wither of a data class field (`withRoom` for
     * `room`), as the label of an argument, or in a `{@link}` of a doc comment.
     */
    enum Kind { NAME, MEMBER, WITHER, LABEL, LINK }

    // `{@link Type}`, `{@link Type#member}`; the arguments of a method in parentheses are left out.
    private static final Pattern LINK = Pattern.compile("\\{@link(?:plain)?\\s+((?:\\w+\\.)*\\w+)?(?:#(\\w+))?");

    /**
     * The uses of declarations, and the places that may be uses that the server cannot tell: a member access, `x.left`,
     * on a value whose type it does not know.
     */
    record Scan(List<Use> uses, List<Use> unknown) {}

    /** A member of an .axl type: the document and the type that declare it. */
    record Member(Document document, Decl type, String name) {}

    private final Workspace workspace;
    private final Definitions definitions;
    private final Declarations axl;

    References(Workspace workspace) {
        this.workspace = workspace;
        this.definitions = new Definitions(workspace);
        this.axl = new Declarations(workspace);
    }

    /** The uses of what the name at a position declares or refers to, the declaration first when it is asked for. */
    List<Location> references(String uri, int line, int character, boolean declaration) {
        Document current = workspace.document(uri);
        Document parsed = workspace.parsed(uri);
        Place target = current == null || parsed == null ? null : target(current, parsed, line, character);
        if (target == null) {
            return List.of();
        }
        List<Location> result = new ArrayList<>();
        Set<Place> declarations = related(target, nameAt(target));
        for (Use use : uses(current.module, declarations, nameAt(target))) {
            boolean declared = declarations.contains(use.place());
            if (declaration || !declared) {
                Location location = new Location(use.document().uri, use.range());
                if (declared) {
                    result.addFirst(location);
                } else {
                    result.add(location);
                }
            }
        }
        return result;
    }

    /**
     * The declaration that a name at a position of the current text declares or refers to, as go to definition finds
     * it, or the field or constant it declares; null when it is not a name, or none is found.
     */
    Place target(Document current, Document parsed, int line, int character) {
        List<Location> found = definitions.definition(current, parsed, line, character);
        if (!found.isEmpty()) {
            return Place.of(found.getFirst());
        }
        int parsedLine = current.sameLineIn(parsed, line);
        Token token = parsedLine < 0 ? null : parsed.tokenAt(parsedLine, character);
        if (token == null || token.getType() != AxolotlLexer.IDENTIFIER || token.getText().equals("constructor")) {
            return null;
        }
        Declarations.Found declared = Declarations.declaredAt(parsed, token);
        if (declared == null || !declared.pos().equals(Document.start(token))) {
            return null;
        }
        Position position = parsed.position(declared.pos());
        int currentLine = parsed.sameLineIn(current, position.getLine());
        return currentLine < 0 ? null : new Place(current.path, currentLine, position.getCharacter());
    }

    /** The name at a place, or null when there is no name there. */
    String nameAt(Place place) {
        Token token = tokenAt(place);
        return token == null ? null : token.getText();
    }

    /** The name token at a place of the current text of a file, from the version that parsed; null if none. */
    Token tokenAt(Place place) {
        if (!place.file().toString().endsWith(".axl")) {
            return null;
        }
        Document current = workspace.load(place.file());
        Document parsed = parsedVersion(current);
        int line = current.sameLineIn(parsed, place.line());
        Token token = line < 0 ? null : parsed.tokenAt(line, place.character());
        return token != null && token.getType() == AxolotlLexer.IDENTIFIER && Document.start(token).column() - 1
                == parsed.codePointColumn(line, place.character()) ? token : null;
    }

    private Document parsedVersion(Document current) {
        Document parsed = workspace.parsed(current.uri);
        return parsed != null ? parsed : current;
    }

    /**
     * The uses of the declarations at the places, in the files of the modules that see them: every name spelled like
     * them whose definition is one of them, the declarations included, and for a field of a data class its wither.
     */
    List<Use> uses(Module from, Set<Place> declarations, String name) {
        return scan(from, declarations, name).uses();
    }

    /** Like {@link #uses}, with the member accesses on values of unknown type that are spelled like the declarations. */
    Scan scan(Module from, Set<Place> declarations, String name) {
        List<Use> result = new ArrayList<>();
        List<Use> unknown = new ArrayList<>();
        if (name == null || declarations.isEmpty()) {
            return new Scan(result, unknown);
        }
        String wither = declarations.stream().anyMatch(d -> dataClassField(d, name)) ? Decl.witherName(name) : null;
        Set<Path> files = new LinkedHashSet<>();
        for (Place declaration : declarations) {
            files.addAll(workspace.axlFilesSeeing(declaration.file(), from));
        }
        for (Path file : files) {
            String text = workspace.text(file);
            if (text == null || !text.contains(name) && (wither == null || !text.contains(wither))) {
                continue;
            }
            Document current = workspace.load(file);
            Document parsed = parsedVersion(current);
            for (Token token : parsed.tokens) {
                if (token.getType() == AxolotlLexer.BLOCK_COMMENT) {
                    links(current, parsed, token, name, declarations, result);
                }
                if (token.getType() != AxolotlLexer.IDENTIFIER || !token.getText().equals(name) && !token.getText().equals(wither)) {
                    continue;
                }
                int line = parsed.sameLineIn(current, token.getLine() - 1);
                if (line < 0) {
                    continue;
                }
                int start = current.utf16Column(line, token.getCharPositionInLine());
                Place target = target(current, parsed, line, start);
                int end = current.utf16Column(line, token.getCharPositionInLine() + token.getStopIndex() - token.getStartIndex() + 1);
                Range range = new Range(new Position(line, start), new Position(line, end));
                Token previous = parsed.previous(token);
                boolean member = previous != null && (previous.getType() == AxolotlLexer.DOT
                        || previous.getType() == AxolotlLexer.SAFE_DOT || previous.getType() == AxolotlLexer.COLONCOLON);
                if (target != null && declarations.contains(target)) {
                    Kind kind = !token.getText().equals(name) ? Kind.WITHER : member ? Kind.MEMBER
                            : Labels.isLabel(parsed, token) ? Kind.LABEL : Kind.NAME;
                    result.add(new Use(current, range, kind));
                } else if (target == null && access(parsed, token) && !receiverKnown(parsed, token)) {
                    unknown.add(new Use(current, range, Kind.MEMBER));
                }
            }
        }
        return new Scan(result, unknown);
    }

    /**
     * The `{@link}`s of a doc comment that name a declaration: `Type` or `Type#member` as written in the file. Other
     * words of a comment are not uses, and neither are links that cannot be resolved here, such as `{@link #member}`.
     */
    private void links(Document current, Document parsed, Token comment, String name, Set<Place> declared, List<Use> out) {
        if (parsed.ast == null || !comment.getText().startsWith("/**") || !comment.getText().contains("{@link")) {
            return;
        }
        Matcher m = LINK.matcher(comment.getText());
        while (m.find()) {
            String type = m.group(1);
            String member = m.group(2);
            if (type != null && type.substring(type.lastIndexOf('.') + 1).equals(name)
                    && declared.contains(typePlace(parsed, type))) {
                link(current, parsed, comment, m.end(1) - name.length(), name, out);
            }
            if (type != null && name.equals(member) && declared.contains(memberPlace(parsed, type, name))) {
                link(current, parsed, comment, m.start(2), name, out);
            }
        }
    }

    private void link(Document current, Document parsed, Token comment, int offset, String name, List<Use> out) {
        String text = comment.getText();
        int newlines = (int) text.substring(0, offset).chars().filter(c -> c == '\n').count();
        int line = parsed.sameLineIn(current, comment.getLine() - 1 + newlines);
        if (line < 0) {
            return;
        }
        int lineStart = text.lastIndexOf('\n', offset - 1) + 1;
        int column = text.codePointCount(lineStart, offset) + (newlines == 0 ? comment.getCharPositionInLine() : 0);
        int start = current.utf16Column(line, column);
        out.add(new Use(current, new Range(new Position(line, start), new Position(line, start + name.length())), Kind.LINK));
    }

    private Place typePlace(Document document, String type) {
        TypeElement element = workspace.javaModel(document.module).resolveType(document.ast, type);
        Declarations.TypeAt at = element == null ? null : axl.type(document.module, element.getQualifiedName().toString());
        return at == null || at.decl() == null ? null : placeOf(at.document(), at.decl().namePos());
    }

    private Place memberPlace(Document document, String type, String name) {
        TypeElement element = workspace.javaModel(document.module).resolveType(document.ast, type);
        Declarations.Found found = element == null ? null
                : axl.memberOf(document.module, element.getQualifiedName().toString(), name, () -> null);
        return found == null ? null : placeOf(found.document(), found.pos());
    }

    /** The place of a position of a document in the current text of its file; null when its line was edited. */
    private Place placeOf(Document declaring, Pos pos) {
        Document current = workspace.load(declaring.path);
        Position position = declaring.position(pos);
        int line = declaring.sameLineIn(current, position.getLine());
        return line < 0 ? null : new Place(current.path, line, position.getCharacter());
    }

    /** Whether a name is written after a dot, `x.left`, and not in an import. */
    private static boolean access(Document document, Token token) {
        Token previous = document.previous(token);
        return previous != null && (previous.getType() == AxolotlLexer.DOT || previous.getType() == AxolotlLexer.SAFE_DOT)
                && document.ast != null && document.ast.imports().stream().noneMatch(i -> i.pos().line() == token.getLine());
    }

    /** Whether the server knows the type of what stands before the dot of a member access, so that it can tell whose member it is. */
    private boolean receiverKnown(Document document, Token member) {
        if (document.ast == null) {
            return false;
        }
        List<Receivers.Step> steps = Receivers.steps(document, document.previous(member),
                t -> workspace.typeName(document, Document.start(t), t.getText()));
        return steps != null && !steps.isEmpty()
                && Receivers.typeOf(workspace.javaModel(document.module), document.ast, Document.start(member), steps).type() != null;
    }

    /**
     * The declaration, and for a member of an .axl type, the members of that name of the .axl types it implements or
     * that implement it, directly or through each other.
     */
    Set<Place> related(Place target, String name) {
        Set<Place> result = new LinkedHashSet<>(List.of(target));
        Member member = memberAt(target, name);
        if (member == null) {
            return result;
        }
        Token declared = tokenAt(target);
        Token after = declared == null ? null : parsedVersion(workspace.load(target.file())).next(declared);
        boolean method = after != null && (after.getType() == AxolotlLexer.LPAREN || after.getType() == AxolotlLexer.LT);
        List<Member> hierarchy = hierarchy(member);
        for (Member other : hierarchy.subList(1, hierarchy.size())) {
            // A method may be required of a type whose field makes it: `fn name()` and `val name`.
            Pos same = memberPos(other.document(), other.type(), name, method);
            Pos pos = same != null ? same : memberPos(other.document(), other.type(), name);
            Place place = pos == null ? null : placeOf(other.document(), pos);
            if (place != null) {
                result.add(place);
            }
        }
        return result;
    }

    /** Whether a place declares a field of a data class, which has a wither. */
    boolean dataClassField(Place place, String name) {
        Member member = memberAt(place, name);
        return member != null && member.type() instanceof Decl.DataClass data && data.fields().stream().anyMatch(f -> f.name().equals(name));
    }

    /** The member of an .axl type declared at a place; null for any other declaration. */
    Member memberAt(Place place, String name) {
        if (name == null || !place.file().toString().endsWith(".axl")) {
            return null;
        }
        Document current = workspace.load(place.file());
        Document parsed = parsedVersion(current);
        int line = current.sameLineIn(parsed, place.line());
        if (line < 0 || parsed.ast == null) {
            return null;
        }
        Pos pos = parsed.pos(line, place.character());
        for (Decl decl : parsed.ast.decls()) {
            if (isType(decl) && memberPositions(parsed, decl, name).contains(pos)) {
                return new Member(parsed, decl, name);
            }
        }
        return null;
    }

    /** The members of the name in the types connected to the member's type by supertypes that declare it too, the member's own first. */
    List<Member> hierarchy(Member member) {
        Map<String, Member> types = typesDeclaring(member);
        String start = qualifiedName(member.document(), member.type());
        List<Member> result = new ArrayList<>(List.of(member));
        if (start == null) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<>(List.of(start));
        Deque<String> waiting = new ArrayDeque<>(List.of(start));
        while (!waiting.isEmpty()) {
            String type = waiting.removeFirst();
            Member at = type.equals(start) ? member : types.get(type);
            List<String> connected = new ArrayList<>(supertypes(at));
            types.forEach((name, other) -> {
                if (supertypes(other).contains(type)) {
                    connected.add(name);
                }
            });
            for (String next : connected) {
                if (types.containsKey(next) && seen.add(next)) {
                    waiting.add(next);
                    result.add(types.get(next));
                }
            }
        }
        return result;
    }

    /** The .axl types of the modules that see a member's file and declare a member of its name, by qualified name. */
    private Map<String, Member> typesDeclaring(Member member) {
        Map<String, Member> result = new LinkedHashMap<>();
        for (Path file : workspace.axlFilesSeeing(member.document().path, member.document().module)) {
            String text = workspace.text(file);
            if (text == null || !text.contains(member.name())) {
                continue;
            }
            Document document = parsedVersion(workspace.load(file));
            if (document.ast == null) {
                continue;
            }
            for (Decl decl : document.ast.decls()) {
                String qualified = isType(decl) && memberPos(document, decl, member.name()) != null ? qualifiedName(document, decl) : null;
                if (qualified != null) {
                    result.putIfAbsent(qualified, new Member(document, decl, member.name()));
                }
            }
        }
        return result;
    }

    /** The qualified names of the supertypes of a member's type that javac knows. */
    List<String> supertypes(Member member) {
        JavaModel java = workspace.javaModel(member.document().module);
        List<String> result = new ArrayList<>();
        for (TypeRef supertype : supertypesOf(member.type())) {
            TypeElement element = java.resolveType(member.document().ast, supertype);
            if (element != null) {
                result.add(element.getQualifiedName().toString());
            }
        }
        return result;
    }

    /** The supertypes of a member's type that are not .axl types, such as a Java interface it implements. */
    List<TypeElement> javaSupertypes(Member member) {
        JavaModel java = workspace.javaModel(member.document().module);
        List<TypeElement> result = new ArrayList<>();
        for (TypeRef supertype : supertypesOf(member.type())) {
            TypeElement element = java.resolveType(member.document().ast, supertype);
            if (element != null && axl.type(member.document().module, element.getQualifiedName().toString()) == null) {
                result.add(element);
            }
        }
        return result;
    }

    String qualifiedName(Document document, Decl type) {
        TypeElement element = workspace.javaModel(document.module).resolveType(document.ast, type.name());
        return element == null ? null : element.getQualifiedName().toString();
    }

    static boolean isType(Decl decl) {
        return decl instanceof Decl.DataClass || decl instanceof Decl.Interface || decl instanceof Decl.ClassDecl
                || decl instanceof Decl.EnumDecl;
    }

    static List<TypeRef> supertypesOf(Decl type) {
        return switch (type) {
            case Decl.DataClass data -> data.supertypes();
            case Decl.Interface iface -> iface.supertypes();
            case Decl.ClassDecl classDecl -> classDecl.supertypes();
            case Decl.EnumDecl enumeration -> enumeration.supertypes();
            default -> List.of();
        };
    }

    /** Where a type declares a member of a name, the first of overloaded methods; null if it declares none. */
    static Pos memberPos(Document document, Decl type, String name) {
        List<Pos> positions = memberPositions(document, type, name);
        return positions.isEmpty() ? null : positions.getFirst();
    }

    /** Where a type declares a method of a name, or a field, value, property or constant of it. */
    static Pos memberPos(Document document, Decl type, String name, boolean method) {
        List<Pos> methods = methods(type).stream().filter(m -> m.name().equals(name)).map(Decl.Function::namePos).toList();
        return memberPositions(document, type, name).stream().filter(p -> methods.contains(p) == method).findFirst().orElse(null);
    }

    private static List<Decl.Function> methods(Decl type) {
        return switch (type) {
            case Decl.DataClass data -> data.methods();
            case Decl.Interface iface -> iface.methods();
            case Decl.ClassDecl classDecl -> classDecl.methods();
            case Decl.EnumDecl enumeration -> enumeration.methods();
            default -> List.of();
        };
    }

    /** The positions of the names of the members of a name that a type declares: fields, values, properties, constants and methods. */
    static List<Pos> memberPositions(Document document, Decl type, String name) {
        List<Pos> result = new ArrayList<>();
        List<Expr.Param> fields = switch (type) {
            case Decl.DataClass data -> data.fields();
            case Decl.Interface iface -> iface.members();
            case Decl.EnumDecl enumeration -> enumeration.fields();
            default -> List.of();
        };
        fields.stream().filter(f -> f.name().equals(name)).forEach(f -> result.add(Outline.fieldName(document, f)));
        if (type instanceof Decl.ClassDecl classDecl) {
            classDecl.parameters().stream().filter(p -> p.name().equals(name)).forEach(p -> result.add(p.namePos()));
            classDecl.properties().stream().filter(p -> p.name().equals(name)).forEach(p -> result.add(p.namePos()));
        }
        if (type instanceof Decl.EnumDecl enumeration) {
            List<Pos> constants = document.constantPositions(enumeration);
            int index = enumeration.constants().indexOf(name);
            if (index >= 0 && index < constants.size()) {
                result.add(constants.get(index));
            }
        }
        methods(type).stream().filter(m -> m.name().equals(name)).forEach(m -> result.add(m.namePos()));
        return result;
    }
}

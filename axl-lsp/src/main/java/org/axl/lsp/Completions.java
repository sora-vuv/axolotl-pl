package org.axl.lsp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;

/** Keywords that fit the place, visible names, and members of types after a dot. */
final class Completions {

    private static final List<String> PRELUDE = List.of("println", "print", "readLine", "Ok", "Err");
    private static final List<String> BUILTIN_TYPES = List.of("Int", "Long", "Float", "Double", "Boolean", "Result", "ByteArray",
            "CharArray");
    static final List<String> PIPE_STAGES = List.of("filter", "map", "flatMap", "mapResult", "peek", "sorted", "distinct",
            "limit", "skip", "forEach", "anyMatch", "allMatch", "noneMatch", "count", "first", "toSet", "join", "groupBy", "sum");
    private static final Set<Integer> DOTS = Set.of(AxolotlLexer.DOT, AxolotlLexer.SAFE_DOT, AxolotlLexer.COLONCOLON);
    private static final Set<Integer> QUIET = Set.of(AxolotlLexer.STRING_LITERAL, AxolotlLexer.CHAR_LITERAL,
            AxolotlLexer.LINE_COMMENT, AxolotlLexer.BLOCK_COMMENT);
    private static final Pattern PIPE_STAGE = Pattern.compile("\\|>\\s*\\w*$");
    // An import being typed, with the qualifier before the last segment as group 1.
    private static final Pattern IMPORT = Pattern.compile("^\\s*import\\s+(?:(?:fn|val)\\s+)?((?:\\w+\\.)*)\\w*$");
    /** The name right after `@`; a qualified one is completed after its dots like any member. */
    private static final Pattern ANNOTATION = Pattern.compile("@\\s*\\w*$");
    private static final Pattern IMPORTED_TYPE = Pattern.compile("^\\s*import\\s+([\\w.]+)\\s*$", Pattern.MULTILINE);

    // The word being typed at a name, whose classes of the JDK, the classpath and the sources are offered.
    private static final Pattern WORD = Pattern.compile("(\\w*)$");
    private static final String OWN = "1";
    private static final String PACKAGE = "2";
    private static final String MODULE = "3";
    private static final String BUILTIN = "4";
    private static final String JAVA = "5";
    private static final String LIBRARY = "6";

    private final Workspace workspace;

    Completions(Workspace workspace) {
        this.workspace = workspace;
    }

    List<CompletionItem> complete(String uri, int line, int character) {
        return completion(uri, line, character).getItems();
    }

    /**
     * incomplete when the classes of the libraries that start like the word typed were offered: a longer or a shorter
     * word has others, which the editor asks for again.
     */
    CompletionList completion(String uri, int line, int character) {
        Document current = workspace.document(uri);
        if (current == null || line < 0 || character < 0 || line >= current.lines.size() || inLiteralOrComment(current, line, character)) {
            return new CompletionList(false, List.of());
        }
        return list(current, workspace.parsed(uri), line, character);
    }

    private static CompletionList complete(List<CompletionItem> items) {
        return new CompletionList(false, items);
    }

    private CompletionList list(Document current, Document parsed, int line, int character) {
        String prefix = current.lines.get(line).substring(0, Math.min(character, current.lines.get(line).length()));
        Pos pos = parsed == null ? null : positionIn(current, parsed, line, character);
        if (PIPE_STAGE.matcher(prefix).find()) {
            return complete(PIPE_STAGES.stream().map(name -> {
                CompletionItem item = new CompletionItem(name);
                item.setKind(CompletionItemKind.Method);
                return item;
            }).toList());
        }
        Matcher imported = IMPORT.matcher(prefix);
        if (imported.matches()) {
            return complete(imported(current, imported.group(1).isEmpty() ? "" : imported.group(1).substring(0, imported.group(1).length() - 1)));
        }
        if (ANNOTATION.matcher(prefix).find()) {
            return complete(annotationTypes(current));
        }
        Token dot = memberDot(current, line, character);
        if (dot != null) {
            List<Receivers.Step> receiver = parsed == null ? null : workspace.receiverSteps(parsed, current, pos, dot);
            boolean methodReference = dot.getType() == AxolotlLexer.COLONCOLON;
            return complete(parsed == null || receiver == null ? List.of() : members(parsed, pos, receiver, methodReference));
        }
        boolean typeOnly = Keywords.typeExpected(current, line, character);
        List<CompletionItem> items = new ArrayList<>();
        if (parsed != null) {
            Map<String, Symbols.Symbol> names = new LinkedHashMap<>();
            List<Symbols.Symbol> visible = Outline.inDeclaration(parsed, pos) ? Symbols.visibleAt(parsed.withPackage(), pos)
                    : Symbols.topLevelSymbols(parsed.withPackage());
            visible.stream().filter(s -> !typeOnly || isType(s)).forEach(s -> names.put(s.name(), s));
            for (Symbols.Symbol symbol : names.values()) {
                CompletionItem item = new CompletionItem(symbol.name());
                item.setInsertText(Keywords.quoted(symbol.name()));
                item.setKind(kind(symbol.kind()));
                item.setSortText((isType(symbol) ? OWN : "0") + symbol.name());
                if (symbol.kind() == Symbols.Kind.FUNCTION && !symbol.function().typeParams().isEmpty()) {
                    // The result type of a generic function says little on its own: `T?`.
                    item.setDetail(Hovers.signature(symbol.function()));
                } else if (symbol.type() != null) {
                    item.setDetail(Symbols.resultCase(symbol) ? new Hovers(workspace).type(parsed, symbol) : Hovers.typeText(symbol.type()));
                }
                items.add(item);
            }
            if (typeOnly) {
                for (Decl.TypeParam parameter : TypeParameters.inScope(parsed.ast, pos)) {
                    CompletionItem item = new CompletionItem(parameter.name());
                    item.setKind(CompletionItemKind.TypeParameter);
                    if (parameter.bound() != null) {
                        item.setDetail(Hovers.typeText(parameter.bound()));
                    }
                    items.add(item);
                }
            }
        }
        Set<String> declared = items.stream().map(CompletionItem::getLabel).collect(Collectors.toSet());
        if (typeOnly) {
            builtinTypes(current).stream().filter(item -> declared.add(item.getLabel())).forEach(items::add);
        }
        boolean incomplete = false;
        if (parsed != null) {
            Matcher word = WORD.matcher(prefix);
            String typed = word.find() ? word.group(1) : "";
            incomplete = classes(current, parsed.packageName(), typed, items, declared);
        }
        if (typeOnly) {
            return new CompletionList(incomplete, items);
        }
        if (parsed != null) {
            items.addAll(0, labels(current, parsed, pos, line, character));
        }
        List<String> keywords = Keywords.at(current, line, character);
        // The prelude's functions are values, which only fit where an expression does.
        for (String name : keywords.contains("null") ? PRELUDE : List.<String>of()) {
            CompletionItem item = new CompletionItem(name);
            item.setKind(CompletionItemKind.Function);
            item.setSortText("0" + name);
            items.add(item);
        }
        for (String keyword : keywords) {
            CompletionItem item = new CompletionItem(keyword);
            item.setKind(CompletionItemKind.Keyword);
            item.setSortText("0" + keyword);
            items.add(item);
        }
        return new CompletionList(incomplete, items);
    }

    /**
     * Adds the classes that a name may be: those of the package, then, for a word that starts with a capital, the public
     * classes of the JDK, the classpath and the sources that start with it, with the import that names them. Returns
     * whether the second were looked for. declared: the names offered already, which hide the classes of the same name.
     */
    private boolean classes(Document current, String pkg, String typed, List<CompletionItem> items, Set<String> declared) {
        JavaModel java = workspace.javaModel(current.module);
        for (TypeElement type : java.classesOf(pkg, pkg)) {
            String name = type.getSimpleName().toString();
            if (!name.contains("$") && declared.add(name)) {
                items.add(classItem(type, PACKAGE, null));
            }
        }
        if (typed.isEmpty() || !Character.isUpperCase(typed.charAt(0))) {
            return false;
        }
        Map<String, TypeElement> found = new LinkedHashMap<>();
        java.sourceClassesStarting(typed).forEach(type -> found.put(type.getQualifiedName().toString(), type));
        Set<String> sources = new HashSet<>(found.keySet());
        for (String qualified : workspace.classIndex(current.module).startingWith(typed)) {
            TypeElement type = found.containsKey(qualified) ? null : java.type(qualified);
            if (type != null && type.getModifiers().contains(Modifier.PUBLIC)) {
                found.put(qualified, type);
            }
        }
        // Classes of one name in several packages are all offered, each with the import that names it.
        Set<String> taken = new HashSet<>(declared);
        for (TypeElement type : found.values()) {
            String name = type.getSimpleName().toString();
            String owner = java.packageOf(type);
            boolean visible = owner.equals("java.lang") || owner.equals("axl.lang") || owner.equals(pkg);
            if (!taken.contains(name)) {
                String qualified = type.getQualifiedName().toString();
                String rank = visible ? BUILTIN : sources.contains(qualified) ? MODULE : qualified.startsWith("java.") ? JAVA : LIBRARY;
                items.add(classItem(type, rank, visible ? null : importEdit(current, type.getQualifiedName().toString())));
                declared.add(name);
            }
        }
        return true;
    }

    private static CompletionItem classItem(TypeElement type, String rank, TextEdit importing) {
        String name = type.getSimpleName().toString();
        CompletionItem item = new CompletionItem(name);
        item.setKind(switch (type.getKind()) {
            case INTERFACE, ANNOTATION_TYPE -> CompletionItemKind.Interface;
            case ENUM -> CompletionItemKind.Enum;
            default -> CompletionItemKind.Class;
        });
        item.setInsertText(Keywords.quoted(name));
        item.setSortText(rank + name);
        item.setDetail(type.getQualifiedName().toString());
        if (importing != null) {
            item.setAdditionalTextEdits(List.of(importing));
        }
        return item;
    }

    /** Adds `import name` among the imports of a document, in order, or after its package line. */
    private static TextEdit importEdit(Document document, String name) {
        List<String> lines = document.lines;
        int packageLine = -1;
        int last = -1;
        int later = -1;
        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i).strip();
            if (text.startsWith("import ")) {
                String imported = text.substring("import ".length()).strip();
                last = i;
                if (later < 0 && !imported.startsWith("fn ") && !imported.startsWith("val ") && imported.compareTo(name) > 0) {
                    later = i;
                }
            } else if (text.startsWith("package ") && packageLine < 0) {
                packageLine = i;
            }
        }
        String statement = "import " + name;
        if (later >= 0) {
            return insert(lines, later, 0, statement + "\n");
        }
        if (last >= 0) {
            return insert(lines, last + 1, 0, statement + "\n");
        }
        return packageLine >= 0 ? insert(lines, packageLine + 1, 0, "\n" + statement + "\n") : insert(lines, 0, 0, statement + "\n\n");
    }

    /** Text at the start of a line; at the end of the last line when the document ends there without a line break. */
    private static TextEdit insert(List<String> lines, int line, int character, String text) {
        if (line < lines.size()) {
            Position at = new Position(line, character);
            return new TextEdit(new Range(at, at), text);
        }
        Position end = new Position(lines.size() - 1, lines.getLast().length());
        return new TextEdit(new Range(end, end), "\n" + text.stripTrailing());
    }

    /**
     * At the start of an argument of a call, `Order(|` or `Order(id = "1", |`: the labels of the parameters of what it
     * calls, the parameter of this argument first.
     */
    private List<CompletionItem> labels(Document current, Document parsed, Pos pos, int line, int character) {
        Token previous = Keywords.previous(current, line, character);
        SignatureHelps.Call call = previous != null && (previous.getType() == AxolotlLexer.LPAREN || previous.getType() == AxolotlLexer.COMMA)
                ? SignatureHelps.callAt(current, line, character) : null;
        if (call == null) {
            return List.of();
        }
        Map<String, CompletionItem> labels = new LinkedHashMap<>();
        List<SignatureHelps.Signature> signatures = new SignatureHelps(workspace).signatures(current, parsed, pos, call.name());
        for (boolean expected : List.of(true, false)) {
            for (SignatureHelps.Signature signature : signatures) {
                for (int i = 0; i < signature.parameters().size(); i++) {
                    String name = signature.name(i);
                    if (name != null && (i == call.argument()) == expected && !labels.containsKey(name)) {
                        CompletionItem item = new CompletionItem(name + " =");
                        item.setKind(CompletionItemKind.Variable);
                        item.setInsertText(Keywords.quoted(name) + " = ");
                        item.setFilterText(name);
                        item.setDetail(signature.parameters().get(i));
                        item.setSortText(String.format("0%03d", labels.size()));
                        if (expected && labels.isEmpty()) {
                            item.setPreselect(true);
                        }
                        labels.put(name, item);
                    }
                }
            }
        }
        return new ArrayList<>(labels.values());
    }

    /**
     * The position in the version that parsed. The line being typed is usually the edited one: the
     * start of the edit on its earlier version sees the names declared before it on that line, as
     * the parameters of a one-line lambda. A new line sees what the end of the line above sees.
     */
    static Pos positionIn(Document current, Document parsed, int line, int character) {
        int[] same = current.linesIn(parsed);
        if (same[line] >= 0) {
            return parsed.pos(same[line], character);
        }
        int above = line - 1;
        while (above >= 0 && same[above] < 0) {
            above--;
        }
        int earlier = above < 0 ? line : same[above] + line - above;
        if (earlier < nextKeptLine(same, line, parsed)) {
            String was = parsed.lines.get(earlier);
            return parsed.pos(earlier, Math.min(character, sharedPrefix(current.lines.get(line), was)));
        }
        return above < 0 ? new Pos(1, 1) : parsed.pos(same[above], parsed.lines.get(same[above]).length());
    }

    /** The line of the parsed version that the first unchanged line after a line is. */
    private static int nextKeptLine(int[] same, int line, Document parsed) {
        for (int i = line + 1; i < same.length; i++) {
            if (same[i] >= 0) {
                return same[i];
            }
        }
        return parsed.lines.size();
    }

    private static int sharedPrefix(String a, String b) {
        int length = 0;
        while (length < a.length() && length < b.length() && a.charAt(length) == b.charAt(length)) {
            length++;
        }
        return length;
    }

    /**
     * The `.`, `?.` or `::` before the member being typed, or null. The cursor is in or after the
     * member's name, which may start a line after the dot; without a name, the dot is on the
     * cursor's line.
     */
    private static Token memberDot(Document document, int line, int character) {
        int column = document.codePointColumn(line, character);
        Token last = null;
        for (Token token : document.tokens) {
            int tokenLine = token.getLine() - 1;
            if (tokenLine > line || tokenLine == line && token.getCharPositionInLine() >= column) {
                break;
            }
            if (token.getChannel() == Token.DEFAULT_CHANNEL) {
                last = token;
            }
        }
        if (last != null && isWord(last)) {
            boolean typed = last.getLine() - 1 == line
                    && last.getCharPositionInLine() + last.getStopIndex() - last.getStartIndex() + 1 >= column;
            last = typed ? document.previous(last) : null;
        } else if (last != null && last.getLine() - 1 != line) {
            return null;
        }
        return last != null && DOTS.contains(last.getType()) ? last : null;
    }

    /** A name, or a keyword typed as far as it goes: `is` of `isEmpty`. */
    private static boolean isWord(Token token) {
        return token.getType() == AxolotlLexer.IDENTIFIER || Character.isLetter(token.getText().codePointAt(0));
    }

    /** Inside a string, a character or a comment, where nothing is completed. */
    private static boolean inLiteralOrComment(Document document, int line, int character) {
        Pos cursor = new Pos(line + 1, document.codePointColumn(line, character) + 1);
        for (Token token : document.tokens) {
            Pos start = Document.start(token);
            if (!Symbols.before(start, cursor) || start.equals(cursor)) {
                break;
            }
            boolean inside = token.getType() == AxolotlLexer.LINE_COMMENT ? start.line() == cursor.line()
                    : !Symbols.before(Document.end(token), cursor);
            if (QUIET.contains(token.getType()) && inside) {
                return true;
            }
        }
        return false;
    }

    /** methodReference: after `::`, where a class takes its static and instance methods. */
    private List<CompletionItem> members(Document document, Pos pos, List<Receivers.Step> receiver, boolean methodReference) {
        JavaModel java = workspace.javaModel(document.module);
        Receivers.Receiver type = Receivers.typeOf(java, document.ast, pos, receiver);
        TypeElement element = JavaModel.elementOf(type.type());
        if (element == null) {
            return List.of();
        }
        String pkg = document.ast.packageName() == null ? "" : document.ast.packageName();
        List<Element> members = new ArrayList<>(java.members(element, type.statics(), pkg));
        if (methodReference) {
            if (type.statics()) {
                members.addAll(java.members(element, false, pkg));
            }
            members.removeIf(m -> m.getKind() != ElementKind.METHOD);
        }
        List<CompletionItem> items = items(members, element);
        if (!type.statics()) {
            withers(document.module, element, items);
        }
        return items;
    }

    /**
     * The withers of a data class of an .axl file, `withRoom(room: String)`, as its file writes them; a private data class
     * has only the ones its file calls in its Java.
     */
    private void withers(Module module, TypeElement element, List<CompletionItem> items) {
        Declarations.TypeAt type = new Declarations(workspace).type(module, element.getQualifiedName().toString());
        if (type == null || !(type.decl() instanceof Decl.DataClass data)) {
            return;
        }
        for (Expr.Param field : data.fields()) {
            String name = Decl.witherName(field.name());
            items.removeIf(item -> name.equals(item.getFilterText()));
            CompletionItem item = new CompletionItem(name + "(" + field.name() + ": " + Hovers.typeText(field.type()) + ")");
            item.setKind(CompletionItemKind.Method);
            item.setInsertText(name);
            item.setFilterText(name);
            item.setSortText("0" + name);
            item.setDetail(Declarations.selfType(data));
            items.add(item);
        }
    }

    /**
     * In an import, after the qualifier typed so far: the packages and classes of a package, or the
     * nested classes and static members of a class.
     */
    private List<CompletionItem> imported(Document document, String qualifier) {
        JavaModel java = workspace.javaModel(document.module);
        String pkg = Workspace.packageName(document.text);
        TypeElement type = qualifier.isEmpty() ? null : java.type(qualifier);
        if (type != null) {
            return items(java.members(type, true, pkg), null);
        }
        List<CompletionItem> items = new ArrayList<>();
        for (String name : java.subpackages(qualifier)) {
            CompletionItem item = new CompletionItem(name);
            item.setKind(CompletionItemKind.Module);
            items.add(item);
        }
        items.addAll(items(new ArrayList<>(java.classesOf(qualifier, pkg)), null));
        return items;
    }

    /**
     * After `@`: the annotation types among the imports, in the file's package and in java.lang. The
     * imports are read from the text, since a bare `@` keeps the file from parsing.
     */
    private List<CompletionItem> annotationTypes(Document document) {
        String pkg = Workspace.packageName(document.text);
        JavaModel java = workspace.javaModel(document.module);
        List<TypeElement> types = new ArrayList<>();
        Matcher imports = IMPORTED_TYPE.matcher(document.text);
        while (imports.find()) {
            TypeElement type = java.type(imports.group(1));
            if (type != null) {
                types.add(type);
            }
        }
        types.addAll(java.classesOf(pkg, pkg));
        types.addAll(java.classesOf("java.lang", pkg));
        Set<String> seen = new HashSet<>();
        List<CompletionItem> items = new ArrayList<>();
        for (TypeElement type : types) {
            if (type.getKind() == ElementKind.ANNOTATION_TYPE && seen.add(type.getSimpleName().toString())) {
                CompletionItem item = new CompletionItem(type.getSimpleName().toString());
                item.setKind(CompletionItemKind.Interface);
                item.setDetail(type.getQualifiedName().toString());
                items.add(item);
            }
        }
        return items;
    }

    /** The types every file sees: Axolotl's own and the classes of java.lang. */
    private List<CompletionItem> builtinTypes(Document document) {
        String pkg = Workspace.packageName(document.text);
        List<String> names = new ArrayList<>(BUILTIN_TYPES);
        workspace.javaModel(document.module).classesOf("java.lang", pkg).forEach(t -> names.add(t.getSimpleName().toString()));
        return names.stream().distinct().map(name -> {
            CompletionItem item = new CompletionItem(name);
            item.setKind(CompletionItemKind.Class);
            item.setSortText(BUILTIN + name);
            return item;
        }).toList();
    }

    /** owner: the type whose members these are, whose own come before the inherited ones and those of Object; null for no order. */
    private static List<CompletionItem> items(List<Element> members, TypeElement owner) {
        List<CompletionItem> items = new ArrayList<>();
        for (Element member : members) {
            CompletionItem item = new CompletionItem(member.getSimpleName().toString());
            if (owner != null) {
                Element declaring = member.getEnclosingElement();
                boolean object = declaring instanceof TypeElement t && t.getQualifiedName().contentEquals("java.lang.Object");
                item.setSortText((declaring.equals(owner) ? "0" : object ? "2" : "1") + member.getSimpleName());
            }
            item.setKind(member.getKind() == ElementKind.METHOD ? CompletionItemKind.Method
                    : member instanceof TypeElement ? CompletionItemKind.Class : CompletionItemKind.Field);
            item.setLabel(JavaModel.signature(member));
            item.setInsertText(Keywords.quoted(member.getSimpleName().toString()));
            item.setFilterText(member.getSimpleName().toString());
            item.setDetail(JavaModel.typeOf(member));
            items.add(item);
        }
        return items;
    }

    private static boolean isType(Symbols.Symbol symbol) {
        return symbol.kind() == Symbols.Kind.TYPE || symbol.kind() == Symbols.Kind.DECLARED_TYPE;
    }

    private static CompletionItemKind kind(Symbols.Kind kind) {
        return switch (kind) {
            case FUNCTION, IMPORTED_FUNCTION -> CompletionItemKind.Function;
            case VALUE, IMPORTED_VALUE -> CompletionItemKind.Constant;
            case TYPE, DECLARED_TYPE -> CompletionItemKind.Class;
            case PARAMETER, LOCAL, VARIABLE -> CompletionItemKind.Variable;
        };
    }
}

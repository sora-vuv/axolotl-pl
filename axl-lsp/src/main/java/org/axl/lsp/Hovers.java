package org.axl.lsp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeMirror;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.MarkupKind;

/** The declaration or inferred type, its source documentation, and the Java generated from the line. */
final class Hovers {

    private static final int MAX_JAVA_LINES = 20;
    private static final int MAX_JAVA_LINE = 200;

    private final Workspace workspace;
    private final Declarations declarations;
    private final SourceDocs docs;

    Hovers(Workspace workspace) {
        this.workspace = workspace;
        this.declarations = new Declarations(workspace);
        this.docs = new SourceDocs(workspace);
    }

    /** While the text does not parse, an earlier version answers for the lines that are unchanged. */
    Hover hover(String uri, int line, int character) {
        Document current = workspace.document(uri);
        Document document = workspace.parsed(uri);
        if (current == null || document == null || line < 0 || character < 0) {
            return null;
        }
        line = current.sameLineIn(document, line);
        if (line < 0) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        Token token = document.tokenAt(line, character);
        String axl = token != null && token.getType() == AxolotlLexer.IDENTIFIER ? axl(document, token) : null;
        if (axl != null) {
            parts.add("```axl\n" + axl + "\n```");
            String documentation = docs.at(document, line, character);
            if (!documentation.isEmpty()) {
                parts.add(documentation);
            }
        }
        String java = generatedJava(document.translation.unit(), line + 1);
        if (!java.isEmpty()) {
            parts.add("Generated Java:\n```java\n" + java + "\n```");
        }
        return parts.isEmpty() ? null : new Hover(new MarkupContent(MarkupKind.MARKDOWN, String.join("\n\n", parts)));
    }

    /**
     * The parameter a label names, a member, a type parameter, a name in scope, a field or constant being declared, or a
     * class of the package; null if none.
     */
    private String axl(Document document, Token token) {
        Import imported = document.ast.imports().stream().filter(i -> i.pos().line() == token.getLine()).findFirst().orElse(null);
        if (imported != null) {
            return importSegment(document, imported, token);
        }
        if (Labels.isLabel(document, token)) {
            return Labels.parameterText(new SignatureHelps(workspace), document, token);
        }
        if (Labels.isAnnotationElement(document, token)) {
            return null;
        }
        Supplier<List<String>> argumentTypes = () -> workspace.argumentTypes(document, token);
        if (Document.memberOperator(document.previous(token))) {
            Declarations.Found member = declarations.member(document, token, argumentTypes);
            if (member != null) {
                return member.hiddenFrom(document, Document.start(token)) ? null : member.text();
            }
            if (document.methodReference(token)) {
                JavaModel java = workspace.javaModel(document.module);
                ExecutableElement method = java.calledMethod(document, token);
                if (method == null || !(method.getEnclosingElement() instanceof TypeElement owner)) {
                    return null;
                }
                return javaMemberText(java, owner.asType(), method) + "\n// " + owner.getQualifiedName();
            }
            return javaMember(document, token, argumentTypes);
        }
        if (document.previous(token) != null && document.previous(token).getType() == AxolotlLexer.PIPE
                && PIPE_STAGES.containsKey(token.getText())) {
            return pipeStage(document, token);
        }
        TypeParameters.Owner owner = TypeParameters.ownerOf(document.ast, Document.start(token), token.getText());
        if (owner != null) {
            // A type parameter is explained by the declaration that takes it.
            return declaration(owner.declaring());
        }
        Symbols.Symbol symbol = Symbols.lookup(document.ast, Document.start(token), token.getText(), argumentTypes);
        if (symbol != null) {
            return describe(document, symbol);
        }
        Declarations.Found declared = Declarations.declaredAt(document, token);
        if (declared != null) {
            return declared.text();
        }
        String sibling = siblingClass(document, token.getText());
        return sibling != null ? sibling : javaType(document, token.getText());
    }

    /** A segment of an import: the class, function or value it ends with, or a class of the path; nothing for a package. */
    private String importSegment(Document document, Import imported, Token token) {
        String line = document.lines.get(token.getLine() - 1);
        int start = line.indexOf(imported.name());
        int end = document.utf16Column(token.getLine() - 1, token.getCharPositionInLine() + token.getStopIndex() - token.getStartIndex() + 1);
        if (start < 0 || end <= start) {
            return null;
        }
        String path = line.substring(start, end);
        boolean last = path.equals(imported.name());
        if (last && imported.kind() != Import.Kind.TYPE) {
            String owner = imported.name().substring(0, imported.name().lastIndexOf('.'));
            Declarations.Found member = declarations.memberOf(document.module, owner, imported.simpleName(), () -> null);
            return member != null ? member.text() : importedJavaMember(document, imported, owner);
        }
        Declarations.TypeAt type = declarations.type(document.module, path);
        if (type != null) {
            return type.decl() != null ? declaration(type.decl()) : "class " + path.substring(path.lastIndexOf('.') + 1);
        }
        TypeElement java = workspace.javaModel(document.module).type(path);
        return java == null ? null : typeText(java);
    }

    /** The methods of a name, or the field, that an import takes from a Java class, a few of the overloads. */
    private String importedJavaMember(Document document, Import imported, String owner) {
        JavaModel java = workspace.javaModel(document.module);
        TypeElement type = java.type(owner);
        String name = imported.simpleName();
        List<Element> members = type == null ? List.of() : java.members(type, true, document.packageName()).stream()
                .filter(m -> m.getSimpleName().contentEquals(name)).limit(3).toList();
        if (members.isEmpty()) {
            return "import " + (imported.kind() == Import.Kind.FN ? "fn " : "val ") + imported.name();
        }
        return members.stream().map(m -> javaMemberText(java, type.asType(), m)).collect(Collectors.joining("\n")) + "\n// " + owner;
    }

    /** A field, constant, method or nested type of a Java class after a dot, as Axolotl writes it, with the class that declares it. */
    private String javaMember(Document document, Token name, Supplier<List<String>> argumentTypes) {
        List<Receivers.Step> steps = workspace.receiverSteps(document, document, null, document.previous(name));
        if (steps == null || steps.isEmpty()) {
            return null;
        }
        JavaModel java = workspace.javaModel(document.module);
        Receivers.Receiver receiver = Receivers.typeOf(java, document.ast, Document.start(name), steps);
        TypeElement owner = JavaModel.elementOf(receiver.type());
        if (owner == null) {
            // A class written with its package: `java.util.List`.
            String qualified = steps.stream().map(Receivers.Step::name).collect(Collectors.joining(".")) + "." + name.getText();
            TypeElement type = steps.stream().allMatch(s -> s.arguments() == null) ? java.type(qualified) : null;
            return type == null ? null : typeText(type);
        }
        Element member = java.member(document.ast, owner, name.getText(), argumentTypes.get());
        if (member == null && receiver.statics()) {
            TypeElement nested = java.nestedType(owner, name.getText());
            return nested == null ? null : typeText(nested);
        }
        if (member == null) {
            return null;
        }
        String declaring = ((TypeElement) member.getEnclosingElement()).getQualifiedName().toString();
        return javaMemberText(java, receiver.type(), member) + "\n// " + declaring;
    }

    private static String javaMemberText(JavaModel java, TypeMirror receiver, Element member) {
        if (member instanceof ExecutableElement method) {
            SignatureHelps.Signature signature = SignatureHelps.javaSignature(method, method.getSimpleName().toString(),
                    java.asMember(receiver, method) instanceof ExecutableType type ? type : null);
            return "fn " + signature.before() + "(" + String.join(", ", signature.parameters()) + ")" + signature.after();
        }
        String name = member.getSimpleName().toString();
        if (member.getKind() == ElementKind.ENUM_CONSTANT) {
            return name + ": " + member.getEnclosingElement().getSimpleName();
        }
        String keyword = member.getModifiers().contains(Modifier.FINAL) ? "val " : "var ";
        return keyword + name + ": " + JavaModel.display(java.asMember(receiver, member));
    }

    /** A class named in the file by import, by its package or by java.lang, such as `String` or `HashMap`. */
    private String javaType(Document document, String name) {
        JavaModel java = workspace.javaModel(document.module);
        TypeElement type = java.resolveType(document.ast, new TypeRef(new Pos(0, 0), name, List.of(), false, List.of()));
        return type == null ? null : typeText(type);
    }

    /** `class HashMap<K, V>`, `interface List<E>`, with the qualified name of the class. */
    private static String typeText(TypeElement type) {
        String keyword = switch (type.getKind()) {
            case INTERFACE -> "interface";
            case ANNOTATION_TYPE -> "annotation class";
            case ENUM -> "enum";
            default -> "class";
        };
        String parameters = type.getTypeParameters().isEmpty() ? ""
                : type.getTypeParameters().stream().map(p -> p.getSimpleName().toString()).collect(Collectors.joining(", ", "<", ">"));
        return keyword + " " + type.getSimpleName() + parameters + "\n// " + type.getQualifiedName();
    }

    // What a stage of a pipe does and what it gives, as the language reference describes them.
    private static final Map<String, String> PIPE_STAGES = Map.ofEntries(
            Map.entry("filter", "filter { }: keeps the elements for which the lambda is true; a List of the same elements"),
            Map.entry("map", "map { }: replaces each element by the lambda's result; a List of the results"),
            Map.entry("flatMap", "flatMap { }: puts the collection the lambda gives for each element in its place; a List"),
            Map.entry("mapResult", "mapResult { }: maps every element to a Result; the first Err is returned from the function"),
            Map.entry("peek", "peek { }: runs the lambda on each element and keeps the elements; a List of the same elements"),
            Map.entry("sorted", "sorted, sorted(comparator), sorted { a, b -> }: natural order, a Comparator or a comparison; a List"),
            Map.entry("distinct", "distinct: drops the elements equal to an earlier one; a List"),
            Map.entry("limit", "limit(n): the first n elements; a List"),
            Map.entry("skip", "skip(n): all but the first n elements; a List"),
            Map.entry("forEach", "forEach { }: runs the lambda on each element; ends the pipe, with no value"),
            Map.entry("anyMatch", "anyMatch { }: whether the lambda is true for some element; ends the pipe with a Boolean"),
            Map.entry("allMatch", "allMatch { }: whether the lambda is true for every element; ends the pipe with a Boolean"),
            Map.entry("noneMatch", "noneMatch { }: whether the lambda is true for no element; ends the pipe with a Boolean"),
            Map.entry("count", "count: the number of elements; ends the pipe with a Long"),
            Map.entry("first", "first: the first element, or null for none; ends the pipe with the element type, nullable"),
            Map.entry("toSet", "toSet: the elements as a Set in element order; ends the pipe"),
            Map.entry("join", "join, join(separator): the toString of each element, joined; ends the pipe with a String"),
            Map.entry("groupBy", "groupBy { }: the elements by the lambda's result, in element order; ends the pipe with a Map<K, List<T>>"),
            Map.entry("sum", "sum: the sum of Int, Long or Double elements, 0 for none; ends the pipe with that type"));

    /** The stage after `|>`, with the type of the element it takes when its lambda says it. */
    private String pipeStage(Document document, Token stage) {
        String text = PIPE_STAGES.get(stage.getText());
        Token open = document.next(stage);
        Token inLambda = open == null ? null : lambdaElement(document, open);
        if (inLambda == null) {
            return text;
        }
        Symbols.Symbol element = Symbols.lookup(document.ast, Document.end(inLambda), "it");
        return element == null ? text : text + "\nit: " + type(document, element);
    }

    /** The first token inside the braces of a stage's lambda that takes `it`, `{ it`; null for no lambda or one with parameters. */
    private static Token lambdaElement(Document document, Token after) {
        Token first = after.getType() == AxolotlLexer.LBRACE ? document.next(after) : null;
        Token second = first == null ? null : document.next(first);
        boolean parameters = first != null && second != null && first.getType() == AxolotlLexer.IDENTIFIER
                && (second.getType() == AxolotlLexer.ARROW || second.getType() == AxolotlLexer.COMMA);
        return first == null || first.getType() == AxolotlLexer.RBRACE || parameters ? null : first;
    }

    /** A class of another file of the package, such as `Counter` in `Counter.start()`. */
    private String siblingClass(Document document, String name) {
        String pkg = document.ast.packageName() == null ? "" : document.ast.packageName();
        Declarations.TypeAt type = declarations.type(document.module, pkg.isEmpty() ? name : pkg + "." + name);
        if (type == null) {
            return null;
        }
        return type.decl() != null ? declaration(type.decl()) : "class " + name;
    }

    private String describe(Document document, Symbols.Symbol symbol) {
        return switch (symbol.kind()) {
            case FUNCTION -> signature(symbol.function());
            case VALUE -> "val " + symbol.name() + ": " + type(document, symbol);
            case IMPORTED_FUNCTION -> "import fn " + symbol.imported().name();
            case IMPORTED_VALUE -> "import val " + symbol.imported().name()
                    + (Symbols.resultCase(symbol) ? ": " + type(document, symbol) : "");
            case TYPE -> {
                // A class of the package is imported for its members written `Outer.Member`; show the class.
                String name = symbol.imported().name();
                String pkg = document.ast.packageName() == null ? "" : document.ast.packageName();
                String sibling = name.equals(pkg.isEmpty() ? symbol.name() : pkg + "." + symbol.name())
                        ? siblingClass(document, symbol.name()) : null;
                yield sibling != null ? sibling : "import " + name;
            }
            case DECLARED_TYPE -> declaration(Symbols.topLevel(document.ast, symbol.name(), () -> null));
            case PARAMETER, LOCAL, VARIABLE -> {
                Decl.Function fn = symbol.function();
                if (symbol.kind() == Symbols.Kind.PARAMETER && fn != null && fn.vararg() && fn.params().getLast().pos().equals(symbol.pos())) {
                    yield vararg(fn.params().getLast());
                }
                String keyword = symbol.kind() == Symbols.Kind.VARIABLE ? (isLate(document, symbol) ? "late var " : "var ")
                        : symbol.kind() == Symbols.Kind.LOCAL ? "val " : "";
                yield keyword + symbol.name() + ": " + type(document, symbol);
            }
        };
    }

    /** A `late var` property of a class of the document. */
    private static boolean isLate(Document document, Symbols.Symbol symbol) {
        return document.ast != null && document.ast.decls().stream().filter(d -> d instanceof Decl.ClassDecl)
                .flatMap(d -> ((Decl.ClassDecl) d).properties().stream())
                .anyMatch(p -> p.isLate() && p.namePos().equals(symbol.pos()));
    }

    String type(Document document, Symbols.Symbol symbol) {
        if (symbol.type() != null && !Symbols.resultCase(symbol)) {
            return typeText(symbol.type());
        }
        JavaModel java = workspace.javaModel(document.module);
        String text = JavaModel.display(java.valueType(document.ast, symbol));
        boolean nullable = !Symbols.resultCase(symbol) && java.isNullable(document.ast, symbol)
                || symbol.origin() == Symbols.Origin.RESULT_COMPLEMENT && JavaModel.isNullable(java.typeOf(document.ast, symbol));
        return !text.endsWith("?") && nullable ? text + "?" : text;
    }

    static String declaration(Decl decl) {
        String visibility = decl.isPrivate() ? "private " : "";
        return switch (decl) {
            case Decl.DataClass data -> visibility + "data class " + data.name() + TypeParameters.text(data.typeParams())
                    + fields(data.fields()) + supertypes(data.supertypes(), false)
                    + body(Stream.concat(data.constructors().stream().map(Hovers::constructor),
                    data.methods().stream().map(Hovers::signature)).toList());
            case Decl.Interface iface -> visibility + (iface.isSealed() ? "sealed " : "") + "interface " + iface.name()
                    + TypeParameters.text(iface.typeParams()) + supertypes(iface.supertypes(), false) + interfaceBody(iface);
            case Decl.ClassDecl classDecl -> visibility + "class " + classDecl.name() + TypeParameters.text(classDecl.typeParams())
                    + (classDecl.constructorPos() == null ? "" : " " + primaryModifiers(classDecl) + "constructor")
                    + classDecl.parameters().stream()
                    .map(p -> (p.isPrivate() ? "private " : "") + (p.mutable() ? "var " : "val ") + p.name() + ": " + typeText(p.type()))
                    .collect(Collectors.joining(", ", "(", ")"))
                    + supertypes(classDecl.supertypes(), classDecl.superArgs() != null)
                    + body(classDecl.constructors().stream().map(Hovers::constructor).toList());
            case Decl.EnumDecl enumeration -> visibility + "enum " + enumeration.name()
                    + (enumeration.fields().isEmpty() ? "" : fields(enumeration.fields())) + supertypes(enumeration.supertypes(), false)
                    + body(enumeration.methods().stream().map(Hovers::signature).toList());
            case Decl.Function fn -> signature(fn);
            case Decl.Value value -> "val " + value.name();
        };
    }

    /** `(val x: Int, val y: Int)`: the fields of a data class or an enum. */
    private static String fields(List<Expr.Param> fields) {
        return fields.stream().map(f -> "val " + f.name() + ": " + typeText(f.type())).collect(Collectors.joining(", ", "(", ")"));
    }

    /** The values and methods an interface requires, one to a line; nothing for an interface that requires none. */
    private static String interfaceBody(Decl.Interface iface) {
        List<String> lines = new ArrayList<>();
        iface.members().forEach(m -> lines.add("val " + m.name() + ": " + typeText(m.type())));
        iface.methods().forEach(m -> lines.add(signature(m)));
        return body(lines);
    }

    /** Members in braces, one to a line; nothing for none. */
    private static String body(List<String> lines) {
        return lines.isEmpty() ? "" : lines.stream().map(l -> "    " + l).collect(Collectors.joining("\n", " {\n", "\n}"));
    }

    /** `: Shape, Other`; extended: the first supertype is a Java class extended with constructor arguments, shown as `Thread(...)`. */
    private static String supertypes(List<TypeRef> supertypes, boolean extended) {
        List<String> names = new ArrayList<>();
        for (TypeRef type : supertypes) {
            names.add(typeText(type) + (extended && names.isEmpty() ? "(...)" : ""));
        }
        return names.isEmpty() ? "" : " : " + String.join(", ", names);
    }

    /** `constructor(opt: String?, description: String?)`, the other ways to create a class. */
    static String constructor(Decl.Constructor constructor) {
        return (constructor.isPrivate() ? "private " : "") + "constructor" + parameters(constructor.params(), constructor.vararg());
    }

    /** `private constructor(partial: Boolean)`: the constructor that the parameters of a class make, as its header writes it. */
    static String primaryConstructor(Decl.ClassDecl classDecl) {
        return primaryModifiers(classDecl) + "constructor" + primaryParameters(classDecl);
    }

    /** `(partial: Boolean)`: the class's parameters, as the constructor they make takes them. */
    static String primaryParameters(Decl.ClassDecl classDecl) {
        return classDecl.parameters().stream().map(p -> p.name() + ": " + typeText(p.type())).collect(Collectors.joining(", ", "(", ")"));
    }

    /** `@Deprecated private `: the annotations and visibility of the constructor of a class's header. */
    private static String primaryModifiers(Decl.ClassDecl classDecl) {
        return classDecl.constructorAnnotations().stream().map(a -> "@" + a.name() + (a.args().isEmpty() ? " " : "(...) "))
                .collect(Collectors.joining()) + (classDecl.privateConstructor() ? "private " : "");
    }

    /** `(a: String, b: Int)`: the parameters of a function or a constructor. */
    static String parameters(List<Expr.Param> params, boolean vararg) {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < params.size(); i++) {
            Expr.Param p = params.get(i);
            texts.add(vararg && i == params.size() - 1 ? vararg(p) : p.name() + ": " + typeText(p.type()));
        }
        return "(" + String.join(", ", texts) + ")";
    }

    /** `vararg ids: String`, as it is written, for the parameter whose type is the `List<String>` the body reads. */
    static String vararg(Expr.Param p) {
        return "vararg " + p.name() + ": " + typeText(Decl.elementType(p));
    }

    static String signature(Decl.Function fn) {
        String result = fn.returnType() == null ? "" : " -> " + typeText(fn.returnType());
        return (fn.isPrivate() ? "private " : "") + "fn " + fn.name() + TypeParameters.text(fn.typeParams())
                + parameters(fn.params(), fn.vararg()) + result;
    }

    static String typeText(TypeRef type) {
        String args = type.args().isEmpty() ? ""
                : type.args().stream().map(Hovers::typeText).collect(Collectors.joining(", ", "<", ">"));
        return type.name() + args + (type.nullable() ? "?" : "");
    }

    /**
     * The Java lines generated from one .axl line, without their indentation, cut to a size that a
     * hover can show: a long line would otherwise be sent and rendered whole.
     */
    static String generatedJava(GeneratedUnit unit, int axlLine) {
        if (unit == null) {
            return "";
        }
        String[] lines = unit.javaSource().split("\n");
        List<String> result = new ArrayList<>();
        for (int javaLine = 1; javaLine <= lines.length; javaLine++) {
            if (unit.lineMap().axlLine(javaLine) != axlLine) {
                continue;
            }
            if (result.size() == MAX_JAVA_LINES) {
                result.add("...");
                break;
            }
            String line = lines[javaLine - 1].strip();
            result.add(line.length() > MAX_JAVA_LINE ? line.substring(0, MAX_JAVA_LINE) + " ..." : line);
        }
        return String.join("\n", result);
    }
}

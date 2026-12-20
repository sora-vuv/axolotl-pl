package org.axl.lsp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.ParameterInformation;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureInformation;
import org.eclipse.lsp4j.jsonrpc.messages.Tuple;

/**
 * Signature help: the parameters of the functions, methods and constructors a call may be of, with the one the cursor
 * is at. Axolotl declarations show as they are written; Java methods with Axolotl's type names and the parameter
 * names javac knows, which come from Java sources and from classes compiled with `-parameters`.
 */
final class SignatureHelps {

    /**
     * A signature: what comes before the parentheses, the parameters, and what comes after; java: of a Java method or
     * constructor, whose parameter types are types.
     */
    record Signature(String before, List<String> parameters, String after, boolean vararg, boolean java, List<TypeMirror> types) {
        Signature(String before, List<String> parameters, String after, boolean vararg) {
            this(before, parameters, after, vararg, false, null);
        }

        /** Whether the signature takes an argument at an index. */
        boolean takes(int index) {
            return index < parameters.size() || vararg && !parameters.isEmpty();
        }

        /** Whether the signature takes a number of arguments, the last of which may be many for a vararg. */
        boolean takesAll(int count) {
            return count == parameters.size() || vararg && count >= parameters.size() - 1;
        }

        /** The name of the parameter at an index, which a label of its argument writes; null for a Java method, which takes none. */
        String name(int index) {
            if (java) {
                return null;
            }
            String parameter = parameters.get(index).replaceFirst("^vararg ", "");
            int colon = parameter.indexOf(": ");
            return colon < 0 ? null : parameter.substring(0, colon);
        }
    }

    /** The name of a call and the argument the cursor is in. */
    record Call(Token name, int argument) {}

    // javac names the parameters of a class file compiled without `-parameters` arg0, arg1, ...
    private static final Pattern UNKNOWN_NAME = Pattern.compile("arg\\d+");

    private final Workspace workspace;
    private final Declarations declarations;

    SignatureHelps(Workspace workspace) {
        this.workspace = workspace;
        this.declarations = new Declarations(workspace);
    }

    /** Null outside the parentheses of a call, or for a call whose signatures are not known. */
    SignatureHelp help(String uri, int line, int character) {
        Document current = workspace.document(uri);
        Document parsed = workspace.parsed(uri);
        if (current == null || parsed == null || line < 0 || line >= current.lines.size()) {
            return null;
        }
        Call call = callAt(current, line, character);
        if (call == null) {
            return null;
        }
        Pos pos = Completions.positionIn(current, parsed, line, character);
        List<Signature> signatures = new ArrayList<>(signatures(current, parsed, pos, call.name()));
        if (signatures.isEmpty()) {
            return null;
        }
        signatures.sort(Comparator.comparingInt(s -> s.parameters().size()));
        List<String> arguments = workspace.argumentTypes(parsed, current, call.name(), pos);
        Document.Arguments written = current.arguments(call.name());
        JavaModel java = workspace.javaModel(parsed.module);
        int active = 0;
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < signatures.size(); i++) {
            int score = fit(java, parsed.ast, signatures.get(i), call.argument(), written != null && written.closed() ? written.list().size() : -1,
                    arguments);
            if (score > best) {
                active = i;
                best = score;
            }
        }
        List<SignatureInformation> information = signatures.stream().map(SignatureHelps::information).toList();
        Signature chosen = signatures.get(active);
        int parameter = chosen.vararg() ? Math.min(call.argument(), chosen.parameters().size() - 1) : call.argument();
        return new SignatureHelp(information, active, parameter);
    }

    /**
     * Higher for a better fit: a signature that takes as many arguments as the call has, when it is closed, else one that
     * takes the argument at the cursor, then one whose parameters the arguments with a known type fit; of equal ones the one
     * with fewer parameters. count: the number of arguments of a closed call, else -1.
     */
    private static int fit(JavaModel java, SourceFile file, Signature signature, int argument, int count, List<String> arguments) {
        // The cursor in an argument not written yet, `f(a, |)`, is where one more is wanted.
        int score = (argument < count ? signature.takesAll(count) : signature.takes(argument)) ? 1000 : 0;
        for (int i = 0; arguments != null && i < arguments.size() && (i < signature.parameters().size() || signature.vararg()); i++) {
            if (arguments.get(i) == null) {
                continue;
            }
            int index = Math.min(i, signature.parameters().size() - 1);
            if (signature.types() != null) {
                int fits = java.fits(file, arguments.get(i), parameterType(signature, index, i));
                score += fits == 0 ? -10 : 9 + fits;
            } else {
                String parameter = signature.parameters().get(index);
                String type = parameter.substring(parameter.indexOf(": ") + 1).strip().replace("?", "");
                score += arguments.get(i).equals(type) ? 10 : -10;
            }
        }
        return score;
    }

    /** The type the argument number i goes to, which for the arguments of a vararg is the type of its elements. */
    private static TypeMirror parameterType(Signature signature, int index, int argument) {
        TypeMirror type = signature.types().get(index);
        return signature.vararg() && argument >= index && type instanceof ArrayType array ? array.getComponentType() : type;
    }

    /**
     * The name before the innermost `(` that is open at the cursor, and how many commas of its arguments come before the
     * cursor; null when the cursor is in no parentheses of a call, or in a lambda inside them.
     */
    static Call callAt(Document document, int line, int character) {
        int column = document.codePointColumn(line, character);
        int index = document.firstTokenFrom(new Pos(line + 1, column + 1));
        int depth = 0;
        int commas = 0;
        for (int i = index - 1; i >= 0; i--) {
            Token token = document.tokens.get(i);
            if (token.getChannel() != Token.DEFAULT_CHANNEL) {
                continue;
            }
            if (token.getType() == AxolotlLexer.GT) {
                Token start = document.witnessStart(token);
                if (start != null) { i = start.getTokenIndex(); continue; }
            }
            switch (token.getType()) {
                case AxolotlLexer.RPAREN, AxolotlLexer.RBRACE -> depth++;
                case AxolotlLexer.LBRACE -> {
                    if (depth == 0) {
                        return null;
                    }
                    depth--;
                }
                case AxolotlLexer.LPAREN -> {
                    if (depth == 0) {
                        Token name = callee(document, token);
                        return name == null ? null : new Call(name, commas);
                    }
                    depth--;
                }
                case AxolotlLexer.COMMA -> commas += depth == 0 ? 1 : 0;
                default -> { }
            }
        }
        return null;
    }

    /**
     * The name a `(` calls: the token before it, before the type arguments of `ArrayList<String>(`; null for the
     * parameters of a function or class being declared and for the arguments of an annotation.
     */
    private static Token callee(Document document, Token open) {
        Token before = document.previous(open);
        if (before != null && before.getType() == AxolotlLexer.GT) {
            int depth = 0;
            for (Token token = before; token != null; token = document.previous(token)) {
                if (token.getType() == AxolotlLexer.GT) {
                    depth++;
                } else if (token.getType() == AxolotlLexer.LT && --depth == 0) {
                    before = document.previous(token);
                    break;
                }
            }
        }
        Token keyword = before == null ? null : document.previous(before);
        boolean declared = keyword != null && (keyword.getType() == AxolotlLexer.FN || keyword.getType() == AxolotlLexer.CLASS
                || keyword.getType() == AxolotlLexer.ENUM);
        return before != null && before.getType() == AxolotlLexer.IDENTIFIER && !declared && !annotation(document, before) ? before : null;
    }

    /** Whether a name is that of an annotation: `@Size(` or `@jakarta.validation.constraints.Size(`. */
    static boolean annotation(Document document, Token name) {
        Token before = document.previous(name);
        while (before != null && before.getType() == AxolotlLexer.DOT && document.previous(before) != null
                && document.previous(before).getType() == AxolotlLexer.IDENTIFIER) {
            before = document.previous(document.previous(before));
        }
        return before != null && before.getType() == AxolotlLexer.AT;
    }

    /** The signatures a call by a name may be of; current: the text the name is in, parsed: its version that parsed. */
    List<Signature> signatures(Document current, Document parsed, Pos pos, Token name) {
        Token dot = current.previous(name);
        JavaModel java = workspace.javaModel(parsed.module);
        if (dot != null && (dot.getType() == AxolotlLexer.DOT || dot.getType() == AxolotlLexer.SAFE_DOT)) {
            List<Receivers.Step> steps = workspace.receiverSteps(parsed, current, pos, dot);
            if (steps == null || steps.isEmpty()) {
                return List.of();
            }
            Receivers.Receiver receiver = Receivers.typeOf(java, parsed.ast, pos, steps);
            TypeElement owner = JavaModel.elementOf(receiver.type());
            if (owner == null) {
                return List.of();
            }
            TypeElement nested = receiver.statics() ? java.nestedType(owner, name.getText()) : null;
            return nested != null ? javaConstructors(java, nested) : methods(parsed.module, java, receiver.type(), owner, name.getText());
        }
        List<Symbols.Symbol> visible = Symbols.visibleAt(parsed.withPackage(), pos).stream()
                .filter(s -> s.name().equals(name.getText())).toList();
        List<Signature> functions = visible.stream().filter(s -> s.kind() == Symbols.Kind.FUNCTION)
                .map(s -> function(s.function())).toList();
        if (!functions.isEmpty()) {
            return functions;
        }
        Symbols.Symbol symbol = visible.isEmpty() ? null : visible.getLast();
        if (symbol != null && symbol.kind() == Symbols.Kind.IMPORTED_FUNCTION) {
            String imported = symbol.imported().name();
            TypeElement owner = java.type(imported.substring(0, imported.lastIndexOf('.')));
            return owner == null ? List.of() : methods(parsed.module, java, owner.asType(), owner, name.getText());
        }
        if (symbol != null && symbol.kind() != Symbols.Kind.TYPE && symbol.kind() != Symbols.Kind.DECLARED_TYPE) {
            return List.of();
        }
        TypeElement type = java.resolveType(parsed.ast, name.getText());
        if (type == null) {
            return List.of();
        }
        Declarations.TypeAt axl = declarations.type(parsed.module, type.getQualifiedName().toString());
        return axl != null && axl.decl() != null ? constructors(axl.decl()) : javaConstructors(java, type);
    }

    /** The methods of a name of an .axl type as they are written, of other types as javac sees them. */
    private List<Signature> methods(Module module, JavaModel java, TypeMirror receiver, TypeElement owner, String name) {
        Declarations.TypeAt axl = declarations.type(module, owner.getQualifiedName().toString());
        if (axl != null) {
            List<Decl.Function> declared = new ArrayList<>();
            if (axl.decl() != null) {
                methodsOf(axl.decl()).stream().filter(m -> m.name().equals(name)).forEach(declared::add);
            }
            Expr.Param field = axl.decl() instanceof Decl.DataClass data ? Declarations.witherField(data, name) : null;
            if (declared.isEmpty() && field != null) {
                Decl.DataClass data = (Decl.DataClass) axl.decl();
                return List.of(new Signature("fn " + name, parameters(List.of(field), false), " -> " + Declarations.selfType(data), false));
            }
            boolean fileClass = axl.decl() == null || axl.decl().name().equals(axl.document().ast.className());
            if (fileClass) {
                axl.document().ast.decls().stream().filter(d -> d instanceof Decl.Function && d.name().equals(name))
                        .forEach(d -> declared.add((Decl.Function) d));
            }
            if (!declared.isEmpty()) {
                return declared.stream().map(SignatureHelps::function).toList();
            }
        }
        return java.methods(owner, name).stream().map(m -> javaSignature(m, m.getSimpleName().toString(),
                java.asMember(receiver, m) instanceof ExecutableType type ? type : null)).toList();
    }

    private static List<Decl.Function> methodsOf(Decl type) {
        return switch (type) {
            case Decl.DataClass data -> data.methods();
            case Decl.Interface iface -> iface.methods();
            case Decl.ClassDecl classDecl -> classDecl.methods();
            case Decl.EnumDecl enumeration -> enumeration.methods();
            default -> List.of();
        };
    }

    private static List<Signature> constructors(Decl type) {
        List<Signature> result = new ArrayList<>();
        switch (type) {
            case Decl.DataClass data -> {
                result.add(new Signature(data.name(), parameters(data.fields(), false), "", false));
                for (Decl.Constructor constructor : data.constructors()) {
                    result.add(new Signature(data.name(), parameters(constructor.params(), constructor.vararg()), "", constructor.vararg()));
                }
            }
            case Decl.ClassDecl classDecl -> {
                result.add(new Signature(classDecl.name(), classDecl.parameters().stream()
                        .map(p -> p.name() + ": " + Hovers.typeText(p.type())).toList(), "", false));
                for (Decl.Constructor constructor : classDecl.constructors()) {
                    result.add(new Signature(classDecl.name(), parameters(constructor.params(), constructor.vararg()), "",
                            constructor.vararg()));
                }
            }
            default -> { }
        }
        return result;
    }

    private static List<Signature> javaConstructors(JavaModel java, TypeElement type) {
        return java.constructors(type).stream().map(c -> javaSignature(c, type.getSimpleName().toString())).toList();
    }

    private static Signature function(Decl.Function fn) {
        return new Signature("fn " + fn.name() + TypeParameters.text(fn.typeParams()), parameters(fn.params(), fn.vararg()),
                fn.returnType() == null ? "" : " -> " + Hovers.typeText(fn.returnType()), fn.vararg());
    }

    private static List<String> parameters(List<Expr.Param> params, boolean vararg) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < params.size(); i++) {
            Expr.Param p = params.get(i);
            result.add(vararg && i == params.size() - 1 ? Hovers.vararg(p) : p.name() + ": " + Hovers.typeText(p.type()));
        }
        return result;
    }

    /** `substring(beginIndex: Int, endIndex: Int) -> String`; a parameter javac knows no name of shows its type only. */
    static Signature javaSignature(ExecutableElement method, String name) {
        return javaSignature(method, name, null);
    }

    /** like {@link #javaSignature(ExecutableElement, String)}; type: the method as a receiver has it, with its type arguments filled in. */
    static Signature javaSignature(ExecutableElement method, String name, ExecutableType type) {
        List<String> parameters = new ArrayList<>();
        List<? extends VariableElement> params = method.getParameters();
        for (int i = 0; i < params.size(); i++) {
            VariableElement p = params.get(i);
            TypeMirror parameterType = type == null ? p.asType() : type.getParameterTypes().get(i);
            boolean vararg = method.isVarArgs() && i == params.size() - 1 && parameterType instanceof ArrayType;
            String written = JavaModel.display(vararg ? ((ArrayType) parameterType).getComponentType() : parameterType);
            String parameterName = p.getSimpleName().toString();
            String text = UNKNOWN_NAME.matcher(parameterName).matches() ? written : parameterName + ": " + written;
            parameters.add(vararg ? "vararg " + text : text);
        }
        TypeMirror result = type == null ? method.getReturnType() : type.getReturnType();
        boolean nothing = method.getKind() == ElementKind.CONSTRUCTOR || result.getKind() == TypeKind.VOID;
        List<TypeMirror> types = new ArrayList<>();
        for (int i = 0; i < params.size(); i++) {
            types.add(type == null ? params.get(i).asType() : type.getParameterTypes().get(i));
        }
        return new Signature(name, parameters, nothing ? "" : " -> " + JavaModel.display(result), method.isVarArgs(), true, types);
    }

    private static SignatureInformation information(Signature signature) {
        StringBuilder label = new StringBuilder(signature.before()).append('(');
        List<ParameterInformation> parameters = new ArrayList<>();
        for (String parameter : signature.parameters()) {
            if (!parameters.isEmpty()) {
                label.append(", ");
            }
            ParameterInformation information = new ParameterInformation();
            information.setLabel(Tuple.two(label.length(), label.length() + parameter.length()));
            parameters.add(information);
            label.append(parameter);
        }
        label.append(')').append(signature.after());
        return new SignatureInformation(label.toString(), (String) null, parameters);
    }
}

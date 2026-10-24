package org.axl.lsp;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;

/**
 * The labels of arguments, `Order(id = "1", total = 5L)`: each names the parameter of the function, constructor, data
 * class or wither its value goes to, which go to definition, find references, rename and hover follow.
 */
final class Labels {

    private Labels() {}

    /** Whether a name is the label of an argument: before `=`, at the start of an argument in the parentheses of a call. */
    static boolean isLabel(Document document, Token token) {
        Token next = document.next(token);
        Token previous = document.previous(token);
        return token.getType() == AxolotlLexer.IDENTIFIER && next != null && next.getType() == AxolotlLexer.ASSIGN && previous != null
                && (previous.getType() == AxolotlLexer.LPAREN || previous.getType() == AxolotlLexer.COMMA) && callOf(document, token) != null;
    }

    /** Whether a name is an element an annotation sets, `max` in `@Size(max = 1)`, which no declaration of the project is. */
    static boolean isAnnotationElement(Document document, Token token) {
        Token next = document.next(token);
        Token previous = document.previous(token);
        if (token.getType() != AxolotlLexer.IDENTIFIER || next == null || next.getType() != AxolotlLexer.ASSIGN || previous == null
                || previous.getType() != AxolotlLexer.LPAREN && previous.getType() != AxolotlLexer.COMMA) {
            return false;
        }
        int depth = 0;
        for (Token t = previous; t != null; t = document.previous(t)) {
            int type = t.getType();
            if (type == AxolotlLexer.RPAREN || type == AxolotlLexer.RBRACE) {
                depth++;
            } else if (type == AxolotlLexer.LBRACE && depth-- == 0) {
                return false;
            } else if (type == AxolotlLexer.LPAREN && depth-- == 0) {
                Token name = document.previous(t);
                return name != null && name.getType() == AxolotlLexer.IDENTIFIER && SignatureHelps.annotation(document, name);
            }
        }
        return false;
    }

    /** The call whose argument a label starts, or null. */
    static SignatureHelps.Call callOf(Document document, Token label) {
        int line = label.getLine() - 1;
        return SignatureHelps.callAt(document, line, document.utf16Column(line, label.getCharPositionInLine()));
    }

    /** The parameter a label names, `id: String`, as signature help shows it; null when no signature of the call has it. */
    static String parameterText(SignatureHelps helps, Document document, Token label) {
        SignatureHelps.Call call = callOf(document, label);
        if (call == null) {
            return null;
        }
        String found = null;
        for (SignatureHelps.Signature signature : helps.signatures(document, document, Document.start(call.name()), call.name())) {
            for (int i = 0; i < signature.parameters().size(); i++) {
                if (label.getText().equals(signature.name(i)) && (found == null || i == call.argument())) {
                    found = signature.parameters().get(i);
                }
            }
        }
        return found;
    }

    /**
     * The declaration of the parameter a label names, from the declaration of what the call calls: a parameter of an
     * Axolotl function, method or constructor, a field of a data class, or for a wither the field it changes. None for
     * Java methods.
     */
    static List<Location> declaration(Workspace workspace, Definitions definitions, Document current, Document parsed, Token label) {
        SignatureHelps.Call call = callOf(parsed, label);
        Token callee = call == null ? null : call.name();
        int calleeLine = callee == null ? -1 : parsed.sameLineIn(current, callee.getLine() - 1);
        if (calleeLine < 0) {
            return List.of();
        }
        List<Location> callees = definitions.definition(current, parsed, calleeLine,
                parsed.utf16Column(callee.getLine() - 1, callee.getCharPositionInLine()));
        List<Location> result = new ArrayList<>();
        for (Location location : callees) {
            Path file = Path.of(URI.create(location.getUri()));
            if (!file.toString().endsWith(".axl")) {
                continue;
            }
            Document declaring = workspace.load(file);
            Document declared = workspace.parsed(declaring.uri) != null ? workspace.parsed(declaring.uri) : declaring;
            int line = declaring.sameLineIn(declared, location.getRange().getStart().getLine());
            if (line < 0 || declared.ast == null) {
                continue;
            }
            Pos pos = parameter(declared, declared.pos(line, location.getRange().getStart().getCharacter()), label.getText(),
                    call.argument());
            Position position = pos == null ? null : declared.position(pos);
            int currentLine = position == null ? -1 : declared.sameLineIn(declaring, position.getLine());
            if (currentLine >= 0) {
                Position start = new Position(currentLine, position.getCharacter());
                result.add(new Location(declaring.uri, new Range(start, start)));
            }
        }
        return result;
    }

    /** The position of a parameter of a name of what is declared at a position; argument: where the label is, which picks a constructor. */
    private static Pos parameter(Document document, Pos declared, String name, int argument) {
        for (Decl decl : document.ast.decls()) {
            if (decl.namePos().equals(declared)) {
                return switch (decl) {
                    case Decl.Function fn -> named(document, fn.params(), name);
                    case Decl.DataClass data -> dataConstructorParameter(document, data, name, argument);
                    case Decl.ClassDecl classDecl -> constructorParameter(document, classDecl, name, argument);
                    default -> null;
                };
            }
            for (Decl.Function method : methods(decl)) {
                if (method.namePos().equals(declared)) {
                    return named(document, method.params(), name);
                }
            }
            // A wither leads to the field it changes, whose name its parameter has.
            if (decl instanceof Decl.DataClass data && data.fields().stream().anyMatch(f -> f.name().equals(name)
                    && Outline.fieldName(document, f).equals(declared))) {
                return declared;
            }
        }
        return null;
    }

    /** The fields of a data class, or the parameters of its other constructors, of which one with the label's argument first. */
    private static Pos dataConstructorParameter(Document document, Decl.DataClass data, String name, int argument) {
        List<Pos> found = new ArrayList<>();
        List<Pos> atArgument = new ArrayList<>();
        List<List<Expr.Param>> lists = new ArrayList<>();
        lists.add(data.fields());
        data.constructors().forEach(k -> lists.add(k.params()));
        for (List<Expr.Param> params : lists) {
            for (int i = 0; i < params.size(); i++) {
                if (params.get(i).name().equals(name)) {
                    (i == argument ? atArgument : found).add(document.nameAfter(params.get(i).pos(), name));
                }
            }
        }
        return !atArgument.isEmpty() ? atArgument.getFirst() : found.isEmpty() ? null : found.getFirst();
    }

    /** The parameters of the class's header, or of its other constructors, of which one with the label's argument first. */
    private static Pos constructorParameter(Document document, Decl.ClassDecl classDecl, String name, int argument) {
        List<Pos> found = new ArrayList<>();
        List<Pos> atArgument = new ArrayList<>();
        for (int i = 0; i < classDecl.parameters().size(); i++) {
            Decl.Property p = classDecl.parameters().get(i);
            if (p.name().equals(name)) {
                (i == argument ? atArgument : found).add(p.namePos());
            }
        }
        for (Decl.Constructor constructor : classDecl.constructors()) {
            List<Expr.Param> params = constructor.params();
            for (int i = 0; i < params.size(); i++) {
                if (params.get(i).name().equals(name)) {
                    (i == argument ? atArgument : found).add(document.nameAfter(params.get(i).pos(), name));
                }
            }
        }
        return !atArgument.isEmpty() ? atArgument.getFirst() : found.isEmpty() ? null : found.getFirst();
    }

    private static Pos named(Document document, List<Expr.Param> params, String name) {
        return params.stream().filter(p -> p.name().equals(name)).map(p -> document.nameAfter(p.pos(), name)).findFirst().orElse(null);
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
}

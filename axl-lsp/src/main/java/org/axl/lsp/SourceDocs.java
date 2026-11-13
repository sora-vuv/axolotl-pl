package org.axl.lsp;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;

/** Source comments of the same Axolotl declarations that go-to-definition selects. */
final class SourceDocs {
    private static final Pattern PARAM = Pattern.compile("^@param\\s+(<[^>]+>|\\S+)(?:\\s+(.*))?$");
    private final Workspace workspace;
    private final Definitions definitions;

    SourceDocs(Workspace workspace) {
        this.workspace = workspace;
        this.definitions = new Definitions(workspace);
    }

    String at(Document document, int line, int character) {
        List<Location> targets = definitions.definition(document, document, line, character);
        if (targets.isEmpty()) {
            return "";
        }
        Location target = targets.getFirst();
        if (!target.getUri().endsWith(".axl")) {
            return "";
        }
        Document source = target.getUri().equals(document.uri) ? document : workspace.parsed(target.getUri());
        if (source == null) {
            source = workspace.load(Path.of(URI.create(target.getUri())));
        }
        return source.ast == null ? "" : DocMarkdown.render(comment(source, target.getRange().getStart()));
    }

    private static String comment(Document document, Position name) {
        for (var entry : document.ast.docs().entrySet()) {
            if (document.position(entry.getKey()).equals(name)) {
                return entry.getValue();
            }
        }
        for (Decl declaration : document.ast.decls()) {
            if (document.position(declaration.namePos()).equals(name)) {
                return document.ast.docs().get(declaration.pos());
            }
            List<Decl.Function> methods = switch (declaration) {
                case Decl.Function f -> List.of(f);
                case Decl.ClassDecl c -> c.methods();
                case Decl.DataClass d -> d.methods();
                case Decl.Interface i -> i.methods();
                case Decl.EnumDecl e -> e.methods();
                default -> List.of();
            };
            for (Decl.Function method : methods) {
                if (document.position(method.namePos()).equals(name)) {
                    return document.ast.docs().get(method.pos());
                }
                for (Expr.Param parameter : method.params()) {
                    if (document.position(Outline.fieldName(document, parameter)).equals(name)) {
                        return parameter(document, parameter.pos(), method.pos(), parameter.name());
                    }
                }
            }
            List<Expr.Param> fields = switch (declaration) {
                case Decl.DataClass d -> d.fields();
                case Decl.Interface i -> i.members();
                case Decl.EnumDecl e -> e.fields();
                default -> List.of();
            };
            for (Expr.Param field : fields) {
                if (document.position(Outline.fieldName(document, field)).equals(name)) {
                    return parameter(document, field.pos(), declaration.pos(), field.name());
                }
            }
            if (declaration instanceof Decl.ClassDecl c) {
                for (Decl.Property property : java.util.stream.Stream.concat(c.parameters().stream(), c.properties().stream()).toList()) {
                    if (document.position(property.namePos()).equals(name)) {
                        return parameter(document, property.pos(), declaration.pos(), property.name());
                    }
                }
            }
        }
        return null;
    }

    /** A field's own comment wins over its owner's param tag. */
    private static String parameter(Document document, Pos at, Pos owner, String name) {
        String direct = document.ast.docs().get(at);
        if (direct != null) {
            return direct;
        }
        String comment = document.ast.docs().get(owner);
        if (comment == null) {
            return null;
        }
        StringBuilder text = null;
        int depth = 0;
        for (String line : comment.lines().toList()) {
            String stripped = line.stripLeading();
            if (text != null && depth == 0 && stripped.startsWith("@")) {
                break;
            }
            var tag = PARAM.matcher(stripped);
            if (depth == 0 && tag.matches() && tag.group(1).equals(name)) {
                text = new StringBuilder(tag.group(2) == null ? "" : tag.group(2));
            } else if (text != null) {
                text.append('\n').append(line);
            }
            depth = inlineDepth(line, depth);
        }
        return text == null ? null : text.toString().strip();
    }

    private static int inlineDepth(String line, int depth) {
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (depth == 0 && ch == '{' && i + 1 < line.length() && line.charAt(i + 1) == '@') {
                depth = 1;
                i++;
            } else if (depth > 0) {
                if (ch == '{') { depth++; }
                if (ch == '}') { depth--; }
            }
        }
        return depth;
    }
}

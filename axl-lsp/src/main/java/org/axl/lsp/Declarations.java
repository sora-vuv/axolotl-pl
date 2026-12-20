package org.axl.lsp;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.gen.Generator;

/**
 * The declarations in .axl files that member accesses and type names lead to: fields and methods of
 * data classes, members of interfaces, properties and methods of classes, constants and fields of
 * enums, and types nested in the class of another file. Each comes with the text a hover shows for it.
 */
final class Declarations {

    /** A declaration: the document it is in, the position of its name, and its hover text; privateTo is the class a private member is in. */
    record Found(Document document, Pos pos, String text, Decl.ClassDecl privateTo) {
        Found(Document document, Pos pos, String text) {
            this(document, pos, text, null);
        }

        /** Whether code at a position of a document cannot use the member: it is private to a class the position is not in. */
        boolean hiddenFrom(Document from, Pos at) {
            if (privateTo == null) {
                return false;
            }
            Decl own = from.ast == null || !from.path.equals(document.path) ? null : from.ast.decls().stream()
                    .filter(d -> d instanceof Decl.ClassDecl && d.name().equals(privateTo.name())).findFirst().orElse(null);
            return own == null || !Outline.within(from, own, at);
        }
    }

    /** A type of an .axl file; decl is null for the class of a file that declares no type of its name. */
    record TypeAt(Document document, Decl decl) {}

    private final Workspace workspace;

    Declarations(Workspace workspace) {
        this.workspace = workspace;
    }

    /** The declaration of a member after a dot or `::`; null when none is in an .axl file. */
    Found member(Document document, Token name, Supplier<List<String>> argumentTypes) {
        if (document.methodReference(name)) {
            // The functional interface selects the overload, also for unbound references such as Invoice::total.
            ExecutableElement target = workspace.javaModel(document.module).calledMethod(document, name);
            return target == null ? null : selected(document.module, target);
        }
        Token dot = document.previous(name);
        List<Receivers.Step> steps = dot == null ? null : workspace.receiverSteps(document, document, null, dot);
        if (steps == null || steps.isEmpty()) {
            return null;
        }
        JavaModel java = workspace.javaModel(document.module);
        Receivers.Receiver receiver = Receivers.typeOf(java, document.ast, Document.start(name), steps);
        TypeElement owner = JavaModel.elementOf(receiver.type());
        if (owner != null && !receiver.statics() && document.callOpen(name) != null) {
            Found called = overload(java, document, name, owner);
            if (called != null) {
                return called;
            }
        }
        Found found = owner == null ? null : inheritedMember(document.module, owner, name.getText(), argumentTypes);
        return found != null || owner == null || !receiver.statics() ? found : nestedType(document.module, owner, name.getText());
    }

    /** A method selected from the overloads of an .axl type, including inherited default methods. */
    Found overload(JavaModel java, Document document, Token name, TypeElement owner) {
        String written = name.getText();
        if (type(document.module, owner.getQualifiedName().toString()) == null || !java.overloaded(owner, written)) {
            return null;
        }
        ExecutableElement called = java.calledMethod(document, name);
        if (called == null) {
            List<ExecutableElement> visible = java.overloads(owner, document, name);
            if (visible.size() != 1) {
                return null;
            }
            called = visible.getFirst();
        }
        return selected(document.module, called);
    }

    /** A generated method can also be a top-level function, a field accessor or a wither. */
    private Found selected(Module module, ExecutableElement called) {
        if (!(called.getEnclosingElement() instanceof TypeElement declaring)) {
            return null;
        }
        TypeAt at = type(module, declaring.getQualifiedName().toString());
        boolean topLevel = called.getModifiers().contains(Modifier.STATIC);
        if (at == null || !topLevel && at.decl() == null) {
            return null;
        }
        String written = called.getSimpleName().toString();
        boolean held = topLevel && declaring.getSimpleName().toString().endsWith(Generator.PRIVATE_TYPES);
        boolean split = topLevel && holdsPrivateFunctions(at.document());
        List<Decl.Function> methods = topLevel ? at.document().ast.decls().stream()
                .filter(d -> d instanceof Decl.Function && (!split || d.isPrivate() == held))
                .map(d -> (Decl.Function) d).toList() : methods(at.decl());
        for (Decl.Function method : methods) {
            if (method.name().equals(written) && called.equals(JavaModel.declaredMethod(declaring, written, methods, method, topLevel))) {
                Decl.ClassDecl hidden = !topLevel && method.isPrivate() && at.decl() instanceof Decl.ClassDecl c ? c : null;
                return new Found(at.document(), method.namePos(), Hovers.signature(method), hidden);
            }
        }
        if (!topLevel && called.equals(JavaModel.declaredMethod(declaring, written, methods, null))) {
            return inType(at.document(), at.decl(), written, () -> null);
        }
        if (!topLevel && at.decl() instanceof Decl.DataClass data && called.getParameters().size() == 1) {
            Expr.Param field = witherField(data, written);
            if (field != null) {
                return new Found(at.document(), Outline.fieldName(at.document(), field), witherSignature(data, field));
            }
        }
        return null;
    }

    static List<Decl.Function> methods(Decl type) {
        return switch (type) {
            case Decl.DataClass data -> data.methods();
            case Decl.Interface iface -> iface.methods();
            case Decl.ClassDecl classDecl -> classDecl.methods();
            case Decl.EnumDecl enumeration -> enumeration.methods();
            default -> List.of();
        };
    }

    /** A type nested in the class of an .axl file, written after its owner: `Binary` in `Expr.Binary`. */
    private Found nestedType(Module module, TypeElement owner, String name) {
        TypeAt nested = type(module, owner.getQualifiedName() + "." + name);
        return nested == null || nested.decl() == null ? null
                : new Found(nested.document(), nested.decl().namePos(), Hovers.declaration(nested.decl()));
    }

    /** A member of the type or, for a method with a body that it inherits, of an interface it implements. */
    private Found inheritedMember(Module module, TypeElement owner, String name, Supplier<List<String>> argumentTypes) {
        Found found = memberOf(module, owner.getQualifiedName().toString(), name, argumentTypes);
        for (TypeMirror parent : owner.getInterfaces()) {
            TypeElement iface = JavaModel.elementOf(parent);
            if (found == null && iface != null) {
                found = inheritedMember(module, iface, name, argumentTypes);
            }
        }
        return found;
    }

    /** A member of a class of an .axl file: of its type declaration, or a function or value of the file for the file's class. */
    Found memberOf(Module module, String className, String name, Supplier<List<String>> argumentTypes) {
        TypeAt type = type(module, className);
        if (type == null) {
            return null;
        }
        Document document = type.document();
        Found found = type.decl() == null ? null : inType(document, type.decl(), name, argumentTypes);
        boolean fileClass = type.decl() == null || type.decl().name().equals(document.ast.className());
        if (found != null || !fileClass) {
            return found;
        }
        Decl decl = Symbols.topLevel(document.ast, name, argumentTypes);
        return decl instanceof Decl.Function || decl instanceof Decl.Value
                ? new Found(document, decl.namePos(), Hovers.declaration(decl)) : null;
    }

    /** The generator moves private functions beside the interface when private nested types need to see them. */
    private static boolean holdsPrivateFunctions(Document file) {
        return typeNamed(file.ast, file.ast.className()) instanceof Decl.Interface
                && file.ast.decls().stream().anyMatch(d -> d.isPrivate() && References.isType(d));
    }

    /** The .axl type of a qualified class name: the class of a file, its private holder or a type nested in either. */
    TypeAt type(Module module, String qualifiedName) {
        Document file = axlFile(module, qualifiedName);
        if (file != null) {
            return new TypeAt(file, typeNamed(file.ast, file.ast.className()));
        }
        int dot = qualifiedName.lastIndexOf('.');
        String outerName = dot < 0 ? "" : qualifiedName.substring(0, dot);
        String holder = Generator.PRIVATE_TYPES;
        if (qualifiedName.endsWith(holder)) {
            Document owner = axlFile(module, qualifiedName.substring(0, qualifiedName.length() - holder.length()));
            if (owner != null && holdsPrivateFunctions(owner)) {
                return new TypeAt(owner, null);
            }
        }
        if (outerName.endsWith(holder)) {
            // The private types of an interface's file are nested in a class beside the interface.
            outerName = outerName.substring(0, outerName.length() - holder.length());
        }
        Document outer = dot < 0 ? null : axlFile(module, outerName);
        Decl nested = outer == null ? null : typeNamed(outer.ast, qualifiedName.substring(dot + 1));
        return nested == null ? null : new TypeAt(outer, nested);
    }

    private Document axlFile(Module module, String qualifiedName) {
        Path source = workspace.sourceOf(module, qualifiedName);
        if (source == null || !source.toString().endsWith(".axl")) {
            return null;
        }
        Document document = workspace.load(source);
        return document.ast == null ? null : document;
    }

    private static Decl typeNamed(SourceFile file, String name) {
        return file.decls().stream().filter(d -> !(d instanceof Decl.Function) && !(d instanceof Decl.Value))
                .filter(d -> d.name().equals(name)).findFirst().orElse(null);
    }

    private static Found inType(Document document, Decl decl, String name, Supplier<List<String>> argumentTypes) {
        return switch (decl) {
            case Decl.DataClass data -> {
                Found field = field(document, data.fields(), name);
                Found found = fieldOrMethod(document, field, data.methods(), name, argumentTypes);
                Expr.Param changed = found == null ? witherField(data, name) : null;
                yield changed == null ? found
                        : new Found(document, Outline.fieldName(document, changed), witherSignature(data, changed));
            }
            case Decl.Interface iface -> {
                Found value = field(document, iface.members(), name);
                yield fieldOrMethod(document, value, iface.methods(), name, argumentTypes);
            }
            case Decl.ClassDecl classDecl -> classMember(document, classDecl, name, argumentTypes);
            case Decl.EnumDecl enumeration -> {
                Found constant = constant(document, enumeration, name);
                Found field = constant != null ? constant : field(document, enumeration.fields(), name);
                yield fieldOrMethod(document, field, enumeration.methods(), name, argumentTypes);
            }
            default -> null;
        };
    }

    /** The field whose wither a name is, `room` for `withRoom`; null when the data class has none. */
    static Expr.Param witherField(Decl.DataClass data, String name) {
        return data.fields().stream().filter(f -> Decl.witherName(f.name()).equals(name)).findFirst().orElse(null);
    }

    /** `fn withRoom(room: String) -> Player`: the copy of a data class with one field changed. */
    static String witherSignature(Decl.DataClass data, Expr.Param field) {
        return "fn " + Decl.witherName(field.name()) + "(" + field.name() + ": " + Hovers.typeText(field.type()) + ") -> " + selfType(data);
    }

    /** `Box<T>`: a data class as its own methods name it. */
    static String selfType(Decl.DataClass data) {
        return data.name() + (data.typeParams().isEmpty() ? ""
                : data.typeParams().stream().map(Decl.TypeParam::name).collect(Collectors.joining(", ", "<", ">")));
    }

    private static Found field(Document document, List<Expr.Param> fields, String name) {
        for (Expr.Param field : fields) {
            if (field.name().equals(name)) {
                return new Found(document, Outline.fieldName(document, field), "val " + name + ": " + Hovers.typeText(field.type()));
            }
        }
        return null;
    }

    /** A field supplies the no-argument accessor. A call with arguments can select an overload of it. */
    private static Found fieldOrMethod(Document document, Found field, List<Decl.Function> methods, String name,
                                       Supplier<List<String>> argumentTypes) {
        if (field == null) {
            return method(document, methods, name, argumentTypes);
        }
        List<String> arguments = argumentTypes.get();
        Found called = arguments == null || arguments.isEmpty() ? null : method(document, methods, name, () -> arguments);
        return called != null ? called : field;
    }

    private static Found classMember(Document document, Decl.ClassDecl classDecl, String name, Supplier<List<String>> argumentTypes) {
        Found method = method(document, classDecl.methods(), name, argumentTypes);
        boolean hidden = method != null && method.text().startsWith("private ");
        Found called = hidden ? new Found(method.document(), method.pos(), method.text(), classDecl) : method;
        // A property and a method of a class may share a name: a call tells which one is meant.
        if (called != null && argumentTypes.get() != null) {
            return called;
        }
        for (Decl.Property property : classDecl.parameters()) {
            if (property.name().equals(name)) {
                return property(document, property, classDecl);
            }
        }
        for (Decl.Property property : classDecl.properties()) {
            if (property.name().equals(name)) {
                return property(document, property, classDecl);
            }
        }
        return called;
    }

    private static Found method(Document document, List<Decl.Function> all, String name, Supplier<List<String>> argumentTypes) {
        List<Decl.Function> methods = all.stream().filter(m -> m.name().equals(name)).toList();
        if (methods.isEmpty()) {
            return null;
        }
        Decl.Function method = methods.size() == 1 ? methods.getFirst() : Symbols.bestOverload(methods, argumentTypes.get());
        return new Found(document, method.namePos(), Hovers.signature(method));
    }

    private static Found property(Document document, Decl.Property property, Decl.ClassDecl owner) {
        String type = property.type() == null ? "" : ": " + Hovers.typeText(property.type());
        String text = (property.isPrivate() ? "private " : "") + (property.isLate() ? "late " : "") + (property.mutable() ? "var " : "val ")
                + property.name() + type;
        return new Found(document, property.namePos(), text, property.isPrivate() ? owner : null);
    }

    private static Found constant(Document document, Decl.EnumDecl enumeration, String name) {
        int index = enumeration.constants().indexOf(name);
        List<Pos> positions = document.constantPositions(enumeration);
        return index < 0 || index >= positions.size() ? null
                : new Found(document, positions.get(index), name + ": " + enumeration.name());
    }

    /**
     * A field of a data class or an interface, a constant of an enum, or the `constructor` of a class, whose name is the
     * token; null for other tokens.
     */
    static Found declaredAt(Document document, Token token) {
        Pos pos = Document.start(token);
        for (Decl decl : document.ast.decls()) {
            if (decl instanceof Decl.ClassDecl classDecl && pos.equals(classDecl.constructorPos())) {
                return new Found(document, pos, Hovers.primaryConstructor(classDecl));
            }
            List<Decl.Constructor> constructors = decl instanceof Decl.ClassDecl classDecl ? classDecl.constructors()
                    : decl instanceof Decl.DataClass data ? data.constructors() : List.of();
            for (Decl.Constructor constructor : constructors) {
                if (constructor.namePos().equals(pos)) {
                    return new Found(document, pos, Hovers.constructor(constructor));
                }
            }
            Found found = inType(document, decl, token.getText(), () -> null);
            if (found != null && found.pos().equals(pos)) {
                return found;
            }
        }
        return null;
    }
}

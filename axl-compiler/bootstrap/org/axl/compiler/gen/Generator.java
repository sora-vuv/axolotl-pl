package org.axl.compiler.gen;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.JavaClasses.ClassShape;
import org.axl.compiler.JavaClasses.Signature;
import org.axl.compiler.JavaClasses.TypeTerm;
import org.axl.compiler.JavaTypes;
import org.axl.compiler.LabelSites;
import org.axl.compiler.LineMap;
import org.axl.compiler.Options;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Expr.Binary;
import org.axl.compiler.ast.Expr.Literal;
import org.axl.compiler.ast.Expr.Name;
import org.axl.compiler.ast.Expr.Paren;
import org.axl.compiler.ast.Expr.Pipe;
import org.axl.compiler.ast.Expr.Unary;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.check.Equality.Operand;
import org.axl.compiler.check.Implementations.Overridable;
import org.axl.compiler.check.Implementations.RequiredMethod;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.Stmt.Block;
import org.axl.compiler.ast.Stmt.ExprStmt;
import org.axl.compiler.ast.Stmt.If;
import org.axl.compiler.ast.Stmt.Return;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.check.Analysis;
import org.axl.compiler.check.Checker;
import org.axl.compiler.check.Equality;
import org.axl.compiler.check.Exhaustiveness;
import org.axl.compiler.check.Frameworks;
import org.axl.compiler.check.Implementations;
import org.axl.compiler.check.Libraries;
import org.axl.compiler.check.Overrides;
import org.axl.compiler.check.Overrides.JavaMethod;
import org.axl.compiler.check.TypeInference;
import org.axl.compiler.check.Whens;

/** Generates Java following the expansion rules of the specification. Expects a file without errors. */
@NullMarked public final class Generator {
    public final SourceFile file;
    public final Analysis analysis;
    public final Options options;
    public final Map<String, String> valueTypes;
    public final Map<String, TypeRef> propertyTypes;
    public final Set<String> probed;
    public final Set<String> declaredFunctions;
    public final Map<String, List<String>> referenceThrows;
    public Emitter em;
    public Map<String, String> smart;
    public final IdentityHashMap<Expr.Is, String> patternVariables;
    public final HashMap<String, TypeRef> narrowedTypes;
    public final IdentityHashMap<Expr, @Nullable TypeRef> branchTypes;
    public @Nullable TypeRef storedType;
    public @Nullable Expr storedValue;
    public final IdentityHashMap<Chains.Step, String> typedSteps;
    public int patternCount;
    public final IdentityHashMap<Expr, String> arrayArguments;
    public final Set<Expr> genericArrayArguments;
    public final HashMap<String, String> varargReads;
    public final Set<Stmt> lastContinues;
    public Overridable overridden;
    /** The methods of the interfaces of the build the current class implements, for the types Java boxes. */
    public List<RequiredMethod> requiredMethods;
    /** The supertypes of the class, data class or enum whose methods are being emitted, which may override Java's. */
    public List<TypeRef> currentSupertypes;
    /** The methods of the Java supertypes of that class, data class or enum, which its methods may override. */
    public List<JavaMethod> javaOverridable;
    /** The type parameters of that class or data class. */
    public List<Decl.TypeParam> currentTypeParams;
    public @Nullable TypeRef subjectTypeOf;
    public Map<String, String> whenBindings;
    public final IdentityHashMap<Expr, Integer> startLines;
    public final IdentityHashMap<Expr, Pos> leftmosts;
    public Decl.@Nullable ClassDecl currentClass;
    /** The methods of the class or data class being emitted, which a call by a bare name may mean. */
    public List<Decl.Function> currentMethods;
    /** Whether the methods being emitted are those of an interface, Java's default methods unless private. */
    public boolean inInterface;
    /** The values of that interface, which its methods read as Java's `name()`. */
    public List<String> interfaceValues;
    /** The fields of the data class being emitted that Java boxes, see Implementations.boxedFields. */
    public Set<String> boxedFields;
    /** The types of the parameters, properties or fields of that class or data class, and of `this`, which its methods read. */
    public Map<String, TypeRef> memberTypes;
    public Set<String> constructorOnly;
    public boolean inPrivateType;
    public Set<String> nullableVariables;
    public Set<String> functionVariables;
    public boolean inEquals;
    public boolean inOpenClass;
    public boolean holding;
    public String elseLabel;
    public boolean inPropertyInit;
    public boolean storedInLocal;
    public int lambdaDepth;
    public List<Expr> whenValues;
    public @Nullable String loopLabel;
    public boolean inSwitch;
    public boolean inWrapper;
    public int tempCount;
    public int nullCount;
    public int exceptionCount;
    public int copyCount;
    public int listCount;
    public int loopCount;
    public Map<String, String> copies;
    public @Nullable String returnType;
    public @Nullable TypeRef resultTypeRef;
    public final HashMap<String, @Nullable TypeRef> localTypes;
    public final HashMap<String, @Nullable TypeRef> writtenLocalTypes;
    public Map<String, TypeRef> conditionalLocals;
    public Set<String> methodTypeParams;
    public final IdentityHashMap<Expr, String> callbackTargets;
    public final IdentityHashMap<List<Expr>, Expr.Call> callsByArguments;
    public final HashMap<String, TypeRef> elementTypes;
    public Expr.@Nullable Member assignedMember;
    public final Set<String> accessorReads;
    public final ArrayList<GeneratedUnit.Kept> keptComparisons;
    public final LabelSites labelSites;
    public final Map<String, List<String>> referred;
    public @Nullable Set<String> components;
    public final HashSet<String> boxedLocals;
    public final HashSet<String> collectionLocals;
    public int nestedValues;
    /** Inside the lambda of a pipe stage that gives a value, where a lone `attempt` is the value. */
    public boolean valueStage;
    public boolean readsCopies;
    public final IdentityHashMap<Stmt, WhenForm> ifTails;
    public final IdentityHashMap<Expr.Lambda, List<@Nullable TypeRef>> javaLambdaTypes;
    public Generator(SourceFile file, Analysis analysis, Options options, Map<String, String> valueTypes, Map<String, TypeRef> propertyTypes, Set<String> probed) {
        Nulls.param(file, "file");
        Nulls.param(analysis, "analysis");
        Nulls.param(options, "options");
        Nulls.param(valueTypes, "valueTypes");
        Nulls.param(propertyTypes, "propertyTypes");
        Nulls.param(probed, "probed");
        this.file = file;
        this.analysis = analysis;
        this.options = options;
        this.valueTypes = valueTypes;
        this.propertyTypes = propertyTypes;
        this.probed = probed;
        this.declaredFunctions = declaredFunctionNames(file);
        this.referenceThrows = References.referenceThrows(file, options.classes());
        this.em = new Emitter();
        this.smart = new HashMap<String, String>();
        this.patternVariables = new IdentityHashMap<Expr.Is, String>();
        this.narrowedTypes = new HashMap<String, TypeRef>();
        this.branchTypes = new IdentityHashMap<Expr, @Nullable TypeRef>();
        this.storedType = null;
        this.storedValue = null;
        this.typedSteps = new IdentityHashMap<Chains.Step, String>();
        this.patternCount = 0;
        this.arrayArguments = new IdentityHashMap<Expr, String>();
        this.genericArrayArguments = Collections.newSetFromMap(new IdentityHashMap<Expr, Boolean>());
        this.varargReads = new HashMap<String, String>();
        this.lastContinues = Collections.newSetFromMap(new IdentityHashMap<Stmt, Boolean>());
        this.overridden = new Overridable(Set.of(), List.of());
        this.requiredMethods = List.of();
        this.currentSupertypes = List.of();
        this.javaOverridable = List.of();
        this.currentTypeParams = List.of();
        this.subjectTypeOf = null;
        this.whenBindings = Map.of();
        this.startLines = new IdentityHashMap<Expr, Integer>();
        this.leftmosts = new IdentityHashMap<Expr, Pos>();
        this.currentClass = null;
        this.currentMethods = List.of();
        this.inInterface = false;
        this.interfaceValues = List.of();
        this.boxedFields = Set.of();
        this.memberTypes = Map.of();
        this.constructorOnly = Set.of();
        this.inPrivateType = false;
        this.nullableVariables = Set.of();
        this.functionVariables = Set.of();
        this.inEquals = false;
        this.inOpenClass = false;
        this.holding = false;
        this.elseLabel = "default";
        this.inPropertyInit = false;
        this.storedInLocal = false;
        this.lambdaDepth = 0;
        this.whenValues = List.of();
        this.loopLabel = null;
        this.inSwitch = false;
        this.inWrapper = false;
        this.tempCount = 0;
        this.nullCount = 0;
        this.exceptionCount = 0;
        this.copyCount = 0;
        this.listCount = 0;
        this.loopCount = 0;
        this.copies = Map.of();
        this.returnType = null;
        this.resultTypeRef = null;
        this.localTypes = new HashMap<String, @Nullable TypeRef>();
        this.writtenLocalTypes = new HashMap<String, @Nullable TypeRef>();
        this.conditionalLocals = Map.of();
        this.methodTypeParams = Set.of();
        this.callbackTargets = new IdentityHashMap<Expr, String>();
        this.callsByArguments = new IdentityHashMap<List<Expr>, Expr.Call>();
        this.elementTypes = new HashMap<String, TypeRef>();
        this.assignedMember = null;
        this.accessorReads = new HashSet<String>();
        this.keptComparisons = new ArrayList<GeneratedUnit.Kept>();
        this.labelSites = new LabelSites();
        this.referred = new HashMap<String, List<String>>();
        this.components = null;
        this.boxedLocals = new HashSet<String>();
        this.collectionLocals = new HashSet<String>();
        this.nestedValues = 0;
        this.valueStage = false;
        this.readsCopies = false;
        this.ifTails = new IdentityHashMap<Stmt, WhenForm>();
        this.javaLambdaTypes = new IdentityHashMap<Expr.Lambda, List<@Nullable TypeRef>>();
    }
    public void emitFile() {
        final var packageName = Nulls.<String>or(file.packageName(), () -> "");
        final var packagePos = Nulls.<Pos>or(file.packagePos(), () -> new Pos(1, 1));
        em.line(packagePos.line(), "package " + packageName + ";");
        em.line(0, "import axl.lang.*;");
        em.line(0, "import org.jspecify.annotations.*;");
        for (final var imp : file.imports()) {
            if (imp.pos().line() == 0 && imp.kind() == Import.Kind.TYPE && java.util.Objects.equals(imp.name().substring(0, Math.max(imp.name().lastIndexOf("."), 0)), packageName)) {
                continue;
            }
            final var keyword = (imp.kind() == Import.Kind.TYPE ? "import " : "import static ");
            em.line(imp.pos().line(), keyword + imp.name() + ";");
        }
        final var held = file.decls().stream().filter(d -> isHeld(d)).toList();
        if (!held.isEmpty()) {
            final var holder = packageName + "." + holderName();
            final var functions = new LinkedHashSet<String>();
            for (final var decl : held) {
                if (decl instanceof Decl.Function decl$1) {
                    functions.add(decl$1.name());
                } else {
                    em.line(0, "import " + holder + "." + decl.name() + ";");
                }
            }
            for (final var name : functions) {
                em.line(0, "import static " + holder + "." + name + ";");
            }
            em.line(0, "import static " + packageName + "." + file.className() + ".*;");
        }
        em.blank();
        final var fileType = typeOfFile();
        if (fileType == null) {
            em.line(0, "@NullMarked public final class " + file.className() + " {");
            em.indent();
            em.line(0, "private " + file.className() + "() {}");
        } else {
            emitFileType(fileType);
        }
        for (final var decl : file.decls()) {
            resetCounters();
            if (!decl.equals(fileType) && !isHeld(decl)) {
                emitDecl(decl);
            }
        }
        if (!probed.isEmpty()) {
            emitProbe();
        }
        em.dedent();
        em.line(0, "}");
        if (!held.isEmpty()) {
            emitHeld(held);
        }
    }
    /**
     * The members of a Java interface are public, so the private types of an interface's file, and the private functions
     * that they may call, are members of a package-private class beside the interface, which the imports name: they still
     * see the rest of the file, and other packages cannot see them.
     */
    private boolean isHeld(Decl decl) {
        return decl.isPrivate() && typeOfFile() instanceof Decl.Interface && (isTypeDecl(decl) || (decl instanceof Decl.Function decl$1 && hasHeldTypes()));
    }
    /**
     * `Listener::twice` and `Listener.twice(5)` name a private function of an interface's file through the file's
     * class; it is a member of the class beside the interface.
     */
    private String heldQualifier(Expr base, String name, String code) {
        final var held = base instanceof Expr.Name base$1 && base$1.name().equals(file.className()) &&
                (file.decls().stream().anyMatch(d -> d instanceof Decl.Function d$2 && isHeld(d$2) && d$2.name().equals(name)));
        return (held ? holderName() : code);
    }
    private String firstStep(Chains.Chain chain) {
        return (chain.steps().isEmpty() ? "" : chain.steps().getFirst().name());
    }
    private boolean hasHeldTypes() {
        return typeOfFile() instanceof Decl.Interface && (file.decls().stream().anyMatch(d -> d.isPrivate() && isTypeDecl(d)));
    }
    /** `Config$Private`: the name keeps the class files of the file together, which the line maps look for by the name of the file's class. */
    private String holderName() {
        return file.className() + PRIVATE_TYPES;
    }
    private void emitHeld(List<Decl> held) {
        em.blank();
        em.line(0, "@SuppressWarnings(\"MultipleTopLevelClasses\") @NullMarked final class " + holderName() + " {");
        em.indent();
        em.line(0, "private " + holderName() + "() {}");
        holding = true;
        for (final var decl : held) {
            resetCounters();
            emitDecl(decl);
        }
        holding = false;
        em.dedent();
        em.line(0, "}");
    }
    private void emitDecl(Decl decl) {
        switch (decl) {
            case Decl.Value decl$1 -> {
                if (!probed.contains(decl$1.name())) {
                    emitValue(decl$1);
                }
            }
            case Decl.Function decl$2 -> {
                emitFunction(decl$2, true);
            }
            case Decl.ClassDecl decl$3 -> {
                emitClass(decl$3);
            }
            case Decl.EnumDecl decl$4 -> {
                emitEnum(decl$4);
            }
            case Decl.DataClass decl$5 -> {
                emitDataClass(decl$5);
            }
            case Decl.Interface decl$6 -> {
                emitInterface(decl$6);
            }
        }
    }
    /**
     * The doc comment of the declaration that starts at pos as its Javadoc, for Java callers and the tools that read it.
     * A record documents its components with `@param`. The lines map to the line of the declaration, where a warning
     * about the Javadoc belongs.
     */
    private void emitDoc(Pos pos, List<Expr.Param> fields) {
        emitDoc(pos, fields, List.of());
    }
    /** typeParams: those of a data class, which get the {@code @param <T>} that Javadoc asks for where the comment has none. */
    private void emitDoc(Pos pos, List<Expr.Param> fields, List<Decl.TypeParam> typeParams) {
        final var lines = new ArrayList<String>();
        final var doc = file.docs().get(pos);
        if (doc != null) {
            lines.addAll(doc.lines().toList());
        }
        final var tags = new ArrayList<String>();
        for (final var f : fields) {
            final var field = file.docs().get(f.pos());
            if (field != null) {
                tags.addAll(("@param " + f.name() + " " + field).lines().toList());
            }
        }
        if (doc != null || !tags.isEmpty()) {
            for (final var t : typeParams) {
                final var written = "@param <" + t.name() + ">";
                if (lines.stream().noneMatch(l -> l.stripLeading().startsWith(written))) {
                    lines.add(written + " the type parameter");
                }
            }
        }
        lines.addAll(tags);
        if (lines.isEmpty()) {
            return;
        }
        if (lines.size() == 1) {
            em.line(pos.line(), "/** " + javaDocText(lines.getFirst()) + " */");
            return;
        }
        em.line(pos.line(), "/**");
        for (final var line : lines) {
            em.line(pos.line(), (line.isEmpty() ? " *" : " * " + javaDocText(line)));
        }
        em.line(pos.line(), " */");
    }
    /** The doc comment of a declaration on one line, for an enum constant among the others. */
    private String inlineDoc(Pos pos) {
        final var doc = file.docs().get(pos);
        return (doc == null ? "" : "/** " + javaDocText(String.join(" ", doc.lines().toList())) + " */ ");
    }
    /** Encode complete backslash runs before u; Java's Unicode translation is not recursive. */
    private String javaDocText(String text) {
        var next = text.indexOf("\\u");
        if (next < 0) {
            return text;
        }
        final var out = new StringBuilder();
        var from = 0;
        while (next >= 0) {
            var start = next;
            while (start > from && text.charAt(start - 1) == '\\') {
                start -= 1;
            }
            out.append(text, from, start);
            out.append("\\u005c".repeat(next - start + 1)).append('u');
            from = next + 2;
            next = text.indexOf("\\u", from);
        }
        return out.append(text, from, text.length()).toString();
    }
    private void resetCounters() {
        tempCount = 0;
        nullCount = 0;
        exceptionCount = 0;
        copyCount = 0;
        listCount = 0;
        loopCount = 0;
        patternCount = 0;
        smart = new HashMap<String, String>();
        copies = Map.of();
    }
    private String newTemp() {
        tempCount += 1;
        return "$t" + tempCount;
    }
    private String newNull() {
        nullCount += 1;
        return "$n" + nullCount;
    }
    private String newCopy() {
        copyCount += 1;
        return "$c" + copyCount;
    }
    private String newList() {
        listCount += 1;
        return "$p" + listCount;
    }
    /** `shape$1` for a narrowed `shape`: errors about it can then name `shape`, and no Axolotl name has a `$`. */
    private String patternVariable(@Nullable String narrowed) {
        return Nulls.<String>or(narrowed, () -> "") + "$" + ((narrowed == null ? "s" : "")) + newPattern();
    }
    private int newPattern() {
        patternCount += 1;
        return patternCount;
    }
    /** A data class or interface named like the file is the class of the file; the rest of the file is in it. */
    private @Nullable Decl typeOfFile() {
        for (final var d : file.decls()) {
            if (java.util.Objects.equals(d.name(), file.className()) && isTypeDecl(d)) {
                return d;
            }
        }
        return null;
    }
    private void emitFileType(Decl fileType) {
        final var line = fileType.pos().line();
        final var marked = "@NullMarked " + annotations(Nulls.stream(fileType.annotations()).map(Nulls.nonNull(a -> headerAnnotation(a))).toList());
        final var typeParams = headerTypeParams(typeParamsOf(fileType));
        final var supertypes = supertypesOf(fileType).stream().map(Nulls.asGiven(t -> headerType(t))).toList();
        emitDoc(fileType.pos(), (fileType instanceof Decl.DataClass fileType$1 ? fileType$1.fields() : List.of()),
                (fileType instanceof Decl.DataClass fileType$2 ? fileType$2.typeParams() : List.of()));
        if (fileType instanceof Decl.DataClass fileType$3) {
            em.line(line, marked + "public record " + fileType$3.name() + typeParamList(typeParams) + "(" +
                    parameters(fileType$3.fields(), line, boxedFieldsOf(fileType$3)) +
                    ")" +
                    typeList(" implements ", supertypes) +
                    " {");
            em.indent();
            emitDataClassMethods(fileType$3);
            em.dedent();
        } else if (fileType instanceof Decl.Interface fileType$4) {
            em.line(line, marked + "public" + interfaceModifier(fileType$4) + " interface " + fileType$4.name() + typeParamList(typeParams) +
                    typeList(" extends ", supertypes) +
                    permits(fileType$4) +
                    " {");
            emitRequiredValues(fileType$4);
        } else if (fileType instanceof Decl.ClassDecl fileType$5) {
            em.line(line, marked + "public " + classModifiers(fileType$5) + " " + fileType$5.name() + typeParamList(typeParams) +
                    supertypeList(fileType$5, supertypes) +
                    " {");
            emitClassMembers(fileType$5);
        } else if (fileType instanceof Decl.EnumDecl fileType$6) {
            em.line(line, marked + "public enum " + fileType$6.name() + typeList(" implements ", supertypes) + " { " +
                    constantList(fileType$6) +
                    ";");
            em.indent();
            emitEnumFields(fileType$6);
            emitEnumMethods(fileType$6);
            em.dedent();
        } else {
            throw new IllegalStateException();
        }
        em.indent();
    }
    private void emitClass(Decl.ClassDecl classDecl) {
        emitDoc(classDecl.pos(), List.of());
        em.line(classDecl.pos().line(), annotations(classDecl.annotations()) + typeModifiers(classDecl, "static " + classModifiers(classDecl)) + " " + classDecl.name() +
                typeParamList(classDecl.typeParams()) +
                supertypeList(classDecl, classDecl.supertypes()) +
                " {");
        emitClassMembers(classDecl);
        em.line(classDecl.pos().line(), "}");
    }
    /**
     * A class is final, except one that frameworks subclass, which Java code may then extend too; under a sealed
     * interface it is `non-sealed`, which Java requires of a class that is not final there.
     */
    private String classModifiers(Decl.ClassDecl classDecl) {
        if (!Frameworks.isOpen(file, classDecl, options.classes(), options.allOpen())) {
            return "final class";
        }
        final var underSealed = Nulls.stream(Exhaustiveness.declsOf(file, options.siblings()))
                .anyMatch(d -> d instanceof Decl.Interface d$1 && d$1.isSealed() && extendsInterface(classDecl.supertypes(), d$1.name()));
        return (underSealed ? "non-sealed class" : "class");
    }
    /** The visibility before the modifiers of a type nested in the class of the file, which a held type does without. */
    private String typeModifiers(Decl decl, String modifiers) {
        return (holding ? modifiers : typeVisibility(decl, decl.annotations()) + " " + modifiers);
    }
    /** `: Thread(name), Runnable` extends Thread and implements Runnable; without arguments every supertype is an interface. */
    private String supertypeList(Decl.ClassDecl classDecl, List<TypeRef> supertypes) {
        if (classDecl.superArgs() == null || supertypes.isEmpty()) {
            return typeList(" implements ", supertypes);
        }
        return " extends " + javaType(supertypes.getFirst()) + typeList(" implements ", supertypes.subList(1, supertypes.size()));
    }
    /** The other types of the file are nested in the type of the file, so its header, outside its body, names them through it. */
    private TypeRef headerType(TypeRef type) {
        final var nested = !type.name().equals(file.className()) &&
                (file.decls().stream().anyMatch(d -> isTypeDecl(d) && !isHeld(d) && java.util.Objects.equals(d.name(), type.name())));
        return new TypeRef(type.pos(), (nested ? file.className() + "." + type.name() : type.name()),
                type.args().stream().map(Nulls.nonNull(t -> headerType(t))).toList(), type.nullable(), type.annotations());
    }
    /**
     * An annotation of the type the file is named after, whose arguments name the other types of the file as Java names them
     * there, outside the class they are nested in: `@RegisterConstructorMapper(TaskDao.Summary.class)`.
     */
    private Decl.Annotation headerAnnotation(Decl.Annotation a) {
        return new Decl.Annotation(a.pos(), a.name(), a.args().stream().map(Nulls.nonNull(arg -> headerArgument(arg))).toList());
    }
    private Decl.AnnotationArg headerArgument(Decl.AnnotationArg arg) {
        final var value = arg.value();
        return new Decl.AnnotationArg(arg.name(), (value == null ? null : headerValue(value)), arg.elements().stream().map(Nulls.nonNull(e -> headerArgument(e))).toList());
    }
    private Expr headerValue(Expr e) {
        switch (e) {
            case Expr.Name e$1 -> {
                return (headerType(new TypeRef(e$1.pos(), e$1.name(), List.of(), false, List.of())).name().equals(e$1.name()) ? e$1 :
                        new Name(e$1.pos(), file.className() + "." + e$1.name()));
            }
            case Expr.Member e$2 -> {
                return new Expr.Member(e$2.pos(), headerValue(e$2.target()), e$2.name(), e$2.safe());
            }
            case Expr.ClassLiteral e$3 -> {
                return new Expr.ClassLiteral(e$3.pos(), headerValue(e$3.target()));
            }
            case Expr.Unary e$4 -> {
                return new Unary(e$4.pos(), e$4.op(), headerValue(e$4.operand()));
            }
            case Expr.Binary e$5 -> {
                return new Binary(e$5.pos(), e$5.op(), headerValue(e$5.left()), headerValue(e$5.right()));
            }
            case Expr.Paren e$6 -> {
                return new Paren(e$6.pos(), headerValue(e$6.inner()));
            }
            default -> {
                return e;
            }
        }
    }
    private List<Decl.TypeParam> headerTypeParams(List<Decl.TypeParam> params) {
        return params.stream().map(Nulls.nonNull(p -> headerTypeParam(p))).toList();
    }
    private Decl.TypeParam headerTypeParam(Decl.TypeParam param) {
        final var bound = param.bound();
        return new Decl.TypeParam(param.pos(), param.name(), (bound == null ? null : headerType(bound)));
    }
    private void emitEnum(Decl.EnumDecl e) {
        final var line = e.pos().line();
        final var head = annotations(e.annotations()) + typeModifiers(e, "enum") + " " + e.name() +
                typeList(" implements ", e.supertypes());
        emitDoc(e.pos(), List.of());
        if (e.fields().isEmpty() && e.methods().isEmpty()) {
            em.line(line, head + " { " + constantList(e) + " }");
            return;
        }
        em.line(line, head + " {");
        em.indent();
        em.line(line, constantList(e) + ";");
        emitEnumFields(e);
        emitEnumMethods(e);
        em.dedent();
        em.line(line, "}");
    }
    /** The methods after the fields, then a method for each field that a value of its interfaces requires, as a class gets. */
    private void emitEnumMethods(Decl.EnumDecl e) {
        emitBodyMethods(e.supertypes(), e.methods(), e.isPrivate(), List.of(), Set.of(),
                withThis(fieldTypes(e.fields()), e.name(), List.of()));
        final var written = new HashSet<String>();
        for (final var member : Implementations.requiredValues(file, options.siblings(), e.supertypes())) {
            final var field = Nulls.first(e.fields().stream().filter(f -> f.name().equals(member.name())).iterator());
            final var ownMethod = e.methods().stream().anyMatch(m -> m.name().equals(member.name()) && m.params().isEmpty());
            if (field != null && !ownMethod && written.add(member.name())) {
                em.line(field.pos().line(), "@Override public " + javaType(memberType(field)) + " " + member.name() +
                        "() { return " +
                        member.name() +
                        "; }");
            }
        }
    }
    /** `MERCURY(3.3e23), EARTH(5.97e24)`: the constants with the values of their fields. */
    private String constantList(Decl.EnumDecl e) {
        final var texts = new ArrayList<String>();
        var i = 0;
        while (i < e.constants().size()) {
            final var arguments = e.arguments().get(i);
            final var args = arguments.stream().map(Nulls.asGiven(a -> expr(a))).toList();
            texts.add(inlineDoc(e.constantPositions().get(i)) + e.constants().get(i) +
                    ((arguments.isEmpty() ? "" : "(" + String.join(", ", args) + ")")));
            i += 1;
        }
        return String.join(", ", texts);
    }
    /** The fields of an enum and the constructor that sets them, after the constants. */
    private void emitEnumFields(Decl.EnumDecl e) {
        if (e.fields().isEmpty()) {
            return;
        }
        final var line = e.pos().line();
        for (final var f : e.fields()) {
            emitDoc(f.pos(), List.of());
            em.line(f.pos().line(), annotations(f.annotations()) + "public final " + javaType(memberType(f)) + " " + f.name() + ";");
        }
        em.line(line, e.name() + "(" + parameters(e.fields(), line) + ") {");
        em.indent();
        for (final var f : e.fields()) {
            em.line(line, "this." + f.name() + " = " + f.name() + ";");
        }
        em.dedent();
        em.line(line, "}");
    }
    /** Fields, the constructor and the methods, inside the class that is open. */
    private void emitClassMembers(Decl.ClassDecl classDecl) {
        em.indent();
        final var outerClass = currentClass;
        final var outerMethods = currentMethods;
        final var outerPrivate = inPrivateType;
        final var outerVariables = nullableVariables;
        final var outerMembers = memberTypes;
        final var outerOpen = inOpenClass;
        currentClass = classDecl;
        inOpenClass = Frameworks.isOpen(file, classDecl, options.classes(), options.allOpen());
        currentMethods = classDecl.methods();
        memberTypes = withThis(withProbed(TypeInference.propertyTypes(file, options.siblings(), classDecl, options.classes()), classDecl), classDecl.name(),
                classDecl.typeParams());
        inPrivateType = classDecl.isPrivate();
        nullableVariables = nullableVariablesOf(classDecl.typeParams(), Set.of());
        final var lifting = classDecl.properties().stream().anyMatch(p -> !p.isLate() && Lifts.needed(propertyInit(p)));
        final var superArgs = classDecl.superArgs();
        final var inConstructor = !classDecl.parameters().isEmpty() || lifting || (superArgs != null && !superArgs.isEmpty()) ||
                !classDecl.constructors().isEmpty() ||
                classDecl.constructorPos() != null;
        final var outerConstructorOnly = constructorOnly;
        final var required = new HashSet<String>(Nulls.stream(Implementations.requiredValues(file, options.siblings(), classDecl.supertypes()))
                .map(Nulls.nonNull(v -> v.name())).toList());
        constructorOnly = Reads.constructorOnly(classDecl, file, options.siblings(), required);
        for (final var p : classDecl.parameters()) {
            if (!constructorOnly.contains(p.name())) {
                emitDoc(p.pos(), List.of());
                em.line(p.pos().line(), field(p, Nulls.stream(p.annotations()).filter(a -> onField(a)).toList()) + ";");
            }
        }
        for (final var p : classDecl.properties()) {
            resetCounters();
            final var initial = (inConstructor || p.isLate() ? "" : " = " + propertyCode(p, () -> expr(propertyInit(p))));
            emitDoc(p.pos(), List.of());
            em.line(p.pos().line(), field(p, p.annotations()) + initial + ";");
        }
        if (inConstructor) {
            emitConstructor(classDecl);
        }
        final var outerOverridden = overridden;
        final var outerRequired = requiredMethods;
        final var outerSupertypes = currentSupertypes;
        final var outerJava = javaOverridable;
        final var outerTypeParams = currentTypeParams;
        overridden = Implementations.overridable(file, options.siblings(), classDecl.supertypes());
        requiredMethods = Implementations.requiredMethods(file, options.siblings(), options.classes(), classDecl.supertypes());
        currentSupertypes = classDecl.supertypes();
        javaOverridable = Overrides.javaMethods(file, options.siblings(), options.classes(), classDecl.supertypes());
        currentTypeParams = classDecl.typeParams();
        for (final var method : classDecl.methods()) {
            resetCounters();
            emitFunction(method, false);
        }
        emitAccessors(classDecl);
        emitPropertyProbe(classDecl);
        overridden = outerOverridden;
        requiredMethods = outerRequired;
        currentSupertypes = outerSupertypes;
        javaOverridable = outerJava;
        currentTypeParams = outerTypeParams;
        constructorOnly = outerConstructorOnly;
        currentClass = outerClass;
        currentMethods = outerMethods;
        memberTypes = outerMembers;
        inPrivateType = outerPrivate;
        nullableVariables = outerVariables;
        inOpenClass = outerOpen;
        em.dedent();
    }
    /** The written types of fields, by name, which the methods of their data class or enum read. */
    private Map<String, TypeRef> fieldTypes(List<Expr.Param> fields) {
        final var types = new HashMap<String, TypeRef>();
        for (final var f : fields) {
            types.put(f.name(), memberType(f));
        }
        return types;
    }
    private Map<String, TypeRef> withThis(Map<String, TypeRef> members, String name, List<Decl.TypeParam> typeParams) {
        final var result = new HashMap<String, TypeRef>(members);
        final var pos = new Pos(1, 1);
        result.put("this", new TypeRef(pos, name, typeParams.stream().map(Nulls.nonNull(p -> new TypeRef(pos, p.name(), List.of(), false, List.of()))).toList(), false, List.of()));
        return result;
    }
    /** The types of a class's members, with those the compiler gave its properties. */
    private Map<String, TypeRef> withProbed(Map<String, TypeRef> types, Decl.ClassDecl classDecl) {
        final var result = new HashMap<String, TypeRef>(types);
        for (final var p : classDecl.properties()) {
            final var type = propertyTypes.get(classDecl.name() + "." + p.name());
            if (type != null && !result.containsKey(p.name())) {
                result.put(p.name(), type);
            }
        }
        return result;
    }
    /**
     * The probe method of a class, `$infer$Name`, which takes the class's parameters and declares the properties whose
     * types the compiler tells as locals, in their order, so that each may read the ones before it.
     */
    private void emitPropertyProbe(Decl.ClassDecl classDecl) {
        final var properties = classDecl.properties().stream().filter(p -> probed.contains(classDecl.name() + "." + p.name())).toList();
        if (properties.isEmpty()) {
            return;
        }
        resetCounters();
        final var params = classDecl.parameters().stream().map(Nulls.asGiven(p -> javaType(propertyTypeOf(p)) + " " + p.name())).toList();
        em.line(0, "private void " + JavaTypes.PROBE_METHOD + "$" + classDecl.name() + "(" + String.join(", ", params) + ") {");
        em.indent();
        for (final var p : properties) {
            final var init = propertyInit(p);
            em.line(p.pos().line(), "var " + p.name() + " = " + fieldValue(null, init, () -> expr(init)) + ";");
        }
        em.dedent();
        em.line(0, "}");
    }
    /** The written type of a property, or the one its value tells, which may read the class's parameters and typed properties. */
    private TypeRef propertyTypeOf(Decl.Property p) {
        final var type = p.type();
        if (type != null) {
            return type;
        }
        final var init = p.init();
        final @Nullable TypeRef inferred = (init == null ? null : TypeInference.propertyTypes(file, options.siblings(), currentClass, options.classes()).get(p.name()));
        final var key = Nulls.<String>or(Nulls.map(currentClass, $n1 -> $n1.name()), () -> "") + "." + p.name();
        final var probedType = (probed.contains(key) ? new TypeRef(p.pos(), "Object", List.of(), true, List.of()) : null);
        final var found = Nulls.or(Nulls.<@Nullable TypeRef>or(inferred, () -> propertyTypes.get(key)), () -> probedType);
        if (found == null) {
            throw new IllegalStateException("property " + p.name() + " has no type");
        }
        return found;
    }
    private void emitConstructor(Decl.ClassDecl classDecl) {
        final var line = classDecl.pos().line();
        final var params = classDecl.parameters().stream().map(Nulls.asGiven(p ->
                annotations(Nulls.stream(p.annotations()).filter(a -> onParameter(a)).toList()) + javaType(propertyTypeOf(p)) + " " + p.name())).toList();
        final var access = (classDecl.privateConstructor() ? "private " : "public ");
        em.line(line, annotations(classDecl.constructorAnnotations()) + access + classDecl.name() + "(" +
                String.join(", ", params) +
                ")" +
                throwsClause(declaredThrows(classDecl.constructorAnnotations())) +
                " {");
        em.indent();
        final var unchecked = new LinkedHashSet<String>();
        final var superArgs = classDecl.superArgs();
        final Set<String> own = (superArgs == null || superArgs.isEmpty() ? ownPropertyChecks(classDecl) : Set.of());
        if (!classDecl.privateConstructor() && !inPrivateType) {
            for (final var p : classDecl.parameters()) {
                if (isChecked(propertyTypeOf(p), false, nullableVariables) && !own.contains(p.name())) {
                    unchecked.add(p.name());
                }
            }
        }
        if (superArgs != null && !superArgs.isEmpty()) {
            final var args = superArgs.stream().map(Nulls.asGiven(a -> delegatedArgument(a, unchecked))).toList();
            em.line(line, "super(" + String.join(", ", args) + ");");
        }
        emitParamChecks(line, new ArrayList<String>(unchecked));
        for (final var p : classDecl.parameters()) {
            if (!constructorOnly.contains(p.name())) {
                em.line(p.pos().line(), "this." + p.name() + " = " + p.name() + ";");
            }
        }
        resetCounters();
        for (final var p : classDecl.properties()) {
            if (!p.isLate()) {
                final var stored = nullableType(propertyTypeOf(p));
                em.line(p.pos().line(), "this." + p.name() + " = " + propertyCode(p, () -> valueCode(p.pos().line(), propertyInit(p), stored)) + ";");
            }
        }
        em.dedent();
        em.line(line, "}");
        emitDelegatingConstructors(classDecl.name(), classDecl.constructors(), classDecl.typeParams());
        if (needsEmptyConstructor(classDecl)) {
            emitEmptyConstructor(classDecl);
        }
    }
    /**
     * `constructor(a: String) = this(a, 0)`: the constructors of a class or a data class that pass their values on, which
     * the type's own checks and fields come after.
     */
    private void emitDelegatingConstructors(String name, List<Decl.Constructor> constructors, List<Decl.TypeParam> typeParams) {
        for (final var k : constructors) {
            final var start = k.pos().line();
            final var visibility = (k.isPrivate() ? "private " : "public ");
            final var rest = (k.vararg() ? k.params().getLast() : null);
            final var safe = rest != null && !reifiable(Decl.elementType(rest), typeParams);
            emitDoc(k.pos(), List.of());
            em.line(start, annotations(k.annotations()) + ((safe ? "@SafeVarargs " : "")) + visibility + name + "(" +
                    parameters(k.params(), start, Set.of(), (rest == null ? null : rest.name())) +
                    ")" +
                    throwsClause(declaredThrows(k.annotations())) +
                    " {");
            em.indent();
            resetCounters();
            localTypes.clear();
            writtenLocalTypes.clear();
            elementTypes.clear();
            final var pending = new LinkedHashSet<String>();
            final var checks = !k.isPrivate() && !inPrivateType;
            for (final var p : k.params()) {
                localTypes.put(p.name(), p.type());
                writtenLocalTypes.put(p.name(), p.type());
                if (checks && isChecked(memberType(p), false, nullableVariables) && (rest == null || !p.name().equals(rest.name()))) {
                    pending.add(p.name());
                }
            }
            if (rest != null) {
                varargReads.put(rest.name(), varargList(rest, checks, false, nullableVariables));
            }
            final var args = Nulls.stream(k.args()).map(Nulls.asGiven(a -> delegatedArgument(a, pending))).toList();
            varargReads.clear();
            em.line(k.thisPos().line(), "this(" + String.join(", ", args) + ");");
            emitParamChecks(start, new ArrayList<String>(pending));
            em.dedent();
            em.line(start, "}");
        }
    }
    /**
     * JPA creates an entity without arguments and then sets its fields; a superclass that takes arguments may have
     * no such constructor to call.
     */
    private boolean needsEmptyConstructor(Decl.ClassDecl classDecl) {
        final var superArgs = classDecl.superArgs();
        return !classDecl.parameters().isEmpty() && (superArgs == null || superArgs.isEmpty()) &&
                (classDecl.constructors().stream().noneMatch(k -> k.params().isEmpty())) &&
                Frameworks.isEntity(file, classDecl, options.classes());
    }
    /** Protected, so that only JPA and subclasses reach it; Axolotl code does not see it. The fields JPA sets are null until then. */
    private void emitEmptyConstructor(Decl.ClassDecl classDecl) {
        final var line = classDecl.pos().line();
        em.line(line, "@SuppressWarnings({\"NullAway\", \"ProtectedMembersInFinalClass\"}) protected " + classDecl.name() + "() {");
        em.indent();
        for (final var p : classDecl.parameters()) {
            if (!p.mutable() && !constructorOnly.contains(p.name())) {
                em.line(line, "this." + p.name() + " = " + zero(javaType(propertyTypeOf(p))) + ";");
            }
        }
        for (final var p : classDecl.properties()) {
            if (!p.mutable()) {
                em.line(line, "this." + p.name() + " = " + zero(javaType(propertyTypeOf(p))) + ";");
            }
        }
        em.dedent();
        em.line(line, "}");
    }
    private String propertyCode(Decl.Property p, Supplier<String> code) {
        inPropertyInit = true;
        final var result = fieldValue(p.type(), propertyInit(p), code);
        inPropertyInit = false;
        return result;
    }
    /** A record has a method for each field; a class gets one for each value its interfaces require. */
    private void emitAccessors(Decl.ClassDecl classDecl) {
        final var written = new HashSet<String>();
        for (final var member : Implementations.requiredValues(file, options.siblings(), classDecl.supertypes())) {
            final var property = propertyNamed(classDecl, member.name());
            final var ownMethod = classDecl.methods().stream().anyMatch(m -> m.name().equals(member.name()) && m.params().isEmpty());
            if (property != null && !ownMethod && written.add(member.name())) {
                final var boxed = requiredMethods.stream().anyMatch(r -> r.name().equals(member.name()) && r.boxedParams().isEmpty() && r.boxedResult());
                final var type = (boxed ? boxedType(propertyTypeOf(property)) : javaType(propertyTypeOf(property)));
                em.line(property.pos().line(), "@Override public " + type + " " + member.name() + "() { return " + member.name() + "; }");
            }
        }
    }
    private Decl.@Nullable Property propertyNamed(Decl.ClassDecl classDecl, String name) {
        for (final var p : classDecl.parameters()) {
            if (p.name().equals(name)) {
                return p;
            }
        }
        for (final var p : classDecl.properties()) {
            if (p.name().equals(name)) {
                return p;
            }
        }
        return null;
    }
    private String field(Decl.Property p, List<Decl.Annotation> annotated) {
        final var visibility = (p.isPrivate() ? "private" : "public");
        final var modifier = (p.mutable() ? "" : " final");
        final var suppresses = annotated.stream().anyMatch(a -> a.name().equals("SuppressWarnings") || a.name().equals("java.lang.SuppressWarnings"));
        final var late = (p.isLate() && !suppresses ? "@SuppressWarnings(\"" + LATE_INIT + "\") " : "");
        return annotations(annotated) + late + visibility + modifier + " " + javaType(propertyTypeOf(p)) + " " + p.name();
    }
    /** `spec` or `this.spec` of a late property of the class whose code this is, which a read checks; null otherwise. */
    private @Nullable String lateProperty(Expr e) {
        @Nullable String name = null;
        if (e instanceof Expr.Name e$1 && analysis.fieldNames().contains(e$1)) {
            name = e$1.name();
        } else if (e instanceof Expr.Member e$2 && !e$2.safe()) {
            final var target = e$2.target();
            if (target instanceof Expr.Name target$3 && target$3.name().equals("this")) {
                name = e$2.name();
            }
        }
        final var found = name;
        return (found != null && isLate(found) ? found : null);
    }
    private boolean isLate(String name) {
        final var c = currentClass;
        return c != null && (c.properties().stream().anyMatch(p -> p.isLate() && p.name().equals(name)));
    }
    /** `Nulls.late(spec, "spec", "Ledger")`, which fails with the names when the property is not set yet. */
    private String lateRead(String name, String field) {
        return "Nulls.late(" + field + ", \"" + name + "\", \"" + java.util.Objects.requireNonNull(currentClass).name() + "\")";
    }
    /**
     * An annotation of a class parameter goes where its `@Target` allows, as Java does for a record component: on the
     * constructor parameter, on the field, or on both. One that cannot be read stays on the field.
     */
    private boolean onParameter(Decl.Annotation a) {
        final var targets = annotationTargets(a);
        return targets != null && targets.contains("PARAMETER");
    }
    /**
     * Spring injects a field with `@Autowired` or `@Value` once more after the constructor, and Micronaut one with its
     * `@Value` or `@Property`, so these stay on the parameter.
     */
    private boolean onField(Decl.Annotation a) {
        final var library = Libraries.classNamed(file, options.classes(), a.name());
        final var targets = (library == null ? null : options.classes().targets(library.name()));
        if (library == null || targets == null || !targets.contains("PARAMETER")) {
            return true;
        }
        return targets.contains("FIELD") && !INJECTING_ANNOTATIONS.contains(library.name());
    }
    private @Nullable List<String> annotationTargets(Decl.Annotation a) {
        final var library = Libraries.classNamed(file, options.classes(), a.name());
        return (library == null ? null : options.classes().targets(library.name()));
    }
    private void emitDataClass(Decl.DataClass dataClass) {
        final var line = dataClass.pos().line();
        final var head = annotations(dataClass.annotations()) + typeModifiers(dataClass, "record") + " " + dataClass.name() +
                typeParamList(dataClass.typeParams()) +
                "(" +
                parameters(dataClass.fields(), line, boxedFieldsOf(dataClass)) +
                ")" +
                typeList(" implements ", dataClass.supertypes());
        emitDoc(dataClass.pos(), dataClass.fields(), dataClass.typeParams());
        if (witherFields(dataClass).isEmpty() && dataClass.methods().isEmpty() && checkedFields(dataClass).isEmpty() &&
                dataClass.init() == null &&
                dataClass.constructors().isEmpty()) {
            em.line(line, head + " {}");
            return;
        }
        em.line(line, head + " {");
        em.indent();
        emitDataClassMethods(dataClass);
        em.dedent();
        em.line(line, "}");
    }
    /**
     * The fields a Java caller of a public data class's constructor could pass null for, and the nullable collections it
     * could pass a null element in.
     */
    private Map<String, FieldCheck> checkedFields(Decl.DataClass dataClass) {
        if (dataClass.isPrivate() || !options.paramChecks()) {
            return Map.of();
        }
        final var variables = nullableVariablesOf(dataClass.typeParams(), Set.of());
        final var boxed = boxedFieldsOf(dataClass);
        final var checks = new LinkedHashMap<String, FieldCheck>();
        for (final var f : dataClass.fields()) {
            final var type = memberType(f);
            final var elements = elementCheck(type, f.name(), variables);
            if (elements != null) {
                checks.put(f.name(), elements);
            } else if (isChecked(type, boxed.contains(f.name()), variables)) {
                checks.put(f.name(), new FieldCheck(paramCheck(f.name()), false));
            }
        }
        return checks;
    }
    /**
     * A field gets a call to the runtime. Inside a collection (name is null), return the check
     * its parent needs for each element. No check means that the contents may all be null.
     */
    private @Nullable FieldCheck elementCheck(TypeRef type, @Nullable String name, Set<String> variables) {
        final var args = type.args();
        if (args.size() == 1 && isJavaUtil(type.name(), COLLECTION_TYPES)) {
            final var item = args.getFirst();
            final var nested = elementCheck(item, null, variables);
            if (nested == null) {
                if (!nonNullElement(item, variables)) {
                    return null;
                }
                if (name != null) {
                    return new FieldCheck("Nulls.elements(" + name + ", \"" + name + "\")", false);
                }
            }
            return contentsCheck(name, type.nullable(), "Nulls.collectionOf(" + Nulls.<String>or(Nulls.map(nested, $n1 -> $n1.code()), () -> "Nulls.REQUIRED") + ")");
        }
        if (args.size() == 2 && isJavaUtil(type.name(), Set.of("Map"))) {
            final var keys = nonNullElement(args.getFirst(), variables);
            final var values = nonNullElement(args.getLast(), variables);
            final var keyCheck = elementCheck(args.getFirst(), null, variables);
            final var valueCheck = elementCheck(args.getLast(), null, variables);
            if (keyCheck == null && valueCheck == null) {
                if (!keys && !values) {
                    return null;
                }
                if (name != null) {
                    return new FieldCheck("Nulls.entries(" + name + ", \"" + name + "\", " + keys + ", " + values + ")", false);
                }
            }
            final var key = Nulls.<String>or(Nulls.map(keyCheck, $n2 -> $n2.code()), () -> ((keys ? "Nulls.REQUIRED" : "Nulls.ANY")));
            final var value = Nulls.<String>or(Nulls.map(valueCheck, $n3 -> $n3.code()), () -> ((values ? "Nulls.REQUIRED" : "Nulls.ANY")));
            return contentsCheck(name, type.nullable(), "Nulls.mapOf(" + key + ", " + value + ")");
        }
        return null;
    }
    private FieldCheck contentsCheck(@Nullable String name, boolean nullable, String check) {
        return new FieldCheck((name == null && nullable ? "Nulls.orNull(" + check + ")" : check), true);
    }
    /** `java.util.List` as written, or `List` that the file imports from java.util. */
    private boolean isJavaUtil(String name, Set<String> names) {
        if (name.startsWith("java.util.")) {
            return names.contains(name.substring("java.util.".length()));
        }
        return names.contains(name) && (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.name(), "java.util." + name)));
    }
    private boolean nonNullElement(TypeRef type, Set<String> variables) {
        return !type.nullable() && !type.name().equals("*") && (!type.args().isEmpty() || !variables.contains(type.name()));
    }
    private Set<String> boxedFieldsOf(Decl.DataClass dataClass) {
        return Implementations.boxedFields(file, options.siblings(), options.classes(), dataClass);
    }
    /**
     * The checks of the fields and the `init` block in a compact constructor, then the methods, which read the fields by name
     * as a class's do.
     */
    private void emitDataClassMethods(Decl.DataClass dataClass) {
        final var checked = checkedFields(dataClass);
        final var init = dataClass.init();
        if (!checked.isEmpty() || init != null) {
            final var line = dataClass.pos().line();
            final var holder = "Checks$" + dataClass.name();
            if (checked.values().stream().anyMatch(c -> c.nested())) {
                em.line(line, "private static final class " + holder + " {");
                em.indent();
                for (final var entry : checked.entrySet()) {
                    final var check = entry.getValue();
                    if (check.nested()) {
                        em.line(line, "static final Nulls.Check " + entry.getKey() + " = " + check.code() + ";");
                    }
                }
                em.dedent();
                em.line(line, "}");
            }
            em.line(line, "/** Creates the record, checking the values of its fields. */");
            em.line(line, "public " + dataClass.name() + " {");
            em.indent();
            for (final var f : dataClass.fields()) {
                final var check = checked.get(f.name());
                if (check != null) {
                    final var call = (check.nested() ? "Nulls.nested(" + f.name() + ", \"" + f.name() + "\", " + holder + "." +
                            f.name() +
                            ")" :
                            check.code());
                    if (memberType(f).nullable()) {
                        em.line(line, "if (" + f.name() + " != null) {");
                        em.indent();
                        em.line(line, call + ";");
                        em.dedent();
                        em.line(line, "}");
                    } else {
                        em.line(line, call + ";");
                    }
                }
            }
            if (init != null) {
                emitInit(dataClass, init);
            }
            em.dedent();
            em.line((init == null ? line : init.end().line()), "}");
        }
        if (!dataClass.constructors().isEmpty()) {
            final var outerPrivate = inPrivateType;
            final var outerVariables = nullableVariables;
            inPrivateType = dataClass.isPrivate();
            nullableVariables = nullableVariablesOf(dataClass.typeParams(), Set.of());
            emitDelegatingConstructors(dataClass.name(), dataClass.constructors(), dataClass.typeParams());
            inPrivateType = outerPrivate;
            nullableVariables = outerVariables;
        }
        emitWithers(dataClass);
        emitBodyMethods(dataClass.supertypes(), dataClass.methods(), dataClass.isPrivate(), dataClass.typeParams(),
                boxedFieldsOf(dataClass), withThis(fieldTypes(dataClass.fields()), dataClass.name(), dataClass.typeParams()));
    }
    /** The statements of `init`, after the checks, where the fields are the parameters of the compact constructor. */
    private void emitInit(Decl.DataClass dataClass, Stmt.Block init) {
        resetCounters();
        returnType = null;
        resultTypeRef = null;
        localTypes.clear();
        writtenLocalTypes.clear();
        elementTypes.clear();
        boxedLocals.clear();
        boxedLocals.addAll(boxedFieldsOf(dataClass));
        collectionLocals.clear();
        for (final var f : dataClass.fields()) {
            localTypes.put(f.name(), f.type());
            writtenLocalTypes.put(f.name(), f.type());
        }
        functionVariables = nullableVariablesOf(dataClass.typeParams(), Set.of());
        emitStatements(init.statements());
        functionVariables = Set.of();
        methodTypeParams = Set.of();
    }
    /**
     * `withRoom(room)` for each field: a copy of the record with that field changed, `state.withRoom(next).withTurns(n)`,
     * which Java code calls as well. The constructor checks the new value as it checks the others. Only its file sees a
     * private data class, which gets the ones the file uses.
     */
    private void emitWithers(Decl.DataClass dataClass) {
        final var boxed = boxedFieldsOf(dataClass);
        final var typeArgs = dataClass.typeParams().stream().map(Nulls.asGiven(p -> p.name())).toList();
        final var self = dataClass.name() + ((typeArgs.isEmpty() ? "" : "<" + String.join(", ", typeArgs) + ">"));
        final var created = dataClass.name() + ((typeArgs.isEmpty() ? "" : "<>"));
        final var names = dataClass.fields().stream().map(Nulls.asGiven(f -> f.name())).toList();
        for (final var f : witherFields(dataClass)) {
            final var line = f.pos().line();
            final var type = (boxed.contains(f.name()) ? boxedType(memberType(f)) : javaType(memberType(f)));
            em.line(line, "/**");
            em.line(line, " * Returns a copy with {@code " + f.name() + "} set to the given value.");
            em.line(line, " *");
            em.line(line, " * @param " + f.name() + " the new value");
            em.line(line, " * @return the copy");
            em.line(line, " */");
            em.line(line, "public " + self + " " + Decl.witherName(f.name()) + "(" + type + " " + f.name() + ") {");
            em.indent();
            em.line(line, "return new " + created + "(" + String.join(", ", names) + ");");
            em.dedent();
            em.line(line, "}");
        }
    }
    private List<Expr.Param> witherFields(Decl.DataClass dataClass) {
        if (!dataClass.isPrivate()) {
            return dataClass.fields();
        }
        final var used = References.usedNames(file, options.classes());
        return dataClass.fields().stream().filter(f -> used.contains(Decl.witherName(f.name()))).toList();
    }
    /** The methods of a data class or an enum, which read the fields by name. */
    private void emitBodyMethods(List<TypeRef> supertypes, List<Decl.Function> methods, boolean isPrivate,
            List<Decl.TypeParam> typeParams, Set<String> boxed, Map<String, TypeRef> members) {
        final var outerOverridden = overridden;
        final var outerRequired = requiredMethods;
        final var outerMethods = currentMethods;
        final var outerPrivate = inPrivateType;
        final var outerVariables = nullableVariables;
        final var outerBoxed = boxedFields;
        final var outerMembers = memberTypes;
        final var outerOpen = inOpenClass;
        inOpenClass = false;
        final var outerSupertypes = currentSupertypes;
        final var outerJava = javaOverridable;
        final var outerTypeParams = currentTypeParams;
        overridden = Implementations.overridable(file, options.siblings(), supertypes);
        requiredMethods = Implementations.requiredMethods(file, options.siblings(), options.classes(), supertypes);
        currentSupertypes = supertypes;
        javaOverridable = Overrides.javaMethods(file, options.siblings(), options.classes(), supertypes);
        currentTypeParams = typeParams;
        boxedFields = boxed;
        currentMethods = methods;
        memberTypes = members;
        inPrivateType = isPrivate;
        nullableVariables = nullableVariablesOf(typeParams, Set.of());
        for (final var method : methods) {
            resetCounters();
            emitFunction(method, false);
        }
        currentMethods = outerMethods;
        memberTypes = outerMembers;
        overridden = outerOverridden;
        requiredMethods = outerRequired;
        currentSupertypes = outerSupertypes;
        javaOverridable = outerJava;
        currentTypeParams = outerTypeParams;
        boxedFields = outerBoxed;
        inPrivateType = outerPrivate;
        nullableVariables = outerVariables;
        inOpenClass = outerOpen;
    }
    private void emitInterface(Decl.Interface iface) {
        final var line = iface.pos().line();
        final var head = annotations(iface.annotations()) + typeModifiers(iface, (interfaceModifier(iface) + " interface").trim()) + " " + iface.name() +
                typeParamList(iface.typeParams()) +
                typeList(" extends ", iface.supertypes()) +
                permits(iface);
        emitDoc(iface.pos(), List.of());
        if (iface.members().isEmpty() && iface.methods().isEmpty()) {
            em.line(line, head + " {}");
            return;
        }
        em.line(line, head + " {");
        emitRequiredValues(iface);
        em.line(line, "}");
    }
    private void emitRequiredValues(Decl.Interface iface) {
        em.indent();
        for (final var member : iface.members()) {
            emitDoc(member.pos(), List.of());
            em.line(member.pos().line(), javaType(memberType(member)) + " " + member.name() + "();");
        }
        for (final var method : iface.methods()) {
            final var returnType = method.returnType();
            final var resultType = (returnType == null ? "void" : javaType(returnType));
            if (!Implementations.hasBody(method)) {
                final var rest = (method.vararg() ? method.params().getLast().name() : null);
                emitDoc(method.pos(), List.of());
                em.line(method.pos().line(), annotations(method.annotations()) + typeParams(method.typeParams(), iface.typeParams()) + resultType + " " +
                        method.name() +
                        "(" +
                        parameters(method.params(), method.pos().line(), Set.of(), rest) +
                        ")" +
                        throwsClause(declaredThrows(method.annotations())) +
                        ";");
            }
        }
        emitDefaultMethods(iface);
        em.dedent();
    }
    /** The methods with a body, Java's default methods, which read the values of the interface as the methods they are. */
    private void emitDefaultMethods(Decl.Interface iface) {
        final var methods = iface.methods().stream().filter(m -> Implementations.hasBody(m)).toList();
        if (methods.isEmpty()) {
            return;
        }
        final var outerOverridden = overridden;
        final var outerRequired = requiredMethods;
        final var outerMethods = currentMethods;
        final var outerPrivate = inPrivateType;
        final var outerVariables = nullableVariables;
        final var outerMembers = memberTypes;
        final var outerSupertypes = currentSupertypes;
        final var outerTypeParams = currentTypeParams;
        overridden = Implementations.overridable(file, options.siblings(), iface.supertypes());
        requiredMethods = Implementations.requiredMethods(file, options.siblings(), options.classes(), iface.supertypes());
        currentSupertypes = iface.supertypes();
        currentTypeParams = iface.typeParams();
        currentMethods = iface.methods();
        final var values = new ArrayList<Expr.Param>(iface.members());
        for (final var inherited : Implementations.requiredValues(file, options.siblings(), iface.supertypes())) {
            if (values.stream().noneMatch(m -> m.name().equals(inherited.name()))) {
                values.add(inherited);
            }
        }
        memberTypes = withThis(fieldTypes(values), iface.name(), iface.typeParams());
        interfaceValues = values.stream().map(Nulls.nonNull(m -> m.name())).toList();
        inInterface = true;
        inPrivateType = iface.isPrivate();
        nullableVariables = nullableVariablesOf(iface.typeParams(), Set.of());
        for (final var method : methods) {
            resetCounters();
            emitFunction(method, false);
        }
        interfaceValues = List.of();
        inInterface = false;
        currentSupertypes = outerSupertypes;
        currentTypeParams = outerTypeParams;
        currentMethods = outerMethods;
        memberTypes = outerMembers;
        overridden = outerOverridden;
        requiredMethods = outerRequired;
        inPrivateType = outerPrivate;
        nullableVariables = outerVariables;
    }
    /** Java wants an interface under a sealed one to be sealed or open itself. */
    private String interfaceModifier(Decl.Interface iface) {
        if (iface.isSealed()) {
            return " sealed";
        }
        final var underSealed = Nulls.stream(Exhaustiveness.declsOf(file, options.siblings()))
                .anyMatch(d -> d instanceof Decl.Interface d$1 && d$1.isSealed() && extendsInterface(iface, d$1.name()));
        return (underSealed ? " non-sealed" : "");
    }
    /**
     * A sealed interface that types of other files of its package implement names all its implementations, since Java
     * finds only those of its own file: a type its file is named after by its name, any other by its file's class.
     */
    private String permits(Decl.Interface iface) {
        if (!iface.isSealed()) {
            return "";
        }
        final var others = new ArrayList<String>();
        for (final var sibling : options.siblings()) {
            if (Objects.equals(sibling.packageName(), file.packageName())) {
                for (final var d : sibling.decls()) {
                    if (isTypeDecl(d) && extendsInterface(supertypesOf(d), iface.name())) {
                        others.add((d.name().equals(sibling.className()) ? d.name() : sibling.className() + "." + d.name()));
                    }
                }
            }
        }
        if (others.isEmpty()) {
            return "";
        }
        Collections.sort(others);
        final var own = new ArrayList<String>();
        for (final var d : file.decls()) {
            if (isTypeDecl(d) && extendsInterface(supertypesOf(d), iface.name())) {
                final var nestedInInterface = iface.name().equals(file.className()) && !java.util.Objects.equals(d.name(), file.className()) && !isHeld(d);
                own.add((nestedInInterface ? iface.name() + "." + d.name() : d.name()));
            }
        }
        own.addAll(others);
        return " permits " + String.join(", ", own);
    }
    private boolean extendsInterface(Decl.Interface iface, String parentName) {
        return extendsInterface(iface.supertypes(), parentName);
    }
    private boolean extendsInterface(List<TypeRef> supertypes, String parentName) {
        return supertypes.stream().anyMatch(t -> t.name().equals(parentName));
    }
    private void emitValue(Decl.Value value) {
        final var declared = value.type();
        final var type = (declared != null ? javaType(declared) : valueTypes.getOrDefault(value.name(), "Object"));
        final var line = value.pos().line();
        final var head = annotations(value.annotations()) + visibility(value) + " static final " + type + " " + value.name();
        emitDoc(value.pos(), List.of());
        em.line(line, joined(head, " = ", fieldValue(declared, value.init(), () -> expr(value.init())), line, startLine(value.init())) + ";");
    }
    /** The value of a top-level {@code val} or a class property, which a pipe stored as a {@code List<String?>} keeps nulls in. */
    private String fieldValue(@Nullable TypeRef declared, Expr init, Supplier<String> code) {
        storedType = declared;
        storedValue = withoutParens(init);
        final var result = code.get();
        storedType = null;
        storedValue = null;
        return result;
    }
    private void emitProbe() {
        resetCounters();
        em.line(0, "private static void " + JavaTypes.PROBE_METHOD + "() {");
        em.indent();
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Value decl$1 && probed.contains(decl$1.name())) {
                em.line(decl$1.pos().line(), "var " + decl$1.name() + " = " + fieldValue(null, decl$1.init(), () -> expr(decl$1.init())) + ";");
            }
        }
        em.dedent();
        em.line(0, "}");
    }
    private void emitFunction(Decl.Function f, boolean isStatic) {
        final var required = (isStatic ? null : Nulls.first(requiredMethods.stream().filter(r -> Implementations.isRequired(r, f)).iterator()));
        final var boxed = boxedParameters(f, required);
        final var rest = (f.vararg() ? f.params().getLast() : null);
        final var inherited = (isStatic || inInterface ? null : Overrides.overriddenJava(f, javaOverridable, currentMethods, currentTypeParams));
        final Map<String, String> javaTypes = (inherited == null ? Map.of() : overriddenTypes(f, inherited));
        final var chars = new HashSet<String>();
        for (final var name : javaTypes.keySet()) {
            if ("char".equals(javaTypes.get(name))) {
                chars.add(name);
            }
        }
        final var params = (isStatic && isMain(f) ? "String[] args" :
                parameters(f.params(), f.pos().line(), boxed, (rest == null ? null : rest.name()), javaTypes));
        final var declaredReturn = f.returnType();
        final var resultType = (declaredReturn == null ? "void" :
                (required != null && required.boxedResult() ? boxedType(declaredReturn) :
                (inherited != null && Overrides.givesChar(f, inherited) ? "char" :
                javaType(declaredReturn))));
        final var modifier = (isStatic ? ((holding ? "" : visibility(f) + " ")) + "static " : (inInterface && !f.isPrivate() ? "default " : visibility(f) + " "));
        final var written = f.annotations().stream().anyMatch(a -> a.name().equals("Override"));
        final var overrides = Implementations.overrides(f, overridden) || overridesObject(f);
        final var overridesJava = inherited != null;
        final var override = (!isStatic && !written && (overrides || overridesJava) ? "@Override " : "");
        final var overridable = (inInterface || inOpenClass) && !isStatic && !f.isPrivate();
        final var safe = rest != null && !overridable && !reifiable(Decl.elementType(rest), f.typeParams());
        final var safeVarargs = (safe ? "@SafeVarargs " : "");
        final var fixed = (safe && !isStatic && !f.isPrivate() ? "final " : "");
        emitDoc(f.pos(), List.of());
        final var generics = typeParams(f.typeParams(), (isStatic ? List.of() : currentTypeParams));
        em.line(f.pos().line(), override + annotations(f.annotations()) + safeVarargs + modifier + fixed + generics + resultType +
                " " +
                f.name() +
                "(" +
                params +
                ")" +
                referenceThrowsOf(f, overrides) +
                " {");
        returnType = (declaredReturn == null ? null : nullableType(declaredReturn));
        resultTypeRef = declaredReturn;
        localTypes.clear();
        writtenLocalTypes.clear();
        elementTypes.clear();
        boxedLocals.clear();
        boxedLocals.addAll(boxed);
        if (!isStatic) {
            boxedLocals.addAll(boxedFields.stream().filter(n -> f.params().stream().noneMatch(p -> p.name().equals(n))).toList());
        }
        collectionLocals.clear();
        for (final var p : f.params()) {
            localTypes.put(p.name(), p.type());
            writtenLocalTypes.put(p.name(), p.type());
        }
        em.indent();
        final var variables = nullableVariablesOf(f.typeParams(), nullableVariables);
        functionVariables = variables;
        methodTypeParams = Set.copyOf(f.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList());
        inEquals = f.name().equals("equals") && f.params().size() == 1;
        final var checks = !f.isPrivate() && (isStatic || !inPrivateType);
        final Set<String> own = (checks ? ownChecks(f, (isStatic ? List.of() : currentMethods)) : Set.of());
        for (final var name : chars) {
            em.line(f.pos().line(), "Character " + name + "$ = " + name + ";");
            varargReads.put(name, name + "$");
        }
        if (checks) {
            final var checked = f.params().stream().filter(p -> isChecked(memberType(p), boxed.contains(p.name()), variables) && !own.contains(p.name()) && !chars.contains(p.name()))
                    .map(Nulls.asGiven(p -> p.name())).toList();
            emitParamChecks(f.pos().line(), Nulls.stream(checked).filter(name -> rest == null || !name.equals(rest.name())).toList());
        }
        if (rest != null) {
            final var list = varargList(rest, checks && !own.contains(rest.name()), boxed.contains(rest.name()), variables);
            em.line(f.pos().line(), listType(rest) + " " + rest.name() + "$ = " + list + ";");
            varargReads.put(rest.name(), rest.name() + "$");
        }
        final var exprBody = f.exprBody();
        final var body = f.body();
        final var throwsNothing = exprBody instanceof Expr.Literal exprBody$1 || (body != null && body.statements().isEmpty()) || (exprBody == null && body == null);
        final List<String> passed = (isStatic || inInterface || throwsNothing ? List.of() : passedOn(f));
        if (!passed.isEmpty()) {
            openPassingOn(f.pos().line(), passed);
        }
        if (exprBody != null) {
            final var line = exprBody.pos().line();
            final Stmt stmt = (declaredReturn == null ? new ExprStmt(exprBody.pos(), exprBody) : new Return(exprBody.pos(), exprBody));
            statement(stmt);
            closePassingOn(line, passed);
            em.dedent();
            em.line(line, "}");
        } else if (body != null) {
            emitStatements(body.statements());
            closePassingOn(body.end().line(), passed);
            em.dedent();
            em.line(body.end().line(), "}");
        }
        varargReads.clear();
        functionVariables = Set.of();
        methodTypeParams = Set.of();
        inEquals = false;
    }
    /**
     * The checked exceptions that the Java methods a method overrides declare, which its body may throw as Java's could:
     * `doFilterInternal` of a servlet filter calls `chain.doFilter`, which throws `IOException` and `ServletException`.
     */
    private List<String> passedOn(Decl.Function f) {
        @Nullable List<String> result = null;
        for (final var type : currentSupertypes) {
            final var library = Libraries.classNamed(file, options.classes(), type.name());
            final var thrown = (library == null ? null : options.classes().thrown(library.name(), f.name(), f.params().size()));
            final var common = result;
            if (thrown != null) {
                result = (common == null ? thrown : common.stream().filter(x -> thrown.contains(x)).toList());
            }
        }
        return Nulls.<List<String>>or(result, () -> List.of());
    }
    private String referenceThrowsOf(Decl.Function f, boolean overrides) {
        if (Frameworks.isTestMethod(file, f.annotations())) {
            return " throws Exception";
        }
        final var declared = declaredThrows(f.annotations());
        if (!f.isPrivate()) {
            final var allowed = Nulls.map(options.references().get(Nulls.<String>or(file.packageName(), () -> "")), $n1 -> $n1.get(f.name()));
            if (allowed != null && !overrides && !inInterface && (f.exprBody() != null || f.body() != null)) {
                referred.put(f.name(), allowed);
            }
            return throwsClause(declared);
        }
        final var thrown = referenceThrows.get(f.name());
        final var all = new LinkedHashSet<String>(declared);
        if (thrown != null) {
            all.addAll(thrown);
        }
        return throwsClause(all);
    }
    private String throwsClause(Collection<String> names) {
        return (names.isEmpty() ? "" : " throws " + String.join(", ", names));
    }
    /**
     * The classes of `@Throws(IOException.class)` or `@Throws({ IOException.class, SQLException.class })`, which the Java
     * signature declares so that Java callers can catch them. The annotation stays in the Java, where javac checks its classes.
     */
    private List<String> declaredThrows(List<Decl.Annotation> annotations) {
        final var result = new ArrayList<String>();
        for (final var a : annotations) {
            if (isThrowsAnnotation(a)) {
                for (final var arg : a.args()) {
                    collectThrown(arg, result);
                }
            }
        }
        return result;
    }
    private void collectThrown(Decl.AnnotationArg arg, List<String> out) {
        final var value = arg.value();
        if (value instanceof Expr.ClassLiteral value$1) {
            final var name = Expr.pathName(value$1.target());
            final var thrown = (name == null ? null : javaType(new TypeRef(value$1.pos(), name, List.of(), false, List.of())));
            if (thrown != null && !out.contains(thrown)) {
                out.add(thrown);
            }
        }
        for (final var element : arg.elements()) {
            collectThrown(element, out);
        }
    }
    /** `axl.lang.Throws`, unless the file has a `Throws` of its own. */
    private boolean isThrowsAnnotation(Decl.Annotation a) {
        if (a.name().equals("axl.lang.Throws")) {
            return true;
        }
        return a.name().equals("Throws") && (file.imports().stream().noneMatch(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), "Throws"))) &&
                (file.decls().stream().noneMatch(d -> java.util.Objects.equals(d.name(), "Throws")));
    }
    /**
     * The body goes into a `try` whose `catch` throws those exceptions on undeclared, as Axolotl code does: the method declares
     * nothing, so that callers of the class, a `use` of an `AutoCloseable` among them, are not asked to handle them.
     */
    private void openPassingOn(int line, List<String> passed) {
        em.line(line, "try {");
        em.indent();
        for (final var x : passed) {
            if (!CATCH_ALL.contains(x)) {
                em.line(line, "Attempts.mayThrow(" + x + ".class);");
            }
        }
    }
    private void closePassingOn(int line, List<String> passed) {
        if (passed.isEmpty()) {
            return;
        }
        final var error = "$ex" + nextException();
        em.dedent();
        em.line(line, "} catch (" + String.join(" | ", passed.stream().map(Nulls.nonNull(x -> passedName(x))).toList()) + " " + error + ") {");
        em.line(line, "    throw Attempts.passOn(" + error + ");");
        em.line(line, "}");
    }
    /** `Exception` and `Throwable` as the generated code names them elsewhere, other classes by their canonical name. */
    private String passedName(String exception) {
        return (CATCH_ALL.contains(exception) ? exception.substring("java.lang.".length()) : exception);
    }
    /**
     * `fn save(key: String, value: Int)` implementing `fn save(key: K, value: V)`: Java has `Integer` where
     * the interface has a type variable, and `int` would not override.
     */
    private Set<String> boxedParameters(Decl.Function f, @Nullable RequiredMethod required) {
        final var result = new HashSet<String>();
        if (required == null) {
            return result;
        }
        var i = 0;
        while (i < f.params().size()) {
            if (required.boxedParams().get(i)) {
                result.add(f.params().get(i).name());
            }
            i += 1;
        }
        return result;
    }
    /**
     * Whether a parameter of this type is checked on entry: Java callers can pass null for any reference, while
     * Axolotl's own calls pass none where the type is not `T?` or a type variable that may stand for one.
     */
    private boolean isChecked(TypeRef type, boolean boxed, Set<String> variables) {
        if (!options.paramChecks() || type.nullable() || (PRIMITIVE_NAMES.containsKey(type.name()) && !boxed)) {
            return false;
        }
        return !type.args().isEmpty() || !variables.contains(type.name());
    }
    /**
     * The list a `vararg` parameter is in the body, from the array Java passes under the parameter's own name, so that
     * Javadoc and Kotlin see it; the body's list is `ids$`. A null array from Java is no values, as if the caller had passed
     * none; checked, a null element fails on entry, where the values may not be null.
     */
    private String varargList(Expr.Param p, boolean checked, boolean boxed, Set<String> variables) {
        final var array = p.name();
        if (!checked || !options.paramChecks() || !isChecked(Decl.elementType(p), boxed, variables)) {
            return "Nulls.varargs(" + array + ")";
        }
        return "Nulls.varargs(" + array + ", \"" + p.name() + "\")";
    }
    /** The type of the list of a {@code vararg} parameter, {@code List<String>} where the file imports the interface. */
    private String listType(Expr.Param p) {
        final var type = memberType(p);
        final var imported = file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.name(), type.name()));
        return javaType((imported ? new TypeRef(type.pos(), "List", type.args(), false, List.of()) : type));
    }
    /**
     * Whether Java keeps the class of the values of `T...` at run time: not for a type variable or a type with arguments, for
     * which Java callers would create a generic array.
     */
    private boolean reifiable(TypeRef element, List<Decl.TypeParam> typeParams) {
        final var own = memberTypes.get("this");
        final var variables = new HashSet<String>(typeParams.stream().map(Nulls.nonNull(p -> p.name())).toList());
        if (own != null) {
            variables.addAll(own.args().stream().map(Nulls.nonNull(a -> a.name())).toList());
        }
        return (element.args().stream().allMatch(a -> a.name().equals(TypeRef.ANY))) && !variables.contains(element.name());
    }
    /** Only the variable's own bound matters. In {@code <T, U : T>} a T can be null and a U cannot. */
    private Set<String> nullableVariablesOf(List<Decl.TypeParam> typeParams, Set<String> outer) {
        final var result = new HashSet<String>(outer);
        for (final var p : typeParams) {
            final var bound = p.bound();
            if (bound == null || bound.nullable()) {
                result.add(p.name());
            }
        }
        return result;
    }
    /**
     * The parameters a function checks itself before anything else, so that its own check is the one a null from Java
     * meets: with `Objects.requireNonNull(p, ...)` or another validator of `p`, see validates.
     */
    private Set<String> ownChecks(Decl.Function f, List<Decl.Function> methods) {
        final var params = new HashMap<String, @Nullable TypeRef>();
        for (final var p : f.params()) {
            params.put(p.name(), p.type());
        }
        final var leading = new ArrayList<Expr>();
        final var exprBody = f.exprBody();
        final var body = f.body();
        if (exprBody != null) {
            leading.add(exprBody);
        } else if (body != null) {
            for (final var st : body.statements()) {
                final @Nullable Expr value = switch (st) {
                    case Stmt.ExprStmt st$1 -> st$1.expr();
                    case Stmt.Local st$2 -> st$2.init();
                    case Stmt.Return st$3 -> st$3.value();
                    case null, default -> null;
                };
                if (value == null) {
                    break;
                }
                leading.add(value);
            }
        }
        return checkedFirst(leading, params, methods);
    }
    /**
     * The class parameters the first properties of a class check, as the first statements of a function do: the
     * constructor sets them first, before anything reads the parameters.
     */
    private Set<String> ownPropertyChecks(Decl.ClassDecl classDecl) {
        final var params = new HashMap<String, @Nullable TypeRef>();
        for (final var p : classDecl.parameters()) {
            params.put(p.name(), propertyTypeOf(p));
        }
        final var leading = new ArrayList<Expr>();
        for (final var property : classDecl.properties()) {
            final var init = property.init();
            if (init == null) {
                break;
            }
            leading.add(init);
        }
        return checkedFirst(leading, params, classDecl.methods());
    }
    /** The parameters the leading expressions check, one each, for as long as each expression is only the check. */
    private Set<String> checkedFirst(List<Expr> leading, Map<String, @Nullable TypeRef> params, List<Decl.Function> methods) {
        final var result = new HashSet<String>();
        for (final var e : leading) {
            final var call = firstCall(e);
            final var checked = (call == null ? null : checkedParameter(call, params, methods));
            if (call == null || checked == null) {
                break;
            }
            result.add(checked);
            if (!java.util.Objects.equals(call, withoutParens(e))) {
                break;
            }
        }
        return result;
    }
    /** The call Java makes first in an expression: `nonNull(v, "v")` of `nonNull(v, "v").length()`. */
    private Expr.@Nullable Call firstCall(Expr e) {
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Call inner$1) {
            final var target = inner$1.target();
            final var before = (target == null ? null : firstCall(target));
            return (before != null ? before : inner$1);
        }
        return (inner instanceof Expr.Member inner$2 ? firstCall(inner$2.target()) : null);
    }
    /** `p` of a call that checks the parameter `p`, its first argument. */
    private @Nullable String checkedParameter(Expr.Call call, Map<String, @Nullable TypeRef> params, List<Decl.Function> methods) {
        final var first = (call.args().isEmpty() ? null : withoutParens(call.args().getFirst()));
        if (!(first instanceof Expr.Name first$1) || !params.containsKey(first$1.name()) || call.safe()) {
            return null;
        }
        return (validates(call, params.get(first$1.name()), methods) ? first$1.name() : null);
    }
    /**
     * A static import also brings in methods of the same name as a field. With several owners javac can
     * select a method of another class. An inherited method, even a protected one, can hide the imports.
     */
    private boolean uncertainValidatorImport(String name, int arity) {
        @Nullable String imported = null;
        for (final var i : file.imports()) {
            if (i.kind() != Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), name)) {
                if (imported != null && !java.util.Objects.equals(imported, i.name())) {
                    return true;
                }
                imported = i.name();
            }
        }
        if (imported == null) {
            return false;
        }
        if (name.equals("equals") && arity == 1) {
            return true;
        }
        final var supertypes = Nulls.or(Nulls.map(currentClass, $n1 -> $n1.supertypes()), () -> currentSupertypes);
        final var owner = typeOfFile();
        return !supertypes.isEmpty() || (owner != null && !supertypesOf(owner).isEmpty());
    }
    /** `Objects.requireNonNull(p)` or `Objects.requireNonNull(p, message)`, with the class imported or the function. */
    private boolean isRequireNonNull(Expr.Call e) {
        if (!e.name().equals("requireNonNull") || e.args().size() > 2) {
            return false;
        }
        final var target = e.target();
        final var owner = (target == null ? null : Expr.pathName(target));
        final var viaClass = owner != null && (java.util.Objects.equals(owner, "java.util.Objects") ||
                (java.util.Objects.equals(owner, "Objects") && (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.name(), "java.util.Objects")))));
        final var viaFunction = target == null &&
                (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.FN && java.util.Objects.equals(i.name(), "java.util.Objects.requireNonNull")));
        return viaClass || viaFunction;
    }
    /**
     * Whether a call validates its first argument, of the type given: the parameter there takes null, {@code T?} or a Java
     * parameter that says nothing of null, and the result is that type without {@code ?}, the type of the argument, as
     * {@code fn nonNull<T : Object>(value: T?, name: String) -> T}. A function that only reads the value, as {@code println(p)} or
     * {@code log(p)}, gives nothing or another type.
     */
    private boolean validates(Expr.Call call, @Nullable TypeRef type, List<Decl.Function> methods) {
        final var target = call.target();
        final var owner = (target == null ? null : Expr.pathName(target));
        if (type == null || (target != null && owner == null) || FALLBACKS.contains(call.name())) {
            return false;
        }
        final var arity = call.args().size();
        if (owner == null && uncertainValidatorImport(call.name(), arity)) {
            return false;
        }
        final var functions = functionsCalled(owner, call.name(), arity, methods);
        if (functions != null) {
            return !functions.isEmpty() && (functions.stream().allMatch(f -> isValidator(f, type)));
        }
        if (isRequireNonNull(call)) {
            return true;
        }
        final var javaOwner = (owner != null ? Nulls.box(owner) : importedOwner(call.name()));
        final var library = (javaOwner == null ? null : Libraries.classNamed(file, options.classes(), javaOwner));
        final var validated = (library == null ? null : options.classes().validated(library.name(), call.name(), arity));
        return validated != null && (validated.isEmpty() || java.util.Objects.equals(validated, type.name()) || validated.endsWith("." + type.name()));
    }
    /**
     * The functions of the build a call may reach, by the owner written before it: the methods of the class, the
     * functions of the file, of another file of the build or one imported from there; null for a Java class.
     */
    private @Nullable List<Decl.Function> functionsCalled(@Nullable String owner, String name, int arity, List<Decl.Function> methods) {
        if (owner == null) {
            final var own = methods.stream().filter(m -> m.name().equals(name) && Decl.takes(m, arity)).toList();
            if (!own.isEmpty()) {
                return own;
            }
            final var functions = functionsOf(file, name, arity);
            final var owners = file.imports().stream().filter(i -> i.kind() == Import.Kind.FN && java.util.Objects.equals(i.simpleName(), name))
                    .map(Nulls.asGiven(i -> i.name().substring(0, i.name().lastIndexOf(".")))).toList();
            if (!functions.isEmpty() || owners.isEmpty()) {
                return functions;
            }
            final var siblings = Nulls.stream(options.siblings()).filter(s -> owners.contains(qualifiedClassName(s))).toList();
            if (siblings.isEmpty()) {
                return null;
            }
            final var imported = new ArrayList<Decl.Function>();
            for (final var sibling : siblings) {
                imported.addAll(functionsOf(sibling, name, arity));
            }
            return imported;
        }
        if (java.util.Objects.equals(owner, file.className())) {
            return functionsOf(file, name, arity);
        }
        final var importedType = Nulls.first(file.imports().stream().filter(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), owner)).iterator());
        for (final var sibling : options.siblings()) {
            final var named = (importedType != null ? importedType.name().equals(qualifiedClassName(sibling)) :
                    Boolean.valueOf((java.util.Objects.equals(sibling.className(), owner) && samePackage(sibling)) || qualifiedClassName(sibling).equals(owner)));
            if (named) {
                return functionsOf(sibling, name, arity);
            }
        }
        return null;
    }
    /** `pkg.Checks` of `import fn pkg.Checks.nonNull`, or null when no function of that name is imported. */
    private @Nullable String importedOwner(String name) {
        final var imported = Nulls.first(file.imports().stream().filter(i -> i.kind() == Import.Kind.FN && java.util.Objects.equals(i.simpleName(), name)).iterator());
        return (imported == null ? null : imported.name().substring(0, imported.name().lastIndexOf(".")));
    }
    private List<Decl.Function> functionsOf(SourceFile source, String name, int arity) {
        final var own = source.className().equals(file.className()) && samePackage(source);
        final var result = new ArrayList<Decl.Function>();
        for (final var decl : source.decls()) {
            if (decl instanceof Decl.Function decl$1 && decl$1.name().equals(name) && Decl.takes(decl$1, arity) && (own || !decl$1.isPrivate())) {
                result.add(decl$1);
            }
        }
        return result;
    }
    private String qualifiedClassName(SourceFile source) {
        final var pkg = source.packageName();
        return (pkg == null ? source.className() : pkg + "." + source.className());
    }
    /** `T?` in, `T` out: a type variable of the function, or the class of the value passed. */
    private boolean isValidator(Decl.Function f, TypeRef type) {
        final var taken = (f.params().isEmpty() ? null : f.params().getFirst().type());
        final var given = f.returnType();
        if (taken == null || given == null || !taken.nullable() || given.nullable() ||
                !javaType(new TypeRef(taken.pos(), taken.name(), taken.args(), false, taken.annotations())).equals(javaType(given))) {
            return false;
        }
        return (f.typeParams().stream().anyMatch(p -> p.name().equals(given.name()))) || given.name().equals(type.name());
    }
    /** One check per parameter at the start of the body, on the line of the declaration. */
    private void emitParamChecks(int line, List<String> names) {
        for (final var name : names) {
            em.line(line, paramCheck(name) + ";");
        }
    }
    private String paramCheck(String name) {
        return "Nulls.param(" + name + ", \"" + name + "\")";
    }
    /**
     * An argument of `this(...)` or `super(...)`, before which Java allows no statement: a parameter that is still
     * to be checked is checked where it is passed on.
     */
    private String delegatedArgument(Expr a, Set<String> unchecked) {
        final var code = expr(a);
        return (a instanceof Expr.Name a$1 && code.equals(a$1.name()) && unchecked.remove(a$1.name()) ? paramCheck(code) : code);
    }
    private void emitStatements(List<Stmt> list) {
        final var writtenBefore = new HashMap<String, @Nullable TypeRef>(writtenLocalTypes);
        final var choicesBefore = conditionalLocals;
        for (final var stmt : list) {
            statement(stmt);
        }
        conditionalLocals = choicesBefore;
        writtenLocalTypes.clear();
        writtenLocalTypes.putAll(writtenBefore);
    }
    private void statement(Stmt stmt) {
        switch (stmt) {
            case Stmt.Local stmt$1 -> {
                localStatement(stmt$1);
            }
            case Stmt.Assign stmt$2 -> {
                assignStatement(stmt$2);
            }
            case Stmt.Return stmt$3 -> {
                returnStatement(stmt$3);
            }
            case Stmt.Jump stmt$4 -> {
                em.line(stmt$4.pos().line(), jumpCode(stmt$4));
            }
            case Stmt.AttemptExit stmt$5 -> {
                attemptExitStatement(stmt$5);
            }
            case Stmt.Use stmt$6 -> {
                useStatement(stmt$6);
            }
            case Stmt.If stmt$7 -> {
                ifStatement(stmt$7);
            }
            case Stmt.While stmt$8 -> {
                emitWhile(stmt$8);
            }
            case Stmt.For stmt$9 -> {
                emitFor(stmt$9);
            }
            case Stmt.Count stmt$10 -> {
                emitCount(stmt$10);
            }
            case Stmt.ExprStmt stmt$11 -> {
                exprStatement(stmt$11);
            }
            case Stmt.Block stmt$12 -> {
                em.line(stmt$12.pos().line(), "{");
                em.indent();
                emitStatements(stmt$12.statements());
                em.dedent();
                em.line(stmt$12.end().line(), "}");
            }
        }
    }
    private void localStatement(Stmt.Local local) {
        final var line = local.pos().line();
        final var declared = local.type();
        final var init = widened(local.init(), declared);
        final var modifiers = (local.mutable() ? "" : "final ");
        final var whole = withoutParens(init);
        final var branchType = (declared == null && whole instanceof Expr.Conditional whole$1 ? typedBranch(whole$1) : null);
        final var thrown = (declared == null && whole instanceof Expr.Attempt whole$2 && withoutParens(whole$2.handler()) instanceof Expr.Throw ? typeOf(whole$2.body()) : null);
        final var unboxed = (thrown == null ? null : primitive(thrown));
        final var typeCode = (declared != null ? javaType(declared) : (branchType != null ? javaType(branchType) : Nulls.or(unboxed, () -> "var")));
        if (whole instanceof Expr.When whole$3) {
            emitWhen(line, whole$3, modifiers + typeCode + " " + local.name() + " = ", WhenForm.VALUE);
            localTypes.put(local.name(), declared);
            writtenLocalTypes.put(local.name(), declared);
            return;
        }
        final var localType = Nulls.or(declared, () -> Nulls.or(branchType, () -> Nulls.or(typeOf(init), () -> floatingType(comparedJavaType(whole)))));
        if (localType == null && whole instanceof Expr.Conditional whole$4) {
            final var agreed = agreedBranchType(whole$4);
            if (agreed != null) {
                final var choices = new HashMap<String, TypeRef>(conditionalLocals);
                choices.put(local.name(), agreed);
                conditionalLocals = choices;
            }
        }
        final var stored = (declared == null ? null : nullableType(declared));
        final var tried = (whole instanceof Expr.Attempt whole$5 && throwsInHandler(whole$5) ? Nulls.<@Nullable TypeRef>or(declared, () -> knownType(whole$5.body())) : null);
        if (tried != null && whole instanceof Expr.Attempt whole$6) {
            withCopiesOf(line, Captures.inTryCatch(whole$6, analysis), () -> {
                em.line(line, modifiers + javaType(tried) + " " + local.name() + ";");
                tryValue(line, local.name() + " = ", whole$6, declared, stored);
            });
        } else {
            withCopiesOf(line, Captures.capturedIn(init, analysis, inlinesElvis(init)), () -> {
                storedType = declared;
                storedValue = whole;
                storedInLocal = declared == null;
                final var code = (init instanceof Expr.Try init$7 ? unwrapTry(line, init$7) : valueCode(line, init, stored));
                storedType = null;
                storedValue = null;
                storedInLocal = false;
                em.line(line, modifiers + typeCode + " " + local.name() + " = " + code + ";");
            });
        }
        localTypes.put(local.name(), localType);
        writtenLocalTypes.put(local.name(), declared);
        final var first = (localType == null && whole instanceof Expr.Pipe whole$8 ? firstElement(whole$8) : null);
        if (first != null) {
            elementTypes.put(local.name(), first);
        }
        if (declared == null && isCollectionValue(whole)) {
            collectionLocals.add(local.name());
        } else {
            collectionLocals.remove(local.name());
        }
        final var unwrapped = whole instanceof Expr.Try whole$9 || whole instanceof Expr.Elvis whole$10 || whole instanceof Expr.NotNull whole$11 || isBoxedResult(whole);
        if (declared == null && unwrapped) {
            boxedLocals.add(local.name());
        } else {
            boxedLocals.remove(local.name());
        }
    }
    /** The type of the one typed branch of a conditional whose other branch is a call of unknown type, such as `List.of()`. */
    private @Nullable TypeRef typedBranch(Expr.Conditional c) {
        final var thenType = typeOf(c.then());
        final var elseType = typeOf(c.otherwise());
        if (thenType == null && elseType != null && !elseType.args().isEmpty() && withoutParens(c.then()) instanceof Expr.Call) {
            return elseType;
        }
        if (elseType == null && thenType != null && !thenType.args().isEmpty() && withoutParens(c.otherwise()) instanceof Expr.Call) {
            return thenType;
        }
        if (thenType == null && elseType == null) {
            return Nulls.or(emptyBranch(c.then(), c.otherwise()), () -> emptyBranch(c.otherwise(), c.then()));
        }
        return null;
    }
    /** Java infers {@code List<?>} from {@code List.of()} alongside a prior conditional over {@code List<T>}. */
    private @Nullable TypeRef emptyBranch(Expr factory, Expr source) {
        final var call = withoutParens(factory);
        if (!(call instanceof Expr.Call call$1) || !call$1.args().isEmpty() || !call$1.typeArgs().isEmpty() ||
                (!call$1.name().equals("of") && !call$1.name().startsWith("empty"))) {
            return null;
        }
        final var value = withoutParens(source);
        final var agreed = (value instanceof Expr.Conditional value$2 ? agreedBranchType(value$2) :
                Nulls.box((value instanceof Expr.Name value$3 && !elementTypes.containsKey(value$3.name()) ? conditionalLocals.get(value$3.name()) : null)));
        return (agreed == null ? null : factoryResultType(agreed, call$1, true));
    }
    private @Nullable TypeRef agreedBranchType(Expr.Conditional c) {
        final var a = branchContract(withoutParens(c.then()));
        if (a == null || a.nullable() || a.args().isEmpty() || hasWildcard(a)) {
            return null;
        }
        final var b = branchContract(withoutParens(c.otherwise()));
        return (b != null && javaType(a).equals(javaType(b)) ? a : null);
    }
    private @Nullable TypeRef branchContract(Expr value) {
        if (value instanceof Expr.Name value$1) {
            return writtenLocalType(value$1);
        }
        if (!(value instanceof Expr.Call value$2) || value$2.target() != null || !currentSupertypes.isEmpty() ||
                (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.FN && java.util.Objects.equals(i.simpleName(), value$2.name())))) {
            return null;
        }
        final var functions = functionsCalled(null, value$2.name(), value$2.args().size(), currentMethods);
        if (functions == null || functions.size() != 1) {
            return null;
        }
        final var f = functions.getFirst();
        final var type = f.returnType();
        if (type == null || !f.typeParams().isEmpty() || (!currentMethods.contains(f) && !file.decls().contains(f))) {
            return null;
        }
        return factoryParameter(type, file.decls().contains(f));
    }
    private void assignStatement(Stmt.Assign assign) {
        final var line = assign.pos().line();
        final var assigned = assign.value();
        final var lhs = assign.target();
        final var inlineElvis = inlinesElvis(assigned) &&
                !(lhs instanceof Expr.Member lhs$1 && lhs$1.target() instanceof Expr.Member && isPath(lhs$1.target()));
        withCopiesOf(line, Captures.capturedIn(assigned, analysis, inlineElvis), () -> {
            final var valueLifts = inlineElvis || Lifts.needed(assigned);
            final var target = assignTarget(line, assign.target(), valueLifts);
            final var readsOld = valueLifts && !assign.op().equals("=") && !isLocal(assign.target());
            final @Nullable String old = (readsOld ? newTemp() : null);
            if (old != null) {
                em.line(line, "var " + old + " = " + target + ";");
            }
            final var code = (valueLifts ? valueCode(line, assigned, null) : expr(assigned));
            em.line(line, Nulls.<String>or(old, () -> target) + " " + assign.op() + " " + code + ";");
            if (old != null) {
                em.line(line, target + " = " + old + ";");
            }
        });
    }
    private void returnStatement(Stmt.Return ret) {
        final var line = ret.pos().line();
        final var value = ret.value();
        if (value == null) {
            em.line(line, "return;");
            return;
        }
        final var whole = withoutParens(value);
        if (whole instanceof Expr.When whole$1) {
            emitWhen(line, whole$1, "", WhenForm.RESULT);
            return;
        }
        if (throwsInHandler(whole) && whole instanceof Expr.Attempt whole$2) {
            withCopiesOf(line, Captures.inTryCatch(whole$2, analysis), () -> tryValue(line, "return ", whole$2, resultTypeRef, returnType));
            return;
        }
        withCopiesOf(line, Captures.capturedIn(value, analysis, inlinesElvis(value)), () -> {
            storedType = resultTypeRef;
            storedValue = whole;
            final var code = valueCode(line, widened(value, resultTypeRef), returnType);
            storedType = null;
            storedValue = null;
            em.line(line, "return " + code + ";");
        });
    }
    private void ifStatement(Stmt.If ifStmt) {
        final var split = shortCircuitWithLift(ifStmt.condition());
        if (split != null && leavesOnEither(ifStmt, split)) {
            exitingOr(ifStmt, split);
            return;
        }
        if (split != null && splitsCondition(ifStmt)) {
            shortCircuitIf(ifStmt, split);
            return;
        }
        emitIf(ifStmt, "");
        em.line(blockEnd(ifStmt), "}");
        smart = union(smart, narrowedAfter(ifStmt));
    }
    private void exprStatement(Stmt.ExprStmt exprStmt) {
        final var line = exprStmt.pos().line();
        final var e = withoutParens(exprStmt.expr());
        final var condition = runsWhen(e);
        final var tail = ifTails.remove(exprStmt);
        if (Nulls.same(tail, WhenForm.RESULT)) {
            returnStatement(new Return(exprStmt.pos(), exprStmt.expr()));
        } else if (tail != null) {
            emitYield(exprStmt);
        } else if (e instanceof Expr.When e$1) {
            emitWhen(line, e$1, "", WhenForm.STATEMENT);
        } else if (e instanceof Expr.Throw e$2) {
            withCopies(line, e$2.value(), () -> em.line(line, "throw " + lifted(line, e$2.value()).code() + ";"));
        } else if (condition != null) {
            final var action = actionOf(e);
            final var thenBlock = new Block(action.pos(), List.of(new ExprStmt(action.pos(), action)), action.pos());
            statement(new If(exprStmt.pos(), condition, thenBlock, null));
        } else if (e instanceof Expr.Try e$3) {
            withCopies(line, e$3.inner(), () -> unwrapTry(line, e$3));
        } else if (e instanceof Expr.Attempt e$4) {
            attemptStatement(line, e$4);
        } else if (Chains.hasSafeStep(e)) {
            typeJavaLambdas(e);
            final var chain = deconstructed(flattened(e));
            withCopiesOf(line, Captures.inStatementChain(chain, analysis), () -> safeChainStatement(line, chain, Lifts.needed(e)));
        } else if (Lifts.needed(e)) {
            withCopies(line, e, () -> liftedStatement(line, e));
        } else {
            withCopies(line, e, () -> em.line(line, expr(e) + ";"));
        }
    }
    /**
     * Emits the `if` chain up to, but not including, the final closing brace.
     * An `else if` whose condition needs copies becomes `else { copies; if ... }`.
     */
    private void emitIf(Stmt.If ifStmt, String prefix) {
        final var line = ifStmt.pos().line();
        final var condition = ifStmt.condition();
        final var captured = Captures.capturedIn(condition, analysis);
        final var prelude = !captured.isEmpty() || Lifts.needed(condition);
        if (!prefix.isEmpty() && prelude) {
            em.line(line, prefix + "{");
            em.indent();
            statement(ifStmt);
            em.dedent();
            return;
        }
        final var plain = prefix.isEmpty() && captured.isEmpty() && ifStmt.elseBranch() == null;
        final var nested = (plain ? andWithLiftedRight(condition) : null);
        if (nested != null) {
            em.line(line, "if (" + lifted(line, nested.left()).code() + ") {");
            em.indent();
            final var inner = new If(ifStmt.pos(), nested.right(), ifStmt.then(), null);
            narrowed(whenTrue(nested.left()), () -> {
                emitIf(inner, "");
                em.line(blockEnd(inner), "}");
            });
            em.dedent();
            return;
        }
        withCopies(line, condition, () -> em.line(line, prefix + "if (" + lifted(line, condition).code() + ") {"));
        narrowed(whenTrue(condition), () -> emitBlock(ifStmt.then()));
        final var negated = whenFalse(condition);
        final var otherwise = (negated.isEmpty() ? otherCase(condition) : negated);
        final var elseBranch = ifStmt.elseBranch();
        if (elseBranch instanceof Stmt.If elseBranch$1) {
            narrowed(otherwise, () -> emitIf(elseBranch$1, "} else "));
        } else if (elseBranch instanceof Stmt.Block elseBranch$2) {
            em.line(elseBranch$2.pos().line(), "} else {");
            narrowed(otherwise, () -> emitBlock(elseBranch$2));
        }
    }
    private boolean splitsCondition(Stmt.If ifStmt) {
        final var condition = ifStmt.condition();
        final var simpleAnd = ifStmt.elseBranch() == null && condition instanceof Expr.Binary condition$1 && condition$1.op().equals("&&");
        if (simpleAnd || !Captures.capturedIn(condition, analysis).isEmpty()) {
            return false;
        }
        return shortCircuitWithLift(condition) != null;
    }
    /**
     * {@code if (s != null && try ok(s)) {...} else {...}}, or {@code ||}: nested ifs keep what the left side
     * checks known where it holds, which a boolean temporary would hide from NullAway. The branch
     * taken inside them leaves a loop that runs once, so that the other one is written only once.
     */
    private void shortCircuitIf(Stmt.If ifStmt, Expr.Binary b) {
        final var line = ifStmt.pos().line();
        final var and = b.op().equals("&&");
        final var otherwise = asBlock(ifStmt.elseBranch());
        final Stmt.@Nullable Block inside = (and ? ifStmt.then() : otherwise);
        final Stmt.@Nullable Block after = (and ? otherwise : ifStmt.then());
        em.line(line, "do {");
        em.indent();
        final var left = lifted(line, b.left()).code();
        em.line(line, "if (" + ((and ? left : negated(left))) + ") {");
        em.indent();
        final var right = narrowedValue(rightNarrowing(b), () -> lifted(line, b.right()).code());
        em.line(line, "if (" + ((and ? right : negated(right))) + ") {");
        final var outerWrapper = inWrapper;
        inWrapper = true;
        if (inside != null) {
            final var holds = (and ? whenTrue(b) : whenFalse(b));
            narrowed(holds, () -> emitBlock(inside));
        }
        final var closing = (inside == null ? line : inside.end().line());
        if (inside == null || !exits(inside)) {
            em.indent();
            em.line(closing, "break;");
            em.dedent();
        }
        em.line(closing, "}");
        em.dedent();
        em.line(line, "}");
        if (after != null) {
            emitStatements(after.statements());
        }
        inWrapper = outerWrapper;
        em.dedent();
        em.line(blockEnd(ifStmt), "} while (false);");
    }
    private boolean leavesOnEither(Stmt.If ifStmt, Expr.Binary b) {
        final var simple = b.op().equals("||") && ifStmt.elseBranch() == null;
        return simple && exits(ifStmt.then()) && Captures.capturedIn(b, analysis).isEmpty();
    }
    /**
     * `if (x !is T || try bad()) { return }`: one `if` for each side, each leaving with the body, so
     * that what the left side tested still holds after them, as after a single `if`.
     */
    private void exitingOr(Stmt.If ifStmt, Expr.Binary b) {
        final var line = ifStmt.pos().line();
        em.line(line, "if (" + lifted(line, b.left()).code() + ") {");
        narrowed(whenTrue(b.left()), () -> emitBlock(ifStmt.then()));
        em.line(ifStmt.then().end().line(), "}");
        smart = union(smart, whenFalse(b.left()));
        em.line(line, "if (" + lifted(line, b.right()).code() + ") {");
        narrowed(whenTrue(b.right()), () -> emitBlock(ifStmt.then()));
        em.line(ifStmt.then().end().line(), "}");
        smart = union(smart, whenFalse(b.right()));
    }
    /**
     * After `if (r is Err) { ...; return }` a Result can only be an Ok, and after `r is Ok` an Err:
     * `r.value()` then reads the value through the runtime, which javac types from `r`. The entry is
     * `!value:r` or `!error:r`.
     */
    private Map<String, String> otherCase(Expr condition) {
        final var test = withoutParens(condition);
        if (!(test instanceof Expr.Is test$1) || test$1.negated() || !(test$1.target() instanceof Expr.Name)) {
            return Map.of();
        }
        final var target = test$1.target();
        if (!(target instanceof Expr.Name target$2) || !neverChanges(target$2)) {
            return Map.of();
        }
        final var accessor = resultAccessor(test$1.type());
        if (accessor != null) {
            final var remaining = (java.util.Objects.equals(accessor, "value") ? "error" : "value");
            return Map.of(target$2.name(), "!" + remaining + ":" + bareName(target$2.name()));
        }
        final var subject = typeOf(target$2);
        final var other = otherImplementation(test$1.type(), subject);
        if (other == null) {
            return Map.of();
        }
        final var cast = "((" + testedType(other, subject) + ") " + bareName(target$2.name()) + ")";
        narrowedTypes.put(cast, other);
        return Map.of(target$2.name(), cast);
    }
    /**
     * {@code if (o is None) { return }} on an {@code Option<T>} of the build with the two implementations {@code Some} and
     * {@code None}: afterwards {@code o} is a {@code Some}, which a cast tells Java, with the type arguments the subject gives.
     */
    private @Nullable TypeRef otherImplementation(TypeRef tested, @Nullable TypeRef subject) {
        if (subject == null) {
            return null;
        }
        final var parent = declaredType(subject.name());
        if (parent == null) {
            return otherLibraryImplementation(tested, subject);
        }
        if (!(parent instanceof Decl.Interface parent$1) || !parent$1.isSealed()) {
            return null;
        }
        final var testedName = tested.name().substring(tested.name().lastIndexOf('.') + 1);
        final var implementations = Nulls.stream(Exhaustiveness.declsOf(file, options.siblings()))
                .filter(d -> isTypeDecl(d) && (supertypesOf(d).stream().anyMatch(t -> sameType(t.name(), subject.name()))))
                .map(Nulls.asGiven(d -> d.name())).toList();
        if (implementations.size() != 2 || !implementations.contains(testedName)) {
            return null;
        }
        final var otherName = (java.util.Objects.equals(implementations.get(0), testedName) ? implementations.get(1) : implementations.get(0));
        final var other = new TypeRef(tested.pos(), otherName, List.of(), false, List.of());
        final var otherDecl = declaredType(otherName);
        if (otherDecl != null && !typeParamsOf(otherDecl).isEmpty() && argumentsOf(other, subject) == null) {
            return null;
        }
        return other;
    }
    /** The same for a sealed type of the classpath, whose permitted classes the compiled class names. */
    private @Nullable TypeRef otherLibraryImplementation(TypeRef tested, TypeRef subject) {
        final var parent = Libraries.classNamed(file, options.classes(), subject.name());
        final var test = Libraries.classNamed(file, options.classes(), tested.name());
        if (parent == null || test == null) {
            return null;
        }
        final var permitted = parent.shape().permitted();
        if (permitted.size() != 2 || !permitted.contains(test.name())) {
            return null;
        }
        final var otherName = (permitted.get(0).equals(test.name()) ? permitted.get(1) : permitted.get(0));
        final var other = new TypeRef(tested.pos(), otherName, List.of(), false, List.of());
        final var otherClass = Libraries.classNamed(file, options.classes(), otherName);
        if (otherClass == null || (!otherClass.shape().typeParameters().isEmpty() && argumentsOf(other, subject) == null)) {
            return null;
        }
        return other;
    }
    private Map<String, String> narrowedAfter(Stmt.If ifStmt) {
        final var thenExits = exits(ifStmt.then());
        final var elseBranch = ifStmt.elseBranch();
        final var elseExits = elseBranch != null && exits(elseBranch);
        if (thenExits && !elseExits) {
            final var other = otherCase(ifStmt.condition());
            return (other.isEmpty() ? whenFalse(ifStmt.condition()) : other);
        }
        if (elseExits && !thenExits) {
            return whenTrue(ifStmt.condition());
        }
        return Map.of();
    }
    private void emitWhile(Stmt.While loop) {
        final var line = loop.pos().line();
        final var condition = loop.condition();
        final var label = newLoopLabel(loop.body());
        markLastContinue(loop.body());
        final var plain = Captures.capturedIn(condition, analysis).isEmpty();
        if (plain && !Lifts.needed(condition)) {
            em.line(line, loopHead(label) + "while (" + expr(condition) + ") {");
            inLoop(label, () -> narrowed(whenTrue(condition), () -> emitBlock(loop.body())));
        } else {
            em.line(line, loopHead(label) + "while (true) {");
            em.indent();
            final var split = (plain ? shortCircuitWithLift(condition) : null);
            if (split != null) {
                whileChecks(line, split);
            } else {
                withCopies(line, condition, () -> em.line(line, "if (" + negated(lifted(line, condition).code()) + ") break;"));
            }
            inLoop(label, () -> narrowed(whenTrue(condition), () -> emitStatements(loop.body().statements())));
            em.dedent();
        }
        em.line(loop.body().end().line(), "}");
    }
    private void whileChecks(int line, Expr.Binary b) {
        final var left = lifted(line, b.left()).code();
        final var and = b.op().equals("&&");
        em.line(line, "if (" + negated(left) + ") " + ((and ? "break;" : "{")));
        if (!and) {
            em.indent();
        }
        final var right = narrowedValue(rightNarrowing(b), () -> lifted(line, b.right()).code());
        em.line(line, "if (" + negated(right) + ") break;");
        if (!and) {
            em.dedent();
            em.line(line, "}");
        }
    }
    /**
     * A `when` is a Java switch. As a statement its branches are statements, after `return` they return
     * their last expression, and as a value they yield it; head is what comes before a switch that is
     * a value. Each `is` condition has a branch of its own, so a branch with several is written for each.
     */
    private void emitWhen(int line, Expr.When w, String head, WhenForm form) {
        final var subject = new ArrayList<String>();
        final var bindingName = w.bindingName();
        final var subjectType = typeOf(w.subject());
        final var byIndex = switchesByIndex(w, subjectType);
        final var gives = form == WhenForm.VALUE || form == WhenForm.EXPRESSION;
        withCopies(line, w.subject(), () -> {
            if (bindingName != null || (byIndex && (form != WhenForm.EXPRESSION || !isPure(w.subject())))) {
                final var name = Nulls.<String>or(bindingName, () -> "") + "$e" + newPattern();
                em.line(line, "final var " + name + " = " + lifted(line, w.subject()).code() + ";");
                subject.add(name);
            } else {
                subject.add(Nulls.<String>or(unnarrowed(w.subject()), () -> lifted(line, w.subject()).code()));
            }
        });
        final var subjectCode = subject.getFirst();
        final var narrowedName = Nulls.or(bindingName, () -> narrowableName(withoutParens(w.subject())));
        final var whole = nameBinding(bindingName, subjectCode);
        final var mayBeNull = subjectType == null || subjectType.nullable();
        final var selector = (byIndex ? armIndex(subjectCode, w, mayBeNull) : (boxesSubject(w, subjectType) ? "Nulls.box(" + subjectCode + ")" : subjectCode));
        em.line(line, head + "switch (" + selector + ") {");
        em.indent();
        final var outerValues = whenValues;
        final var outerElse = elseLabel;
        whenValues = (gives ? armValues(w) : List.of());
        elseLabel = elseLabelOf(w, subjectType, byIndex);
        final var outerBindings = whenBindings;
        final var hadLocal = bindingName != null && localTypes.containsKey(bindingName);
        final var outerType = (bindingName == null ? null : localTypes.put(bindingName, subjectType));
        if (bindingName != null) {
            whenBindings = union(outerBindings, whole);
        }
        final var outerSubject = subjectTypeOf;
        subjectTypeOf = subjectType;
        final var outerSwitch = inSwitch;
        inSwitch = true;
        var i = 0;
        while (i < w.arms().size()) {
            final var arm = w.arms().get(i);
            final var index = (byIndex ? i : -1);
            narrowed(whole, () -> emitArm(arm, narrowedName, form, index));
            i += 1;
        }
        inSwitch = outerSwitch;
        whenValues = outerValues;
        elseLabel = outerElse;
        subjectTypeOf = outerSubject;
        whenBindings = outerBindings;
        if (bindingName != null) {
            if (hadLocal) {
                localTypes.put(bindingName, outerType);
            } else {
                localTypes.remove(bindingName);
            }
        }
        if (form == WhenForm.RESULT && needsUnreachableDefault(w)) {
            em.line(w.end().line(), "default -> throw new IllegalStateException();");
        } else if (form == WhenForm.STATEMENT && !byIndex && hasNullArm(w) && needsUnreachableDefault(w)) {
            em.line(w.end().line(), "default -> {}");
        }
        em.dedent();
        em.line(w.end().line(), (form == WhenForm.VALUE ? "};" : "}"));
    }
    /**
     * A `when` inside an expression that is not split into statements: a lambda of one expression, a branch of an `if`
     * value, what `?.`, `?:` and `attempt` run in a lambda, or the value of a top-level `val`. It is a Java switch
     * expression; one that needs statements for its subject is wrapped in a switch whose block holds them.
     */
    private String inlineWhen(Expr.When w, boolean inLambda) {
        final var line = w.pos().line();
        final var subject = w.subject();
        final var statements = w.bindingName() != null || (switchesByIndex(w, typeOf(subject)) && !isPure(subject)) ||
                !Captures.capturedIn(subject, analysis).isEmpty();
        final var outer = em;
        final var outerCopied = readsCopies;
        em = new Emitter();
        readsCopies = readsCopies || inLambda;
        if (statements) {
            em.line(line, "switch (0) {");
            em.indent();
            em.line(line, "default -> {");
            em.indent();
            emitWhen(line, w, "yield ", WhenForm.VALUE);
            em.dedent();
            em.line(w.end().line(), "}");
            em.dedent();
            em.line(w.end().line(), "}");
        } else {
            emitWhen(line, w, "", WhenForm.EXPRESSION);
        }
        final var code = em.inlined();
        em = outer;
        readsCopies = outerCopied;
        return code;
    }
    /**
     * A name narrowed by an earlier test is switched on as it was declared: its `is` branches may test
     * the other classes, which Java rejects for the narrowed type.
     */
    private @Nullable String unnarrowed(Expr subject) {
        final var inner = withoutParens(subject);
        if (inner instanceof Expr.Name inner$1 && smart.containsKey(inner$1.name())) {
            return whenBindings.getOrDefault(inner$1.name(), inner$1.name());
        }
        return null;
    }
    private @Nullable String narrowableName(Expr subject) {
        if (subject instanceof Expr.Name subject$1 && neverChanges(subject$1)) {
            return subject$1.name();
        }
        return null;
    }
    /**
     * Java switches on numbers that fit an int, strings, enums and types only: a `when` over a Long,
     * Double, Float or Boolean switches on the number of the branch that matches.
     */
    private boolean switchesByIndex(Expr.When w, @Nullable TypeRef subjectType) {
        if (subjectType != null && Set.of("Long", "Double", "Float", "Boolean").contains(subjectType.name())) {
            return true;
        }
        for (final var arm : w.arms()) {
            for (final var condition : arm.conditions()) {
                final var constant = condition.constant();
                if (constant != null && notSwitchable(constant.text())) {
                    return true;
                }
            }
        }
        return false;
    }
    /**
     * `t == 1L || t == 2L ? 0 : t == 5L ? 1 : -1`. Null is tested first, as comparing it with a number
     * unboxes it, and goes to the `null ->` branch or else to the `else` branch.
     */
    private String armIndex(String subject, Expr.When w, boolean mayBeNull) {
        final var sb = new StringBuilder();
        final var nullArm = nullArmIndex(w);
        if (mayBeNull || nullArm >= 0) {
            sb.append("java.util.Objects.isNull(").append(subject).append(") ? ").append(nullArm).append(" : ");
        }
        var i = 0;
        while (i < w.arms().size()) {
            final var constants = w.arms().get(i).conditions().stream().map(Nulls.asGiven(c -> constantOf(c).text())).filter(t -> !"null".equals(t)).toList();
            if (!constants.isEmpty()) {
                final var tests = Nulls.stream(constants).map(Nulls.asGiven(t -> subject + " == " + literal(t))).toList();
                sb.append(String.join(" || ", tests)).append(" ? ").append(i).append(" : ");
            }
            i += 1;
        }
        return sb.append("-1").toString();
    }
    private int nullArmIndex(Expr.When w) {
        var i = 0;
        while (i < w.arms().size()) {
            if (w.arms().get(i).conditions().stream().anyMatch(c -> "null".equals(Nulls.typed(Nulls.map(c.constant(), $n1 -> $n1.text())).value()))) {
                return i;
            }
            i += 1;
        }
        return -1;
    }
    /** A nullable subject goes to `else`, as Java sends null to no other branch than `case null`. */
    private String elseLabelOf(Expr.When w, @Nullable TypeRef subjectType, boolean byIndex) {
        if (byIndex || (subjectType != null && !subjectType.nullable()) || hasNullArm(w)) {
            return "default";
        }
        if (subjectType == null) {
            return "case null, default";
        }
        final var covered = w.arms().stream().anyMatch(a -> Nulls.stream(a.conditions()).anyMatch(c -> testsType(c, subjectType)));
        return (covered ? "case null" : "case null, default");
    }
    /**
     * Without a written type the subject may be a primitive, which `case null` does not compile for;
     * boxing it lets null go to `else`. Type tests and strings need an object anyway; a named constant
     * may be an enum's or a number, such as `EOF`.
     */
    private boolean boxesSubject(Expr.When w, @Nullable TypeRef subjectType) {
        return subjectType == null && !testsObjects(w) && !hasNullArm(w) && !switchesByIndex(w, subjectType);
    }
    /** A `null ->` branch already takes null, which Java allows only once. */
    private boolean hasNullArm(Expr.When w) {
        return nullArmIndex(w) >= 0;
    }
    private void emitArm(Expr.Arm arm, @Nullable String narrowedName, WhenForm form, int index) {
        final var conditions = arm.conditions();
        if (conditions.isEmpty()) {
            emitBranch(arm, elseLabel, Map.of(), form);
            return;
        }
        if (index >= 0) {
            emitBranch(arm, "case " + index, Map.of(), form);
            return;
        }
        final var testsTypes = conditions.stream().anyMatch(c -> c.type() != null);
        if (!testsTypes) {
            final var constants = conditions.stream().map(Nulls.asGiven(c -> literal(constantOf(c).text()))).toList();
            emitBranch(arm, "case " + String.join(", ", constants), Map.of(), form);
            return;
        }
        for (final var condition : conditions) {
            if (condition.type() == null) {
                emitBranch(arm, "case null", Map.of(), form);
            } else {
                final var type = conditionType(condition);
                final var bare = (narrowedName == null ? "" : bareName(narrowedName));
                final var taken = recordPattern(type, subjectTypeOf, narrowedName, bare);
                if (taken != null) {
                    narrowedTypes.put(taken.marker(), type);
                    emitBranch(arm, "case " + taken.label(), nameBinding(narrowedName, taken.marker()), form);
                } else {
                    final var variable = patternVariable(narrowedName);
                    narrowedTypes.put(variable, type);
                    final var narrowing = nameBinding(narrowedName, variable);
                    emitBranch(arm, "case " + patternType(type, testedType(type, subjectTypeOf)) + " " + variable, narrowing, form);
                }
            }
        }
    }
    private void emitBranch(Expr.Arm arm, String label, Map<String, String> narrowing, WhenForm form) {
        final var line = arm.pos().line();
        final var single = singleExpression(arm);
        if ((form == WhenForm.VALUE || form == WhenForm.EXPRESSION) && single != null) {
            if (single instanceof Expr.Throw single$1 && !Lifts.needed(single$1.value())) {
                em.line(line, label + " -> throw " + narrowedValue(narrowing, () -> expr(single$1.value())) + ";");
                return;
            }
            if (!Lifts.needed(single) && Captures.capturedIn(single, analysis).isEmpty()) {
                final var code = narrowedValue(narrowing, () -> expr(single));
                em.line(line, label + " -> " + boxedBranch(code, single, whenValues) + ";");
                return;
            }
        }
        em.line(line, label + " -> {");
        em.indent();
        final var writtenBefore = new HashMap<String, @Nullable TypeRef>(writtenLocalTypes);
        final var choicesBefore = conditionalLocals;
        narrowed(narrowing, () -> emitArmBody(arm, form));
        conditionalLocals = choicesBefore;
        writtenLocalTypes.clear();
        writtenLocalTypes.putAll(writtenBefore);
        em.dedent();
        em.line((arm.body().isEmpty() ? Integer.valueOf(line) : arm.body().getLast().pos().line()), "}");
    }
    private void emitArmBody(Expr.Arm arm, WhenForm form) {
        final List<Stmt> body = (form == WhenForm.RESULT ? Whens.returning(arm) : arm.body());
        final var tails = (form == WhenForm.STATEMENT || body.isEmpty() ? null : Whens.ifValues(body.getLast()));
        if (tails != null) {
            for (final var tail : tails) {
                ifTails.put(tail, form);
            }
        }
        var i = 0;
        while (i < body.size()) {
            final var stmt = body.get(i);
            final var last = i == body.size() - 1;
            if ((form == WhenForm.VALUE || form == WhenForm.EXPRESSION) && last && stmt instanceof Stmt.ExprStmt stmt$1 && !(stmt$1.expr() instanceof Expr.Throw)) {
                emitYield(stmt$1);
            } else {
                statement(stmt);
            }
            i += 1;
        }
    }
    private void emitYield(Stmt.ExprStmt stmt) {
        final var valueLine = stmt.pos().line();
        withCopies(valueLine, stmt.expr(), () -> {
            final var code = lifted(valueLine, stmt.expr()).code();
            em.line(valueLine, "yield " + boxedBranch(code, stmt.expr(), whenValues) + ";");
        });
    }
    private void emitFor(Stmt.For loop) {
        final var line = loop.pos().line();
        final var label = newLoopLabel(loop.body());
        markLastContinue(loop.body());
        withCopies(line, loop.iterable(), () -> {
            final var name = (loop.name().equals("_") ? "$unused" + newPattern() : loop.name());
            em.line(line, loopHead(label) + "for (final var " + name + " : " + lifted(line, loop.iterable()).code() + ") {");
        });
        final var element = elementTypeOf(typeOf(loop.iterable()));
        withElement(loop.name(), element, () -> {
            inLoop(label, () -> emitBlock(loop.body()));
            return "";
        });
        em.line(loop.body().end().line(), "}");
    }
    /**
     * `for (i in a until b step s)` as a plain Java `for`. The bounds and the step are evaluated once, into
     * temporaries unless they are constants or locals the body cannot change, and a step is checked once. When
     * the variable could step past the end of its type, as in `0..Int.MAX_VALUE`, the loop stops at the last value
     * it reaches, as Kotlin's translation does: a flag set after each step ends it, so `continue` needs nothing
     * else. Without known types javac decides between `int` and `long`, through `Math.min` or `Math.max`.
     */
    private void emitCount(Stmt.Count loop) {
        final var line = loop.pos().line();
        final var label = newLoopLabel(loop.body());
        markLastContinue(loop.body());
        final var type = countType(loop);
        final var declared = Nulls.<String>or(type, () -> "var");
        final var kind = loop.kind();
        final var step = loop.step();
        final var stepValue = (step == null ? BigInteger.ONE : Expr.integerValue(step));
        final var plainUntil = kind.equals("until") && step == null;
        final var plain = type != null && (plainUntil || reachesEnd(loop, type, stepValue));
        final var captured = new ArrayList<String>(Captures.capturedIn(loop.from(), analysis));
        captured.addAll(Captures.capturedIn(loop.to(), analysis));
        if (step != null) {
            captured.addAll(Captures.capturedIn(step, analysis));
        }
        final var bodyReads = new Reads();
        bodyReads.expansions = true;
        bodyReads.statement(loop.body());
        final var name = (loop.name().equals("_") ? "$unused" + newPattern() : loop.name());
        final var counter = (bodyReads.inLambdas.contains(loop.name()) ? name + "$" + newPattern() : name);
        withCopiesOf(line, new ArrayList<String>(new LinkedHashSet<String>(captured)), () -> {
            final var toInInit = plain && !Lifts.needed(loop.to());
            final var fromEarly = !toInInit && !steadyBound(loop.from(), bodyReads);
            final var from = countBound(line, loop.from(), fromEarly, declared, bodyReads, false);
            final var to = countBound(line, loop.to(), !toInInit, declared, bodyReads, !plain && step != null && java.util.Objects.equals(type, "long"));
            final var by = (step == null ? null : countBound(line, step, true, declared, bodyReads, false));
            if (by != null && stepValue == null) {
                em.line(line, "if (" + by + " <= 0) throw new IllegalArgumentException(\"Step must be positive, was: \" + " + by + " + \".\");");
            }
            final var stepCode = (by == null ? ((kind.equals("downTo") ? counter + "--" : counter + "++")) :
                    counter + ((kind.equals("downTo") ? " -= " : " += ")) + by);
            final var compare = (kind.equals("downTo") ? " >= " : (kind.equals("until") ? " < " : " <= "));
            if (plain) {
                var end = to;
                var init = declared + " " + counter + " = " + from;
                if (toInInit && !steadyBound(loop.to(), bodyReads)) {
                    end = newTemp();
                    init += ", " + end + " = " + to;
                }
                em.line(line, loopHead(label) + "for (" + init + "; " + counter + compare + end + "; " + stepCode + ") {");
            } else if (plainUntil) {
                em.line(line, loopHead(label) + "for (var " + counter + " = Math.min(" + from + ", " + to + "); " + counter + " < " +
                        to +
                        "; " +
                        stepCode +
                        ") {");
            } else {
                var last = to;
                if (by != null) {
                    var bound = to;
                    if (type == null && !java.util.Objects.equals(Nulls.map(typeOf(loop.from()), $n1 -> $n1.name()), "Int")) {
                        bound = newTemp();
                        final var pick = (kind.equals("downTo") ? "Math.min" : "Math.max");
                        em.line(line, "final var " + bound + " = " + pick + "(" + from + ", " + to + ");");
                    }
                    last = newTemp();
                    em.line(line, "final " + declared + " " + last + " = " + lastCode(kind, from, bound, by) + ";");
                }
                final var more = newTemp();
                em.line(line, "boolean " + more + " = " + startsCounting(loop, from + compare + to) + ";");
                final var start = (type != null ? from : ((kind.equals("downTo") ? "Math.max(" : "Math.min(")) + from + ", " + last + ")");
                em.line(line, loopHead(label) + "for (" + declared + " " + counter + " = " + start + "; " + more + "; " + more + " = " +
                        counter +
                        " != " +
                        last +
                        ", " +
                        stepCode +
                        ") {");
            }
        });
        final var writtenOuter = writtenLocalTypes.remove(loop.name());
        localTypes.put(loop.name(), (type == null ? null : new TypeRef(loop.namePos(), (java.util.Objects.equals(type, "long") ? "Long" : "Int"), List.of(), false, List.of())));
        inLoop(label, () -> {
            if (!counter.equals(name)) {
                em.indent();
                em.line(line, "final " + declared + " " + name + " = " + counter + ";");
                em.dedent();
            }
            emitBlock(loop.body());
        });
        em.line(loop.body().end().line(), "}");
        if (writtenOuter != null) {
            writtenLocalTypes.put(loop.name(), writtenOuter);
        }
    }
    /** Whether the loop runs at all: for constant bounds `true` or `false`, which Error Prone wants in place of the comparison. */
    private String startsCounting(Stmt.Count loop, String comparison) {
        final var from = Expr.integerValue(loop.from());
        final var to = Expr.integerValue(loop.to());
        if (from == null || to == null) {
            return comparison;
        }
        final var order = from.compareTo(to);
        final var runs = (loop.kind().equals("downTo") ? order >= 0 : (loop.kind().equals("until") ? order < 0 : order <= 0));
        return (runs ? "true" : "false");
    }
    /** `long` when a bound or the step is a `Long`, `int` when all are `Int`s, null when the code does not tell. */
    private @Nullable String countType(Stmt.Count loop) {
        final var parts = new ArrayList<Expr>(List.of(loop.from(), loop.to()));
        final var step = loop.step();
        if (step != null) {
            parts.add(step);
        }
        @Nullable String result = "int";
        for (final var part : parts) {
            final var name = Nulls.map(typeOf(part), $n1 -> $n1.name());
            if ("Long".equals(name)) {
                return "long";
            }
            if (!"Int".equals(name)) {
                result = null;
            }
        }
        return result;
    }
    /** Whether a constant end and step let the variable step past the end without leaving its type. */
    private boolean reachesEnd(Stmt.Count loop, String type, @Nullable BigInteger step) {
        final var end = Expr.integerValue(loop.to());
        if (end == null || step == null) {
            return false;
        }
        final var max = BigInteger.valueOf((type.equals("long") ? Long.MAX_VALUE : Integer.MAX_VALUE));
        final var min = BigInteger.valueOf((type.equals("long") ? Long.MIN_VALUE : Integer.MIN_VALUE));
        switch (loop.kind()) {
            case "downTo" -> {
                return end.subtract(step).compareTo(min) >= 0;
            }
            case "until" -> {
                return end.subtract(BigInteger.ONE).add(step).compareTo(max) <= 0;
            }
            default -> {
                return end.add(step).compareTo(max) <= 0;
            }
        }
    }
    /** A constant, or a local or parameter that the loop's body does not assign. */
    private boolean steadyBound(Expr e, Reads body) {
        final var inner = withoutParens(e);
        if (Expr.integerValue(inner) != null) {
            return true;
        }
        return inner instanceof Expr.Name inner$1 && (neverChanges(inner$1) || (isLocal(inner$1) && !body.assigned.contains(inner$1.name())));
    }
    /** The code of a bound or the step; early, one that may change is first stored in a temporary. */
    private String countBound(int line, Expr e, boolean early, String declared, Reads body, boolean wideEnd) {
        final var lifted = lifted(line, e).code();
        final var known = Nulls.map(typeOf(e), $n1 -> $n1.name());
        final var checked = declared.equals("var") && !"Int".equals(known) && !"Long".equals(known);
        final var code = (checked ? "Nulls.bound(" + lifted + ")" : lifted);
        if (!early || (steadyBound(e, body) && !checked && (!wideEnd || java.util.Objects.equals(known, "Long")))) {
            return code;
        }
        final var temp = newTemp();
        em.line(line, "final " + declared + " " + temp + " = " + code + ";");
        return temp;
    }
    /** `loop$1`, for a loop that a `break` inside one of its `when`s leaves: Java's `break` names the loop to leave a switch. */
    private @Nullable String newLoopLabel(Stmt.Block body) {
        if (!leavesThroughJava(body.statements())) {
            return null;
        }
        loopCount += 1;
        return "loop$" + loopCount;
    }
    private String loopHead(@Nullable String label) {
        return (label == null ? "" : label + ": ");
    }
    /** The `attempt ... else e -> continue` that ends the body, also in the last branches of an `if` there. */
    private void markLastContinue(Stmt.Block body) {
        if (!body.statements().isEmpty()) {
            markEnd(body.statements().getLast());
        }
    }
    private void markEnd(Stmt last) {
        if (last instanceof Stmt.AttemptExit last$1) {
            final var exit = last$1.exit();
            if (exit instanceof Stmt.Jump exit$2 && !exit$2.isBreak()) {
                lastContinues.add(last$1);
            }
        } else if (last instanceof Stmt.Block last$3) {
            markLastContinue(last$3);
        } else if (last instanceof Stmt.If last$4) {
            markLastContinue(last$4.then());
            final var otherwise = last$4.elseBranch();
            if (otherwise != null) {
                markEnd(otherwise);
            }
        }
    }
    /** Emits the body of a loop, whose jumps leave this loop and no longer a `when` or a split `if` around it. */
    private void inLoop(@Nullable String label, Runnable body) {
        final var outerLabel = loopLabel;
        final var outerSwitch = inSwitch;
        final var outerWrapper = inWrapper;
        loopLabel = label;
        inSwitch = false;
        inWrapper = false;
        body.run();
        loopLabel = outerLabel;
        inSwitch = outerSwitch;
        inWrapper = outerWrapper;
    }
    /**
     * A `break` inside a `when` names the loop, as a plain one would leave the switch only; `continue`
     * leaves it anyway. Inside the `do { ... } while (false)` of a split `if` condition both need the name.
     */
    private String jumpCode(Stmt.Jump stmt) {
        final var label = loopLabel;
        final var word = (stmt.isBreak() ? "break" : "continue");
        if (label != null && (inWrapper || (inSwitch && stmt.isBreak()))) {
            return word + " " + label + ";";
        }
        return word + ";";
    }
    private void emitBlock(Stmt.Block block) {
        final var outer = smart;
        em.indent();
        emitStatements(block.statements());
        em.dedent();
        smart = outer;
    }
    /** What is left of a lifted statement may not be a Java statement: `$p1`, `$t1 + 1`, `(f())`. */
    private void liftedStatement(int line, Expr rest) {
        final var left = (rest instanceof Expr.Pipe rest$1 ? pipeLifted(line, rest$1, true) : lifted(line, rest));
        var code = left.code();
        while (code.startsWith("(") && code.endsWith(")") && closingParen(code) == code.length() - 1) {
            code = code.substring(1, code.length() - 1);
        }
        if (code.matches("[\\w$]+")) {
            return;
        }
        final var e = withoutParens(rest);
        final var call = (e instanceof Expr.Call e$2 || e instanceof Expr.GenericNew e$3 || e instanceof Expr.Try e$4 || e instanceof Expr.Pipe e$5) && code.endsWith(")");
        em.line(line, (call ? code + ";" : "final var " + newTemp() + " = " + code + ";"));
    }
    /**
     * The value of a statement; with inlineElvis a root `?:` becomes a temporary and a conditional.
     *
     * stored: the type the value is stored as, if the code says; a root `?:` whose right side
     * needs statements gets its temporary declared with it
     */
    private String valueCode(int line, Expr e, @Nullable String stored) {
        if (e instanceof Expr.Elvis e$1 && Lifts.needed(e$1.right())) {
            return elvisChain(line, e$1, stored).code();
        }
        if (Lifts.needed(e)) {
            return lifted(line, e).code();
        }
        if (!inlinesElvis(e) || !(e instanceof Expr.Elvis e$2)) {
            return expr(e);
        }
        final var temp = newTemp();
        em.line(line, "final var " + temp + " = " + expr(e$2.left()) + ";");
        return "java.util.Objects.nonNull(" + temp + ") ? " + temp + " : " + expr(e$2.right());
    }
    /**
     * Whether Java widens the number to the type on the left without boxing. Otherwise the overloads
     * of Nulls.or for numbers and for any type both apply, and Java cannot pick one.
     */
    private boolean widens(Expr number, @Nullable TypeRef left) {
        final var type = TypeInference.typeOf(file, number);
        if (left == null) {
            return type != null && java.util.Objects.equals(type.name(), "Int");
        }
        return type != null && WIDENING.contains(type.name()) && WIDENING.indexOf(type.name()) <= WIDENING.indexOf(left.name());
    }
    /** Whether `value` emits a root `?:` as a conditional rather than Nulls.or. */
    private boolean inlinesElvis(Expr e) {
        if (!options.inlineElvis()) {
            return false;
        }
        return e instanceof Expr.Elvis e$1 && !Lifts.needed(e$1.right()) && !Lifts.needed(e$1) && !mayMixNumbers(e$1);
    }
    /**
     * `Int? ?: Long?` or `Int? ?: 1.5`: Java unboxes both sides of such a conditional, which fails on a
     * null right side, and widens the result. Nulls.or keeps them as they are. A side whose type the
     * code does not state may be a number.
     */
    private boolean mayMixNumbers(Expr.Elvis elvis) {
        final var left = typeOf(elvis.left());
        final var right = typeOf(elvis.right());
        if (left != null && right != null && left.name().equals(right.name())) {
            return false;
        }
        final var leftOther = left != null && !NUMBERS.contains(left.name());
        final var rightOther = right != null && !NUMBERS.contains(right.name());
        return !(leftOther || rightOther);
    }
    private @Nullable TypeRef typeOf(Expr e) {
        if (branchTypes.containsKey(e)) {
            return branchTypes.get(e);
        }
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Name inner$1 && localTypes.containsKey(inner$1.name())) {
            return localTypes.get(inner$1.name());
        }
        if (inner instanceof Expr.Elvis inner$2) {
            final var left = typeOf(inner$2.left());
            final var right = typeOf(inner$2.right());
            return (left == null || right == null || !left.name().equals(right.name()) ? null :
                    new TypeRef(left.pos(), left.name(), left.args(), right.nullable(), left.annotations()));
        }
        if (inner instanceof Expr.NotNull inner$3) {
            final var target = typeOf(inner$3.target());
            return (target == null ? null : new TypeRef(target.pos(), target.name(), target.args(), false, target.annotations()));
        }
        if (inner instanceof Expr.Conditional inner$4) {
            final var thrown = Lifts.thrownBranch(inner$4);
            return (thrown == null ? commonBranchType(typeOf(inner$4.then()), typeOf(inner$4.otherwise()), inner$4) :
                    typeOf((withoutParens(inner$4.then()) instanceof Expr.Throw ? inner$4.otherwise() : inner$4.then())));
        }
        final var fromMap = mapGet(inner);
        if (fromMap != null) {
            return fromMap;
        }
        if (inner instanceof Expr.Pipe inner$5) {
            return pipeType(inner$5);
        }
        return infer(inner);
    }
    /**
     * {@code xs |> map { parse(it) }} is a {@code List<Result<Int, String>>} when the stages tell the element type,
     * so that a {@code filter { it is Ok }} of the list keeps the type arguments.
     */
    private @Nullable TypeRef pipeType(Expr.Pipe pipe) {
        var element = elementTypeOf(typeOf(pipe.source()));
        for (final var stage : pipe.stages()) {
            if (Checker.TERMINAL_STAGES.contains(stage.name()) || keptType(stage, element, null) != null) {
                return null;
            }
            if (MAPPING_STAGES.contains(stage.name())) {
                element = analysis.mapResultTypes().get(stage);
            }
            final var kept = element;
            if (kept != null && dropsNulls(stage)) {
                element = new TypeRef(kept.pos(), kept.name(), kept.args(), false, kept.annotations());
            }
        }
        return (element == null ? null : new TypeRef(pipe.pos(), "java.util.List", List.of(element), false, List.of()));
    }
    /** The file-wide inference, told the types of the locals and the ones the `is` tests around the expression gave. */
    private @Nullable TypeRef infer(Expr e) {
        final var inference = new TypeInference(file, knownTypes(), options.siblings());
        inference.methods = currentMethods;
        inference.classes = options.classes();
        return inference.of(e);
    }
    private Map<String, TypeRef> knownTypes() {
        final var result = new HashMap<String, TypeRef>(memberTypes);
        final var narrowed = narrowedThis();
        final var narrowedDecl = (narrowed == null ? null : buildType(narrowed.name()));
        if (narrowedDecl != null) {
            for (final var member : memberTypesOf(narrowedDecl).entrySet()) {
                result.putIfAbsent(member.getKey(), member.getValue());
            }
        }
        for (final var local : localTypes.entrySet()) {
            final var type = local.getValue();
            if (type != null) {
                result.put(local.getKey(), type);
            } else {
                result.remove(local.getKey());
            }
        }
        for (final var entry : smart.entrySet()) {
            final var type = narrowedTypes.get(entry.getValue());
            if (type != null) {
                result.put(entry.getKey(), type);
            }
        }
        return result;
    }
    /** {@code m.get(k)} on a local {@code Map<K, V>} is a {@code V?}: the usual left side of {@code ?: List.of()}. */
    private @Nullable TypeRef mapGet(Expr e) {
        if (!(e instanceof Expr.Call e$1) || !e$1.name().equals("get") || e$1.args().size() != 1 || e$1.safe()) {
            return null;
        }
        final var target = e$1.target();
        if (!(target instanceof Expr.Name target$2)) {
            return null;
        }
        final var type = localTypes.get(target$2.name());
        if (type == null || type.nullable() || type.args().size() != 2 || !MAP_TYPES.contains(type.name())) {
            return null;
        }
        final var value = type.args().get(1);
        return new TypeRef(value.pos(), value.name(), value.args(), true, value.annotations());
    }
    private @Nullable TypeRef commonBranchType(@Nullable TypeRef a, @Nullable TypeRef b, Expr.Conditional c) {
        final var same = a != null && b != null && a.name().equals(b.name()) && a.args().isEmpty() && b.args().isEmpty();
        return (a != null && same ? new TypeRef(a.pos(), a.name(), a.args(), a.nullable() || java.util.Objects.requireNonNull(b).nullable(), a.annotations()) :
                infer(c));
    }
    /**
     * A number on the right is passed as is, so that Java widens it to the type on the left. After
     * `?.` only when the left side is a temporary: Java could not infer the type of its Nulls.map.
     */
    private String elvisCode(Expr.Elvis elvis, String left, @Nullable TypeRef target) {
        final var right = elvis.right();
        final var leftType = typeOf(elvis.left());
        final var isNumber = Lifts.isNumber(right);
        final var number = isNumber && widens(right, leftType) && (!Chains.hasSafeStep(elvis.left()) || left.matches("\\$t\\d+"));
        final @Nullable String narrow = (isNumber ? NARROW_NUMBERS.get(nameOf(leftType)) : null);
        final var fallback = (number ? expr(right) : lambdaFallback(right, narrow));
        final var witness = (number || narrow != null ? "" : elvisWitness(leftType, right, target));
        var operand = left;
        if (number && leftType == null && needsCallbackInference(elvis.left())) {
            final var temp = newTemp();
            operand = "switch (0) { default -> { final var " + temp + " = " + left + "; yield " + temp + "; } }";
        }
        return joined("Nulls." + witness + "or(" + operand, ", ", fallback, startLine(elvis.left()), startLine(right)) + ")";
    }
    /** javac can defer typing an implicit lambda or an overloaded method reference until it has a target. */
    private boolean needsCallbackInference(Expr e) {
        final var call = withoutParens(e);
        return call instanceof Expr.Call call$1 && call$1.typeArgs().isEmpty() && call$1.args().stream().anyMatch(arg -> {
            final var a = withoutParens(arg);
            return a instanceof Expr.MethodRef a$2 || a instanceof Expr.Lambda a$3 && (!a$3.arrow() || a$3.params().stream().anyMatch(it -> it.type() == null));
        });
    }
    private String leftAssociatedCode(Expr.Elvis e, boolean inLambda) {
        final var target = (e.equals(storedValue) ? storedType : null);
        final var chain = leftAssociated(e);
        nestedValues += 1;
        final var left = exprIn(chain.left(), inLambda);
        nestedValues -= 1;
        return elvisCode(chain, left, target);
    }
    /**
     * `a ?: b ?: f()` as `(a ?: b) ?: f()`, which gives the same value. When only the last fallback has
     * a type the code does not tell, Nulls.or gets no witness, and NullAway infers fallbacks nested in
     * fallbacks again at every level, which takes exponential time; nested as left sides they are not.
     */
    private Expr.Elvis leftAssociated(Expr.Elvis e) {
        final var parts = new ArrayList<Expr>();
        parts.add(e.left());
        elvisParts(e.right(), parts);
        final var first = typeOf(e.left());
        if (parts.size() < 3 || typeOf(parts.getLast()) != null || first == null || !first.args().isEmpty()) {
            return e;
        }
        var i = 1;
        while (i < parts.size() - 1) {
            final var type = typeOf(parts.get(i));
            if (type == null || !type.nullable() || !type.name().equals(first.name()) || !type.args().isEmpty()) {
                return e;
            }
            i += 1;
        }
        var chain = new Expr.Elvis(e.pos(), parts.get(0), parts.get(1));
        var k = 2;
        while (k < parts.size()) {
            chain = new Expr.Elvis(e.pos(), chain, parts.get(k));
            k += 1;
        }
        return chain;
    }
    private void elvisParts(Expr e, List<Expr> out) {
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Elvis inner$1) {
            out.add(inner$1.left());
            elvisParts(inner$1.right(), out);
        } else {
            out.add(e);
        }
    }
    /**
     * {@code Nulls.<String>or(...)}: NullAway infers the type of nested fallbacks again at every level, which
     * takes exponential time, and infers {@code requireNonNull} in a fallback as nullable.
     */
    private String elvisWitness(@Nullable TypeRef leftType, Expr right, @Nullable TypeRef target) {
        final var rightType = typeOf(right);
        if (rightType == null && leftType != null && !leftType.args().isEmpty() && !leftType.name().equals("*")) {
            final var type = Nulls.or(target, () -> Nulls.or(factoryResultType(leftType, right, false), () -> leftType));
            return "<" + boxedType(new TypeRef(type.pos(), type.name(), type.args(), false, type.annotations())) + ">";
        }
        if (rightType == null || !rightType.args().isEmpty() || leftType == null || !rightType.name().equals(leftType.name())) {
            return "";
        }
        if (rightType.nullable()) {
            return (nestedValues > 0 ? nullableWitness(rightType) : "");
        }
        return "<" + boxedType(rightType) + ">";
    }
    /** The left value seen as the class an otherwise untyped generic factory returns. */
    private @Nullable TypeRef factoryResultType(TypeRef left, Expr fallback, boolean emptyOnly) {
        final var call = withoutParens(fallback);
        if (!(call instanceof Expr.Call call$1) || call$1.safe() || call$1.spread()) {
            return null;
        }
        final var target = call$1.target();
        @Nullable String owner = null;
        if (target != null) {
            var root = target;
            while (true) {
                final var part = root;
                if (!(part instanceof Expr.Member part$2)) {
                    break;
                }
                root = part$2.target();
            }
            final var base = root;
            if (!(base instanceof Expr.Name base$3) || analysis.stableNames().contains(base$3) || analysis.mutableRefs().contains(base$3) ||
                    analysis.fieldNames().contains(base$3) ||
                    (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.VAL && java.util.Objects.equals(i.simpleName(), base$3.name())))) {
                return null;
            }
            final var path = Expr.pathName(target);
            if (path == null) {
                return null;
            }
            if (target instanceof Expr.Name target$4) {
                if (!isStaticName(target$4)) {
                    return null;
                }
            } else {
                var end = path.indexOf('.');
                while (end >= 0) {
                    final var prefix = path.substring(0, end);
                    if (buildType(prefix) != null || Libraries.classNamed(file, options.classes(), prefix) != null) {
                        return null;
                    }
                    end = path.indexOf('.', end + 1);
                }
            }
            owner = path;
        }
        if (owner == null) {
            final var imports = file.imports().stream().filter(i -> i.kind() == Import.Kind.FN && java.util.Objects.equals(i.simpleName(), call$1.name())).toList();
            if (imports.isEmpty() || (imports.stream().anyMatch(i -> i.name().lastIndexOf(".") < 1))) {
                return null;
            }
            final var owners = imports.stream().map(Nulls.asGiven(i -> i.name().substring(0, i.name().lastIndexOf(".")))).distinct().toList();
            if (owners.size() != 1) {
                return null;
            }
        }
        final var functions = functionsCalled(owner, call$1.name(), call$1.args().size(), currentMethods);
        if (functions != null) {
            return null;
        }
        final var javaOwner = Nulls.or(owner, () -> importedOwner(call$1.name()));
        final var library = (javaOwner == null ? null : Libraries.classNamed(file, options.classes(), javaOwner));
        if (library == null) {
            return null;
        }
        final var empty = call$1.name().equals("of") && call$1.args().isEmpty() &&
                (java.util.Objects.equals(library.name(), "java.util.List") || java.util.Objects.equals(library.name(), "java.util.Set") || java.util.Objects.equals(library.name(), "java.util.Map") ||
                java.util.Objects.equals(library.name(), "java.util.stream.Stream"));
        if (emptyOnly && !empty) {
            if (java.util.Objects.equals(library.name(), "java.util.stream.Stream") && call$1.name().equals("empty")) {
                return factorySupertype(left, library.name());
            }
            if (!java.util.Objects.equals(library.name(), "java.util.Collections") ||
                    !Set.of("emptyList", "emptySet", "emptyMap").contains(call$1.name())) {
                return null;
            }
        }
        final var result = (empty ? library.name() : options.classes().result(library.name(), call$1.name(), call$1.args().size()));
        return (result == null ? null : factorySupertype(left, result));
    }
    /** Follow only fully mapped type variables; an unknown or raw parent keeps the existing inference. */
    private @Nullable TypeRef factorySupertype(TypeRef left, String target) {
        final var pending = new ArrayList<TypeRef>();
        final var visited = new HashSet<String>();
        pending.add(left);
        var next = 0;
        while (next < pending.size()) {
            final var type = pending.get(next);
            next += 1;
            final var library = Libraries.classNamed(file, options.classes(), type.name());
            if (library == null || !visited.add(library.name()) || library.shape().typeParameters().size() != type.args().size()) {
                continue;
            }
            if (java.util.Objects.equals(library.name(), target)) {
                return type;
            }
            for (final var parent : library.shape().supertypes()) {
                final var args = new ArrayList<TypeRef>();
                for (final var parameter : parent.arguments()) {
                    final var index = library.shape().typeParameters().indexOf(parameter);
                    if (index < 0) {
                        break;
                    }
                    args.add(type.args().get(index));
                }
                if (args.size() == parent.arguments().size()) {
                    pending.add(new TypeRef(type.pos(), parent.name(), args, false, List.of()));
                }
            }
        }
        return null;
    }
    /** {@code <@Nullable Integer>} for a nullable type: NullAway would take {@code T} from the target, as not null. */
    private String nullableWitness(@Nullable TypeRef type) {
        if (type == null || !type.nullable() || !type.args().isEmpty() || type.name().contains(".")) {
            return "";
        }
        return "<@Nullable " + boxedType(new TypeRef(type.pos(), type.name(), type.args(), false, type.annotations())) + ">";
    }
    private String lambdaFallback(Expr right, @Nullable String narrow) {
        if (narrow != null) {
            return "() -> " + converted(expr(right), narrow);
        }
        final var inner = withoutParens(right);
        if (inner instanceof Expr.NotNull inner$1) {
            return "() -> Nulls.sure(" + exprIn(inner$1.target(), true) + ")";
        }
        if (inner instanceof Expr.Throw inner$2) {
            return "() -> { throw " + exprIn(inner$2.value(), true) + "; }";
        }
        return "() -> " + exprIn(right, true);
    }
    /** Copies `var`s that lambdas of this statement capture into fresh finals, then emits it. */
    private void withCopies(int line, Expr e, Runnable emit) {
        withCopiesOf(line, Captures.capturedIn(e, analysis), emit);
    }
    private void withCopiesOf(int line, List<String> captured, Runnable emit) {
        if (captured.isEmpty()) {
            emit.run();
            return;
        }
        final var saved = copies;
        final var mine = new HashMap<String, String>(saved);
        copies = mine;
        for (final var name : captured) {
            if (!saved.containsKey(name)) {
                final var copy = newCopy();
                em.line(line, "final var " + copy + " = " + name + ";");
                mine.put(name, copy);
            }
        }
        emit.run();
        copies = saved;
    }
    /** Emits the check and early return of `try` and returns the expression that unwraps the value. */
    private String unwrapTry(int statementLine, Expr.Try t) {
        final var line = Math.max(statementLine, t.pos().line());
        final var inner = tryInner(line, t.inner());
        final var temp = newTemp();
        em.line(line, "final var " + temp + " = " + inner + ";");
        em.line(line, "if (" + temp + ".isErr()) return Attempts.propagate(" + temp + ");");
        return "Attempts.unwrap(" + temp + ")";
    }
    /** A lifted attempt takes a nullable error context from the function it can return from. */
    private String tryInner(int line, Expr value) {
        final var attempted = withoutParens(value);
        final var result = resultTypeRef;
        if (lambdaDepth == 0 && attempted instanceof Expr.Attempt attempted$1 && !throwsInHandler(attempted$1) && result != null &&
                isResultType(result) &&
                result.args().size() == 2 &&
                result.args().get(1).nullable()) {
            final var mapper = newTemp();
            final var errorName = attempted$1.errorName();
            final var error = (errorName != null ? errorName : "$ex" + nextException());
            final var errorType = boxedType(result.args().get(1));
            em.line(line, "final java.util.function.Function<" + caughtType(attempted$1.errorType()) + ", " +
                    errorType +
                    "> " +
                    mapper +
                    " = " +
                    error +
                    " -> {");
            em.indent();
            final var mapped = newTemp();
            em.line(line, "final " + errorType + " " + mapped + " = " + exprIn(attempted$1.handler(), true) + ";");
            em.line(line, "return " + mapped + ";");
            em.dedent();
            em.line(line, "};");
            return attemptMappedCode(attempted$1, mapper);
        }
        return lifted(line, value).code();
    }
    /** `a?.b()` as a statement: no lambda, so void methods work too. */
    private void safeChainStatement(int line, Chains.Chain chain, boolean lift) {
        final var steps = chain.steps();
        final var first = indexOfFirstSafe(steps);
        var currentLine = startLine(chain.base());
        var current = (!lift && first > 0 ? chainCode(new Chains.Chain(chain.base(), steps.subList(0, first)), false) :
                liftedPrefix(line, chain, first));
        var opened = 0;
        var i = first;
        while (i < steps.size()) {
            final var step = steps.get(i);
            if (step.safe()) {
                final var temp = newNull();
                final var value = (opened > 0 ? "Nulls.typed(" + current + ").value()" : current);
                em.line(currentLine, "final var " + temp + " = " + value + ";");
                em.line(line, "if (" + temp + " != null) {");
                em.indent();
                opened += 1;
                currentLine = step.line();
                current = temp + stepText(step, false);
            } else {
                current += stepOnLine(step, false, steps, i, currentLine);
            }
            i += 1;
        }
        em.line(currentLine, current + ";");
        var j = 0;
        while (j < opened) {
            em.dedent();
            em.line(line, "}");
            j += 1;
        }
    }
    private String expr(Expr e) {
        return exprIn(e, false);
    }
    /** inLambda is true inside the lambdas generated for `?:`, `?.` and `attempt`. */
    private String exprIn(Expr e, boolean inLambda) {
        final var spread = analysis.spreads().get(e);
        if (spread != null) {
            return spreadCode(spread, exprCode(e, inLambda));
        }
        final var element = arrayArguments.get(e);
        final var code = exprCode(e, inLambda);
        return (element == null ? code :
                (genericArrayArguments.contains(e) ? "Nulls.arrayOf(" + code + ", " + element + ".class)" :
                code + ".toArray(new " + element + "[0])"));
    }
    private String exprCode(Expr e, boolean inLambda) {
        switch (e) {
            case Expr.Literal e$1 -> {
                return literal(e$1.text());
            }
            case Expr.Name e$2 -> {
                return nameCode(e$2, inLambda);
            }
            case Expr.Member e$3 -> {
                return chainCode(deconstructed(flattened(e$3)), inLambda);
            }
            case Expr.Call e$4 -> {
                return callExpr(e$4, inLambda);
            }
            case Expr.GenericNew e$5 -> {
                typeConstructorLambdas(e$5);
                return genericNew(e$5, argsCode(e$5.args(), inLambda, e$5.pos().line(), e$5.labels()));
            }
            case Expr.MethodRef e$6 -> {
                return heldQualifier(e$6.target(), e$6.name(), exprIn(e$6.target(), inLambda)) + "::" + e$6.name();
            }
            case Expr.ClassLiteral e$7 -> {
                return classLiteral(e$7);
            }
            case Expr.NotNull e$8 -> {
                return "java.util.Objects.requireNonNull(" + exprIn(e$8.target(), inLambda) + ")";
            }
            case Expr.Unary e$9 -> {
                return unary(e$9.op(), exprIn(e$9.operand(), inLambda));
            }
            case Expr.Binary e$10 -> {
                return binaryCode(e$10, inLambda);
            }
            case Expr.Is e$11 -> {
                return typeCheck(e$11, inLambda);
            }
            case Expr.Conditional e$12 -> {
                return conditionalCode(e$12, inLambda);
            }
            case Expr.Throw e$13 -> {
                throw new IllegalStateException("throw at " + e$13.pos() + " cannot be an expression");
            }
            case Expr.Elvis e$14 -> {
                return leftAssociatedCode(e$14, inLambda);
            }
            case Expr.Paren e$15 -> {
                return parenCode(e$15, inLambda);
            }
            case Expr.Attempt e$16 -> {
                return attemptCode(e$16);
            }
            case Expr.Lambda e$17 -> {
                return lambdaCode(e$17);
            }
            case Expr.Pipe e$18 -> {
                final var target = storedType;
                final var whole = e$18.equals(storedValue);
                final var local = whole && storedInLocal;
                storedType = null;
                storedValue = null;
                storedInLocal = false;
                return pipeCode(exprIn(e$18.source(), inLambda), e$18.source(), e$18.stages(), a -> exprIn(a, inLambda), target, whole, local);
            }
            case Expr.Try e$19 -> {
                throw new IllegalStateException("try at " + e$19.pos() + " should have been lifted");
            }
            case Expr.When e$20 -> {
                return inlineWhen(e$20, inLambda);
            }
        }
    }
    /** `*xs` as the array Java takes for a `vararg` parameter: of a primitive type, of the class named, or the one Java infers. */
    private String spreadCode(String element, String code) {
        final var primitive = PRIMITIVE_NAMES.get(element);
        final var helper = (primitive != null ? "Nulls." + primitive + "Array" : (element.isEmpty() ? "Nulls.spread" : "Nulls.<" + element + ">spread"));
        return helper + "(" + code + ")";
    }
    private String nameCode(Expr.Name n, boolean inLambda) {
        final var list = varargReads.get(n.name());
        if (list != null) {
            return list;
        }
        final var known = smart.get(n.name());
        if (known != null) {
            return (known.startsWith("@") || known.startsWith("!") ? known.substring(known.lastIndexOf(":") + 1) : known);
        }
        if (analysis.staticNames().contains(n) && narrowedThisHas(n.name(), -1)) {
            return exprIn(new Expr.Member(n.pos(), new Name(n.pos(), "this"), n.name(), false), inLambda);
        }
        if ((inLambda || readsCopies) && analysis.mutableRefs().contains(n)) {
            return copies.getOrDefault(n.name(), n.name());
        }
        final var late = lateProperty(n) != null;
        final var c = currentClass;
        if (c != null && lambdaDepth > 0 && inPropertyInit && analysis.fieldNames().contains(n)) {
            final var field = c.name() + ".this." + n.name();
            return (late ? lateRead(n.name(), field) : field);
        }
        if (analysis.fieldNames().contains(n) && interfaceValues.contains(n.name())) {
            return n.name() + "()";
        }
        if (late) {
            return lateRead(n.name(), n.name());
        }
        final var owner = analysis.superOwners().get(n);
        return (owner == null ? n.name() : owner + ".super");
    }
    private String callExpr(Expr.Call call, boolean inLambda) {
        final var c = (call.target() == null && !functionInScope(call.name()) && narrowedThisHas(call.name(), call.args().size()) ?
                new Expr.Call(call.pos(), new Name(call.pos(), "this"), call.name(), call.args(), call.safe(), call.spread(), call.labels(), call.typeArgs()) : call);
        final var target = c.target();
        if (target != null && isPath(target) && isTypeName(c.name())) {
            final var path = Expr.pathName(target);
            final var generic = (path == null ? "" : diamond(path + "." + c.name(), c));
            return "new " + exprIn(target, inLambda) + "." + c.name() + generic + "(" + argsCode(c.args(), inLambda, c.pos().line(), c.labels()) + ")";
        }
        if (target != null) {
            if (isStaticName(target) && java.util.Objects.equals(Expr.pathName(target), file.className())) {
                recordCallbackTargets(c, c.args());
            }
            typeJavaLambdas(c);
            final var chain = deconstructed(flattened(c));
            final var stored = storedType;
            if (stored != null && isResultType(stored) && java.util.Objects.equals(c, storedValue)) {
                typeResultMapping(chain, stored);
            }
            return chainCode(chain, inLambda);
        }
        passArraysToConstructor(c);
        final var args = widenedArgs(c);
        recordCallbackTargets(c, args);
        return callCode(c, argsCode(args, inLambda, c.pos().line(), c.labels()));
    }
    private void passArraysToConstructor(Expr.Call c) {
        if (Character.isUpperCase(c.name().charAt(0)) && !declaredFunctions.contains(c.name()) && declaredType(c.name()) == null &&
                !callsMethod(c.name())) {
            passArrays(c.name(), "<init>", c.args());
        }
    }
    /**
     * {@code List.of(Dot(1), Box(2))}: Java gives the list the type {@code List<Record & Shape>}, which no {@code List<Shape>}
     * takes. The one interface of the build that elements of different types share names the type of the
     * elements instead.
     */
    private @Nullable String sharedSupertype(Chains.Chain chain) {
        final var base = chain.base();
        final var steps = chain.steps();
        if (!(base instanceof Expr.Name base$1) || !isStaticName(base$1) || !(base$1.name().equals("List") || base$1.name().equals("Set")) || steps.isEmpty()) {
            return null;
        }
        final var first = steps.getFirst();
        final var args = first.args();
        if (!first.typeArgs().isEmpty() || !first.name().equals("of") || args == null || args.size() < 2 || first.safe()) {
            return null;
        }
        final var types = new HashSet<String>();
        @Nullable Set<String> shared = null;
        for (final var arg : args) {
            final var type = typeOf(arg);
            if (type == null || type.nullable() || !type.args().isEmpty()) {
                return null;
            }
            types.add(type.name());
            final var own = new LinkedHashSet<String>(interfacesOf(type.name()));
            if (declaredType(type.name()) instanceof Decl.Interface) {
                own.add(type.name());
            }
            final var before = shared;
            if (before != null) {
                own.retainAll(before);
            }
            shared = own;
        }
        final var common = shared;
        if (types.size() < 2 || common == null) {
            return null;
        }
        final var closest = common.stream().filter(s -> !(common.stream().anyMatch(o -> !o.equals(s) && interfacesOf(o).contains(s)))).toList();
        return (closest.size() == 1 ? closest.getFirst() : null);
    }
    /** The interfaces of the build without type parameters that a type of the build implements or extends, also indirectly. */
    private Set<String> interfacesOf(String name) {
        final var result = new LinkedHashSet<String>();
        final var decl = declaredType(name);
        final List<TypeRef> supertypes = switch (decl) {
            case Decl.DataClass decl$1 -> decl$1.supertypes();
            case Decl.ClassDecl decl$2 -> decl$2.supertypes();
            case Decl.Interface decl$3 -> decl$3.supertypes();
            case Decl.EnumDecl decl$4 -> decl$4.supertypes();
            case null, default -> List.of();
        };
        for (final var supertype : supertypes) {
            final var found = declaredType(supertype.name());
            if (found instanceof Decl.Interface found$5 && found$5.typeParams().isEmpty() && supertype.args().isEmpty() && result.add(supertype.name())) {
                result.addAll(interfacesOf(supertype.name()));
            }
        }
        return result;
    }
    /** The first call of a chain, on a class or on a value whose type the code tells. */
    private void passArraysToChain(Chains.Chain chain) {
        final var steps = chain.steps();
        final var args = (steps.isEmpty() ? null : steps.getFirst().args());
        final var base = chain.base();
        if (args == null) {
            return;
        }
        final var owner = (base instanceof Expr.Name base$1 && isStaticName(base$1) ? base$1.name() : Nulls.map(typeOf(base), $n1 -> $n1.name()));
        if (owner != null) {
            passArrays(owner, steps.getFirst().name(), args);
        }
    }
    /**
     * `CompletableFuture.allOf(futures)`: a list passed where each method of that name takes an array of
     * objects is passed as such an array, `futures.toArray(new CompletableFuture[0])`. A method that takes
     * a collection there, or a varargs value that a list can be, gets the list.
     */
    private void passArrays(String owner, String name, List<Expr> args) {
        final var lists = args.stream().map(Nulls.asGiven(a -> withoutParens(a))).filter(a -> isListArgument(a)).toList();
        if (lists.isEmpty()) {
            return;
        }
        final var library = Libraries.classNamed(file, options.classes(), owner);
        if (library == null) {
            return;
        }
        final var signatures = options.classes().signatures(library.name(), name);
        var i = 0;
        while (i < args.size()) {
            final var arg = withoutParens(args.get(i));
            final var element = (lists.contains(arg) ? arrayElement(signatures, i, args.size(), listElement(arg)) : null);
            if (element != null) {
                arrayArguments.put(arg, element);
            }
            if (element != null && isGeneric(signatures, i, args.size())) {
                genericArrayArguments.add(arg);
            }
            i += 1;
        }
    }
    /** A collection the code knows as one, written as a value that `.toArray(...)` can follow. */
    private boolean isListArgument(Expr arg) {
        final var plain = arg instanceof Expr.Name arg$1 || arg instanceof Expr.Call arg$2 || arg instanceof Expr.Member arg$3 || arg instanceof Expr.GenericNew arg$4 || arg instanceof Expr.Pipe arg$5;
        final var type = (plain ? typeOf(arg) : null);
        return isCollectionValue(arg) || (arg instanceof Expr.Name arg$6 && collectionLocals.contains(arg$6.name())) ||
                (type != null && !type.nullable() && COLLECTION_NAMES.contains(type.name().substring(type.name().lastIndexOf('.') + 1)));
    }
    /** {@code List.of(...)}, {@code ArrayList<T>(...)} or a pipe without an ending stage: a collection whatever its elements are. */
    private boolean isCollectionValue(Expr e) {
        if (e instanceof Expr.GenericNew e$1) {
            return COLLECTION_NAMES.contains(e$1.type().substring(e$1.type().lastIndexOf('.') + 1));
        }
        if (e instanceof Expr.Pipe e$2) {
            return !(e$2.stages().stream().anyMatch(s -> Checker.TERMINAL_STAGES.contains(s.name()) && !s.name().equals("toSet")));
        }
        return isCollectionFactory(e);
    }
    /** `List.of(...)`, whose type the code does not tell, is a collection all the same. */
    private boolean isCollectionFactory(Expr arg) {
        if (!(arg instanceof Expr.Call arg$1)) {
            return false;
        }
        final var target = arg$1.target();
        return target instanceof Expr.Name target$2 && COLLECTION_NAMES.contains(target$2.name()) && (arg$1.name().equals("of") || arg$1.name().equals("copyOf"));
    }
    /** Whether the class of the elements of the array at that place has type parameters, as `Map.Entry` has. */
    private boolean isGeneric(List<Signature> signatures, int index, int arity) {
        for (final var signature : signatures) {
            final var params = signature.parameters();
            if (params.size() == arity && params.get(index).endsWith("[]")) {
                final var shape = options.classes().shape(params.get(index).substring(0, params.get(index).length() - 2));
                return shape != null && !shape.typeParameters().isEmpty();
            }
        }
        return false;
    }
    /**
     * The class of the elements of the array that each method with as many parameters takes at that
     * place, leaving out those that cannot take a list there at all; null when one takes the list itself.
     * Where the methods take arrays of different classes, `f(String[])` beside `f(Integer[])`, the one of the
     * class of the list's elements (listed) is used; null when the code does not tell it.
     */
    private @Nullable String arrayElement(List<Signature> signatures, int index, int arity, @Nullable String listed) {
        final var elements = new LinkedHashSet<String>();
        for (final var signature : signatures) {
            final var param = parameterAt(signature, index, arity);
            if (param != null && param.endsWith("[]")) {
                final var inner = param.substring(0, param.length() - 2);
                if (!inner.contains(".") || inner.endsWith("]") || LIST_SUPERTYPES.contains(inner)) {
                    return null;
                }
                elements.add(inner);
            } else if (param != null && holdsList(param)) {
                return null;
            }
        }
        if (elements.isEmpty()) {
            return null;
        }
        final var matching = (elements.size() == 1 ? elements.stream().toList() :
                elements.stream().filter(e -> listed != null && e.endsWith("." + listed)).toList());
        if (matching.size() != 1) {
            return null;
        }
        final String found = matching.getFirst();
        final var simple = found.substring(found.lastIndexOf('.') + 1);
        final var imported = file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.name(), found));
        return (imported || found.equals("java.lang." + simple) ? simple : found);
    }
    /** The simple name of the class of the elements of a list the code tells the type of: `Integer` for `List.of(1, 2)`. */
    private @Nullable String listElement(Expr arg) {
        final var element = elementTypeOf(typeOf(arg));
        if (element == null) {
            return null;
        }
        final var simple = element.name().substring(element.name().lastIndexOf('.') + 1);
        return (simple.equals("Int") ? "Integer" : simple);
    }
    /**
     * The type of the parameter that takes the argument at that place, past the fixed parameters the type
     * of one varargs value; null when the method does not take as many arguments.
     */
    private @Nullable String parameterAt(Signature signature, int index, int arity) {
        final var params = signature.parameters();
        if (params.size() == arity) {
            return params.get(index);
        }
        if (!signature.varargs() || arity < params.size() - 1) {
            return null;
        }
        if (index < params.size() - 1) {
            return params.get(index);
        }
        final var last = params.getLast();
        final var value = last.substring(0, last.length() - 2);
        return (value.endsWith("]") ? "" : value);
    }
    /**
     * Whether a parameter that is not an array may take the list as it is: a type variable, a supertype
     * of a list or a class of java.util. Another overload, such as `(Path, OpenOption...)` beside
     * `(Path, Charset, OpenOption...)`, cannot take it, and does not count.
     */
    private boolean holdsList(String param) {
        return !param.contains(".") || LIST_SUPERTYPES.contains(param) || param.startsWith("java.util.");
    }
    /**
     * `f(5)` for `fn f(x: Long?)` needs `5L` for Java to box a Long. Keep the written target for
     * primitives too, as in `-0f` for a Float. Where overloads disagree, leave the literal to javac.
     */
    private List<Expr> widenedArgs(Expr.Call c) {
        if (c.spread() || c.args().isEmpty() || !declaredFunctions.contains(c.name())) {
            return c.args();
        }
        final var functions = functionsOf(file, c.name(), c.args().size());
        if (functions.isEmpty()) {
            return c.args();
        }
        final var args = new ArrayList<Expr>();
        var i = 0;
        while (i < c.args().size()) {
            final var arg = c.args().get(i);
            final var next = widened(arg, literalTarget(functions, i));
            args.add((!Nulls.identical(next, arg) && mayCallMethod(c, i) ? arg : next));
            i += 1;
        }
        return args;
    }
    /** A method of the class can hide a function of the file. The file's own class can inherit overloads too. */
    private boolean mayCallMethod(Expr.Call c, int index) {
        final var arity = c.args().size();
        final var owner = typeOfFile();
        final var supertypes = Nulls.or(Nulls.map(currentClass, $n1 -> $n1.supertypes()), () -> currentSupertypes);
        return (currentMethods.stream().anyMatch(m -> m.name().equals(c.name()) && Decl.takes(m, arity))) ||
                (overridden.methods().stream().anyMatch(m -> m.method().name().equals(c.name()) && Decl.takes(m.method(), arity))) ||
                (supertypes.stream().anyMatch(t -> inheritsNumericMethod(t, c, index))) ||
                (owner != null && (supertypesOf(owner).stream().anyMatch(t -> inheritsNumericMethod(t, c, index))));
    }
    /** An inherited `f(String)` cannot take the number, with or without a suffix. */
    private boolean inheritsNumericMethod(TypeRef supertype, Expr.Call c, int index) {
        final var library = Libraries.classNamed(file, options.classes(), supertype.name());
        if (library == null) {
            return false;
        }
        final var arity = c.args().size();
        for (final var s : options.classes().signatures(library.name(), c.name())) {
            final var params = s.parameters();
            if (arity == params.size() || (s.varargs() && arity >= params.size() - 1)) {
                final var values = s.varargs() && index >= params.size() - 1;
                final var param = (values ? params.getLast() : params.get(index));
                final var type = (values && param.endsWith("[]") ? param.substring(0, param.length() - 2) : param);
                if (mayTakeNumber(type)) {
                    return true;
                }
            }
        }
        return false;
    }
    /** A number can box into one of these classes. Leave type variables, interfaces and unknown types to javac. */
    private boolean mayTakeNumber(String name) {
        if (name.endsWith("[]") || name.equals("boolean") || name.equals("char") || name.equals("short") || name.equals("byte")) {
            return false;
        }
        if (!name.contains(".") || name.equals("java.lang.Object") || name.equals("java.lang.Number") ||
                name.equals("java.lang.Integer") ||
                name.equals("java.lang.Long") ||
                name.equals("java.lang.Float") ||
                name.equals("java.lang.Double")) {
            return true;
        }
        final var shape = options.classes().shape(name);
        return shape == null || shape.isInterface();
    }
    /** The common parameter type for an integer literal in this position, including each value of a `vararg`. */
    private @Nullable TypeRef literalTarget(List<Decl.Function> functions, int index) {
        @Nullable TypeRef agreed = null;
        for (final var f : functions) {
            final var values = f.vararg() && index >= f.params().size() - 1;
            final var type = (values ? Decl.elementType(f.params().getLast()) : f.params().get(index).type());
            if (type == null) {
                return null;
            }
            if (java.util.Objects.equals(type.name(), "String") || java.util.Objects.equals(type.name(), "Boolean") || NARROW_NUMBERS.containsKey(type.name())) {
                continue;
            }
            if (agreed != null && !sameRef(agreed, type)) {
                return null;
            }
            agreed = type;
        }
        return agreed;
    }
    private String binaryCode(Expr.Binary b, boolean inLambda) {
        if (comparesValues(b)) {
            final var operands = widenedOperands(b);
            keepWidened(b, operands);
            return valueEquality(b, exprIn(operands.get(0), inLambda), exprIn(operands.get(1), inLambda));
        }
        final var left = compared(b, b.left(), b.right(), exprIn(b.left(), inLambda));
        final var right = compared(b, b.right(), b.left(), narrowedValue(rightNarrowing(b), () -> exprIn(b.right(), inLambda)));
        return comparison(b, left, right);
    }
    private Equality equality() {
        final var variables = new HashSet<String>(nullableVariables);
        variables.addAll(functionVariables);
        variables.addAll(currentTypeParams.stream().map(Nulls.nonNull(p -> p.name())).toList());
        return new Equality(file, options.siblings(), options.classes(), variables);
    }
    /**
     * The type of an operand of `==` or `!=`, including fields and results from Java. A Java box compares
     * as a nullable number, even if written in full, so that `d == 1` also widens the literal.
     */
    private @Nullable TypeRef comparedType(Expr e) {
        final var type = Nulls.or(receiverType(e), () -> comparedJavaType(withoutParens(e)));
        return Nulls.or(floatingType(type), () -> type);
    }
    private @Nullable TypeRef floatingType(@Nullable TypeRef type) {
        if (type == null || FLOATING.contains(type.name())) {
            return type;
        }
        if (!type.name().equals("java.lang.Float") && !type.name().equals("java.lang.Double")) {
            return null;
        }
        return new TypeRef(type.pos(), type.name().substring("java.lang.".length()), List.of(), true, List.of());
    }
    /** Unknown calls such as `s.toCharArray()`, and floating point fields such as `Double.NaN`. */
    private @Nullable TypeRef comparedJavaType(Expr value) {
        if (value instanceof Expr.NotNull value$1) {
            return floatingType(comparedType(value$1.target()));
        }
        final var target = (value instanceof Expr.Member value$2 ? value$2.target() : Nulls.box((value instanceof Expr.Call value$3 ? value$3.target() : null)));
        if (target == null) {
            return null;
        }
        final var path = isPath(target);
        final var owner = (path ? Nulls.box(Expr.pathName(target)) : (value instanceof Expr.Member value$4 ? Nulls.map(comparedType(target), $n1 -> $n1.name()) : Nulls.map(receiverType(target), $n2 -> $n2.name())));
        if (owner == null || typeVariableNamed(owner) || buildType(owner) != null) {
            return null;
        }
        final var library = Libraries.classNamed(file, options.classes(), owner);
        if (library == null) {
            return null;
        }
        final var result = (value instanceof Expr.Member value$5 ? options.classes().fieldType(library.name(), value$5.name()) :
                (value instanceof Expr.Call value$6 ? options.classes().result(library.name(), value$6.name(), value$6.args().size()) : null));
        if (result == null || java.util.Objects.equals(result, "void")) {
            return null;
        }
        final var primitive = RESULT_TYPES.get(result);
        final var safe = (value instanceof Expr.Member value$7 && value$7.safe()) || (value instanceof Expr.Call value$8 && value$8.safe());
        final var type = new TypeRef(value.pos(), Nulls.or(primitive, () -> result), List.of(), safe || primitive == null, List.of());
        return (value instanceof Expr.Member value$9 || safe || (path && !(target instanceof Expr.Name target$10)) ? floatingType(type) : type);
    }
    /** `a == b` that calls `equals`, see Equality. */
    private boolean comparesValues(Expr.Binary b) {
        if (!b.op().equals("==") && !b.op().equals("!=")) {
            return false;
        }
        final var equality = equality();
        final var left = equality.operand(b.left(), comparedType(b.left()));
        return equality.byValue(left, equality.operand(b.right(), comparedType(b.right())));
    }
    /** The operands of a comparison of values, a number written without a type, `5`, in the type of the other side: `5L`. */
    private List<Expr> widenedOperands(Expr.Binary b) {
        return List.of(widened(b.left(), comparedType(b.right())), widened(b.right(), comparedType(b.left())));
    }
    /**
     * {@code a.equals(b)} when {@code a} is not null, otherwise {@code Objects.equals(a, b)}; {@code Nulls.equal(a, b)} for a boxed value against a
     * number, boolean or character of its type. Two floating point numbers compare as numbers
     * whether or not they may be null, as {@code <} does: {@code NaN} is not equal to itself and {@code 0.0} equals {@code -0.0}.
     */
    private String valueEquality(Expr.Binary b, String left, String right) {
        final var leftType = comparedType(b.left());
        final var line = startLine(b.left());
        final var rightLine = startLine(b.right());
        final var negation = (b.op().equals("==") ? "" : "!");
        if (floatingBoth(b, leftType, comparedType(b.right()))) {
            keep(b, "floating point numbers are compared as numbers: `NaN` is not equal to itself, and `0.0` equals `-0.0`");
            return negation + joined("Nulls.same(" + left, ", ", right, line, rightLine) + ")";
        }
        if (equality().comparesUnboxed(b.left(), leftType, b.right(), comparedType(b.right()))) {
            return negation + joined("Nulls.equal(" + left, ", ", right, line, rightLine) + ")";
        }
        if (equality().callsEquals(leftType)) {
            final var receiver = (b.left() instanceof Expr.Try || b.left() instanceof Expr.NotNull ? left : parenthesized(left, b.left()));
            return negation + joined(receiver + ".equals(", "", right, line, rightLine) + ")";
        }
        return negation + joined("java.util.Objects.equals(" + left, ", ", right, line, rightLine) + ")";
    }
    private boolean floatingBoth(Expr.Binary b, @Nullable TypeRef left, @Nullable TypeRef right) {
        final var l = nameOf(left);
        final var r = nameOf(right);
        final var equality = equality();
        return (FLOATING.contains(l) && (l.equals(r) || equality.widensTo(b.right(), l))) ||
                (FLOATING.contains(r) && equality.widensTo(b.left(), r));
    }
    private String comparison(Expr.Binary b, String left, String right) {
        if (boxedOnBothSides(b)) {
            final var same = joined("Nulls.same(" + left, ", ", right, startLine(b.left()), startLine(b.right())) + ")";
            return (b.op().equals("==") ? same : "!" + same);
        }
        if (b.op().equals("===") || b.op().equals("!==")) {
            return identity(b, left, right);
        }
        keep(b, keptReason(b));
        return joined(left, " " + b.op() + " ", right, startLine(b.left()), startLine(b.right()));
    }
    /** Notes that the comparison is not made with `equals`, for `axl fix`. */
    private void keep(Expr.Binary b, String reason) {
        final var at = leftmost(b);
        if (!(keptComparisons.stream().anyMatch(k -> k.line() == at.line() && k.column() == at.column()))) {
            keptComparisons.add(new GeneratedUnit.Kept(at.line(), at.column(), reason));
        }
    }
    /** Where the code of an expression starts: the name a chain of calls and members begins with, not the last member. */
    private Pos leftmost(Expr e) {
        final var known = leftmosts.get(e);
        if (known != null) {
            return known;
        }
        final var at = leftmostOf(e);
        leftmosts.put(e, at);
        return at;
    }
    private Pos leftmostOf(Expr e) {
        switch (e) {
            case Expr.Call e$1 -> {
                final var target = e$1.target();
                return (target == null ? e$1.pos() : leftmost(target));
            }
            case Expr.Member e$2 -> {
                return leftmost(e$2.target());
            }
            case Expr.NotNull e$3 -> {
                return leftmost(e$3.target());
            }
            case Expr.Binary e$4 -> {
                return leftmost(e$4.left());
            }
            case Expr.Elvis e$5 -> {
                return leftmost(e$5.left());
            }
            default -> {
                return e.pos();
            }
        }
    }
    /** A number written without a type next to a `Long?`, a `Float?` or a `Double?` is written in that type, which `equals` does not do. */
    private void keepWidened(Expr.Binary b, List<Expr> operands) {
        final var left = !Nulls.identical(operands.get(0), b.left());
        if (left || !Nulls.identical(operands.get(1), b.right())) {
            final var name = nameOf(comparedType((left ? b.right() : b.left())));
            keep(b, "an `Int` next to a `" + name + "?` is written as a `" + name + "` there, which `equals` does not do");
        }
    }
    /** Why `==` stays Java's here, in terms of the code: an enum constant, `null`, numbers, or a type the compiler does not know. */
    private String keptReason(Expr.Binary b) {
        final var equality = equality();
        final var leftType = comparedType(b.left());
        final var rightType = comparedType(b.right());
        final var left = equality.operand(b.left(), leftType);
        final var right = equality.operand(b.right(), rightType);
        if (left == Operand.ENUM || right == Operand.ENUM) {
            return "an enum constant is compared as Java's `==` does";
        }
        if (left == Operand.NULL || right == Operand.NULL) {
            return "`null` is compared as Java's `==` does";
        }
        if (left == Operand.UNKNOWN && right == Operand.UNKNOWN) {
            return "the compiler does not know the types of `" + described(b.left()) + "` and `" + described(b.right()) + "`";
        }
        if (left == Operand.UNKNOWN || right == Operand.UNKNOWN) {
            return "the compiler does not know the type of `" + described((left == Operand.UNKNOWN ? b.left() : b.right())) + "`";
        }
        final var l = nameOf(leftType);
        final var r = nameOf(rightType);
        if (FLOATING.contains(l) || FLOATING.contains(r)) {
            return "floating point numbers are compared as numbers: `NaN` is not equal to itself, and `0.0` equals `-0.0`";
        }
        if (!l.equals(r)) {
            return "a `" + l + "` next to " + ((r.equals("Int") ? "an" : "a")) + " `" + r + "` are compared as numbers";
        }
        return "numbers that cannot be null are compared as numbers";
    }
    /** The code of an operand as the author wrote it, as far as a message needs it. */
    private String described(Expr e) {
        switch (e) {
            case Expr.Name e$1 -> {
                return e$1.name();
            }
            case Expr.Literal e$2 -> {
                return e$2.text();
            }
            case Expr.Paren e$3 -> {
                return "(" + described(e$3.inner()) + ")";
            }
            case Expr.NotNull e$4 -> {
                return described(e$4.target()) + "!!";
            }
            case Expr.Member e$5 -> {
                return described(e$5.target()) + ((e$5.safe() ? "?." : ".")) + e$5.name();
            }
            case Expr.Lambda e$6 -> {
                return "{ ... }";
            }
            case Expr.Call e$7 -> {
                final var target = e$7.target();
                final var args = String.join(", ", e$7.args().stream().map(Nulls.nonNull(a -> described(a))).toList());
                return ((target == null ? "" : described(target) + ((e$7.safe() ? "?." : ".")))) + e$7.name() + "(" + ((args.length() > 30 ? "..." : args)) + ")";
            }
            default -> {
                return "this expression";
            }
        }
    }
    /**
     * `a === b` is Java's `==` on references. A call keeps Error Prone's ReferenceEquality, which reports `==` on values that
     * have an `equals` even through a cast, from reporting what is meant; it does not report an enum constant, nor
     * `this == other` in `equals`.
     */
    private String identity(Expr.Binary b, String left, String right) {
        final var equality = equality();
        final var enumeration = equality.operand(b.left(), comparedType(b.left())) == Operand.ENUM ||
                equality.operand(b.right(), comparedType(b.right())) == Operand.ENUM;
        if (enumeration || (inEquals && (isName(b.left(), "this") || isName(b.right(), "this")))) {
            return joined(left, (b.op().equals("===") ? " == " : " != "), right, startLine(b.left()), startLine(b.right()));
        }
        final var same = joined("Nulls.identical(" + left, ", ", right, startLine(b.left()), startLine(b.right())) + ")";
        return (b.op().equals("===") ? same : "!" + same);
    }
    /**
     * `try a() == try b()`, `(a ?: f()) == (b ?: g())` or `a!! == b!!` without a primitive type for either
     * side: Java would compare the boxed numbers as objects.
     */
    private boolean boxedOnBothSides(Expr.Binary b) {
        if (!b.op().equals("==") && !b.op().equals("!=")) {
            return false;
        }
        return (isUnwrapped(b.left()) || isUnwrapped(b.right()) || bothCharacters(b)) && primitiveOf(b.left()) == null &&
                primitiveOf(b.right()) == null &&
                !isNullLiteral(b.left()) &&
                !isNullLiteral(b.right());
    }
    /** `Character` has no primitive in Axolotl, so two of them are compared by value, as unwrapped numbers are. */
    private boolean bothCharacters(Expr.Binary b) {
        final var left = receiverType(b.left());
        final var right = receiverType(b.right());
        return left != null && right != null && left.name().equals("Character") && right.name().equals("Character");
    }
    private boolean isUnwrapped(Expr e) {
        final var inner = withoutParens(e);
        return inner instanceof Expr.Try inner$1 || inner instanceof Expr.Elvis inner$2 || inner instanceof Expr.NotNull inner$3 ||
                (inner instanceof Expr.Name inner$4 && (boxedLocals.contains(inner$4.name()) || isBoxedElement(inner$4.name())));
    }
    /**
     * The variable of a loop over a collection, a parameter of a pipe stage's lambda and a lambda parameter written with a
     * number type: Java holds them as boxes, which `==` would compare as objects.
     */
    private boolean isBoxedElement(String name) {
        final var element = elementTypes.get(name);
        return element != null && !element.nullable() && PRIMITIVE_NAMES.containsKey(element.name());
    }
    /** {@code xs.get(0)} on a {@code List<Int>}: a method whose result is a type variable gives the box, {@code Integer}, in Java. */
    private boolean isBoxedResult(Expr e) {
        final var inner = withoutParens(e);
        if (!(inner instanceof Expr.Call inner$1) || inner$1.safe()) {
            return false;
        }
        final var target = inner$1.target();
        final var receiver = (target == null ? null : typeOf(target));
        if (receiver == null) {
            return false;
        }
        if (Implementations.boxedResult(file, options.siblings(), options.classes(), receiver, inner$1.name(), inner$1.args().size())) {
            return true;
        }
        if (receiver.args().isEmpty()) {
            return false;
        }
        final var library = Libraries.classNamed(file, options.classes(), receiver.name());
        return library != null && returnsTypeVariable(library.name(), library.shape(), inner$1.name(), inner$1.args().size(), 0);
    }
    /** Whether the method of the class or of its supertypes with that many parameters returns a type variable. */
    private boolean returnsTypeVariable(String name, ClassShape shape, String method, int arity, int depth) {
        final var own = Nulls.stream(options.classes().methods(name)).filter(m -> java.util.Objects.equals(m.name(), method) && m.typeVariables().size() == arity).toList();
        if (!own.isEmpty()) {
            return Nulls.stream(own).allMatch(m -> m.typeVariable());
        }
        if (depth > 3) {
            return false;
        }
        for (final var supertype : shape.supertypes()) {
            final var above = options.classes().shape(supertype.name());
            if (above != null && returnsTypeVariable(supertype.name(), above, method, arity, depth + 1)) {
                return true;
            }
        }
        return false;
    }
    private @Nullable String primitiveOf(Expr e) {
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Literal inner$1) {
            return "literal";
        }
        final var type = typeOf(e);
        return (type == null || type.nullable() ? null : PRIMITIVE_NAMES.get(type.name()));
    }
    /**
     * {@code try a() == try b()} compares what Attempts.unwrap and Nulls.or give, which are boxed: a cast to
     * the primitive compares the numbers, not the objects. So does {@code xs.get(0) == xs.get(1)} on a {@code List<Int>}.
     */
    private String compared(Expr.Binary b, Expr operand, Expr other, String code) {
        if (!b.op().equals("==") && !b.op().equals("!=")) {
            return code;
        }
        if (!isUnwrapped(operand) && !(isBoxedResult(operand) && (isUnwrapped(other) || isBoxedResult(other)))) {
            return code;
        }
        final var type = typeOf(operand);
        final var primitive = (type == null || type.nullable() ? null : PRIMITIVE_NAMES.get(type.name()));
        return (primitive == null ? code : "((" + primitive + ") " + code + ")");
    }
    /**
     * {@code s != null && try check(s)} moved into statements leaves a temporary, which tells NullAway nothing
     * about {@code s}; repeating the null tests after it does, and they hold whenever the temporary does.
     */
    private String withNullTests(String code, Expr condition) {
        final var tests = new ArrayList<String>();
        nullTests(condition, tests);
        return (tests.isEmpty() || !Lifts.needed(condition) ? code : code + " && " + String.join(" && ", tests));
    }
    private void nullTests(Expr e, List<String> out) {
        final var inner = withoutParens(e);
        if (!(inner instanceof Expr.Binary inner$1)) {
            return;
        }
        if (inner$1.op().equals("&&")) {
            nullTests(inner$1.left(), out);
            nullTests(inner$1.right(), out);
        } else if (inner$1.op().equals("!=") && inner$1.left() instanceof Expr.Name && isNullLiteral(inner$1.right())) {
            out.add(expr(inner$1));
        }
    }
    private String conditionalCode(Expr.Conditional c, boolean inLambda) {
        return conditional(exprIn(c.condition(), inLambda), c, inLambda);
    }
    /** The branches are evaluated only when chosen, so they stay expressions; the checker keeps `try` out. */
    private String conditional(String condition, Expr.Conditional c, boolean inLambda) {
        final var thrown = Lifts.thrownBranch(c);
        if (thrown != null) {
            return inlineThrowing(condition, c, thrown, inLambda);
        }
        final var branches = List.of(c.then(), c.otherwise());
        nestedValues += 1;
        final var thenCode = narrowedValue(whenTrue(c.condition()), () -> remembered(c.then(), inLambda));
        final var negated = whenFalse(c.condition());
        final var otherwise = narrowedValue((negated.isEmpty() ? otherCase(c.condition()) : negated),
                () -> remembered(c.otherwise(), inLambda));
        nestedValues -= 1;
        final var thenLine = startLine(c.then());
        final var head = joined("(" + condition, " ? ", boxedBranch(thenCode, c.then(), branches), c.pos().line(), thenLine);
        return joined(head, " : ", boxedBranch(otherwise, c.otherwise(), branches), thenLine, startLine(c.otherwise())) + ")";
    }
    /**
     * An `if` value with a branch that throws inside an expression that is not split into statements, such as a lambda of
     * one expression: a switch expression whose block tests and throws first, then yields the other branch.
     */
    private String inlineThrowing(String condition, Expr.Conditional c, Expr.Throw thrown, boolean inLambda) {
        final var line = c.pos().line();
        final var thenThrows = withoutParens(c.then()) instanceof Expr.Throw;
        final var value = (thenThrows ? c.otherwise() : c.then());
        final var outer = em;
        final var outerCopied = readsCopies;
        em = new Emitter();
        readsCopies = readsCopies || inLambda;
        em.line(line, "switch (0) {");
        em.indent();
        em.line(line, "default -> {");
        em.indent();
        em.line(line, "if (" + ((thenThrows ? condition : negated(condition))) + ") {");
        emitThrown(thrown, (thenThrows ? whenTrue(c.condition()) : otherwiseOf(c.condition())));
        em.line(line, "}");
        final var narrowing = (thenThrows ? otherwiseOf(c.condition()) : whenTrue(c.condition()));
        final var valueLine = Math.max(line, startLine(value));
        em.line(valueLine, "yield " + narrowedValue(narrowing, () -> lifted(valueLine, value).code()) + ";");
        em.dedent();
        em.line(valueLine, "}");
        em.dedent();
        em.line(valueLine, "}");
        final var code = em.inlined();
        em = outer;
        readsCopies = outerCopied;
        return code;
    }
    /** The code of a branch, whose type is noted while the names it uses are narrowed; boxedBranch reads it later. */
    private String remembered(Expr branch, boolean inLambda) {
        branchTypes.put(branch, typeOf(branch));
        return exprIn(branch, inLambda);
    }
    /**
     * Java unboxes all branches of a conditional or a switch when one of them is a primitive, or when
     * they hold different kinds of numbers, which fails on a null in another: `c ? maybe() : 0` is an
     * int. Every branch is given the wrapper of the widest number, which keeps the null.
     */
    private String boxedBranch(String code, Expr branch, List<Expr> branches) {
        final var type = typeOf(branch);
        final var noneNull = branches.stream().noneMatch(b -> mayBeNull(b));
        if (noneNull) {
            return code;
        }
        if (type == null) {
            final var wider = widestTypedNumber(branches);
            if (wider != null && mayBeNull(branch)) {
                return "Nulls.to" + wider + "(" + code + ")";
            }
            final var nullable = branches.stream().anyMatch(b -> holdsNull(b));
            final var inner = withoutParens(branch);
            final var plain = inner instanceof Expr.Literal inner$1 || inner instanceof Expr.Lambda inner$2 || inner instanceof Expr.MethodRef inner$3;
            return (nullable && !plain ? "Nulls.box(" + code + ")" : code);
        }
        final var widest = widestNumber(type.name(), branches);
        if (primitiveType(branch) != null) {
            return BOXED_NAMES.getOrDefault(widest, "Object") + ".valueOf(" + code + ")";
        }
        if (!WIDENING.contains(type.name()) || widest.equals(type.name())) {
            return code;
        }
        return "Nulls.to" + widest + "(" + code + ")";
    }
    /**
     * Nulls.inferred keeps the value nullable only when a branch is, as NullAway infers it: a branch
     * that is a Java call, such as `"ab".length()`, gives a value.
     */
    private String typedConditional(Expr.Conditional c, String code) {
        return ((givesValue(c) ? "Nulls.present(" : "Nulls.inferred(")) + code + ").value()";
    }
    private boolean branchBecomesCall(Expr.Conditional c) {
        return List.of(c.then(), c.otherwise()).stream().anyMatch(b -> becomesCallSomewhere(withoutParens(b)));
    }
    private boolean becomesCallSomewhere(Expr e) {
        return becomesCall(e) || (e instanceof Expr.Conditional e$1 && branchBecomesCall(e$1));
    }
    /**
     * Whether the fallback of a `?:` gives a value: everything but null, a `?.` chain and a nullable
     * type. A Java call counts, as NullAway takes its result as not null too.
     */
    private boolean fallbackGivesValue(Expr e) {
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Elvis inner$1) {
            return fallbackGivesValue(inner$1.right());
        }
        if (inner instanceof Expr.Conditional inner$2) {
            return fallbackGivesValue(inner$2.then()) && fallbackGivesValue(inner$2.otherwise());
        }
        return !isNullLiteral(inner) && !Chains.hasSafeStep(inner) && !typedNullable(inner);
    }
    /** Whether an expression gives a value that is not null, as far as the code tells. */
    private boolean givesValue(Expr e) {
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Elvis inner$1) {
            return givesValue(inner$1.right());
        }
        if (inner instanceof Expr.Conditional inner$2) {
            return givesValue(inner$2.then()) && givesValue(inner$2.otherwise());
        }
        return !mayBeNull(inner);
    }
    /** Long, Float or Double when a branch has that type, which an Integer of another branch would be widened to. */
    private @Nullable String widestTypedNumber(List<Expr> branches) {
        @Nullable String widest = null;
        for (final var b : branches) {
            final var name = Nulls.map(typeOf(b), $n1 -> $n1.name());
            if (name != null && WIDENING.indexOf(name) > ((widest == null ? Integer.valueOf(0) : WIDENING.indexOf(widest)))) {
                widest = name;
            }
        }
        return widest;
    }
    /**
     * Whether a branch is written to hold a null that Java would unbox: a nullable type, a `?.` chain or
     * a `?:` ending in one. Next to a `null` literal Java boxes the other branch itself.
     */
    private boolean holdsNull(Expr e) {
        final var inner = withoutParens(e);
        if (inner instanceof Expr.Elvis inner$1) {
            return holdsNull(inner$1.right());
        }
        if (inner instanceof Expr.Conditional inner$2) {
            return holdsNull(inner$2.then()) || holdsNull(inner$2.otherwise());
        }
        return typedNullable(inner) || Chains.hasSafeStep(inner);
    }
    private boolean typedNullable(Expr e) {
        final var type = typeOf(e);
        return type != null && type.nullable();
    }
    /** The Axolotl name of the primitive type of an expression, if the code says it is one. */
    private @Nullable String primitiveType(Expr e) {
        final var type = typeOf(e);
        if (type == null || type.nullable() || !BOXED_NAMES.containsKey(type.name())) {
            return null;
        }
        return type.name();
    }
    /** Whether an expression may give null as far as the code tells; operators always give a value. */
    private boolean mayBeNull(Expr e) {
        final var type = typeOf(e);
        if (type != null) {
            return type.nullable();
        }
        final var inner = withoutParens(e);
        return !(inner instanceof Expr.Binary inner$1) && !(inner instanceof Expr.Unary inner$2) && !(inner instanceof Expr.Literal inner$3) && !(inner instanceof Expr.Is inner$4);
    }
    /** The widest number among the branches, so that `Long?` and `0` both become Long. */
    private String widestNumber(String type, List<Expr> branches) {
        var widest = type;
        for (final var b : branches) {
            final var other = typeOf(b);
            if (other != null && WIDENING.contains(type) && WIDENING.indexOf(other.name()) > WIDENING.indexOf(widest)) {
                widest = other.name();
            }
        }
        return widest;
    }
    private String parenCode(Expr.Paren p, boolean inLambda) {
        if (becomesCall(p.inner())) {
            return exprIn(p.inner(), inLambda);
        }
        return "(" + exprIn(p.inner(), inLambda) + ")";
    }
    private String attemptCode(Expr.Attempt a) {
        final var errorName = a.errorName();
        final var error = (errorName != null ? errorName : "$ex" + nextException());
        final var handler = withoutParens(a.handler());
        final var errorType = a.errorType();
        final var caught = (errorType == null ? "" : ", " + javaType(errorType) + ".class");
        if (handler instanceof Expr.Throw handler$1) {
            return "Attempts.orThrow(() -> " + exprIn(a.body(), true) + ", " + error + " -> " + exprIn(handler$1.value(), true) + caught + ")";
        }
        return "Attempts.attempt(() -> " + exprIn(a.body(), true) + ", " + error + " -> " + exprIn(a.handler(), true) + caught + ")";
    }
    private String attemptMappedCode(Expr.Attempt a, String mapper) {
        final var errorType = a.errorType();
        final var caught = (errorType == null ? "" : ", " + javaType(errorType) + ".class");
        return "Attempts.attempt(() -> " + exprIn(a.body(), true) + ", " + mapper + caught + ")";
    }
    private boolean throwsInHandler(Expr e) {
        return e instanceof Expr.Attempt e$1 && withoutParens(e$1.handler()) instanceof Expr.Throw;
    }
    /**
     * `return attempt X else e -> throw Y` and `val v = attempt X else e -> throw Y` as a Java `try`, without the two
     * lambdas of Attempts.orThrow on each run: the value goes to its place inside the `try`, the `catch` throws what the
     * handler gives, and other exceptions pass through.
     */
    private void tryValue(int line, String target, Expr.Attempt a, @Nullable TypeRef declared, @Nullable String stored) {
        final var errorName = a.errorName();
        final var error = (errorName != null ? errorName : "$ex" + nextException());
        final var handler = withoutParens(a.handler());
        final var thrown = (handler instanceof Expr.Throw handler$1 ? handler$1.value() : handler);
        em.line(line, "try {");
        em.indent();
        declareCaught(line, a.errorType());
        storedType = declared;
        storedValue = withoutParens(a.body());
        final var code = valueCode(line, widened(a.body(), declared), stored);
        storedType = null;
        storedValue = null;
        em.line(line, target + code + ";");
        em.dedent();
        em.line(line, "} catch (" + caughtType(a.errorType()) + " " + error + ") {");
        em.indent();
        keepInterrupt(line, error, a.errorType());
        em.line(startLine(handler), "throw " + exprIn(thrown, false) + ";");
        em.dedent();
        em.line(line, "}");
    }
    /**
     * The type of a value when the code tells it whole, so that a local can be declared with it before it is set: a
     * primitive, or a class of the build or of Java with all its type arguments. A value that may be null is left to
     * `var`, which NullAway reads as Java gives it.
     */
    private @Nullable TypeRef knownType(Expr e) {
        final var type = typeOf(e);
        if (type == null || type.nullable()) {
            return null;
        }
        if (PRIMITIVE_NAMES.containsKey(type.name()) || !type.args().isEmpty()) {
            return type;
        }
        final var decl = declaredType(type.name());
        if (decl != null) {
            return (typeParamsOf(decl).isEmpty() ? type : null);
        }
        final var library = Libraries.classNamed(file, options.classes(), type.name());
        return (library != null && library.shape().typeParameters().isEmpty() ? type : null);
    }
    /** `use (val r = open()) { ... } else e -> h` is a try with the resource, and a catch of Exception when there is an else. */
    private void useStatement(Stmt.Use stmt) {
        final var line = stmt.pos().line();
        final var declared = stmt.type();
        final var typeCode = (declared == null ? "var" : javaType(declared));
        final var name = Nulls.<String>or(stmt.name(), () -> "$r" + nextException());
        final var handler = stmt.handler();
        final var exit = stmt.exit();
        final var wrap = (handler != null || exit != null) && Lifts.needed(stmt.resource());
        if (wrap) {
            em.line(line, "try {");
            em.indent();
        }
        withCopies(line, stmt.resource(), () ->
                em.line(line, "try (" + typeCode + " " + name + " = " + lifted(line, stmt.resource()).code() + ") {"));
        final var writtenBefore = new HashMap<String, @Nullable TypeRef>(writtenLocalTypes);
        localTypes.put(name, Nulls.or(declared, () -> typeOf(stmt.resource())));
        writtenLocalTypes.put(name, declared);
        em.indent();
        declareCaught(line, stmt.errorType());
        em.dedent();
        emitBlock(stmt.body());
        writtenLocalTypes.clear();
        writtenLocalTypes.putAll(writtenBefore);
        if (handler == null && exit == null) {
            em.line(stmt.body().end().line(), "}");
            return;
        }
        if (wrap) {
            em.line(stmt.body().end().line(), "}");
            em.dedent();
        }
        final var errorName = stmt.errorName();
        final var error = (errorName != null ? errorName : "$ex" + nextException());
        em.line(stmt.body().end().line(), "} catch (" + caughtType(stmt.errorType()) + " " + error + ") {");
        em.indent();
        keepInterrupt(stmt.body().end().line(), error, stmt.errorType());
        if (exit != null) {
            statement(exit);
        } else if (handler != null) {
            handlerStatement(handler);
        }
        em.dedent();
        em.line(stmt.body().end().line(), "}");
    }
    /** Lower the handler inside the catch. A `try` in a call may leave the function and a safe call may skip the call. */
    private void handlerStatement(Expr handler) {
        final var inner = withoutParens(handler);
        exprStatement(new ExprStmt(new Pos(startLine(inner), inner.pos().column()), inner));
    }
    /**
     * `attempt conn.commit() else e -> throw X` on a line of its own: the value is not used, so a call
     * that returns nothing is allowed, and the handler runs as a statement.
     */
    private void attemptStatement(int line, Expr.Attempt a) {
        final var errorName = a.errorName();
        final var error = (errorName != null ? errorName : "$ex" + nextException());
        em.line(line, "try {");
        em.indent();
        declareCaught(line, a.errorType());
        exprStatement(new ExprStmt(a.pos(), a.body()));
        em.dedent();
        em.line(line, "} catch (" + caughtType(a.errorType()) + " " + error + ") {");
        em.indent();
        keepInterrupt(line, error, a.errorType());
        handlerStatement(a.handler());
        em.dedent();
        em.line(line, "}");
    }
    /** `attempt send() else e -> continue`: the exit is the statement in the `catch`. */
    private void attemptExitStatement(Stmt.AttemptExit stmt) {
        final var line = stmt.pos().line();
        final var errorName = stmt.errorName();
        final var error = (errorName != null ? errorName : "$ex" + nextException());
        em.line(line, "try {");
        em.indent();
        declareCaught(line, stmt.errorType());
        exprStatement(new ExprStmt(stmt.pos(), stmt.body()));
        em.dedent();
        em.line(line, "} catch (" + caughtType(stmt.errorType()) + " " + error + ") {");
        em.indent();
        keepInterrupt(line, error, stmt.errorType());
        final var exit = stmt.exit();
        if (!(exit instanceof Stmt.Jump exit$1 && lastContinues.contains(stmt) && jumpCode(exit$1).equals("continue;"))) {
            statement(exit);
        }
        em.dedent();
        em.line(line, "}");
    }
    /**
     * Restore the flag before the handler runs, also for subclasses defined by the caller.
     * A typed handler may catch an unrelated class such as IOException. Widen to Object so the test compiles.
     */
    private void keepInterrupt(int line, String error, @Nullable TypeRef caught) {
        final var value = (caught == null ? error : "(java.lang.Object) " + error);
        em.line(line, "if (" + value + " instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();");
    }
    /**
     * `else e: IOException ->` on a statement catches the exception also where the code does not declare it, as the value
     * form does: Axolotl code, which has no `throws`, passes checked exceptions on undeclared. javac accepts the catch
     * after a call that declares the class.
     */
    private void declareCaught(int line, @Nullable TypeRef caught) {
        if (caught != null && isCheckedException(caught)) {
            em.line(line, "Attempts.mayThrow(" + javaType(caught) + ".class);");
        }
    }
    /** Whether javac checks that a `catch` of this class has code that declares it; a class it cannot read counts as checked. */
    private boolean isCheckedException(TypeRef exception) {
        final var decl = declaredType(exception.name());
        if (decl instanceof Decl.ClassDecl decl$1 && decl$1.superArgs() != null) {
            final var parent = Libraries.classNamed(file, options.classes(), decl$1.supertypes().getFirst().name());
            return parent == null || isCheckedClass(parent.name());
        }
        final var library = Libraries.classNamed(file, options.classes(), exception.name());
        return library == null || (!CATCH_ALL.contains(library.name()) && isCheckedClass(library.name()));
    }
    /** A class or superclass of the exception: checked unless it extends `RuntimeException` or `Error`. */
    private boolean isCheckedClass(String name) {
        if (UNCHECKED_ROOTS.contains(name)) {
            return false;
        }
        if (CATCH_ALL.contains(name)) {
            return true;
        }
        final var shape = options.classes().shape(name);
        if (shape == null) {
            return true;
        }
        for (final var supertype : shape.supertypes()) {
            final var parent = options.classes().shape(supertype.name());
            if (parent != null && !parent.isInterface()) {
                return isCheckedClass(supertype.name());
            }
        }
        return true;
    }
    /** A class named Exception in the same package must not narrow an untyped handler. */
    private String caughtType(@Nullable TypeRef caught) {
        return (caught == null ? "java.lang.Exception" : javaType(caught));
    }
    private int nextException() {
        exceptionCount += 1;
        return exceptionCount;
    }
    /** The subject of an `is` test: a name narrowed by a cast after an exit is tested as itself, not as the cast. */
    private String testedSubject(Expr target, boolean inLambda) {
        final var known = (target instanceof Expr.Name target$1 ? smart.get(target$1.name()) : null);
        return (target instanceof Expr.Name target$2 && known != null && known.startsWith("((") ?
                whenBindings.getOrDefault(target$2.name(), target$2.name()) : exprIn(target, inLambda));
    }
    /** `x instanceof T $s1` when `x` can be narrowed, which a name that never changes can. */
    private String typeCheck(Expr.Is check, boolean inLambda) {
        final var type = testedType(check.type(), typeOf(check.target()));
        final var target = check.target();
        if (!(target instanceof Expr.Name target$1) || !neverChanges(target$1)) {
            final var plainTest = testedSubject(target, inLambda) + " instanceof " + caseType(check.type(), typeOf(target));
            return (check.negated() ? "!(" + plainTest + ")" : plainTest);
        }
        final var taken = recordPattern(check.type(), typeOf(target$1), target$1.name(), bareName(target$1.name()));
        if (taken != null) {
            patternVariables.put(check, taken.marker());
            narrowedTypes.put(taken.marker(), check.type());
            final var test = testedSubject(target$1, inLambda) + " instanceof " + taken.label();
            return (check.negated() ? "!(" + test + ")" : test);
        }
        final var variable = patternVariable(target$1.name());
        patternVariables.put(check, variable);
        narrowedTypes.put(variable, check.type());
        final var test = testedSubject(target$1, inLambda) + " instanceof " + patternType(check.type(), type) + " " + variable;
        return (check.negated() ? "!(" + test + ")" : test);
    }
    private @Nullable String resultAccessor(TypeRef type) {
        final var name = type.name();
        if (name.equals("Ok") || name.equals("axl.lang.Ok")) {
            return "value";
        }
        if (name.equals("Err") || name.equals("axl.lang.Err")) {
            return "error";
        }
        return null;
    }
    /**
     * A record pattern, `Ok(var x$1)` or `Some(var x$1, var x$2)`, with the marker that maps the accessors
     * of the taken-apart value to the pattern variables: `@value=x$1:x`, `@present=x$1,value=x$2:x`.
     * Ok and Err are always taken apart; a generic data class of this file is, when the type arguments
     * of the test cannot be told from the subject, since a raw pattern would read its fields as Objects.
     */
    private @Nullable Pattern recordPattern(TypeRef tested, @Nullable TypeRef subject, @Nullable String name, String bare) {
        final var accessor = resultAccessor(tested);
        final List<String> fields = (accessor != null ? List.of(accessor) : genericRecordFields(tested, subject));
        if (fields.isEmpty()) {
            return null;
        }
        final var variables = fields.stream().map(Nulls.asGiven(f -> patternVariable(name))).toList();
        final var pairs = new ArrayList<String>();
        var i = 0;
        while (i < fields.size()) {
            pairs.add(fields.get(i) + "=" + variables.get(i));
            i += 1;
        }
        final var declared = Nulls.stream(variables).map(Nulls.asGiven(v -> "var " + v)).toList();
        return new Pattern(tested.name() + "(" + String.join(", ", declared) + ")", "@" + String.join(",", pairs) + ":" + bare);
    }
    /**
     * The fields of a generic data class of the build or record of the classpath whose type arguments the subject does not tell.
     * A subject without type arguments, an `Object`, tells javac nothing either, and a type pattern keeps the value whole.
     */
    private List<String> genericRecordFields(TypeRef tested, @Nullable TypeRef subject) {
        if (!tested.args().isEmpty() || (subject != null && (subject.args().isEmpty() || argumentsOf(tested, subject) != null))) {
            return List.of();
        }
        final var decl = declaredType(tested.name());
        if (decl instanceof Decl.DataClass decl$1 && !decl$1.typeParams().isEmpty()) {
            return decl$1.fields().stream().map(Nulls.nonNull(f -> f.name())).toList();
        }
        if (decl != null) {
            return List.of();
        }
        final var library = Libraries.classNamed(file, options.classes(), tested.name());
        return (library == null || library.shape().typeParameters().isEmpty() ? List.of() : library.shape().components());
    }
    /**
     * A type declared in this file or, by its simple name, in one other file of the build in the same
     * package. Two files declaring the name leave it to javac and the imports.
     */
    private @Nullable Decl declaredType(String name) {
        for (final var decl : file.decls()) {
            if (isTypeDecl(decl) && names(name, decl, file)) {
                return decl;
            }
        }
        @Nullable Decl found = null;
        for (final var sibling : options.siblings()) {
            if (!samePackage(sibling)) {
                continue;
            }
            for (final var decl : sibling.decls()) {
                if (isTypeDecl(decl) && names(name, decl, sibling)) {
                    if (found != null) {
                        return null;
                    }
                    found = decl;
                }
            }
        }
        return found;
    }
    private boolean samePackage(SourceFile other) {
        final var own = file.packageName();
        final var theirs = other.packageName();
        return (own == null ? theirs == null : java.util.Objects.equals(own, theirs));
    }
    /**
     * Whether the name is that of a type the file declares: its simple name, or the qualified one that a type
     * inferred from another file of the build has where this file does not import it, `app.Model.Option`, or `Model.Option`
     * as written beside the file's class.
     */
    private boolean names(String name, Decl decl, SourceFile owner) {
        if (name.equals(decl.name())) {
            return true;
        }
        if (!name.endsWith(decl.name())) {
            return false;
        }
        final var packageName = owner.packageName();
        final var prefix = (packageName == null ? "" : packageName + ".");
        return name.equals(prefix + decl.name()) || name.equals(prefix + owner.className() + "." + decl.name()) ||
                (!java.util.Objects.equals(decl.name(), owner.className()) && name.equals(owner.className() + "." + decl.name()));
    }
    /** Whether a supertype as written names the type of the subject, which may be written out. */
    private boolean sameType(String written, String subject) {
        if (written.equals(subject)) {
            return true;
        }
        final var decl = declaredType(written);
        return decl != null && java.util.Objects.equals(decl, declaredType(subject));
    }
    /** What a name is in Java where it is used whole: its own name, or what an outer binding made of it. */
    private String bareName(String name) {
        final var known = smart.get(name);
        if (known == null) {
            return name;
        }
        return (known.startsWith("@") || known.startsWith("!") ? known.substring(known.lastIndexOf(":") + 1) : known);
    }
    private Chains.Chain flattened(Expr e) {
        if (!analysis.overloadLabels().isEmpty()) {
            recordCalls(e, false);
        }
        return Chains.flattenReading(e, m -> readsAccessor(m));
    }
    /**
     * `p.name` of a data class field, of a component of a record of the classpath or of an interface `val`, which Java
     * reads through the accessor `p.name()`; a class property and an enum field are Java fields. Where the receiver's
     * type is not known, javac decides: the build adds the parentheses where it finds a record (see `accessorReads`).
     */
    private boolean readsAccessor(Expr.Member m) {
        if (m.equals(assignedMember)) {
            return false;
        }
        if (takenApart(m)) {
            return true;
        }
        final var receiver = receiverType(m.target());
        if (receiver == null) {
            if (componentNames().contains(m.name())) {
                accessorReads.add(m.name());
            }
            return false;
        }
        final var decl = buildType(receiver.name());
        if (decl instanceof Decl.DataClass decl$1) {
            return decl$1.fields().stream().anyMatch(f -> f.name().equals(m.name()));
        }
        if (decl instanceof Decl.Interface decl$2) {
            return hasValue(decl$2, m.name(), new HashSet<String>());
        }
        if (decl != null) {
            return false;
        }
        final var library = Libraries.classNamed(file, options.classes(), receiver.name());
        return library != null && library.shape().components().contains(m.name());
    }
    /** `r.value` of a `Result` that an `is Ok` or `is Err` test narrowed: the call `r.value()` reads the pattern variable. */
    private boolean takenApart(Expr.Member m) {
        final var target = withoutParens(m.target());
        final var known = (target instanceof Expr.Name target$1 ? smart.get(target$1.name()) : null);
        if (known == null || m.safe()) {
            return false;
        }
        if (known.startsWith("!")) {
            return java.util.Objects.equals(known.substring(1, known.indexOf(":")), m.name());
        }
        return known.startsWith("@") && (m.name().equals("value") || m.name().equals("error")) && patternVariableOf(known, m.name()) != null;
    }
    /** Whether the interface requires a `val` of that name itself or through the interfaces it extends. */
    private boolean hasValue(Decl.Interface iface, String name, Set<String> seen) {
        if (iface.members().stream().anyMatch(v -> v.name().equals(name))) {
            return true;
        }
        if (!seen.add(iface.name())) {
            return false;
        }
        for (final var parent : iface.supertypes()) {
            final var decl = buildType(parent.name());
            if (decl instanceof Decl.Interface decl$1 && hasValue(decl$1, name, seen)) {
                return true;
            }
        }
        return false;
    }
    /** The names of the fields of the data classes and the values of the interfaces of the build and of the records the file imports. */
    private Set<String> componentNames() {
        final var known = components;
        if (known != null) {
            return known;
        }
        final var names = new HashSet<String>();
        final var files = new ArrayList<SourceFile>(options.siblings());
        files.add(file);
        for (final var source : files) {
            for (final var decl : source.decls()) {
                if (decl instanceof Decl.DataClass decl$1) {
                    decl$1.fields().forEach(f -> names.add(f.name()));
                }
                if (decl instanceof Decl.Interface decl$2) {
                    decl$2.members().forEach(v -> names.add(v.name()));
                }
            }
        }
        for (final var i : file.imports()) {
            if (i.kind() == Import.Kind.TYPE) {
                final var shape = options.classes().shape(i.name());
                if (shape != null) {
                    names.addAll(shape.components());
                }
            }
        }
        components = names;
        return names;
    }
    /** The type of a value as `is` tests narrow it, also of a stage's parameter or a `for` variable whose collection tells it. */
    private @Nullable TypeRef receiverType(Expr e) {
        final var inner = withoutParens(e);
        final var narrowed = (inner instanceof Expr.Name inner$1 ? narrowedTypes.get(Nulls.<String>or(smart.get(inner$1.name()), () -> "")) : null);
        if (narrowed != null) {
            return narrowed;
        }
        final var type = typeOf(e);
        if (type != null || elementTypes.isEmpty()) {
            return type;
        }
        final var known = new HashMap<String, TypeRef>(knownTypes());
        known.putAll(elementTypes);
        final var inference = new TypeInference(file, known, options.siblings());
        inference.methods = currentMethods;
        inference.classes = options.classes();
        return inference.of(withoutParens(e));
    }
    /** Runs emit with the element type known for the parameter or variable of that name, when there is one. */
    private String withElement(@Nullable String name, @Nullable TypeRef element, Supplier<String> emit) {
        if (name == null || element == null) {
            return emit.get();
        }
        final var outer = elementTypes.get(name);
        elementTypes.put(name, element);
        final var result = emit.get();
        if (outer == null) {
            elementTypes.remove(name);
        } else {
            elementTypes.put(name, outer);
        }
        return result;
    }
    /** The element `xs |> first` gives, when the stages before it tell its type. */
    private @Nullable TypeRef firstElement(Expr.Pipe pipe) {
        final var stages = pipe.stages();
        if (stages.isEmpty() || !stages.getLast().name().equals("first")) {
            return null;
        }
        final var before = (stages.size() == 1 ? typeOf(pipe.source()) : pipeType(new Pipe(pipe.pos(), pipe.source(), stages.subList(0, stages.size() - 1))));
        return elementTypeOf(before);
    }
    /** The parameters of a stage's lambda that are an element: its one parameter, or both of the comparator of `sorted`. */
    private List<String> stageParams(Expr.Stage stage, Expr.Lambda l) {
        if (analysis.implicitIt().contains(l)) {
            return List.of("it");
        }
        final var comparator = stage.name().equals("sorted") && l.params().size() == 2;
        return (l.params().size() == 1 || comparator ? l.params().stream().map(Nulls.nonNull(p -> p.name())).toList() : List.of());
    }
    private String withElements(List<String> names, @Nullable TypeRef element, Supplier<String> emit) {
        if (names.isEmpty()) {
            return emit.get();
        }
        return withElement(names.getFirst(), element, () -> withElements(names.subList(1, names.size()), element, emit));
    }
    /** A type of the build by the name a value's type has here: declared in this package or imported. */
    private @Nullable Decl buildType(String name) {
        final var own = declaredType(name);
        if (own != null) {
            return own;
        }
        var qualified = name;
        final var dot = name.indexOf(".");
        final var head = (dot < 0 ? name : name.substring(0, dot));
        for (final var i : file.imports()) {
            if (i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), head)) {
                qualified = i.name() + name.substring(head.length());
            }
        }
        for (final var sibling : options.siblings()) {
            final var packageName = sibling.packageName();
            final var prefix = (packageName == null ? "" : packageName + ".");
            for (final var decl : sibling.decls()) {
                if (isTypeDecl(decl) && qualified.endsWith(decl.name()) &&
                        (qualified.equals(prefix + decl.name()) || qualified.equals(prefix + sibling.className() + "." + decl.name()))) {
                    return decl;
                }
            }
        }
        return null;
    }
    /** `x.value()` on a taken-apart `Ok` is its pattern variable; the rest of the chain follows it. */
    private Chains.Chain deconstructed(Chains.Chain chain) {
        final var base = chain.base();
        final var steps = chain.steps();
        if (!(base instanceof Expr.Name base$1) || steps.isEmpty()) {
            return chain;
        }
        final var known = smart.get(base$1.name());
        if (known == null || !(known.startsWith("@") || known.startsWith("!"))) {
            return chain;
        }
        final var first = steps.getFirst();
        final var args = first.args();
        if (args == null || !args.isEmpty() || first.safe()) {
            return chain;
        }
        if (known.startsWith("!")) {
            final var accessor = known.substring(1, known.indexOf(":"));
            if (!first.name().equals(accessor)) {
                return chain;
            }
            final var read = (accessor.equals("value") ? "Attempts.unwrap(" : "Attempts.unwrapError(");
            return new Chains.Chain(new Expr.Name(base$1.pos(), read + known.substring(known.lastIndexOf(":") + 1) + ")"), steps.subList(1, steps.size()));
        }
        final var variable = patternVariableOf(known, first.name());
        if (variable == null) {
            return chain;
        }
        return new Chains.Chain(new Expr.Name(base$1.pos(), variable), steps.subList(1, steps.size()));
    }
    /** The pattern variable an accessor maps to in `@present=x$1,value=x$2:x`, or null. */
    private @Nullable String patternVariableOf(String marker, String accessor) {
        final var pairs = marker.substring(1, marker.lastIndexOf(":"));
        var start = 0;
        while (start < pairs.length()) {
            final var comma = pairs.indexOf(",", start);
            final var end = (comma < 0 ? pairs.length() : comma);
            final var separator = pairs.indexOf("=", start);
            if (pairs.substring(start, separator).equals(accessor)) {
                return pairs.substring(separator + 1, end);
            }
            start = end + 1;
        }
        return null;
    }
    private String liftedTypeCheck(int line, Expr.Is check) {
        final var test = lifted(line, check.target()).code() + " instanceof " + caseType(check.type(), typeOf(check.target()));
        return (check.negated() ? "!(" + test + ")" : test);
    }
    /**
     * A test that narrows nothing asks only for the case: {@code Ok<?, ?>} names none of the types of the
     * subject, which may come from another file and are not imported here.
     */
    private String caseType(TypeRef tested, @Nullable TypeRef subject) {
        final var name = tested.name();
        final var ownArguments = name.equals("Ok") || name.equals("Err") || name.equals("axl.lang.Ok") || name.equals("axl.lang.Err");
        if (ownArguments && subject != null && subject.args().size() == 2 && isResultType(subject)) {
            return name + "<?, ?>";
        }
        if (subject != null && !subject.args().isEmpty() && tested.args().isEmpty()) {
            final var arguments = argumentsOf(tested, subject);
            if (arguments != null) {
                return name + "<" + String.join(", ", arguments.stream().map(Nulls.nonNull(a -> "?")).toList()) + ">";
            }
        }
        return boxedType(tested);
    }
    /**
     * A type test names a wrapper for a primitive, and {@code is Ok} on a {@code Result<Int, String>} keeps its
     * type arguments, which Java would otherwise lose: {@code Ok<Integer, String>}.
     */
    private String testedType(TypeRef tested, @Nullable TypeRef subject) {
        final var name = tested.name();
        final var ownArguments = name.equals("Ok") || name.equals("Err") || name.equals("axl.lang.Ok") || name.equals("axl.lang.Err");
        if (ownArguments && subject != null && subject.args().size() == 2 && isResultType(subject)) {
            return name + "<" + boxedType(subject.args().get(0)) + ", " + boxedType(subject.args().get(1)) + ">";
        }
        if (subject != null && !subject.args().isEmpty() && tested.args().isEmpty()) {
            final var arguments = argumentsOf(tested, subject);
            if (arguments != null) {
                return name + "<" + String.join(", ", arguments) + ">";
            }
        }
        return boxedType(tested);
    }
    /**
     * The type of a pattern variable: {@code is Class} that the subject tells no type arguments for binds a
     * {@code Class<?>}, since a raw one would make every call it is passed to an unchecked one.
     */
    private String patternType(TypeRef tested, String type) {
        if (!tested.args().isEmpty() || type.contains("<")) {
            return type;
        }
        final var arity = typeParameterCount(tested.name());
        return (arity == 0 ? type : type + "<" + String.join(", ", Collections.nCopies(arity, "?")) + ">");
    }
    /** {@code Box(x)} creates a {@code Box<>(x)} when the class has type parameters, whose arguments Java takes from the arguments or the type it is stored as. */
    private String diamond(String name, @Nullable Expr creation) {
        return (typeParameterCount(name) == 0 ? "" : (creation == null ? "<>" : constructorArguments(name, creation)));
    }
    /**
     * Java fields always have a type, even for an inferred top-level val or property.
     * Keep a deliberate {@code ArrayList<Object>} distinguishable from the fallback type of
     * `val xs = ArrayList()` when the diamond check sees the generated Java.
     */
    private String constructorArguments(String name, Expr creation) {
        final var target = storedType;
        if (target == null || target.args().isEmpty() || !Nulls.identical(creation, storedValue) ||
                (target.args().stream().anyMatch(it -> !it.name().equals("Object") && !it.name().equals("java.lang.Object")))) {
            return "<>";
        }
        if (!sameType(name, target.name())) {
            final var actual = Libraries.classNamed(file, options.classes(), name);
            if (actual == null) {
                return "<>";
            }
            final var $t1 = actual.name();
            final var $t2 = Nulls.map(Libraries.classNamed(file, options.classes(), target.name()), $n1 -> $n1.name());
            if (!Objects.equals($t1, $t2)) {
                return "<>";
            }
        }
        return "<" + String.join(", ", target.args().stream().map(Nulls.nonNull(it -> boxedType(it))).toList()) + ">";
    }
    /** The type parameters of a class of the build or the classpath; 0 for one this translator does not know. */
    private int typeParameterCount(String name) {
        final var decl = declaredType(name);
        if (decl != null) {
            return typeParamsOf(decl).size();
        }
        final var library = Libraries.classNamed(file, options.classes(), name);
        return (library == null ? Integer.valueOf(0) : library.shape().typeParameters().size());
    }
    /**
     * {@code is Some} on an {@code Option<String>}, where {@code data class Some<T>(...) : Option<T>} is declared in this
     * file or comes from the classpath: the type arguments of the test are the ones of the subject that
     * its supertype passes on. Without them Java would read the fields of the match as Objects.
     */
    private @Nullable List<String> argumentsOf(TypeRef tested, TypeRef subject) {
        final var decl = declaredType(tested.name());
        if (decl != null) {
            final var parent = Nulls.first(supertypesOf(decl).stream().filter(t -> sameType(t.name(), subject.name()) && t.args().size() == subject.args().size()).iterator());
            return (parent == null ? null : passedOn(typeParamsOf(decl).stream().map(Nulls.nonNull(p -> p.name())).toList(), Nulls.stream(parent.args()).map(Nulls.nonNull(a -> a.name())).toList(), subject));
        }
        final var library = Libraries.classNamed(file, options.classes(), tested.name());
        final var parentLibrary = Libraries.classNamed(file, options.classes(), subject.name());
        if (library == null || parentLibrary == null) {
            return null;
        }
        final var parent = Nulls.first(Nulls.stream(library.shape().supertypes()).filter(t -> t.name().equals(parentLibrary.name()) && t.arguments().size() == subject.args().size()).iterator());
        return (parent == null ? null : passedOn(library.shape().typeParameters(), parent.arguments(), subject));
    }
    /** The type arguments of the subject at the places where the supertype writes each type parameter, or null when one has no place. */
    private @Nullable List<String> passedOn(List<String> typeParams, List<String> written, TypeRef subject) {
        if (typeParams.isEmpty()) {
            return null;
        }
        final var arguments = new ArrayList<String>();
        for (final var param : typeParams) {
            @Nullable String found = null;
            var i = 0;
            while (i < written.size()) {
                if (written.get(i).equals(param)) {
                    found = boxedType(subject.args().get(i));
                }
                i += 1;
            }
            if (found == null) {
                return null;
            }
            arguments.add(found);
        }
        return arguments;
    }
    /** The names a condition narrows where it is true. */
    private Map<String, String> whenTrue(Expr condition) {
        if (condition instanceof Expr.Is condition$1) {
            return (condition$1.negated() ? oppositeResultCase(condition$1) : checkedName(condition$1));
        }
        if (condition instanceof Expr.Paren condition$2) {
            return whenTrue(condition$2.inner());
        }
        if (condition instanceof Expr.Unary condition$3 && condition$3.op().equals("!")) {
            return whenFalse(condition$3.operand());
        }
        if (condition instanceof Expr.Binary condition$4 && condition$4.op().equals("&&")) {
            return union(whenTrue(condition$4.left()), whenTrue(condition$4.right()));
        }
        return Map.of();
    }
    /** The names a condition narrows where it is false. */
    private Map<String, String> whenFalse(Expr condition) {
        if (condition instanceof Expr.Is condition$1) {
            return (condition$1.negated() ? checkedName(condition$1) : oppositeResultCase(condition$1));
        }
        if (condition instanceof Expr.Paren condition$2) {
            return whenFalse(condition$2.inner());
        }
        if (condition instanceof Expr.Unary condition$3 && condition$3.op().equals("!")) {
            return whenTrue(condition$3.operand());
        }
        if (condition instanceof Expr.Binary condition$4 && condition$4.op().equals("||")) {
            return union(whenFalse(condition$4.left()), whenFalse(condition$4.right()));
        }
        return Map.of();
    }
    /** The implicit Result case is read through the runtime helper, without an implementation-class cast. */
    private Map<String, String> oppositeResultCase(Expr.Is test) {
        return (resultAccessor(test.type()) == null ? Map.of() :
                otherCase(new Expr.Is(test.pos(), test.target(), test.type(), false)));
    }
    /** The name a type check narrows and the pattern variable that holds it, if it made one. */
    private Map<String, String> checkedName(Expr.Is check) {
        final var variable = patternVariables.get(check);
        final var target = check.target();
        if (variable != null && target instanceof Expr.Name target$1) {
            return Map.of(target$1.name(), variable);
        }
        return Map.of();
    }
    /** What the left side of {@code a && b} or {@code a || b} narrows in {@code b}. */
    private Map<String, String> rightNarrowing(Expr.Binary b) {
        if (b.op().equals("&&")) {
            return whenTrue(b.left());
        }
        if (b.op().equals("||")) {
            return whenFalse(b.left());
        }
        return Map.of();
    }
    /** The type `this` has in a branch of `this is T` or `when (this)`, or null. */
    private @Nullable TypeRef narrowedThis() {
        return narrowedTypes.get(Nulls.<String>or(smart.get("this"), () -> ""));
    }
    /** Whether the type that `this` is narrowed to has a field of that name, or, for arity from 0, a method that takes that many arguments. */
    private boolean narrowedThisHas(String name, int arity) {
        final var type = narrowedThis();
        final var decl = (type == null ? null : buildType(type.name()));
        if (decl == null) {
            return false;
        }
        if (arity >= 0) {
            return methodsOf(decl).stream().anyMatch(m -> m.name().equals(name) && Decl.takes(m, arity));
        }
        return fieldsOf(decl).stream().anyMatch(f -> f.equals(name));
    }
    private Map<String, TypeRef> memberTypesOf(Decl decl) {
        switch (decl) {
            case Decl.Interface decl$1 -> {
                return fieldTypes(decl$1.members());
            }
            case Decl.ClassDecl decl$2 -> {
                return TypeInference.propertyTypes(file, options.siblings(), decl$2, options.classes());
            }
            case Decl.DataClass decl$3 -> {
                return fieldTypes(decl$3.fields());
            }
            case Decl.EnumDecl decl$4 -> {
                return fieldTypes(decl$4.fields());
            }
            default -> {
                return Map.of();
            }
        }
    }
    private List<Decl.Function> methodsOf(Decl decl) {
        switch (decl) {
            case Decl.Interface decl$1 -> {
                return decl$1.methods();
            }
            case Decl.ClassDecl decl$2 -> {
                return decl$2.methods();
            }
            case Decl.DataClass decl$3 -> {
                return decl$3.methods();
            }
            case Decl.EnumDecl decl$4 -> {
                return decl$4.methods();
            }
            default -> {
                return List.of();
            }
        }
    }
    private List<String> fieldsOf(Decl decl) {
        final var names = new ArrayList<String>();
        switch (decl) {
            case Decl.Interface decl$1 -> {
                names.addAll(decl$1.members().stream().map(Nulls.nonNull(m -> m.name())).toList());
            }
            case Decl.ClassDecl decl$2 -> {
                names.addAll(decl$2.parameters().stream().map(Nulls.nonNull(p -> p.name())).toList());
                names.addAll(decl$2.properties().stream().map(Nulls.nonNull(p -> p.name())).toList());
            }
            case Decl.DataClass decl$3 -> {
                names.addAll(decl$3.fields().stream().map(Nulls.nonNull(f -> f.name())).toList());
            }
            case Decl.EnumDecl decl$4 -> {
                names.addAll(decl$4.fields().stream().map(Nulls.nonNull(f -> f.name())).toList());
            }
            default -> {
            }
        }
        return names;
    }
    private String narrowedValue(Map<String, String> names, Supplier<String> body) {
        final var outer = smart;
        smart = union(outer, names);
        final var result = body.get();
        smart = outer;
        return result;
    }
    private void narrowed(Map<String, String> names, Runnable body) {
        final var outer = smart;
        smart = union(outer, names);
        body.run();
        smart = outer;
    }
    private String genericNew(Expr.GenericNew g, String args) {
        final var typeArgs = (g.typeArgs().isEmpty() ? constructorArguments(g.type(), g) :
                "<" + String.join(", ", g.typeArgs().stream().map(Nulls.nonNull(it -> boxedType(it))).toList()) + ">");
        return "new " + g.type() + typeArgs + "(" + args + ")" + ((g.anonymous() ? " {}" : ""));
    }
    private String callCode(Expr.Call c, String args) {
        if (c.name().equals("println") && !functionInScope("println")) {
            return "System.out.println(" + args + ")";
        }
        if (c.name().equals("print") && !functionInScope("print")) {
            return "System.out.print(" + args + ")";
        }
        if (c.name().equals("readLine") && c.args().isEmpty() && !functionInScope("readLine")) {
            return "Console.readLine()";
        }
        if (c.name().equals("Ok") || c.name().equals("Err")) {
            return "new " + c.name() + constructorArguments(c.name(), c) + "(" + args + ")";
        }
        final var array = ARRAY_NAMES.get(c.name());
        if (array != null && c.args().size() == 1 && !declaredFunctions.contains(c.name())) {
            return "new " + array + "[" + args + "]";
        }
        if (c.name().equals("Character") && c.args().size() == 1 && !declaredFunctions.contains(c.name())) {
            return "Nulls.toChar(" + args + ")";
        }
        if (Character.isUpperCase(c.name().charAt(0)) && !declaredFunctions.contains(c.name()) && !callsMethod(c.name())) {
            return "new " + c.name() + diamond(c.name(), c) + "(" + args + ")";
        }
        if (callsHiddenFunction(c)) {
            return file.className() + "." + c.name() + "(" + args + ")";
        }
        return c.name() + "(" + args + ")";
    }
    /**
     * `println`, `print` and `readLine` are the builtins only where no method of the class, also one it inherits from
     * a Java class, and no function of the file has that name, since Java finds those first.
     */
    private boolean functionInScope(String name) {
        if (declaredFunctions.contains(name) || (currentMethods.stream().anyMatch(m -> m.name().equals(name)))) {
            return true;
        }
        final var owner = currentClass;
        return owner != null && (owner.supertypes().stream().anyMatch(t -> inheritsMethod(t, name)));
    }
    /**
     * Whether a call of a name that starts with a capital letter, `DERToJOSE(x)`, runs a method of the class, one it inherits
     * included, and creates no object: no type has that name.
     */
    private boolean callsMethod(String name) {
        if (declaredType(name) != null || Libraries.classNamed(file, options.classes(), name) != null) {
            return false;
        }
        return (currentMethods.stream().anyMatch(m -> m.name().equals(name))) || (overridden.methods().stream().anyMatch(m -> m.method().name().equals(name))) ||
                (currentSupertypes.stream().anyMatch(t -> inheritsMethod(t, name)));
    }
    private boolean inheritsMethod(TypeRef supertype, String name) {
        final var library = Libraries.classNamed(file, options.classes(), supertype.name());
        return library != null && !options.classes().signatures(library.name(), name).isEmpty();
    }
    /**
     * Java finds a method of the class by its name before it looks outside, so a function of the file
     * with the name of a method but other parameters is named with its class.
     */
    private boolean callsHiddenFunction(Expr.Call c) {
        final var owner = currentClass;
        if (currentMethods.isEmpty() || (owner != null && owner.name().equals(file.className()))) {
            return false;
        }
        final var arity = c.args().size();
        final var methods = currentMethods.stream().filter(m -> m.name().equals(c.name())).toList();
        final var method = methods.stream().anyMatch(m -> Decl.takes(m, arity));
        final var function = file.decls().stream().anyMatch(d -> d instanceof Decl.Function d$1 && d$1.name().equals(c.name()) && Decl.takes(d$1, arity));
        return !methods.isEmpty() && !method && function;
    }
    /** Each `?.` wraps the rest of the chain, so the first null skips everything after it. */
    private String chainCode(Chains.Chain chain, boolean inLambda) {
        passArraysToChain(chain);
        final var steps = chain.steps();
        final var base = chain.base();
        if (base instanceof Expr.Name base$1 && base$1.name().equals("this") && !steps.isEmpty() && steps.getFirst().args() == null && !steps.getFirst().safe() &&
                isLate(steps.getFirst().name())) {
            final var name = steps.getFirst().name();
            return chainFrom(lateRead(name, "this." + name), steps, 1, inLambda, startLine(base$1));
        }
        final var baseType = typeOf(base);
        final var c = currentClass;
        if (c != null && !inOpenClass && baseType != null && baseType.name().equals(c.name()) && !steps.isEmpty() &&
                steps.getFirst().args() == null &&
                !steps.getFirst().safe() &&
                isLate(steps.getFirst().name())) {
            final var name = steps.getFirst().name();
            return chainFrom(lateRead(name, exprIn(base, inLambda) + "." + name), steps, 1, inLambda, startLine(base));
        }
        final var created = constructorStep(chain);
        final var shared = sharedSupertype(chain);
        if (created < 0 && shared != null) {
            final var first = steps.getFirst();
            final var text = ".<" + shared + ">" + first.name() + "(" + argsCode(Nulls.<List<Expr>>or(first.args(), () -> List.of()), inLambda, first.line()) + ")";
            final var baseLine = startLine(chain.base());
            final var start = exprIn(chain.base(), inLambda) + ((first.line() > baseLine ? Emitter.continued(first.line(), text) : text));
            return chainFrom(start, steps, 1, inLambda, baseLine);
        }
        if (created < 0) {
            return chainFrom(heldQualifier(chain.base(), firstStep(chain), exprIn(chain.base(), inLambda)), steps, 0, inLambda, startLine(chain.base()));
        }
        final var path = new StringBuilder(exprIn(chain.base(), inLambda));
        var i = 0;
        while (i < created) {
            path.append(".").append(steps.get(i).name());
            i += 1;
        }
        final var step = steps.get(created);
        final var args = argsCode(Nulls.<List<Expr>>or(step.args(), () -> List.of()), inLambda, step.line());
        final var generic = diamond(path + "." + step.name(), null);
        final var prefix = "new " + path + "." + step.name() + generic + "(" + args + ")";
        return chainFrom(prefix, steps, created + 1, inLambda, startLine(chain.base()));
    }
    /**
     * {@code found.map({ Ok(it) }).orElse(Err(e))} stored as a {@code Result<T, E>}: Java gives {@code map} the type of the lambda's value,
     * {@code Ok<T, Object>}, which the {@code Err} does not fit, so {@code map} gets the written type as its type argument, as an {@code if} with
     * {@code Ok} and {@code Err} branches takes its type from where it goes.
     */
    private void typeResultMapping(Chains.Chain chain, TypeRef stored) {
        final var steps = chain.steps();
        if (steps.size() < 2 || !(steps.getLast().name().equals("orElse") || steps.getLast().name().equals("orElseGet"))) {
            return;
        }
        final var mapping = steps.get(steps.size() - 2);
        final var args = mapping.args();
        final var lambda = (args == null || args.size() != 1 || mapping.safe() ? null : withoutParens(args.getFirst()));
        final var value = (lambda instanceof Expr.Lambda lambda$1 ? lambdaExpression(lambda$1.body()) : null);
        if (mapping.typeArgs().isEmpty() && mapping.name().equals("map") && value != null && buildsResult(value)) {
            typedSteps.put(mapping, boxedType(stored));
        }
    }
    /** `Ok(x)`, `Err(e)`, or an `if` whose branches build them. */
    private boolean buildsResult(Expr e) {
        final var inner = withoutParens(e);
        return (inner instanceof Expr.Call inner$1 && inner$1.target() == null && (inner$1.name().equals("Ok") || inner$1.name().equals("Err"))) ||
                (inner instanceof Expr.Conditional inner$2 && buildsResult(inner$2.then()) && buildsResult(inner$2.otherwise()));
    }
    /** The step that creates an object of a class named by the base and the steps before it, or -1. */
    private int constructorStep(Chains.Chain chain) {
        if (!isStaticName(chain.base())) {
            return -1;
        }
        final var steps = chain.steps();
        var i = 0;
        while (i < steps.size() && steps.get(i).args() == null && !steps.get(i).safe()) {
            i += 1;
        }
        if (i < steps.size() && steps.get(i).args() != null && !steps.get(i).safe() && isTypeName(steps.get(i).name())) {
            return i;
        }
        return -1;
    }
    private String chainFrom(String prefix, List<Chains.Step> steps, int index, boolean inLambda, int baseLine) {
        if (index == steps.size()) {
            return prefix;
        }
        final var step = steps.get(index);
        if (step.safe()) {
            final var param = newNull();
            final var rest = chainFrom(param + stepOnLine(step, true, steps, index, baseLine), steps, index + 1, true, baseLine);
            return "Nulls.map(" + prefix + ", " + param + " -> " + rest + ")";
        }
        return chainFrom(prefix + stepOnLine(step, inLambda, steps, index, baseLine), steps, index + 1, inLambda, baseLine);
    }
    /** `.name(args)`, on a new Java line when the step starts a new .axl line. */
    private String stepOnLine(Chains.Step step, boolean inLambda, List<Chains.Step> steps, int index, int baseLine) {
        final var text = stepText(step, inLambda);
        final var previous = (index == 0 ? baseLine : steps.get(index - 1).line());
        return (step.line() > previous ? Emitter.continued(step.line(), text) : text);
    }
    private String stepText(Chains.Step step, boolean inLambda) {
        final var args = step.args();
        if (args == null) {
            return "." + step.name();
        }
        return "." + methodName(step) + "(" + argsCode(args, inLambda, step.line()) + ")";
    }
    private String methodName(Chains.Step step) {
        return methodName(step.name(), step.typeArgs(), typedSteps.get(step));
    }
    private String methodName(String name, List<TypeRef> arguments, @Nullable String inferred) {
        final var witness = (arguments.isEmpty() ? inferred : String.join(", ", arguments.stream().map(Nulls.nonNull(t -> boxedType(t))).toList()));
        return (witness == null ? name : "<" + witness + ">" + name);
    }
    private String argsCode(List<Expr> args, boolean inLambda, int line) {
        return argsCode(args, inLambda, line, Nulls.present(Nulls.<List<org.axl.compiler.ast.Expr.@Nullable Label>>or(Nulls.map(callsByArguments.get(args), $n1 -> $n1.labels()), () -> List.<Expr.@Nullable Label>of())).value());
    }
    private String argsCode(List<Expr> args, boolean inLambda, int line, List<Expr.@Nullable Label> labels) {
        final var codes = args.stream().map(Nulls.asGiven(a -> argument(a, inLambda))).toList();
        return joinedArgs(args, labelled(codes, labels), line);
    }
    /** Retain a label only if it depends on which overload javac selects. */
    private List<String> labelled(List<String> codes, List<Expr.@Nullable Label> labels) {
        if (analysis.overloadLabels().isEmpty() || labels.isEmpty()) {
            return codes;
        }
        final var result = new ArrayList<String>(codes);
        var i = 0;
        while (i < labels.size()) {
            final var label = labels.get(i);
            if (label != null && analysis.overloadLabels().contains(label)) {
                result.set(i, labelSites.mark(label) + result.get(i));
            }
            i += 1;
        }
        return result;
    }
    /** Where a `?.` argument, also on the left of `?:`, cannot be moved into a temporary, Nulls.typed gives it its type. */
    private String argument(Expr arg, boolean inLambda) {
        if (arg instanceof Expr.Paren arg$1) {
            return "(" + argument(arg$1.inner(), inLambda) + ")";
        }
        if (arg instanceof Expr.NotNull arg$2) {
            final var check = (withoutParens(arg$2.target()) instanceof Expr.Name ? "java.util.Objects.requireNonNull(" : "Nulls.sure(");
            return check + argument(arg$2.target(), inLambda) + ")";
        }
        if (arg instanceof Expr.Elvis arg$3 && hasSafeElvis(arg$3) && fallbackGivesValue(arg$3.right())) {
            return "Nulls.present(" + exprIn(arg$3, inLambda) + ").value()";
        }
        if (arg instanceof Expr.Conditional arg$4) {
            final var callback = conditionalCallbackType(arg$4);
            if (callback != null) {
                return "Nulls.<" + javaType(callback) + ">box(" + exprIn(arg$4, inLambda) + ")";
            }
        }
        if (arg instanceof Expr.Conditional arg$5 && branchBecomesCall(arg$5)) {
            return typedConditional(arg$5, exprIn(arg$5, inLambda));
        }
        if (Chains.hasSafeStep(arg) || hasSafeElvis(arg)) {
            return "Nulls.typed(" + exprIn(arg, inLambda) + ").value()";
        }
        return exprIn(arg, inLambda);
    }
    /** A single local declaration whose parameter types we can name in the generated Java. */
    private Decl.@Nullable Function localCallee(Expr.Call call) {
        if (!currentSupertypes.isEmpty() ||
                (file.decls().stream().anyMatch(decl -> isTypeDecl(decl) && java.util.Objects.equals(decl.name(), file.className()))) ||
                (file.imports().stream().anyMatch(item -> item.kind() == Import.Kind.FN && java.util.Objects.equals(item.simpleName(), call.name())))) {
            return null;
        }
        final var owner = (call.target() == null ? null : Expr.pathName(call.target()));
        final var functions = functionsCalled(owner, call.name(), call.args().size(), currentMethods);
        if (functions == null || functions.size() != 1) {
            return null;
        }
        final var function = functions.getFirst();
        if (function.vararg() || (!file.decls().contains(function) && !currentMethods.contains(function))) {
            return null;
        }
        return function;
    }
    /** Do not retarget Java wildcard calls or unresolved overloads using the other branch's type. */
    private void recordCallbackTargets(Expr.Call call, List<Expr> args) {
        for (final var arg : args) {
            callbackTargets.remove(withoutParens(arg));
        }
        if (call.labels().stream().anyMatch(label -> label != null)) {
            return;
        }
        final var function = localCallee(call);
        if (function == null) {
            return;
        }
        var index = 0;
        while (index < args.size() && index < function.params().size()) {
            final var formal = function.params().get(index).type();
            if (formal != null && !hasWildcard(formal) &&
                    (function.typeParams().stream().noneMatch(p -> p.name().equals(formal.name()))) &&
                    (currentTypeParams.stream().noneMatch(p -> p.name().equals(formal.name())))) {
                final var library = Libraries.classNamed(file, options.classes(), formal.name());
                if (library != null && formal.args().size() == library.shape().typeParameters().size() &&
                        options.classes().functionalInterface(library.name())) {
                    callbackTargets.put(withoutParens(args.get(index)), library.name());
                }
            }
            index += 1;
        }
    }
    /** Preserve the written contract of stored SAM values while javac targets a conditional lambda. */
    private @Nullable TypeRef conditionalCallbackType(Expr.Conditional value) {
        final var target = callbackTargets.get(value);
        if (target == null) {
            return null;
        }
        final var left = withoutParens(value.then());
        final var right = withoutParens(value.otherwise());
        final var a = writtenLocalType(left);
        final var b = writtenLocalType(right);
        final var known = (a != null && b != null ?
                Nulls.box((javaType(a).equals(javaType(b)) ? a : null)) :
                Nulls.box((left instanceof Expr.Lambda left$1 ? b : Nulls.box((right instanceof Expr.Lambda right$2 ? a : null)))));
        if (known == null || known.nullable() || hasWildcard(known) || methodTypeParams.contains(known.name()) ||
                (currentTypeParams.stream().anyMatch(p -> p.name().equals(known.name()))) ||
                Implementations.typeNamed(file, options.siblings(), known.name()) != null) {
            return null;
        }
        final var library = Libraries.classNamed(file, options.classes(), known.name());
        return (library != null && java.util.Objects.equals(library.name(), target) && library.shape().supertypes().isEmpty() &&
                known.args().size() == library.shape().typeParameters().size() &&
                options.classes().functionalInterface(library.name()) ?
                known : null);
    }
    private @Nullable TypeRef writtenLocalType(Expr value) {
        return (value instanceof Expr.Name value$1 && !elementTypes.containsKey(value$1.name()) ? writtenLocalTypes.get(value$1.name()) : null);
    }
    private boolean hasWildcard(TypeRef type) {
        return type.name().equals(TypeRef.ANY) || (type.args().stream().anyMatch(arg -> hasWildcard(arg)));
    }
    private String lambdaCode(Expr.Lambda l) {
        lambdaDepth += 1;
        final var names = (analysis.implicitIt().contains(l) ? List.of("it") : l.params().stream().map(Nulls.nonNull(p -> p.name())).toList());
        final var hidden = Nulls.stream(names).filter(n -> memberTypes.containsKey(n) && !localTypes.containsKey(n)).toList();
        for (final var name : hidden) {
            localTypes.put(name, null);
        }
        final var code = withJavaTypes(l, () -> withTypedParams(l.params(), () -> lambdaCodeIn(l)));
        for (final var name : hidden) {
            localTypes.remove(name);
        }
        lambdaDepth -= 1;
        return code;
    }
    /** Runs emit with the types that a Java method gives the parameters of a lambda known. */
    private String withJavaTypes(Expr.Lambda l, Supplier<String> emit) {
        final var types = Nulls.or(javaLambdaTypes.get(l), () -> analysis.lambdaTypes().get(l));
        if (types == null) {
            return emit.get();
        }
        final var names = (analysis.implicitIt().contains(l) ? List.of("it") : l.params().stream().map(Nulls.nonNull(p -> p.name())).toList());
        return (names.size() == types.size() ? withJavaType(names, types, 0, emit) : emit.get());
    }
    private String withJavaType(List<String> names, List<@Nullable TypeRef> types, int index, Supplier<String> emit) {
        if (index == names.size()) {
            return emit.get();
        }
        return withElement(names.get(index), types.get(index), () -> withJavaType(names, types, index + 1, emit));
    }
    /**
     * The lambdas without written parameter types in the calls of a chain get the types of the parameters of the functional
     * interface that the Java method expects, with the type arguments of the receiver: `users.stream().anyMatch({ u -> ... })`
     * takes a `User`. The receiver is a value whose type the code tells, and the methods are those of that name and number
     * of arguments that take a functional interface of that many parameters there; when they disagree, or the type argument
     * is not known, the parameter stays untyped. The types are nullable: Java does not say whether a value is null.
     */
    private void typeJavaLambdas(Expr e) {
        if (e instanceof Expr.Call e$1) {
            final var target = e$1.target();
            if (target != null) {
                if (e$1.typeArgs().isEmpty()) {
                    typeCallLambdas(e$1.name(), e$1.args(), target);
                }
                typeJavaLambdas(target);
            }
        } else if (e instanceof Expr.Member e$2) {
            typeJavaLambdas(e$2.target());
        }
    }
    /** {@code TreeMap<String, Int>({ a, b -> ... })}: the type arguments are written. */
    private void typeConstructorLambdas(Expr.GenericNew g) {
        if (!g.typeArgs().isEmpty()) {
            typeLambdasOf("<init>", g.args(), new TypeRef(g.pos(), g.type(), g.typeArgs(), false, List.of()));
        }
    }
    private void typeCallLambdas(String name, List<Expr> args, Expr target) {
        if (isStaticName(target) || !(args.stream().anyMatch(a -> isUntypedLambda(withoutParens(a))))) {
            return;
        }
        final var receiver = receiverType(target);
        if (receiver != null) {
            typeLambdasOf(name, args, receiver);
        }
    }
    private boolean isUntypedLambda(Expr a) {
        return a instanceof Expr.Lambda a$1 && !javaLambdaTypes.containsKey(a$1) &&
                (analysis.implicitIt().contains(a$1) || (a$1.params().stream().anyMatch(p -> p.type() == null)));
    }
    private void typeLambdasOf(String name, List<Expr> args, TypeRef receiver) {
        if (receiver.args().isEmpty() || buildType(receiver.name()) != null) {
            return;
        }
        final var library = Libraries.classNamed(file, options.classes(), receiver.name());
        if (library == null) {
            return;
        }
        var index = 0;
        while (index < args.size()) {
            final var lambda = withoutParens(args.get(index));
            if (lambda instanceof Expr.Lambda lambda$1 && isUntypedLambda(lambda$1)) {
                final var count = (analysis.implicitIt().contains(lambda$1) ? 1 : lambda$1.params().size());
                final var functions = options.classes().lambdaParameters(library.name(), name, args.size(), index, count);
                if (!functions.isEmpty()) {
                    javaLambdaTypes.put(lambda$1, parameterTypes(lambda$1, functions, receiver, count));
                }
            }
            index += 1;
        }
    }
    /** The type of each parameter that every method agrees on, in the receiver's type arguments; null for one that is written. */
    private List<@Nullable TypeRef> parameterTypes(Expr.Lambda lambda, List<List<TypeTerm>> functions, TypeRef receiver, int count) {
        final var result = new ArrayList<@Nullable TypeRef>();
        var i = 0;
        while (i < count) {
            final var written = !analysis.implicitIt().contains(lambda) && lambda.params().get(i).type() != null;
            @Nullable TypeRef agreed = null;
            var first = true;
            for (final var function : functions) {
                final var type = (written ? null : termType(function.get(i), receiver));
                if (first) {
                    agreed = type;
                } else if (agreed != null && (type == null || !sameRef(agreed, type))) {
                    agreed = null;
                }
                first = false;
            }
            result.add(agreed);
            i += 1;
        }
        return result;
    }
    /** The type that a parameter of the function has, nullable; a type parameter of the class is a type argument of the receiver. */
    private @Nullable TypeRef termType(TypeTerm term, TypeRef receiver) {
        final var type = termArgument(term, receiver);
        return (type == null || type.name().equals(TypeRef.ANY) ? null : new TypeRef(type.pos(), type.name(), type.args(), true, type.annotations()));
    }
    private @Nullable TypeRef termArgument(TypeTerm term, TypeRef receiver) {
        if (term.parameter() >= 0) {
            return (term.parameter() < receiver.args().size() ? receiver.args().get(term.parameter()) : null);
        }
        final var any = new TypeRef(receiver.pos(), TypeRef.ANY, List.of(), false, List.of());
        if (term.isUnknown()) {
            return any;
        }
        final var args = new ArrayList<TypeRef>();
        for (final var argument : term.arguments()) {
            args.add(Nulls.<TypeRef>or(termArgument(argument, receiver), () -> any));
        }
        return new TypeRef(receiver.pos(), term.name(), args, false, List.of());
    }
    private boolean sameRef(TypeRef a, TypeRef b) {
        if (!a.name().equals(b.name()) || a.nullable() != b.nullable() || a.args().size() != b.args().size()) {
            return false;
        }
        var i = 0;
        while (i < a.args().size()) {
            if (!sameRef(a.args().get(i), b.args().get(i))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    /** Runs emit with the written types of a lambda's parameters known. */
    private String withTypedParams(List<Expr.Param> params, Supplier<String> emit) {
        if (params.isEmpty()) {
            return emit.get();
        }
        final var rest = params.subList(1, params.size());
        return withElement(params.getFirst().name(), params.getFirst().type(), () -> withTypedParams(rest, emit));
    }
    /** The body of a lambda that becomes a Java lambda with an expression body. */
    private @Nullable Expr javaExpression(Expr.Lambda l) {
        final var single = lambdaExpression(l.body());
        if (analysis.tryLambdas().contains(l)) {
            return null;
        }
        return (single != null && !Checker.isAttemptStatement(single, valueStage) && !Checker.isWhenStatement(single, valueStage) &&
                !safeCallWithoutResult(single) ?
                single : null);
    }
    private String lambdaCodeIn(Expr.Lambda l) {
        final var params = lambdaParams(l);
        final var checked = lambdaChecks(l);
        final var body = l.body();
        final var outerCopies = copies;
        copies = Map.of();
        final var single = javaExpression(l);
        if (single != null) {
            final var bodyLine = startLine(single);
            final var unchecked = smart;
            final var reads = new HashMap<String, String>();
            for (final var name : checked) {
                reads.put(name, paramCheck(name));
            }
            smart = union(smart, reads);
            final var code = expr(single);
            smart = unchecked;
            copies = outerCopies;
            return (bodyLine > l.pos().line() ? params + " ->" + Emitter.continued(bodyLine, code) : params + " -> " + code);
        }
        final var outer = em;
        final var outerReturnType = returnType;
        final var outerSmart = smart;
        returnType = null;
        em = new Emitter();
        em.indent();
        emitParamChecks(l.pos().line(), checked);
        final var tails = (Checker.isIfValue(body, valueStage) ? Whens.ifValues(body.getFirst()) : null);
        if (tails != null) {
            for (final var tail : tails) {
                ifTails.put(tail, WhenForm.RESULT);
            }
        }
        final var lifting = lambdaExpression(body);
        if (lifting != null && analysis.tryLambdas().contains(l) && !(lifting instanceof Expr.Try lifting$1)) {
            emitStatements(List.of(new Return(lifting.pos(), lifting)));
        } else {
            emitStatements(body);
        }
        final var block = em.embedded();
        em = outer;
        smart = outerSmart;
        copies = outerCopies;
        returnType = outerReturnType;
        return params + " -> {" + block + Emitter.continuation(l.end().line(), "}");
    }
    /**
     * `{ i -> progress?.step(i) }` for a method `step` without a result: `Nulls.map` needs a value, so the body is
     * written as the statement, which only a lambda that returns nothing can be.
     */
    private boolean safeCallWithoutResult(Expr e) {
        final var call = withoutParens(e);
        if (!(call instanceof Expr.Call call$1) || !Chains.hasSafeStep(call$1)) {
            return false;
        }
        final var target = call$1.target();
        final var type = (target == null ? null : typeOf(target));
        if (type == null) {
            return false;
        }
        final var arity = call$1.args().size();
        final var decl = declaredType(type.name());
        if (decl != null) {
            final List<Decl.Function> methods = switch (decl) {
                case Decl.Interface decl$2 -> decl$2.methods();
                case Decl.ClassDecl decl$3 -> decl$3.methods();
                case Decl.DataClass decl$4 -> decl$4.methods();
                case Decl.EnumDecl decl$5 -> decl$5.methods();
                case null, default -> List.of();
            };
            final var named = methods.stream().filter(m -> m.name().equals(call$1.name()) && Decl.takes(m, arity)).toList();
            return !named.isEmpty() && (named.stream().allMatch(m -> m.returnType() == null));
        }
        final var library = Libraries.classNamed(file, options.classes(), type.name());
        if (library == null) {
            return false;
        }
        final var signatures = Nulls.stream(options.classes().signatures(library.name(), call$1.name())).filter(s -> s.parameters().size() == arity).toList();
        return !signatures.isEmpty() && (Nulls.stream(signatures).allMatch(s -> s.returnsVoid()));
    }
    private String lambdaParams(Expr.Lambda l) {
        if (analysis.implicitIt().contains(l)) {
            return "it";
        }
        final var params = l.params();
        if (params.size() == 1 && params.getFirst().type() == null) {
            return params.getFirst().name();
        }
        final var plain = params.stream().allMatch(p -> isPlainParam(p));
        final var names = (plain ? params.stream().map(Nulls.nonNull(p -> p.name())).toList() : params.stream().map(Nulls.nonNull(p -> typedParam(p))).toList());
        return "(" + String.join(", ", names) + ")";
    }
    /**
     * The parameters of a lambda written with a type without `?`, which Java code may still call it with null: they are
     * checked as those of a public function. Not those of a lambda whose parameters are all numbers, characters or
     * booleans, which Java gets without their types and unboxes.
     */
    private List<String> lambdaChecks(Expr.Lambda l) {
        if (!options.paramChecks() || analysis.implicitIt().contains(l) || (l.params().stream().allMatch(p -> isPlainParam(p)))) {
            return List.of();
        }
        final var variables = new HashSet<String>(nullableVariables);
        variables.addAll(functionVariables);
        return l.params().stream().filter(p -> isCheckedParam(p, variables)).map(Nulls.nonNull(p -> p.name())).toList();
    }
    private boolean isCheckedParam(Expr.Param p, Set<String> variables) {
        final var type = p.type();
        return type != null && isChecked(type, true, variables);
    }
    private boolean isPlainParam(Expr.Param p) {
        final var type = p.type();
        return type == null || javaType(type).equals(primitive(type));
    }
    private String typedParam(Expr.Param p) {
        final var type = p.type();
        if (type == null) {
            return p.name();
        }
        return boxedType(type) + " " + p.name();
    }
    /**
     * Emits the statements a `try` or `mapResult` needs and returns what is left of the expression.
     * Operands to the left of a lifted part are evaluated into temporaries first, so the order of
     * evaluation stays left to right.
     */
    private Lifted lifted(int line, Expr e) {
        if (!Lifts.needed(e)) {
            return new Lifted(expr(e), isPure(e));
        }
        recordCalls(e, true);
        switch (e) {
            case Expr.Try e$1 -> {
                return new Lifted(unwrapTry(line, e$1), true);
            }
            case Expr.When e$2 -> {
                return liftedWhen(line, e$2);
            }
            case Expr.Binary e$3 -> {
                return liftedBinary(line, e$3);
            }
            case Expr.Elvis e$4 -> {
                return liftedElvis(line, e$4);
            }
            case Expr.Unary e$5 -> {
                return new Lifted(unary(e$5.op(), lifted(line, e$5.operand()).code()), false);
            }
            case Expr.Paren e$6 -> {
                return liftedParen(line, e$6);
            }
            case Expr.Call e$7 -> {
                return liftedCall(line, e$7);
            }
            case Expr.Member e$8 -> {
                return chainLifted(line, deconstructed(flattened(e$8)));
            }
            case Expr.GenericNew e$9 -> {
                return new Lifted(genericNew(e$9, codes(operands(line, e$9.args()), e$9.labels())), false);
            }
            case Expr.MethodRef e$10 -> {
                return new Lifted(heldQualifier(e$10.target(), e$10.name(), lifted(line, e$10.target()).code()) + "::" + e$10.name(), false);
            }
            case Expr.ClassLiteral e$11 -> {
                return new Lifted(classLiteral(e$11), false);
            }
            case Expr.NotNull e$12 -> {
                return new Lifted("java.util.Objects.requireNonNull(" + lifted(line, e$12.target()).code() + ")", false);
            }
            case Expr.Pipe e$13 -> {
                return pipeLifted(line, e$13, false);
            }
            case Expr.Conditional e$14 -> {
                final var thrown = Lifts.thrownBranch(e$14);
                return (thrown != null ? liftedThrowing(line, e$14, thrown) :
                        new Lifted(conditional(withNullTests(lifted(line, e$14.condition()).code(), e$14.condition()), e$14, false), false));
            }
            case Expr.Is e$15 -> {
                return new Lifted(liftedTypeCheck(line, e$15), false);
            }
            default -> {
                throw new IllegalStateException("nothing to lift in " + e);
            }
        }
    }
    /**
     * `val n = if (s.isEmpty()) throw Bad() else s.length()`: the test and its `throw` come first as an `if` statement, as
     * Java writes them, and the other branch is the value, where the names stay narrowed as after the test.
     */
    private Lifted liftedThrowing(int line, Expr.Conditional c, Expr.Throw thrown) {
        final var thenThrows = withoutParens(c.then()) instanceof Expr.Throw;
        final var condition = lifted(line, c.condition()).code();
        em.line(line, "if (" + ((thenThrows ? condition : negated(condition))) + ") {");
        emitThrown(thrown, (thenThrows ? whenTrue(c.condition()) : otherwiseOf(c.condition())));
        em.line(line, "}");
        final var value = (thenThrows ? c.otherwise() : c.then());
        final var narrowing = (thenThrows ? otherwiseOf(c.condition()) : whenTrue(c.condition()));
        return new Lifted(narrowedValue(narrowing, () -> lifted(Math.max(line, startLine(value)), value).code()), false);
    }
    private void emitThrown(Expr.Throw thrown, Map<String, String> narrowing) {
        final var at = thrown.pos().line();
        em.indent();
        narrowed(narrowing, () -> em.line(at, "throw " + lifted(at, thrown.value()).code() + ";"));
        em.dedent();
    }
    /** The names a condition narrows where it is false, as in the `else` of an `if`. */
    private Map<String, String> otherwiseOf(Expr condition) {
        final var negated = whenFalse(condition);
        return (negated.isEmpty() ? otherCase(condition) : negated);
    }
    private Lifted liftedWhen(int line, Expr.When w) {
        final var temp = newTemp();
        emitWhen(line, w, "final var " + temp + " = ", WhenForm.VALUE);
        return new Lifted(temp, true);
    }
    private Lifted liftedBinary(int line, Expr.Binary b) {
        if (shortCircuitWithLift(b) != null) {
            return shortCircuit(line, b);
        }
        if (comparesValues(b)) {
            final var widenedBoth = widenedOperands(b);
            keepWidened(b, widenedBoth);
            final var ops = operands(line, widenedBoth);
            return new Lifted(valueEquality(b, ops.get(0).code(), ops.get(1).code()), false);
        }
        final var ops = operands(line, List.of(b.left(), b.right()));
        final var left = compared(b, b.left(), b.right(), ops.get(0).code());
        return new Lifted(comparison(b, left, compared(b, b.right(), b.left(), ops.get(1).code())), false);
    }
    private Lifted liftedElvis(int line, Expr.Elvis el) {
        final var target = (el.equals(storedValue) ? storedType : null);
        if (Lifts.needed(el.right())) {
            return elvisChain(line, el, null);
        }
        if (Lifts.numberAfterSafeCall(el) && !Lifts.needed(el.left())) {
            final var temp = newTemp();
            em.line(line, "final var " + temp + " = " + expr(el.left()) + ";");
            return new Lifted(elvisCode(el, temp, target), false);
        }
        return new Lifted(elvisCode(el, lifted(line, el.left()).code(), target), false);
    }
    private Lifted liftedParen(int line, Expr.Paren p) {
        final var inner = lifted(line, p.inner());
        final var code = (becomesCall(p.inner()) ? inner.code() : "(" + inner.code() + ")");
        return new Lifted(code, inner.pure());
    }
    private Lifted liftedCall(int line, Expr.Call c) {
        if (c.target() == null) {
            passArraysToConstructor(c);
            return new Lifted(callCode(c, codes(operands(line, c.args()), c.labels())), false);
        }
        typeJavaLambdas(c);
        return chainLifted(line, deconstructed(flattened(c)));
    }
    /** A `var` local, which no call can change, unlike a property of a class. */
    private boolean isLocal(Expr target) {
        return target instanceof Expr.Name target$1 && analysis.mutableRefs().contains(target$1);
    }
    /** A `val`, parameter or `val` property, or `this`: a `var` may change between a type test and a use. */
    private boolean neverChanges(Expr.Name name) {
        return name.name().equals("this") || (analysis.stableNames().contains(name) && !analysis.mutableRefs().contains(name));
    }
    /** Java evaluates the object of `a.f = v` before `v`, so before a `try` in `v`. */
    private String assignTarget(int line, Expr target, boolean valueLifts) {
        final var late = lateProperty(target);
        if (late != null) {
            return (target instanceof Expr.Member target$1 ? "this." + late : late);
        }
        if (!(target instanceof Expr.Member target$2) || (!valueLifts && !Lifts.needed(target$2))) {
            assignedMember = (target instanceof Expr.Member target$3 ? target$3 : null);
            final var code = expr(target);
            assignedMember = null;
            return code;
        }
        final var receiver = lifted(line, target$2.target());
        var code = receiver.code();
        if (valueLifts && !receiver.pure()) {
            code = newTemp();
            em.line(line, "final var " + code + " = " + receiver.code() + ";");
        }
        return code + "." + target$2.name();
    }
    /** Keep the original call even for an intermediate step of a chain with a lifted argument. */
    private void recordCalls(Expr e, boolean lifted) {
        @Nullable Expr current = e;
        while (current != null) {
            final var step = current;
            if (step instanceof Expr.Member step$1) {
                current = step$1.target();
            } else if (step instanceof Expr.Call step$2) {
                if ((lifted && step$2.args().size() >= 2 && !step$2.spread()) ||
                        (!analysis.overloadLabels().isEmpty() && (step$2.labels().stream().anyMatch(label -> label != null)))) {
                    callsByArguments.put(step$2.args(), step$2);
                }
                current = step$2.target();
            } else {
                return;
            }
        }
    }
    /**
     * Only look up a receiver's type for a factory before an actual lift. A temporary for
     * List.copyOf(xs) must keep the parameter's {@code List<Object>} when xs is a list of strings.
     */
    private @Nullable String factoryTarget(Expr.Call call, int index) {
        final var arg = withoutParens(call.args().get(index));
        if (arg instanceof Expr.MethodRef arg$1 || !takesTypeFromTarget(arg)) {
            return null;
        }
        final var receiver = call.target();
        if (receiver == null || (isStaticName(receiver) && java.util.Objects.equals(Expr.pathName(receiver), file.className()))) {
            final var function = localCallee(call);
            if (function == null || !function.typeParams().isEmpty()) {
                return null;
            }
            final var formal = function.params().get(index).type();
            if (formal == null) {
                return null;
            }
            final var type = factoryParameter(formal, file.decls().contains(function));
            return (type == null ? null : javaType(type));
        }
        final var owner = (receiver instanceof Expr.Name receiver$2 && isStaticName(receiver$2) ? receiver$2.name() : Nulls.map(comparedType(receiver), $n1 -> $n1.name()));
        if (owner == null || typeVariableNamed(owner) || buildType(owner) != null) {
            return null;
        }
        final var library = Libraries.classNamed(file, options.classes(), owner);
        return (library == null ? null : options.classes().parameterType(library.name(), call.name(), call.args().size(), index));
    }
    /** A caller's type variable can hide a class named in a top-level declaration. */
    private @Nullable TypeRef factoryParameter(TypeRef type, boolean topLevel) {
        if (methodTypeParams.isEmpty() && currentTypeParams.isEmpty()) {
            return type;
        }
        var name = type.name();
        final var written = BOXED_NAMES.getOrDefault(name, name);
        if (typeVariableNamed(written)) {
            if (!topLevel || buildType(written) != null) {
                return null;
            }
            final var library = Libraries.classNamed(file, options.classes(), written);
            if (library == null) {
                return null;
            }
            name = library.name();
        }
        final var args = new ArrayList<TypeRef>();
        for (final var arg : type.args()) {
            final var part = factoryParameter(arg, topLevel);
            if (part == null) {
                return null;
            }
            args.add(part);
        }
        return new TypeRef(type.pos(), name, args, type.nullable(), type.annotations());
    }
    private boolean typeVariableNamed(String name) {
        return methodTypeParams.contains(name) || (currentTypeParams.stream().anyMatch(p -> p.name().equals(name)));
    }
    /** Operands in evaluation order; those left of the last lifted one are kept in temporaries. */
    private List<Lifted> operands(int line, List<Expr> exprs) {
        var last = -1;
        var i = 0;
        while (i < exprs.size()) {
            if (Lifts.hoisted(exprs.get(i))) {
                last = i;
            }
            i += 1;
        }
        final var call = (last > 0 ? callsByArguments.get(exprs) : null);
        final var result = new ArrayList<Lifted>();
        var k = 0;
        while (k < exprs.size()) {
            final var e = exprs.get(k);
            final var at = Math.max(line, startLine(e));
            final var target = (call != null && !call.spread() && k < last ? factoryTarget(call, k) : null);
            var operand = (k < last && target == null && takesTypeFromTarget(e) ? withArgumentsFirst(at, e) : lifted(at, e));
            final var spread = analysis.spreads().get(e);
            if (spread != null && Lifts.needed(e)) {
                operand = new Lifted(spreadCode(spread, operand.code()), operand.pure());
            }
            if ((k < last && !operand.pure()) || Chains.hasSafeStep(e)) {
                final var temp = newTemp();
                em.line(at, "final " + Nulls.or(target, () -> "var") + " " + temp + " = " + operand.code() + ";");
                operand = new Lifted(temp, true);
            } else {
                final var conditional = withoutParens(e);
                if (conditional instanceof Expr.Conditional conditional$1 && branchBecomesCall(conditional$1)) {
                    operand = new Lifted(typedConditional(conditional$1, operand.code()), operand.pure());
                }
            }
            result.add(operand);
            k += 1;
        }
        return result;
    }
    /**
     * {@code Ok(x)}, {@code ArrayList<>()} and {@code List.of(...)} get their type arguments from where they are passed;
     * in an untyped temporary they could get {@code Object}.
     */
    private boolean takesTypeFromTarget(Expr e) {
        if (e instanceof Expr.Call e$1) {
            if (!e$1.typeArgs().isEmpty()) {
                return false;
            }
            final var target = e$1.target();
            if (target == null) {
                return e$1.name().equals("Ok") || e$1.name().equals("Err");
            }
            return target instanceof Expr.Name target$2 && analysis.staticNames().contains(target$2) && TARGET_TYPED_FACTORIES.contains(e$1.name());
        }
        if (e instanceof Expr.GenericNew e$3) {
            return e$3.typeArgs().isEmpty();
        }
        return e instanceof Expr.MethodRef e$4;
    }
    /** Evaluates the arguments into temporaries and keeps the call itself inline, where Java infers its type. */
    private Lifted withArgumentsFirst(int line, Expr e) {
        if (e instanceof Expr.MethodRef e$1) {
            return methodRefFirst(line, e$1);
        }
        final var codes = new ArrayList<String>();
        for (final var arg : argumentsOf(e)) {
            var operand = (takesTypeFromTarget(arg) ? withArgumentsFirst(line, arg) : lifted(line, arg));
            if (!operand.pure()) {
                final var temp = newTemp();
                em.line(line, "final var " + temp + " = " + operand.code() + ";");
                operand = new Lifted(temp, true);
            }
            codes.add(operand.code());
        }
        final var labels = (e instanceof Expr.Call e$2 ? e$2.labels() : (e instanceof Expr.GenericNew e$3 ? e$3.labels() : List.<Expr.@Nullable Label>of()));
        return new Lifted(inlineCall(e, String.join(", ", labelled(codes, labels))), true);
    }
    private Lifted methodRefFirst(int line, Expr.MethodRef r) {
        final var target = lifted(line, r.target());
        if (target.pure() || isPath(r.target())) {
            return new Lifted(heldQualifier(r.target(), r.name(), target.code()) + "::" + r.name(), true);
        }
        final var temp = newTemp();
        em.line(line, "final var " + temp + " = " + target.code() + ";");
        return new Lifted(temp + "::" + r.name(), true);
    }
    private String inlineCall(Expr e, String argsText) {
        if (e instanceof Expr.Call e$1) {
            final var target = e$1.target();
            if (target == null) {
                return callCode(e$1, argsText);
            }
            return heldQualifier(target, e$1.name(), expr(target)) + "." + methodName(e$1.name(), e$1.typeArgs(), null) + "(" + argsText + ")";
        }
        if (e instanceof Expr.GenericNew e$2) {
            return genericNew(e$2, argsText);
        }
        throw new IllegalStateException();
    }
    private String codes(List<Lifted> list, List<Expr.@Nullable Label> labels) {
        final var texts = list.stream().map(Nulls.asGiven(l -> l.code())).toList();
        return String.join(", ", labelled(texts, labels));
    }
    /** `Int.class` is `Integer.class`: the primitive classes are never what a Java API wants. */
    private String classLiteral(Expr.ClassLiteral e) {
        final var name = Nulls.or(Expr.pathName(e.target()), () -> "Object");
        return boxedType(new TypeRef(e.pos(), name, List.of(), false, List.of())) + ".class";
    }
    /** Values that no call can change: literals, lambdas and the file's own names. */
    private boolean isPure(Expr e) {
        switch (e) {
            case Expr.Literal e$1 -> {
                return true;
            }
            case Expr.Name e$2 -> {
                return analysis.stableNames().contains(e$2) || analysis.staticNames().contains(e$2);
            }
            case Expr.Lambda e$3 -> {
                return true;
            }
            case Expr.MethodRef e$4 -> {
                return isPure(e$4.target()) || isPath(e$4.target());
            }
            case Expr.ClassLiteral e$5 -> {
                return true;
            }
            case Expr.Paren e$6 -> {
                return isPure(e$6.inner());
            }
            case Expr.Call e$7 -> {
                return isPureResult(e$7);
            }
            default -> {
                return false;
            }
        }
    }
    private boolean isPureResult(Expr.Call c) {
        if (c.target() == null && (c.name().equals("Ok") || c.name().equals("Err"))) {
            return c.args().stream().allMatch(a -> isPure(a));
        }
        return false;
    }
    /** A class, or a static field reached through classes and packages, such as `System.out`. */
    private boolean isPath(Expr e) {
        switch (e) {
            case Expr.Name e$1 -> {
                return !e$1.name().equals("this") && analysis.staticNames().contains(e$1);
            }
            case Expr.Member e$2 -> {
                return !e$2.safe() && isPath(e$2.target());
            }
            default -> {
                return false;
            }
        }
    }
    /** {@code a && try b} evaluates {@code b} and its {@code try} only when {@code a} holds. */
    private Lifted shortCircuit(int line, Expr.Binary b) {
        final var left = lifted(line, b.left()).code();
        final var temp = newTemp();
        final var and = b.op().equals("&&");
        em.line(line, "boolean " + temp + " = " + ((and ? "false" : "true")) + ";");
        em.line(line, "if (" + ((and ? left : negated(left))) + ") {");
        em.indent();
        em.line(line, temp + " = " + narrowedValue(rightNarrowing(b), () -> lifted(line, b.right()).code()) + ";");
        em.dedent();
        em.line(line, "}");
        return new Lifted(temp, true);
    }
    /** `a ?: try b` evaluates `b` and its `try` only when `a` is null. */
    private Lifted elvisChain(int line, Expr.Elvis elvis, @Nullable String stored) {
        final var left = lifted(line, elvis.left()).code();
        final var right = elvis.right();
        if (stored == null && right instanceof Expr.Try right$1 && !Lifts.needed(right$1.inner())) {
            return elvisTry(line, left, right$1);
        }
        final var temp = newTemp();
        em.line(line, ((stored == null ? "var" : stored)) + " " + temp + " = " + left + ";");
        em.line(line, "if (java.util.Objects.isNull(" + temp + ")) {");
        em.indent();
        final var value = lifted(line, right).code();
        if (stored == null) {
            final var fallback = newTemp();
            em.line(line, "final var " + fallback + " = " + value + ";");
            em.line(line, temp + " = " + fallback + ";");
        } else {
            em.line(line, temp + " = " + value + ";");
        }
        em.dedent();
        em.line(line, "}");
        return new Lifted(temp, true);
    }
    private Lifted elvisTry(int line, String left, Expr.Try t) {
        final var value = newTemp();
        em.line(line, "final var " + value + " = " + left + ";");
        final var result = newTemp();
        em.line(line, "final var " + result + " = java.util.Objects.isNull(" + value + ") ? " + expr(t.inner()) + " : null;");
        em.line(line, "if (" + result + " != null && " + result + ".isErr()) return Attempts.propagate(" + result + ");");
        return new Lifted("(java.util.Objects.nonNull(" + value + ") ? " + value +
                " : Attempts." +
                nullableWitness(typeOf(t)) +
                "unwrap(java.util.Objects.requireNonNull(" +
                result +
                ")))",
                false);
    }
    /** The receiver and the arguments before the first `?.` are evaluated eagerly; the rest only for non-null. */
    private Lifted chainLifted(int line, Chains.Chain chain) {
        final var first = indexOfFirstSafe(chain.steps());
        final var prefix = liftedPrefix(line, chain, first);
        return new Lifted(chainFrom(prefix, chain.steps(), first, false, startLine(chain.base())), false);
    }
    /** The chain up to its first `?.`, with the statements its `try`s need. */
    private String liftedPrefix(int line, Chains.Chain chain, int firstSafe) {
        passArraysToChain(chain);
        final var steps = chain.steps();
        final var created = constructorStep(chain);
        final var base = lifted(line, chain.base());
        var current = heldQualifier(chain.base(), firstStep(chain), base.code());
        var fixed = base.pure();
        var typeOrPackage = isStaticName(chain.base());
        var segment = (typeOrPackage ? baseName(chain) : "");
        var i = 0;
        while (i < firstSafe) {
            final var step = steps.get(i);
            final var stepArgs = step.args();
            if (stepArgs == null) {
                typeOrPackage = typeOrPackage && (Character.isLowerCase(segment.charAt(0)) || isTypeName(step.name()));
                fixed = typeOrPackage;
                segment = step.name();
                current += "." + step.name();
            } else {
                final var hoisted = stepArgs.stream().anyMatch(a -> Lifts.hoisted(a));
                if (hoisted && !fixed) {
                    final var temp = newTemp();
                    em.line(line, "final var " + temp + " = " + current + ";");
                    current = temp;
                }
                final var labels = Nulls.<List<org.axl.compiler.ast.Expr.@Nullable Label>>or(Nulls.map(callsByArguments.get(stepArgs), $n1 -> $n1.labels()), () -> List.<Expr.@Nullable Label>of());
                final var argsText = (hoisted ? codes(operands(line, stepArgs), labels) : plainArgs(stepArgs, labels));
                if (i == created) {
                    final var path = current + "." + step.name();
                    current = "new " + path + diamond(path, null) + "(" + argsText + ")";
                } else {
                    current += "." + methodName(step) + "(" + argsText + ")";
                }
                fixed = false;
                typeOrPackage = false;
            }
            i += 1;
        }
        return current;
    }
    private String plainArgs(List<Expr> args, List<Expr.@Nullable Label> labels) {
        final var texts = args.stream().map(Nulls.asGiven(a -> expr(a))).toList();
        return String.join(", ", labelled(texts, labels));
    }
    private boolean isStaticName(Expr e) {
        return e instanceof Expr.Name e$1 && !e$1.name().equals("this") && analysis.staticNames().contains(e$1);
    }
    /** `xs |> ... |> mapResult { f(it) } |> ...`: a loop that returns the first `Err` from the function. */
    private Lifted pipeLifted(int line, Expr.Pipe pipe, boolean discard) {
        final var stages = pipe.stages();
        var mapResult = 0;
        while (mapResult < stages.size() && !stages.get(mapResult).name().equals("mapResult")) {
            mapResult += 1;
        }
        final var eager = new ArrayList<Expr>();
        eager.add(pipe.source());
        var i = 0;
        while (i < mapResult) {
            eager.addAll(stages.get(i).args());
            i += 1;
        }
        final var ops = operands(line, eager);
        final var argCodes = new IdentityHashMap<Expr, String>();
        var j = 1;
        while (j < eager.size()) {
            argCodes.put(eager.get(j), ops.get(j).code());
            j += 1;
        }
        final Function<Expr, String> argOf = a -> argCodes.getOrDefault(a, "");
        if (mapResult == stages.size()) {
            return new Lifted(pipeCode(ops.getFirst().code(), pipe.source(), stages, argOf, null, false, false), false);
        }
        final var sourceType = typeOf(pipe.source());
        final var prefix = stages.subList(0, mapResult);
        final var direct = prefix.isEmpty() && sourceType != null && !isStream(sourceType);
        final var items = (direct ? parenthesized(ops.getFirst().code(), pipe.source()) :
                "Nulls.once(" + streamCode(ops.getFirst().code(), pipe.source(), prefix, argOf, null, false, false) + ")");
        final var before = (prefix.isEmpty() ? sourceType : pipeType(new Pipe(pipe.pos(), pipe.source(), prefix)));
        final var rest = stages.subList(mapResult + 1, stages.size());
        final var list = mapResultLoop(line, stages.get(mapResult), items, elementTypeOf(before), rest.isEmpty() && !discard);
        if (rest.isEmpty()) {
            return new Lifted(list, true);
        }
        return pipeLifted(line, new Pipe(pipe.pos(), new Name(pipe.pos(), list), rest), discard);
    }
    /** The loop of one `mapResult` stage over items of the element type, when known; returns the name of the list it fills. */
    private String mapResultLoop(int line, Expr.Stage stage, String items, @Nullable TypeRef item, boolean readOnly) {
        final var lambda = stageLambda(stage);
        final var param = (lambda.params().isEmpty() ? "it" : lambda.params().getFirst().name());
        final var body = firstExpression(lambda.body());
        final var list = newList();
        final var element = boxedType(mapResultType(stage));
        em.line(line, "final java.util.List<" + element + "> " + list + " = new java.util.ArrayList<>();");
        em.line(line, "for (final var " + param + " : " + items + ") {");
        em.indent();
        final var temp = newTemp();
        final var bodyLine = lambda.pos().line();
        final var inner = withoutParens(body);
        final var typeCode = (inner instanceof Expr.Conditional inner$1 || inner instanceof Expr.When inner$2 ? stageResultType(element) : "var");
        em.line(bodyLine, "final " + typeCode + " " + temp + " = " + withElement(param, item, () -> expr(body)) + ";");
        if (!isOkCall(body)) {
            em.line(bodyLine, "if (" + temp + ".isErr()) return Attempts.propagate(" + temp + ");");
        }
        em.line(bodyLine, list + ".add(Attempts.<" + element + ">mappedValue(" + temp + "));");
        em.dedent();
        em.line(line, "}");
        if (readOnly) {
            final var view = newList();
            em.line(line, "final java.util.List<" + element + "> " + view + " = java.util.Collections.unmodifiableList(" + list + ");");
            return view;
        }
        return list;
    }
    private Expr.Lambda stageLambda(Expr.Stage stage) {
        final var lambda = stage.lambda();
        if (lambda == null) {
            throw new IllegalStateException("mapResult without a lambda");
        }
        return lambda;
    }
    /** `if (c) Ok(x) else Err(e)` gets no type of its own in Java; the function's error type gives it one. */
    private String stageResultType(String element) {
        final var result = resultTypeRef;
        if (result == null || !isResultType(result) || result.args().size() != 2) {
            return "var";
        }
        return "Result<" + element + ", " + boxedType(result.args().get(1)) + ">";
    }
    private TypeRef mapResultType(Expr.Stage stage) {
        final var type = analysis.mapResultTypes().get(stage);
        if (type == null) {
            throw new IllegalStateException("mapResult without an element type");
        }
        return type;
    }
    /** A complete pipe collects its values into a list unless its last stage already consumes the stream. */
    private String pipeCode(String source, Expr sourceExpr, List<Expr.Stage> stages, Function<Expr, String> arg, @Nullable TypeRef target,
            boolean whole, boolean local) {
        final var code = streamCode(source, sourceExpr, stages, arg, target, whole, local);
        return (Checker.TERMINAL_STAGES.contains(stages.getLast().name()) ? code : code + ".toList()");
    }
    /**
     * The Java stream operations of a complete pipe or of the stages before a mapResult.
     * target: the written type the pipe's list goes to, whose element type a narrowing `filter` keeps and,
     * when the pipe is the whole value stored (whole), a `map` gives.
     */
    private String streamCode(String source, Expr sourceExpr, List<Expr.Stage> stages, Function<Expr, String> arg, @Nullable TypeRef target,
            boolean whole, boolean local) {
        final var sourceType = typeOf(sourceExpr);
        final var sb = (sourceType == null ? new StringBuilder("Nulls.stream(").append(source).append(")") :
                new StringBuilder(parenthesized(source, sourceExpr)));
        if (sourceType != null && !isStream(sourceType)) {
            sb.append(".stream()");
        }
        var previousLine = startLine(sourceExpr);
        var index = 0;
        var element = elementTypeOf(sourceType);
        @Nullable TypeRef mapped = null;
        @Nullable String primitiveMapping = null;
        var read = element;
        for (final var stage : stages) {
            final var stageBody = stage.lambda();
            final var outerStage = valueStage;
            valueStage = !stage.name().equals("forEach") && !stage.name().equals("peek");
            final var lambdaText = (stageBody == null ? "" : withElements(stageParams(stage, stageBody), read, () -> lambdaCode(stageBody)));
            final var single = (stageBody == null ? null : javaExpression(stageBody));
            final var expressionBody = single != null;
            valueStage = outerStage;
            if (stage.pos().line() > previousLine) {
                sb.append(Emitter.continued(stage.pos().line(), ""));
                previousLine = stage.pos().line();
            }
            final var next = (index + 1 < stages.size() ? stages.get(index + 1) : null);
            final var later = stages.subList(index + 1, stages.size());
            final var mapsLater = later.stream().anyMatch(s -> MAPPING_STAGES.contains(s.name()));
            final var readLater = later.stream().anyMatch(s -> !ORDER_STAGES.contains(s.name()));
            final var written = (mapsLater || (stage.name().equals("map") && (readLater || !whole)) ? null : elementTypeOf(target));
            final var $c1 = mapped;
            final var shown = (stage.name().equals("sum") ? Nulls.<@Nullable TypeRef>or(element, () -> $c1) : element);
            final var $c2 = read;
            final var mapType = (stage.name().equals("map") ? Nulls.<@Nullable TypeRef>or(analysis.mapResultTypes().get(stage), () -> mappedType(stage, single, $c2)) : null);
            final var primitiveMap = (!expressionBody || mapType == null || mapType.nullable() ||
                    !primitiveMapTail(later, mapType) ?
                    null :
                    PRIMITIVE_MAPS.get(mapType.name()));
            if (stage.name().equals("sum") && primitiveMapping != null) {
                if (java.util.Objects.equals(primitiveMapping, "mapToDouble")) {
                    sb.insert(0, "Nulls.sum(").append(")");
                } else {
                    sb.append(".sum()");
                }
            } else if (primitiveMap != null) {
                sb.append('.').append((java.util.Objects.equals(primitiveMapping, primitiveMap) ? "map" : primitiveMap)).append('(').append(lambdaText).append(')');
            } else {
                appendStage(sb, stage, lambdaText, arg, mapWrapper(stage, next, later, expressionBody, target, whole, local), shown, written);
            }
            primitiveMapping = primitiveMap;
            if (MAPPING_STAGES.contains(stage.name())) {
                element = analysis.mapResultTypes().get(stage);
                mapped = Nulls.or(element, () -> mapType);
                read = mapped;
            } else {
                final var $c3 = read;
                read = Nulls.or(keptElement(stage, element, written), () -> $c3);
            }
            index += 1;
        }
        return sb.toString();
    }
    /** Whether later stages can read primitive numbers without changing object operations on their parameters. */
    private boolean primitiveMapTail(List<Expr.Stage> stages, TypeRef input) {
        var read = input;
        for (final var stage : stages) {
            if (stage.name().equals("sum")) {
                return true;
            }
            final var lambda = stage.lambda();
            final var body = (lambda == null ? null : lambdaExpression(lambda.body()));
            if (!stage.name().equals("map") || lambda == null || body == null ||
                    (Nulls.stream(lambda.params()).anyMatch(it -> it.type() != null)) ||
                    !primitiveArithmetic(body)) {
                return false;
            }
            final var $c1 = read;
            final var mapped = Nulls.or(analysis.mapResultTypes().get(stage), () -> mappedType(stage, body, $c1));
            if (mapped == null || mapped.nullable() || !PRIMITIVE_MAPS.containsKey(mapped.name())) {
                return false;
            }
            read = mapped;
        }
        return false;
    }
    private boolean primitiveArithmetic(Expr expr) {
        final var pending = new ArrayList<Expr>();
        pending.add(expr);
        while (!pending.isEmpty()) {
            final var value = withoutParens(pending.removeLast());
            switch (value) {
                case Expr.Name value$1 -> {
                }
                case Expr.Literal value$2 -> {
                }
                case Expr.Unary value$3 -> {
                    if (!value$3.op().equals("+") && !value$3.op().equals("-")) {
                        return false;
                    }
                    pending.add(value$3.operand());
                }
                case Expr.Binary value$4 -> {
                    if (!PIPE_ARITHMETIC.contains(value$4.op())) {
                        return false;
                    }
                    pending.add(value$4.left());
                    pending.add(value$4.right());
                }
                default -> {
                    return false;
                }
            }
        }
        return true;
    }
    /**
     * What a `map` stage wraps its lambda in. `Nulls.nonNull` makes NullAway reject a lambda that may give null,
     * where the elements go into a list written without `?` or to a place the javac plugin does not follow them
     * to, such as a field or `Ok(...)`. `Nulls.nullable` lets it give null, where the next stage drops the nulls or
     * the list is written with `?`. `Nulls.asGiven` lets it give null where the stages after it or a local without
     * a written type take the elements, and the javac plugin follows the nulls of its lambda to where they are used;
     * it does so for a lambda with an expression body only.
     */
    private String mapWrapper(Expr.Stage stage, Expr.@Nullable Stage next, List<Expr.Stage> later, boolean expressionBody, @Nullable TypeRef target,
            boolean whole, boolean local) {
        if (!stage.name().equals("map")) {
            return "";
        }
        final var inList = later.stream().noneMatch(s -> MAPPING_STAGES.contains(s.name()) || Checker.TERMINAL_STAGES.contains(s.name()));
        final var targetElement = (whole && inList ? elementTypeOf(target) : null);
        if ((next != null && next.name().equals("filter") && dropsNulls(next)) || (targetElement != null && targetElement.nullable())) {
            return "Nulls.nullable(";
        }
        return (expressionBody && (!inList || local) ? "Nulls.asGiven(" : "Nulls.nonNull(");
    }
    private void appendStage(StringBuilder sb, Expr.Stage stage, String lambdaText, Function<Expr, String> arg,
            String wrap, @Nullable TypeRef element, @Nullable TypeRef targetElement) {
        final var name = stage.name();
        switch (name) {
            case "limit", "skip" -> {
                sb.append('.').append(name).append('(').append(arg.apply(stage.args().getFirst())).append(')');
            }
            case "distinct" -> {
                sb.append(".distinct()");
            }
            case "count" -> {
                sb.append(".count()");
            }
            case "first" -> {
                sb.insert(0, "Nulls.first(").append(".iterator())");
            }
            case "flatMap" -> {
                sb.append(".flatMap(Nulls.flat(").append(lambdaText).append("))");
            }
            case "toSet" -> {
                sb.insert(0, "new java.util.LinkedHashSet<>(").append(".toList())");
            }
            case "groupBy" -> {
                sb.insert(0, "Nulls.groupBy(").append(", ").append(lambdaText).append(")");
            }
            case "join" -> {
                sb.append(".map(Object::toString).collect(java.util.stream.Collectors.joining(")
                        .append((stage.args().isEmpty() ? "" : arg.apply(stage.args().getFirst()))).append("))");
            }
            case "sum" -> {
                final var primitiveSum = (element == null || element.nullable() ? null : PRIMITIVE_SUMS.get(element.name()));
                if (element != null && !element.nullable() && element.name().equals("Double")) {
                    sb.insert(0, "Nulls.sum(").append(".mapToDouble(Double::doubleValue))");
                } else if (primitiveSum != null) {
                    sb.append(primitiveSum);
                } else {
                    sb.insert(0, "Nulls.sum(new Nulls.Ordered<>(").append(").reduce(Nulls::plus), 0)");
                }
            }
            case "map" -> {
                final var given = analysis.mapResultTypes().get(stage);
                final var written = (targetElement == null || targetElement.nullable() || targetElement.name().equals(TypeRef.ANY) ? null :
                        Nulls.box((given != null || declaredType(targetElement.name()) instanceof Decl.Interface ? targetElement : null)));
                final var mapped = Nulls.or(written, () -> given);
                final var nullable = targetElement != null && targetElement.nullable();
                final var result = (mapped == null ? null : new TypeRef(mapped.pos(), mapped.name(), mapped.args(), mapped.nullable() || nullable, mapped.annotations()));
                final var witness = (result == null ? "" : "<" + boxedType(result) + ">");
                sb.append(".").append(witness).append("map(").append(wrap).append(lambdaText).append("))");
            }
            case "sorted" -> {
                final var order = (!lambdaText.isEmpty() ? lambdaText :
                        (!stage.args().isEmpty() ? arg.apply(stage.args().getFirst()) : "java.util.Comparator.naturalOrder()"));
                sb.append(".sorted(").append(order).append(')');
            }
            case "filter" -> {
                sb.append(".filter(").append(lambdaText).append(')');
                if (dropsNulls(stage)) {
                    sb.insert(0, "Nulls.nonNulls(").append(')');
                }
                final var kept = keptType(stage, element, targetElement);
                if (kept != null && kept.contains("<")) {
                    final var variable = newTemp();
                    sb.append(".map(").append(variable).append(" -> (").append(kept).append(") ").append(variable).append(")");
                } else if (kept != null) {
                    sb.append(".<").append(kept).append(">map(").append(kept).append(".class::cast)");
                }
            }
            default -> {
                sb.append('.').append(name).append('(').append(lambdaText).append(')');
            }
        }
    }
    /** The type that the lambda of a `map` stage gives, when its body is one expression of a type the code tells; `read` is the type of `it`. */
    private @Nullable TypeRef mappedType(Expr.Stage stage, @Nullable Expr body, @Nullable TypeRef read) {
        final var lambda = stage.lambda();
        final List<String> names = (lambda == null ? List.of() : stageParams(stage, lambda));
        if (!stage.name().equals("map") || body == null || names.size() != 1) {
            return null;
        }
        final var written = (lambda == null || lambda.params().isEmpty() ? null : lambda.params().getFirst().type());
        final var input = Nulls.or(written, () -> read);
        if (input == null) {
            return null;
        }
        final var name = names.getFirst();
        final var hadLocal = localTypes.containsKey(name);
        final var outer = localTypes.put(name, input);
        final var type = receiverType(body);
        if (hadLocal) {
            localTypes.put(name, outer);
        } else {
            localTypes.remove(name);
        }
        return type;
    }
    /** `Files.lines(p) |> filter { ... }` goes on with the stream itself. */
    private boolean isStream(@Nullable TypeRef type) {
        return type != null && STREAMS.contains(type.name());
    }
    /** The element type of a {@code List<T>} or another collection with one type argument. */
    private @Nullable TypeRef elementTypeOf(@Nullable TypeRef type) {
        return (type == null || type.nullable() || type.args().size() != 1 || MAP_TYPES.contains(type.name()) ? null : type.args().getFirst());
    }
    /**
     * {@code filter { it is Circle }} keeps only circles, so the elements become {@code Circle}s, which the next
     * stages and the list that is built can use as such. {@code Ok}, {@code Err} and a generic data class take
     * the type arguments the elements give, {@code Ok<Integer, String>} for a {@code List<Result<Int, String>>}.
     */
    private @Nullable String keptType(Expr.Stage stage, @Nullable TypeRef element, @Nullable TypeRef targetElement) {
        final var lambda = stage.lambda();
        if (lambda == null || lambda.params().size() > 1 || (lambda.params().isEmpty() && !analysis.implicitIt().contains(lambda))) {
            return null;
        }
        final var param = (lambda.params().isEmpty() ? "it" : lambda.params().getFirst().name());
        final var body = lambdaExpression(lambda.body());
        if (!(body instanceof Expr.Is body$1) || body$1.negated() || !isName(body$1.target(), param)) {
            return null;
        }
        final var tested = body$1.type();
        final var name = tested.name();
        if (targetElement != null && !plainName(targetElement.name()).equals(plainName(name))) {
            return null;
        }
        final var hasArguments = name.equals("Ok") || name.equals("Err") || name.equals("axl.lang.Ok") || name.equals("axl.lang.Err");
        if (hasArguments) {
            return (element != null && isResultType(element) && element.args().size() == 2 ? testedType(tested, element) : null);
        }
        return testedType(tested, element);
    }
    /** The type the elements have after `filter { it is Circle }`, where Java casts them to it. */
    private @Nullable TypeRef keptElement(Expr.Stage stage, @Nullable TypeRef element, @Nullable TypeRef targetElement) {
        final var lambda = stage.lambda();
        if (!stage.name().equals("filter") || lambda == null || keptType(stage, element, targetElement) == null) {
            return null;
        }
        final var body = lambdaExpression(lambda.body());
        return (body instanceof Expr.Is body$1 ? body$1.type() : null);
    }
    /** `filter { it != null }`: Nulls.nonNulls tells NullAway too that the elements are not null. */
    private boolean dropsNulls(Expr.Stage stage) {
        final var lambda = stage.lambda();
        if (lambda == null || lambda.params().size() > 1 || (lambda.params().isEmpty() && !analysis.implicitIt().contains(lambda))) {
            return false;
        }
        final var param = (lambda.params().isEmpty() ? "it" : lambda.params().getFirst().name());
        final var body = lambdaExpression(lambda.body());
        if (!(body instanceof Expr.Binary body$1) || !body$1.op().equals("!=")) {
            return false;
        }
        return (isName(body$1.left(), param) && isNullLiteral(body$1.right())) || (isNullLiteral(body$1.left()) && isName(body$1.right(), param));
    }
    /** Arguments separated by commas; one that starts a new .axl line starts a new Java line. */
    private String joinedArgs(List<Expr> args, List<String> codes, int line) {
        final var sb = new StringBuilder();
        var previous = line;
        var i = 0;
        while (i < codes.size()) {
            final var argLine = startLine(args.get(i));
            if (argLine > previous) {
                sb.append((i > 0 ? "," : "")).append(Emitter.continued(argLine, codes.get(i)));
            } else {
                sb.append((i > 0 ? ", " : "")).append(codes.get(i));
            }
            previous = argLine;
            i += 1;
        }
        return sb.toString();
    }
    /** The .axl line an expression starts on; a chain starts with its base. */
    private int startLine(Expr e) {
        final var known = startLines.get(e);
        if (known != null) {
            return known;
        }
        final var line = firstLine(e);
        startLines.put(e, line);
        return line;
    }
    private int firstLine(Expr e) {
        switch (e) {
            case Expr.Member e$1 -> {
                return startLine(e$1.target());
            }
            case Expr.Call e$2 -> {
                return callStartLine(e$2);
            }
            case Expr.Binary e$3 -> {
                return startLine(e$3.left());
            }
            case Expr.Elvis e$4 -> {
                return startLine(e$4.left());
            }
            case Expr.Pipe e$5 -> {
                return startLine(e$5.source());
            }
            case Expr.MethodRef e$6 -> {
                return startLine(e$6.target());
            }
            case Expr.NotNull e$7 -> {
                return startLine(e$7.target());
            }
            default -> {
                return e.pos().line();
            }
        }
    }
    private int callStartLine(Expr.Call c) {
        final var target = c.target();
        if (target != null) {
            return startLine(target);
        }
        return c.pos().line();
    }
    /** A call in the compact constructor, or the initializer of a shared check for nested contents. */
    @SuppressWarnings("EffectivelyPrivate") private record FieldCheck(String code, boolean nested) {}
    private static final Map<String, String> PRIMITIVE_NAMES = Map.of("Int", "int", "Long", "long", "Boolean", "boolean",
            "Double", "double", "Float", "float");
    private static final String LATE_INIT = "NullAway.Init";
    private static final Map<String, String> BOXED_NAMES = Map.of("Int", "Integer", "Long", "Long", "Boolean", "Boolean",
            "Double", "Double", "Float", "Float");
    private static final Map<String, String> PRIMITIVE_SUMS = Map.of(
            "Int", ".mapToInt(Integer::intValue).sum()", "Integer", ".mapToInt(Integer::intValue).sum()",
            "Long", ".mapToLong(Long::longValue).sum()");
    private static final Map<String, String> PRIMITIVE_MAPS = Map.of(
            "Int", "mapToInt", "Integer", "mapToInt", "Long", "mapToLong", "Double", "mapToDouble");
    private static final Set<String> PIPE_ARITHMETIC = Set.of("+", "-", "*", "/", "%");
    /** What follows the file's name in the package-private class beside an interface that holds the private types of its file. */
    public static final String PRIVATE_TYPES = Implementations.PRIVATE_TYPES;
    private static final Map<String, String> ARRAY_NAMES = Map.of("ByteArray", "byte", "CharArray", "char");
    private static final Set<String> PRIMITIVE_TYPES = Set.of("int", "long", "short", "byte", "char", "float", "double");
    private static final Set<String> COLLECTION_TYPES = Set.of("List", "Set", "Collection", "SortedSet", "NavigableSet");
    private static final Set<String> INJECTING_ANNOTATIONS = Set.of("org.springframework.beans.factory.annotation.Autowired",
            "org.springframework.beans.factory.annotation.Value", "io.micronaut.context.annotation.Value",
            "io.micronaut.context.annotation.Property");
    private static final Set<String> ORDER_STAGES = Set.of("distinct", "limit", "skip");
    private static final Set<String> FALLBACKS = Set.of("requireNonNullElse", "requireNonNullElseGet", "firstNonNull",
            "nullToEmpty", "defaultIfNull", "defaultString");
    private static final Set<String> MAPPING_STAGES = Set.of("map", "mapResult", "flatMap");
    private static final Set<String> NUMBERS = Set.of("Int", "Long", "Double", "Float", "Short", "Byte", "Integer", "Character");
    private static final Map<String, String> NARROW_NUMBERS = Map.of("Short", "short", "Byte", "byte", "Character", "char");
    private static final List<String> WIDENING = List.of("Int", "Long", "Float", "Double");
    private static final Set<String> FLOATING = Set.of("Float", "Double");
    private static final Map<String, String> RESULT_TYPES = Map.of("int", "Int", "long", "Long", "float", "Float", "double", "Double",
            "boolean", "Boolean", "char", "Character", "short", "Short", "byte", "Byte");
    private static final Set<String> TARGET_TYPED_FACTORIES = Set.of("of", "copyOf", "ofEntries", "entry", "empty",
            "emptyList", "emptySet", "emptyMap", "naturalOrder", "reverseOrder", "nullsFirst", "nullsLast", "identity");
    private static final Set<String> UNCHECKED_ROOTS = Set.of("java.lang.RuntimeException", "java.lang.Error");
    private static final Set<String> CATCH_ALL = Set.of("java.lang.Exception", "java.lang.Throwable");
    /**
     * Where a `when` stands: what its branches do with their value. An EXPRESSION is a value inside an expression that
     * cannot be split into statements, such as a lambda of one expression: a switch expression without statements before it.
     */
    public enum WhenForm { STATEMENT, RESULT, VALUE, EXPRESSION }
    /** Code of an expression whose `try`s and `mapResult`s were moved into statements before it. */
    public record Lifted(String code, boolean pure) {
        /** Creates the record, checking the values of its fields. */
        public Lifted {
            Nulls.param(code, "code");
        }
        /**
         * Returns a copy with {@code code} set to the given value.
         *
         * @param code the new value
         * @return the copy
         */
        public Lifted withCode(String code) {
            return new Lifted(code, pure);
        }
        /**
         * Returns a copy with {@code pure} set to the given value.
         *
         * @param pure the new value
         * @return the copy
         */
        public Lifted withPure(boolean pure) {
            return new Lifted(code, pure);
        }
    }
    public static GeneratedUnit generate(String sourcePath, SourceFile file, Analysis analysis, Options options,
            Map<String, String> valueTypes, Map<String, TypeRef> propertyTypes) {
        Nulls.param(sourcePath, "sourcePath");
        Nulls.param(file, "file");
        Nulls.param(analysis, "analysis");
        Nulls.param(options, "options");
        Nulls.param(valueTypes, "valueTypes");
        Nulls.param(propertyTypes, "propertyTypes");
        closedParams.set(closedTypeParams(file, options.siblings()));
        final var generator = new Generator(file, analysis, options, valueTypes, propertyTypes, Set.of());
        generator.emitFile();
        return generator.labelSites.finish(new GeneratedUnit(sourcePath, Nulls.<String>or(file.packageName(), () -> ""), file.className(), generator.em.text(),
                lineMap(sourcePath, generator.em), generator.accessorReads, generator.referred, generator.keptComparisons));
    }
    /**
     * Java source in which the values in `probed` are `var` locals of the method
     * JavaTypes.PROBE_METHOD, so that a compiler can tell their types; its line map tells
     * where the compiler's errors are.
     */
    public static GeneratedUnit probe(SourceFile file, Analysis analysis, Options options, Map<String, String> valueTypes,
            Set<String> probed) {
        Nulls.param(file, "file");
        Nulls.param(analysis, "analysis");
        Nulls.param(options, "options");
        Nulls.param(valueTypes, "valueTypes");
        Nulls.param(probed, "probed");
        closedParams.set(closedTypeParams(file, options.siblings()));
        final var generator = new Generator(file, analysis, options, valueTypes, Map.of(), probed);
        generator.emitFile();
        final var name = file.className() + ".axl";
        return generator.labelSites.finish(new GeneratedUnit(name, Nulls.<String>or(file.packageName(), () -> ""), file.className(), generator.em.text(),
                lineMap(name, generator.em)));
    }
    private static LineMap lineMap(String sourcePath, Emitter em) {
        return new LineMap(sourcePath, em.lineNumbers().stream().mapToInt(Integer::intValue).toArray());
    }
    /** The Java form of a written type. */
    public static String javaType(TypeRef type) {
        Nulls.param(type, "type");
        return typeText(type, false);
    }
    /** Primitive names become wrappers inside generics and when nullable. */
    private static String boxedType(TypeRef type) {
        return typeText(type, true);
    }
    /**
     * For each type of the build with type parameters, whether each has a bound that is not null: {@code Box<*>} of
     * {@code class Box<T : Object>} stays Java's {@code Box<?>}, since {@code ? extends @Nullable Object} is no argument for it.
     * Per thread, set while a file is translated.
     */
    private static final ThreadLocal<Map<String, List<Boolean>>> closedParams = new ThreadLocal<Map<String, List<Boolean>>>();
    private static Map<String, List<Boolean>> closedTypeParams(SourceFile file, List<SourceFile> siblings) {
        final var result = new HashMap<String, List<Boolean>>();
        final var files = new ArrayList<SourceFile>(siblings);
        files.add(file);
        for (final var f : files) {
            for (final var decl : f.decls()) {
                final List<Decl.TypeParam> params = (isTypeDecl(decl) ? typeParamsOf(decl) : List.of());
                if (!params.isEmpty()) {
                    result.put(decl.name(), params.stream().map(Nulls.nonNull(p -> isClosed(p.bound()))).toList());
                }
            }
        }
        return result;
    }
    private static boolean isClosed(@Nullable TypeRef bound) {
        return bound != null && !bound.nullable();
    }
    /** `*` is any type argument, nullable ones too, as Java's `?` is not where the code is null-marked. */
    private static String typeText(TypeRef type, boolean generic) {
        if (type.name().equals(TypeRef.ANY)) {
            return "? extends @Nullable Object";
        }
        final var array = ARRAY_NAMES.get(type.name());
        if (array != null) {
            return (type.nullable() ? array + " @Nullable []" : array + "[]");
        }
        final var primitive = PRIMITIVE_NAMES.get(type.name());
        var name = type.name();
        if (primitive != null) {
            name = (generic || type.nullable() ? BOXED_NAMES.getOrDefault(type.name(), primitive) : primitive);
        }
        if (!type.args().isEmpty()) {
            final var closed = Nulls.<Map<String, List<Boolean>>>or(closedParams.get(), () -> Map.of()).get(plainName(type.name()));
            final var args = new ArrayList<String>();
            for (final var t : type.args()) {
                final var stays = closed != null && args.size() < closed.size() && closed.get(args.size());
                args.add((t.name().equals(TypeRef.ANY) && stays ? "?" : typeText(t, true)));
            }
            name += "<" + String.join(", ", args) + ">";
        }
        final var prefix = annotations(type.annotations()) + ((type.nullable() ? "@Nullable " : ""));
        if (prefix.isEmpty()) {
            return name;
        }
        final var dot = type.name().lastIndexOf(".");
        return (dot < 0 ? prefix + name : name.substring(0, dot + 1) + prefix + name.substring(dot + 1));
    }
    /** The type as a temporary that may hold null before it gets its value. */
    private static String nullableType(TypeRef type) {
        return boxedType(new TypeRef(type.pos(), type.name(), type.args(), true, type.annotations()));
    }
    private static @Nullable String primitive(TypeRef type) {
        final var name = PRIMITIVE_NAMES.get(type.name());
        if (name == null || type.nullable()) {
            return null;
        }
        return name;
    }
    private static Set<String> declaredFunctionNames(SourceFile file) {
        final var names = new LinkedHashSet<String>();
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Function decl$1) {
                names.add(decl$1.name());
            }
        }
        for (final var imp : file.imports()) {
            if (imp.kind() == Import.Kind.FN) {
                names.add(imp.simpleName());
            }
        }
        return names;
    }
    private static Expr propertyInit(Decl.Property p) {
        final var init = p.init();
        if (init == null) {
            throw new IllegalStateException("property " + p.name() + " has no initializer");
        }
        return init;
    }
    private static TypeRef memberType(Expr.Param member) {
        final var type = member.type();
        if (type == null) {
            throw new IllegalStateException("member " + member.name() + " has no type");
        }
        return type;
    }
    private static TypeRef conditionType(Expr.Cond condition) {
        final var type = condition.type();
        if (type == null) {
            throw new IllegalStateException("condition without a type");
        }
        return type;
    }
    private static Expr.Literal constantOf(Expr.Cond condition) {
        final var constant = condition.constant();
        if (constant == null) {
            throw new IllegalStateException("condition without a constant");
        }
        return constant;
    }
    /** The condition under which a statement {@code c && f()}, {@code c || f()} or {@code a ?: f()} runs its right side, or null. */
    private static @Nullable Expr runsWhen(Expr statement) {
        if (statement instanceof Expr.Binary statement$1 && statement$1.op().equals("&&")) {
            return statement$1.left();
        }
        if (statement instanceof Expr.Binary statement$2 && statement$2.op().equals("||")) {
            return new Unary(statement$2.pos(), "!", new Paren(statement$2.pos(), statement$2.left()));
        }
        if (statement instanceof Expr.Elvis statement$3) {
            return new Binary(statement$3.pos(), "==", statement$3.left(), new Literal(statement$3.pos(), "null"));
        }
        return null;
    }
    private static Expr actionOf(Expr statement) {
        if (statement instanceof Expr.Binary statement$1) {
            return statement$1.right();
        }
        if (statement instanceof Expr.Elvis statement$2) {
            return statement$2.right();
        }
        throw new IllegalStateException();
    }
    /** `(f())` as a statement is the call: Java takes no parentheses there. */
    private static Expr withoutParens(Expr e) {
        return (e instanceof Expr.Paren e$1 ? withoutParens(e$1.inner()) : e);
    }
    /** The value Java gives a field of the type before it is set. */
    private static String zero(String javaType) {
        return (javaType.equals("boolean") ? "false" : (PRIMITIVE_TYPES.contains(javaType) ? "0" : "null"));
    }
    private static String annotations(List<Decl.Annotation> list) {
        final var sb = new StringBuilder();
        for (final var a : list) {
            sb.append("@").append(a.name());
            if (!a.args().isEmpty()) {
                sb.append("(").append(String.join(", ", Nulls.stream(a.args()).map(Nulls.nonNull(arg -> annotationArg(arg))).toList())).append(")");
            }
            sb.append(" ");
        }
        return sb.toString();
    }
    private static String annotationArg(Decl.AnnotationArg arg) {
        final var value = arg.value();
        final var code = (value != null ? annotationValue(value) : "{" + String.join(", ", arg.elements().stream().map(Nulls.nonNull(e -> annotationArg(e))).toList()) + "}");
        final var name = arg.name();
        return (name == null ? code : name + " = " + code);
    }
    /** Literals, names such as `Color.RED`, `Int.class` (as `Integer.class`) and `+`, `-` or `!` over them. */
    private static String annotationValue(Expr e) {
        switch (e) {
            case Expr.Literal e$1 -> {
                return literal(e$1.text());
            }
            case Expr.Name e$2 -> {
                return e$2.name();
            }
            case Expr.Member e$3 -> {
                return annotationValue(e$3.target()) + "." + e$3.name();
            }
            case Expr.ClassLiteral e$4 -> {
                return boxedType(new TypeRef(e$4.pos(), Nulls.or(Expr.pathName(e$4.target()), () -> "Object"), List.of(), false, List.of())) + ".class";
            }
            case Expr.Unary e$5 -> {
                return e$5.op() + annotationValue(e$5.operand());
            }
            case Expr.Binary e$6 -> {
                return annotationValue(e$6.left()) + " " + e$6.op() + " " + annotationValue(e$6.right());
            }
            case Expr.Paren e$7 -> {
                return "(" + annotationValue(e$7.inner()) + ")";
            }
            default -> {
                throw new IllegalStateException("not a constant in an annotation at " + e.pos());
            }
        }
    }
    private static String parameters(List<Expr.Param> params, int declarationLine) {
        return parameters(params, declarationLine, Set.of());
    }
    private static String parameters(List<Expr.Param> params, int declarationLine, Set<String> boxed) {
        return parameters(params, declarationLine, boxed, null);
    }
    /** boxed: the parameters whose type Java boxes, see boxedParameters; varargName: the Java name of a last `vararg` parameter. */
    private static String parameters(List<Expr.Param> params, int declarationLine, Set<String> boxed, @Nullable String varargName) {
        return parameters(params, declarationLine, boxed, varargName, Map.of());
    }
    /**
     * javaTypes: the Java types of parameters of a method that overrides one of a Java class, which are not the types written;
     * the body reads a `char` as `Character`: `char c` and the body's `Character c$ = c;`.
     */
    private static String parameters(List<Expr.Param> params, int declarationLine, Set<String> boxed, @Nullable String varargName,
            Map<String, String> javaTypes) {
        final var sb = new StringBuilder();
        var previous = declarationLine;
        var i = 0;
        while (i < params.size()) {
            final var p = params.get(i);
            final var values = varargName != null && i == params.size() - 1;
            final var written = (values ? Decl.elementType(p) : memberType(p));
            final var forced = javaTypes.get(p.name());
            final var type = ((forced != null ? forced : (boxed.contains(p.name()) ? boxedType(written) : javaType(written)))) +
                    ((values ? "..." : ""));
            final var code = annotations(p.annotations()) + type + " " + ((varargName != null && values ? varargName : p.name()));
            if (p.pos().line() > previous) {
                sb.append((i > 0 ? "," : "")).append(Emitter.continued(p.pos().line(), code));
                previous = p.pos().line();
            } else {
                sb.append((i > 0 ? ", " : "")).append(code);
            }
            i += 1;
        }
        return sb.toString();
    }
    /**
     * The types Java writes for the parameters of a method that overrides one of a Java class, where they differ from the
     * ones Axolotl writes: {@code char} for a {@code Character}, and {@code List<? extends X>} for a {@code List<X>} or {@code List<*>}, with which
     * Java's method has the wildcard.
     */
    private static Map<String, String> overriddenTypes(Decl.Function f, JavaMethod inherited) {
        final var result = new HashMap<String, String>();
        for (final var name : Overrides.charParameters(f, inherited)) {
            result.put(name, "char");
        }
        final var wildcards = inherited.method().wildcards();
        var i = 0;
        while (i < f.params().size() && i < wildcards.size()) {
            final var p = f.params().get(i);
            final var type = p.type();
            final var bounds = wildcards.get(i);
            if (type != null && !bounds.isEmpty() && bounds.size() == type.args().size() && !(f.vararg() && i == f.params().size() - 1)) {
                final var written = wildcardArgs(type.args(), bounds);
                if (written != null) {
                    result.put(p.name(), javaType(new TypeRef(type.pos(), type.name(), written, type.nullable(), type.annotations())));
                }
            }
            i += 1;
        }
        return result;
    }
    /** The type arguments written for a Java parameter's wildcards, see OverridableMethod; null when one cannot be written. */
    private static @Nullable List<TypeRef> wildcardArgs(List<TypeRef> args, List<String> bounds) {
        final var result = new ArrayList<TypeRef>();
        var i = 0;
        while (i < args.size()) {
            final var arg = args.get(i);
            final var bound = bounds.get(i);
            final var any = arg.name().equals(TypeRef.ANY);
            if (bound.isEmpty()) {
                result.add(arg);
            } else if (bound.equals("?")) {
                result.add(new TypeRef(arg.pos(), "?", List.of(), false, List.of()));
            } else {
                final var keyword = (bound.startsWith("super") ? "super" : "extends");
                final var text = bound.substring(keyword.length()).strip();
                final var written = (!any ? boxedType(arg) : text);
                if (written.isEmpty()) {
                    return null;
                }
                result.add(new TypeRef(arg.pos(), "? " + keyword + " " + written, List.of(), false, List.of()));
            }
            i += 1;
        }
        return result;
    }
    /** {@code <T extends @Nullable Object, K extends Comparable<K>>} before a result type, or nothing. */
    private static String typeParams(List<Decl.TypeParam> params, List<Decl.TypeParam> outer) {
        final var list = typeParamList(params, outer);
        return (list.isEmpty() ? "" : list + " ");
    }
    /** A type parameter without a bound stands for any type, null included, as `T extends @Nullable Object`. */
    private static String typeParamList(List<Decl.TypeParam> params) {
        return typeParamList(params, List.of());
    }
    private static String typeParamList(List<Decl.TypeParam> params, List<Decl.TypeParam> outer) {
        if (params.isEmpty()) {
            return "";
        }
        final var texts = params.stream().map(Nulls.asGiven(p -> p.name() + boundText(p.bound(), params, outer))).toList();
        return "<" + String.join(", ", texts) + ">";
    }
    /** `T : Object` is Java's plain `T`, which in null-marked code takes no null; Error Prone flags `extends Object`. */
    private static String boundText(@Nullable TypeRef bound, List<Decl.TypeParam> params, List<Decl.TypeParam> outer) {
        if (bound == null) {
            return " extends @Nullable Object";
        }
        if (bound.name().equals("Object") && !bound.nullable()) {
            return "";
        }
        if (!bound.nullable() && bound.args().isEmpty() && ((params.stream().anyMatch(p -> p.name().equals(bound.name()))) ||
                (outer.stream().anyMatch(p -> p.name().equals(bound.name()))))) {
            return " extends @org.jspecify.annotations.NonNull " + javaType(bound);
        }
        return " extends " + javaType(bound);
    }
    private static List<Decl.TypeParam> typeParamsOf(Decl decl) {
        switch (decl) {
            case Decl.DataClass decl$1 -> {
                return decl$1.typeParams();
            }
            case Decl.ClassDecl decl$2 -> {
                return decl$2.typeParams();
            }
            case Decl.Interface decl$3 -> {
                return decl$3.typeParams();
            }
            case Decl.Function decl$4 -> {
                return decl$4.typeParams();
            }
            default -> {
                return List.of();
            }
        }
    }
    private static String plainName(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }
    private static List<TypeRef> supertypesOf(Decl decl) {
        switch (decl) {
            case Decl.DataClass decl$1 -> {
                return decl$1.supertypes();
            }
            case Decl.ClassDecl decl$2 -> {
                return decl$2.supertypes();
            }
            case Decl.Interface decl$3 -> {
                return decl$3.supertypes();
            }
            case Decl.EnumDecl decl$4 -> {
                return decl$4.supertypes();
            }
            default -> {
                return List.of();
            }
        }
    }
    private static String typeList(String keyword, List<TypeRef> types) {
        if (types.isEmpty()) {
            return "";
        }
        final var names = types.stream().map(Nulls.asGiven(t -> javaType(t))).toList();
        return keyword + String.join(", ", names);
    }
    /** `toString()`, `hashCode()` and `equals(Object?)`, which every class has from `Object`. */
    private static boolean overridesObject(Decl.Function f) {
        if (f.params().isEmpty()) {
            return f.name().equals("toString") || f.name().equals("hashCode");
        }
        final var type = f.params().getFirst().type();
        return f.name().equals("equals") && f.params().size() == 1 && type != null &&
                (type.name().equals("Object") || type.name().equals("java.lang.Object"));
    }
    private static boolean isMain(Decl.Function f) {
        return f.name().equals("main") && f.params().isEmpty() && f.returnType() == null && !f.isPrivate();
    }
    private static String visibility(Decl decl) {
        return (decl.isPrivate() ? "private" : "public");
    }
    /**
     * The members of a private type are public for the rest of its file, which Error Prone's EffectivelyPrivate
     * reports for each; the author cannot write them otherwise.
     */
    private static String typeVisibility(Decl decl, List<Decl.Annotation> annotations) {
        if (!decl.isPrivate()) {
            return "public";
        }
        final var suppresses = annotations.stream().anyMatch(a -> a.name().equals("SuppressWarnings") || a.name().equals("java.lang.SuppressWarnings"));
        return (suppresses ? "private" : "@SuppressWarnings(\"EffectivelyPrivate\") private");
    }
    /** The name that reads as the variable, or nothing when there is no name. */
    private static Map<String, String> nameBinding(@Nullable String name, String variable) {
        if (name == null) {
            return Map.of();
        }
        return Map.of(name, variable);
    }
    /** The condition of {@code a && b} or {@code a || b} whose right side needs statements, or null. */
    private static Expr.@Nullable Binary shortCircuitWithLift(Expr condition) {
        if (condition instanceof Expr.Binary condition$1 && (condition$1.op().equals("&&") || condition$1.op().equals("||")) && Lifts.needed(condition$1.right())) {
            return condition$1;
        }
        return null;
    }
    private static Expr.@Nullable Binary andWithLiftedRight(Expr condition) {
        if (condition instanceof Expr.Binary condition$1 && condition$1.op().equals("&&") && Lifts.needed(condition$1.right())) {
            return condition$1;
        }
        return null;
    }
    /** The else branch as a block of its own; an `else if` becomes a block holding it. */
    private static Stmt.@Nullable Block asBlock(@Nullable Stmt elseBranch) {
        if (elseBranch instanceof Stmt.Block elseBranch$1) {
            return elseBranch$1;
        }
        if (elseBranch instanceof Stmt.If elseBranch$2) {
            return new Block(elseBranch$2.pos(), List.of(elseBranch$2), new Pos(blockEnd(elseBranch$2), 1));
        }
        return null;
    }
    /** Java rejects a statement after one that never completes. */
    private static boolean exits(Stmt stmt) {
        switch (stmt) {
            case Stmt.Return stmt$1 -> {
                return true;
            }
            case Stmt.Jump stmt$2 -> {
                return true;
            }
            case Stmt.Use stmt$3 -> {
                return false;
            }
            case Stmt.ExprStmt stmt$4 -> {
                return stmt$4.expr() instanceof Expr.Throw || whenLeaves(stmt$4.expr());
            }
            case Stmt.Block stmt$5 -> {
                return !stmt$5.statements().isEmpty() && exits(stmt$5.statements().getLast());
            }
            case Stmt.If stmt$6 -> {
                return exitsIf(stmt$6);
            }
            case Stmt.While stmt$7 -> {
                return loopsForever(stmt$7);
            }
            default -> {
                return false;
            }
        }
    }
    /** A `when` with `else` whose every branch leaves. */
    private static boolean whenLeaves(Expr e) {
        if (!(e instanceof Expr.When e$1)) {
            return false;
        }
        final var hasElse = e$1.arms().stream().anyMatch(a -> a.conditions().isEmpty());
        final var allLeave = e$1.arms().stream().allMatch(a -> !a.body().isEmpty() && exits(a.body().getLast()));
        return hasElse && allLeave;
    }
    private static boolean exitsIf(Stmt.If ifStmt) {
        final var elseBranch = ifStmt.elseBranch();
        return elseBranch != null && exits(ifStmt.then()) && exits(elseBranch);
    }
    /** Whether a jump of the loop body would leave a Java construct of its own instead of the loop: see jumpCode. */
    private static boolean leavesThroughJava(List<Stmt> body) {
        return body.stream().anyMatch(s -> leavesThroughJava(s, false, false));
    }
    /**
     * inWhen: inside the arms of a `when` of the loop; inWrapper: inside an `if` the loop holds whose
     * condition is split (see shortCircuitIf). A nested loop has jumps of its own, and a lambda none.
     */
    private static boolean leavesThroughJava(Stmt stmt, boolean inWhen, boolean inWrapper) {
        switch (stmt) {
            case Stmt.Jump stmt$1 -> {
                return inWrapper || (inWhen && stmt$1.isBreak());
            }
            case Stmt.Block stmt$2 -> {
                return stmt$2.statements().stream().anyMatch(s -> leavesThroughJava(s, inWhen, inWrapper));
            }
            case Stmt.If stmt$3 -> {
                final var elseBranch = stmt$3.elseBranch();
                final var wrapped = inWrapper || becomesWrapper(stmt$3);
                return leavesThroughJava(stmt$3.then(), inWhen, wrapped) || (elseBranch != null && leavesThroughJava(elseBranch, inWhen, wrapped));
            }
            case Stmt.Use stmt$4 -> {
                return leavesThroughJava(stmt$4.body(), inWhen, inWrapper) || (stmt$4.exit() != null && leavesThroughJava(Nulls.sure(stmt$4.exit()), inWhen, inWrapper));
            }
            case Stmt.AttemptExit stmt$5 -> {
                return leavesThroughJava(stmt$5.exit(), inWhen, inWrapper);
            }
            case Stmt.ExprStmt stmt$6 -> {
                return armsLeave(stmt$6.expr(), inWrapper);
            }
            case Stmt.Return stmt$7 -> {
                final var value = stmt$7.value();
                return value != null && armsLeave(value, inWrapper);
            }
            default -> {
                return false;
            }
        }
    }
    /** The arms of a `when` that is a statement or returned hold such a jump; a `when` that gives a value cannot. */
    private static boolean armsLeave(Expr e, boolean inWrapper) {
        final var w = withoutParens(e);
        if (!(w instanceof Expr.When w$1)) {
            return false;
        }
        return w$1.arms().stream().anyMatch(a -> Nulls.stream(a.body()).anyMatch(s -> leavesThroughJava(s, true, inWrapper)));
    }
    /**
     * An {@code if} with a lifted {@code try} on the right of {@code &&} or {@code ||} becomes a {@code do { ... } while (false)} unless it
     * is a plain {@code &&} without {@code else} or an {@code ||} whose body leaves; see ifStatement. A captured {@code var} in the
     * condition keeps it a plain {@code if}, in which case the loop gets a label it does not need.
     */
    private static boolean becomesWrapper(Stmt.If ifStmt) {
        final var split = shortCircuitWithLift(ifStmt.condition());
        if (split == null) {
            return false;
        }
        final var simpleAnd = ifStmt.elseBranch() == null && split.op().equals("&&");
        final var leaves = ifStmt.elseBranch() == null && split.op().equals("||") && exits(ifStmt.then());
        return !simpleAnd && !leaves;
    }
    /**
     * The last value a counting loop reaches, as Kotlin computes it: the end moved back to a value the steps from the
     * start reach, with remainders that cannot overflow.
     */
    private static String lastCode(String kind, String from, String to, String step) {
        if (kind.equals("downTo")) {
            return to + " + Math.floorMod(Math.floorMod(" + from + ", " + step + ") - Math.floorMod(" + to + ", " + step + "), " + step + ")";
        }
        final var end = (kind.equals("until") ? to + " - 1" : to);
        return end + " - Math.floorMod(Math.floorMod(" + end + ", " + step + ") - Math.floorMod(" + from + ", " + step + "), " + step + ")";
    }
    private static boolean loopsForever(Stmt.While loop) {
        final var condition = loop.condition();
        return condition instanceof Expr.Literal condition$1 && condition$1.text().equals("true");
    }
    private static int blockEnd(Stmt.If ifStmt) {
        final var elseBranch = ifStmt.elseBranch();
        if (elseBranch instanceof Stmt.If elseBranch$1) {
            return blockEnd(elseBranch$1);
        }
        if (elseBranch instanceof Stmt.Block elseBranch$2) {
            return elseBranch$2.end().line();
        }
        return ifStmt.then().end().line();
    }
    private static @Nullable Expr singleExpression(Expr.Arm arm) {
        if (arm.block()) {
            return null;
        }
        final var first = arm.body().getFirst();
        if (first instanceof Stmt.ExprStmt first$1) {
            return first$1.expr();
        }
        return null;
    }
    private static List<Expr> argumentsOf(Expr e) {
        if (e instanceof Expr.Call e$1) {
            return e$1.args();
        }
        if (e instanceof Expr.GenericNew e$2) {
            return e$2.args();
        }
        throw new IllegalStateException();
    }
    private static Expr firstExpression(List<Stmt> body) {
        final var first = body.getFirst();
        if (first instanceof Stmt.ExprStmt first$1) {
            return first$1.expr();
        }
        throw new IllegalStateException();
    }
    private static boolean testsObjects(Expr.When w) {
        for (final var arm : w.arms()) {
            for (final var c : arm.conditions()) {
                final var constant = c.constant();
                if (c.type() != null) {
                    return true;
                }
                if (constant != null && constant.text().startsWith("\"")) {
                    return true;
                }
            }
        }
        return false;
    }
    private static boolean isTypeDecl(Decl d) {
        return d instanceof Decl.DataClass d$1 || d instanceof Decl.Interface d$2 || d instanceof Decl.ClassDecl d$3 || d instanceof Decl.EnumDecl d$4;
    }
    private static boolean isResultType(TypeRef type) {
        return type.name().equals("Result") || type.name().equals("axl.lang.Result");
    }
    private static boolean needsUnreachableDefault(Expr.When w) {
        final var hasElse = w.arms().stream().anyMatch(a -> a.conditions().isEmpty());
        final var testsTypes = w.arms().stream().anyMatch(a -> Nulls.stream(a.conditions()).anyMatch(c -> c.type() != null));
        return !hasElse && !testsTypes;
    }
    /** Literals of the types a Java switch cannot test: long, floating point and boolean. */
    private static boolean notSwitchable(String text) {
        if (text.equals("true") || text.equals("false")) {
            return true;
        }
        final var number = text.startsWith("-") || Character.isDigit(text.charAt(0));
        if (!number) {
            return false;
        }
        final var lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("0x")) {
            return lower.endsWith("l");
        }
        return lower.endsWith("l") || lower.endsWith("f") || lower.endsWith("d") || lower.contains(".") || lower.contains("e");
    }
    private static boolean testsType(Expr.Cond c, TypeRef subjectType) {
        final var type = c.type();
        return type != null && type.name().equals(subjectType.name());
    }
    /** The value each branch of a `when` gives: its last expression, unless it throws, or those of the `if` that ends it. */
    private static List<Expr> armValues(Expr.When w) {
        final var values = new ArrayList<Expr>();
        for (final var arm : w.arms()) {
            final var body = arm.body();
            final var last = (body.isEmpty() ? null : body.getLast());
            final var tails = (last == null ? null : Whens.ifValues(last));
            if (last instanceof Stmt.ExprStmt last$1 && !(last$1.expr() instanceof Expr.Throw)) {
                values.add(last$1.expr());
            } else if (tails != null) {
                values.addAll(Nulls.stream(tails).map(Nulls.nonNull(t -> t.expr())).toList());
            }
        }
        return values;
    }
    /** The expression of a body that is nothing else, other than a `throw`. */
    private static @Nullable Expr lambdaExpression(List<Stmt> body) {
        if (body.size() != 1) {
            return null;
        }
        final var first = body.getFirst();
        if (first instanceof Stmt.ExprStmt first$1 && !(first$1.expr() instanceof Expr.Throw)) {
            return first$1.expr();
        }
        return null;
    }
    private static boolean isOkCall(Expr e) {
        final var inner = withoutParens(e);
        return inner instanceof Expr.Call inner$1 && inner$1.target() == null && inner$1.name().equals("Ok");
    }
    private static boolean isName(Expr e, String name) {
        return e instanceof Expr.Name e$1 && e$1.name().equals(name);
    }
    private static boolean isNullLiteral(Expr e) {
        return e instanceof Expr.Literal e$1 && e$1.text().equals("null");
    }
    private static boolean hasSafeElvis(Expr e) {
        return e instanceof Expr.Elvis e$1 && Chains.hasSafeStep(e$1.left());
    }
    private static boolean becomesCall(Expr e) {
        return e instanceof Expr.Elvis e$1 || e instanceof Expr.Attempt e$2 || Chains.hasSafeStep(e);
    }
    private static Map<String, String> union(Map<String, String> a, Map<String, String> b) {
        final var result = new HashMap<String, String>(a);
        result.putAll(b);
        return result;
    }
    private static int indexOfFirstSafe(List<Chains.Step> steps) {
        var index = 0;
        while (index < steps.size() && !steps.get(index).safe()) {
            index += 1;
        }
        return index;
    }
    private static String baseName(Chains.Chain chain) {
        final var base = chain.base();
        if (base instanceof Expr.Name base$1) {
            return base$1.name();
        }
        return "";
    }
    private static boolean isTypeName(String name) {
        return Character.isUpperCase(name.charAt(0)) && !name.equals(name.toUpperCase(Locale.ROOT));
    }
    private static int closingParen(String code) {
        var depth = 0;
        var i = 0;
        while (i < code.length()) {
            final var c = code.charAt(i);
            if (c == '(') {
                depth += 1;
            } else if (c == ')') {
                depth -= 1;
                if (depth == 0) {
                    return i;
                }
            }
            i += 1;
        }
        return -1;
    }
    private static String converted(String number, String target) {
        return "(" + target + ") " + number;
    }
    private static String nameOf(@Nullable TypeRef type) {
        return (type == null ? "" : type.name());
    }
    /** head, separator and tail, with the tail on a new Java line when it starts a new .axl line. */
    private static String joined(String head, String separator, String tail, int headLine, int tailLine) {
        if (tailLine > headLine) {
            return head + separator.stripTrailing() + Emitter.continued(tailLine, tail);
        }
        return head + separator + tail;
    }
    private static String parenthesized(String code, Expr source) {
        final var simple = source instanceof Expr.Name source$1 || source instanceof Expr.Call source$2 || source instanceof Expr.Member source$3 || source instanceof Expr.Paren source$4 ||
                source instanceof Expr.GenericNew source$5 ||
                source instanceof Expr.Literal source$6;
        return (simple ? code : "(" + code + ")");
    }
    /** An Int literal stored as a `Long`, `Float` or `Double`, which Java widens only to the primitive, as `5L` or `5.0`. */
    private static Expr widened(Expr e, @Nullable TypeRef target) {
        final var name = (target == null ? "" : target.name());
        if (!name.equals("Long") && !name.equals("Float") && !name.equals("Double")) {
            return e;
        }
        if (e instanceof Expr.Unary e$1 && e$1.op().equals("-")) {
            return new Expr.Unary(e$1.pos(), e$1.op(), widened(e$1.operand(), target));
        }
        if (!(e instanceof Expr.Literal e$2) || !e$2.text().matches("[0-9][0-9_]*")) {
            return e;
        }
        return new Expr.Literal(e$2.pos(), e$2.text() + ((name.equals("Long") ? "L" : (name.equals("Float") ? "f" : ".0"))));
    }
    private static String literal(String text) {
        if (!text.contains("\\u") || !(text.startsWith("\"") || text.startsWith("'"))) {
            return text;
        }
        final var sb = new StringBuilder();
        var i = 0;
        while (i < text.length()) {
            final var c = text.charAt(i);
            if (c == '\\' && i + 5 < text.length() && text.charAt(i + 1) == 'u') {
                var end = i + 2;
                while (end < text.length() && text.charAt(end) == 'u') {
                    end += 1;
                }
                sb.append(escaped(Integer.parseInt(text.substring(end, end + 4), 16)));
                i = end + 3;
            } else if (c == '\\') {
                sb.append(c).append(text.charAt(i + 1));
                i += 1;
            } else {
                sb.append(c);
            }
            i += 1;
        }
        return sb.toString();
    }
    private static String escaped(int code) {
        switch (code) {
            case 34 -> {
                return "\\\"";
            }
            case 39 -> {
                return "\\'";
            }
            case 92 -> {
                return "\\\\";
            }
            case 10 -> {
                return "\\n";
            }
            case 13 -> {
                return "\\r";
            }
            case 9 -> {
                return "\\t";
            }
            case 8 -> {
                return "\\b";
            }
            case 12 -> {
                return "\\f";
            }
            default -> {
                return escapedOther(code);
            }
        }
    }
    private static String escapedOther(int code) {
        if (code < 32) {
            return String.format("\\%03o", code);
        }
        if (code > 126) {
            return String.format("\\u%04x", code);
        }
        return String.valueOf(Character.toChars(code));
    }
    private static String negated(String condition) {
        return (condition.matches("[\\w$]+") ? "!" + condition : "!(" + condition + ")");
    }
    /** `- -x` must not become Java's `--x`. */
    private static String unary(String op, String operand) {
        final var merges = !operand.isEmpty() && "+-".indexOf(operand.charAt(0)) >= 0 && !op.equals("!");
        return (merges ? op + " " + operand : op + operand);
    }
    private static final Set<String> MAP_TYPES = Set.of("Map", "HashMap", "TreeMap", "LinkedHashMap", "ConcurrentHashMap",
            "java.util.Map", "java.util.HashMap", "java.util.TreeMap", "java.util.LinkedHashMap", "java.util.concurrent.ConcurrentHashMap");
    private static final Set<String> STREAMS = Set.of("Stream", "java.util.stream.Stream");
    private static final Set<String> COLLECTION_NAMES = Set.of("List", "ArrayList", "LinkedList", "Set", "HashSet", "LinkedHashSet",
            "TreeSet", "Collection");
    private static final Set<String> LIST_SUPERTYPES = Set.of("java.lang.Object", "java.lang.Iterable", "java.util.Collection",
            "java.util.SequencedCollection", "java.util.List", "java.io.Serializable", "java.lang.Cloneable");
    /** A record pattern and the marker for the names it binds. */
    public record Pattern(String label, String marker) {
        /** Creates the record, checking the values of its fields. */
        public Pattern {
            Nulls.param(label, "label");
            Nulls.param(marker, "marker");
        }
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Pattern withLabel(String label) {
            return new Pattern(label, marker);
        }
        /**
         * Returns a copy with {@code marker} set to the given value.
         *
         * @param marker the new value
         * @return the copy
         */
        public Pattern withMarker(String marker) {
            return new Pattern(label, marker);
        }
    }
}

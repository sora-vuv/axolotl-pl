package org.axl.compiler.parse;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Decl.Annotation;
import org.axl.compiler.ast.Decl.AnnotationArg;
import org.axl.compiler.ast.Decl.ClassDecl;
import org.axl.compiler.ast.Decl.DataClass;
import org.axl.compiler.ast.Decl.EnumDecl;
import org.axl.compiler.ast.Decl.Function;
import org.axl.compiler.ast.Decl.Interface;
import org.axl.compiler.ast.Decl.Property;
import org.axl.compiler.ast.Decl.Value;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Expr.Arm;
import org.axl.compiler.ast.Expr.Attempt;
import org.axl.compiler.ast.Expr.Binary;
import org.axl.compiler.ast.Expr.Call;
import org.axl.compiler.ast.Expr.Cond;
import org.axl.compiler.ast.Expr.Conditional;
import org.axl.compiler.ast.Expr.Elvis;
import org.axl.compiler.ast.Expr.GenericNew;
import org.axl.compiler.ast.Expr.Is;
import org.axl.compiler.ast.Expr.Lambda;
import org.axl.compiler.ast.Expr.Literal;
import org.axl.compiler.ast.Expr.ClassLiteral;
import org.axl.compiler.ast.Expr.Member;
import org.axl.compiler.ast.Expr.MethodRef;
import org.axl.compiler.ast.Expr.Name;
import org.axl.compiler.ast.Expr.NotNull;
import org.axl.compiler.ast.Expr.Param;
import org.axl.compiler.ast.Expr.Paren;
import org.axl.compiler.ast.Expr.Pipe;
import org.axl.compiler.ast.Expr.Stage;
import org.axl.compiler.ast.Expr.Throw;
import org.axl.compiler.ast.Expr.Try;
import org.axl.compiler.ast.Expr.Unary;
import org.axl.compiler.ast.Expr.When;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.Stmt.Assign;
import org.axl.compiler.ast.Stmt.Block;
import org.axl.compiler.ast.Stmt.ExprStmt;
import org.axl.compiler.ast.Stmt.For;
import org.axl.compiler.ast.Stmt.If;
import org.axl.compiler.ast.Stmt.Local;
import org.axl.compiler.ast.Stmt.Return;
import org.axl.compiler.ast.Stmt.While;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.parse.AxolotlParser.AdditiveContext;
import org.axl.compiler.parse.AxolotlParser.ArgumentLabelContext;
import org.axl.compiler.parse.AxolotlParser.ArgumentsContext;
import org.axl.compiler.parse.AxolotlParser.AssignOpContext;
import org.axl.compiler.parse.AxolotlParser.AssignStatementContext;
import org.axl.compiler.parse.AxolotlParser.AnnotationArgContext;
import org.axl.compiler.parse.AxolotlParser.AnnotationContext;
import org.axl.compiler.parse.AxolotlParser.AnnotationValueContext;
import org.axl.compiler.parse.AxolotlParser.AttemptExitContext;
import org.axl.compiler.parse.AxolotlParser.AttemptExitStatementContext;
import org.axl.compiler.parse.AxolotlParser.AttemptExpressionContext;
import org.axl.compiler.parse.AxolotlParser.BlockContext;
import org.axl.compiler.parse.AxolotlParser.BreakStatementContext;
import org.axl.compiler.parse.AxolotlParser.CallSuffixContext;
import org.axl.compiler.parse.AxolotlParser.ClassDeclContext;
import org.axl.compiler.parse.AxolotlParser.ClassMemberContext;
import org.axl.compiler.parse.AxolotlParser.ClassParamContext;
import org.axl.compiler.parse.AxolotlParser.ComparisonContext;
import org.axl.compiler.parse.AxolotlParser.CompilationUnitContext;
import org.axl.compiler.parse.AxolotlParser.ConditionArmContext;
import org.axl.compiler.parse.AxolotlParser.ConjunctionContext;
import org.axl.compiler.parse.AxolotlParser.ConstructorDeclContext;
import org.axl.compiler.parse.AxolotlParser.ConstructorMemberContext;
import org.axl.compiler.parse.AxolotlParser.ContinueStatementContext;
import org.axl.compiler.parse.AxolotlParser.CountStatementContext;
import org.axl.compiler.parse.AxolotlParser.DataClassDeclContext;
import org.axl.compiler.parse.AxolotlParser.DisjunctionContext;
import org.axl.compiler.parse.AxolotlParser.ElvisContext;
import org.axl.compiler.parse.AxolotlParser.EmptyStatementContext;
import org.axl.compiler.parse.AxolotlParser.EnumDeclContext;
import org.axl.compiler.parse.AxolotlParser.EqualityContext;
import org.axl.compiler.parse.AxolotlParser.ExpressionContext;
import org.axl.compiler.parse.AxolotlParser.ExpressionStatementContext;
import org.axl.compiler.parse.AxolotlParser.FieldContext;
import org.axl.compiler.parse.AxolotlParser.ForStatementContext;
import org.axl.compiler.parse.AxolotlParser.FunctionBodyContext;
import org.axl.compiler.parse.AxolotlParser.FunctionDeclContext;
import org.axl.compiler.parse.AxolotlParser.GenericConstructorContext;
import org.axl.compiler.parse.AxolotlParser.HandlerParamContext;
import org.axl.compiler.parse.AxolotlParser.IdentifierContext;
import org.axl.compiler.parse.AxolotlParser.IfBranchContext;
import org.axl.compiler.parse.AxolotlParser.IfPrimaryContext;
import org.axl.compiler.parse.AxolotlParser.IfStatementContext;
import org.axl.compiler.parse.AxolotlParser.IfStatementAltContext;
import org.axl.compiler.parse.AxolotlParser.ImportDeclContext;
import org.axl.compiler.parse.AxolotlParser.InterfaceDeclContext;
import org.axl.compiler.parse.AxolotlParser.InterfaceMethodContext;
import org.axl.compiler.parse.AxolotlParser.IsCheckContext;
import org.axl.compiler.parse.AxolotlParser.LambdaContext;
import org.axl.compiler.parse.AxolotlParser.LateMemberContext;
import org.axl.compiler.parse.AxolotlParser.LambdaParamContext;
import org.axl.compiler.parse.AxolotlParser.LambdaPrimaryContext;
import org.axl.compiler.parse.AxolotlParser.LiteralPrimaryContext;
import org.axl.compiler.parse.AxolotlParser.ClassSuffixContext;
import org.axl.compiler.parse.AxolotlParser.MemberSuffixContext;
import org.axl.compiler.parse.AxolotlParser.MethodMemberContext;
import org.axl.compiler.parse.AxolotlParser.MethodRefSuffixContext;
import org.axl.compiler.parse.AxolotlParser.MultiplicativeContext;
import org.axl.compiler.parse.AxolotlParser.NamePrimaryContext;
import org.axl.compiler.parse.AxolotlParser.NotNullSuffixContext;
import org.axl.compiler.parse.AxolotlParser.ParamContext;
import org.axl.compiler.parse.AxolotlParser.ParenPrimaryContext;
import org.axl.compiler.parse.AxolotlParser.PipeStageContext;
import org.axl.compiler.parse.AxolotlParser.PostfixAltContext;
import org.axl.compiler.parse.AxolotlParser.PostfixExpressionContext;
import org.axl.compiler.parse.AxolotlParser.PostfixSuffixContext;
import org.axl.compiler.parse.AxolotlParser.PrefixExpressionContext;
import org.axl.compiler.parse.AxolotlParser.PrimaryContext;
import org.axl.compiler.parse.AxolotlParser.PropertyMemberContext;
import org.axl.compiler.parse.AxolotlParser.QualifiedNameContext;
import org.axl.compiler.parse.AxolotlParser.ReturnStatementContext;
import org.axl.compiler.parse.AxolotlParser.StatementContext;
import org.axl.compiler.parse.AxolotlParser.ThrowExpressionContext;
import org.axl.compiler.parse.AxolotlParser.TopLevelContext;
import org.axl.compiler.parse.AxolotlParser.TryExpressionContext;
import org.axl.compiler.parse.AxolotlParser.TypeArgContext;
import org.axl.compiler.parse.AxolotlParser.TypeContext;
import org.axl.compiler.parse.AxolotlParser.TypeParamsContext;
import org.axl.compiler.parse.AxolotlParser.UseStatementContext;
import org.axl.compiler.parse.AxolotlParser.UnaryExpressionContext;
import org.axl.compiler.parse.AxolotlParser.ValDeclContext;
import org.axl.compiler.parse.AxolotlParser.ValStatementContext;
import org.axl.compiler.parse.AxolotlParser.VarStatementContext;
import org.axl.compiler.parse.AxolotlParser.WhenArmContext;
import org.axl.compiler.parse.AxolotlParser.WhenConditionContext;
import org.axl.compiler.parse.AxolotlParser.WhenExpressionContext;
import org.axl.compiler.parse.AxolotlParser.WhenPrimaryContext;
import org.axl.compiler.parse.AxolotlParser.WhileStatementContext;

@NullMarked public final class AstBuilder {
    private AstBuilder() {}
    /**
     * docs: the text of each doc comment by the position of the token after it. The tree comes from a parse without errors,
     * so every rule has its last token (`stop`) and children, and every token its text.
     */
    public static SourceFile build(String path, String className, CompilationUnitContext ctx, Map<Pos, String> docs) {
        Nulls.param(path, "path");
        Nulls.param(className, "className");
        Nulls.param(ctx, "ctx");
        Nulls.param(docs, "docs");
        final var packageDecl = ctx.packageDecl();
        final @Nullable Pos packagePos = (packageDecl == null ? null : pos(packageDecl.start));
        final @Nullable String packageName = (packageDecl == null ? null : packageDecl.qualifiedName().getText());
        final var imports = new ArrayList<Import>();
        for (final var imp : ctx.importDecl()) {
            imports.add(new Import(pos(imp.start), importKind(imp), imp.qualifiedName().getText()));
        }
        final var decls = new ArrayList<Decl>();
        for (final var top : ctx.topLevel()) {
            final var decl = buildTopLevel(top);
            if (decl != null) {
                decls.add(decl);
            }
        }
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public static Pos pos(Token token) {
        Nulls.param(token, "token");
        return new Pos(token.getLine(), token.getCharPositionInLine() + 1);
    }
    private static Import.Kind importKind(ImportDeclContext imp) {
        final var kind = imp.kind;
        if (kind == null) {
            return Import.Kind.TYPE;
        }
        return (kind.getType() == AxolotlLexer.FN ? Import.Kind.FN : Import.Kind.VAL);
    }
    private static @Nullable Decl buildTopLevel(TopLevelContext top) {
        final var function = top.functionDecl();
        if (function != null) {
            return buildFunction(function);
        }
        final var data = top.dataClassDecl();
        if (data != null) {
            return new DataClass(pos(data.start), pos(data.identifier().start), data.PRIVATE() != null,
                    nameOf(data.identifier()), buildFields(data.field()), buildTypes(data.type()), buildAnnotations(data.annotation()),
                    buildTypeParams(data.typeParams()), Nulls.stream(data.functionDecl()).map(Nulls.nonNull(f -> buildFunction(f))).toList(), buildInit(data),
                    Nulls.stream(data.constructorDecl()).map(Nulls.nonNull(k -> buildConstructor(k))).toList());
        }
        final var enumeration = top.enumDecl();
        if (enumeration != null) {
            return buildEnum(enumeration);
        }
        final var classDecl = top.classDecl();
        if (classDecl != null) {
            return buildClass(classDecl);
        }
        final var iface = top.interfaceDecl();
        if (iface != null) {
            return new Interface(pos(iface.start), pos(iface.identifier().start), iface.PRIVATE() != null,
                    nameOf(iface.identifier()), iface.SEALED() != null, buildFields(iface.field()),
                    Nulls.stream(iface.interfaceMethod()).map(Nulls.nonNull(m -> buildSignature(m))).toList(), buildTypes(iface.type()), buildAnnotations(iface.annotation()),
                    buildTypeParams(iface.typeParams()));
        }
        final var value = top.valDecl();
        if (value != null) {
            return new Value(pos(value.start), pos(value.identifier().start), value.PRIVATE() != null,
                    nameOf(value.identifier()), typeOrNull(value.type()), buildExpr(value.expression()), buildAnnotations(value.annotation()));
        }
        return null;
    }
    /** The one `init` block of a data class, which becomes its one compact constructor. */
    private static Stmt.@Nullable Block buildInit(DataClassDeclContext data) {
        final var blocks = data.initBlock();
        if (blocks.size() > 1) {
            throw new Rejected(pos(blocks.get(1).start), "a data class has one `init` block, which runs before its fields are set; " +
                    "put the checks together in the first");
        }
        return (blocks.isEmpty() ? null : buildBlock(blocks.getFirst().block()));
    }
    private static Decl.EnumDecl buildEnum(EnumDeclContext enumeration) {
        final var constants = Nulls.stream(enumeration.enumConstant()).map(Nulls.asGiven(c -> nameOf(c.identifier()))).toList();
        final var arguments = Nulls.stream(enumeration.enumConstant()).map(Nulls.asGiven(c -> unlabeled(c.arguments(), "the values of an enum constant"))).toList();
        return new EnumDecl(pos(enumeration.start), pos(enumeration.identifier().start), enumeration.PRIVATE() != null,
                nameOf(enumeration.identifier()), constants, buildAnnotations(enumeration.annotation()), buildFields(enumeration.field()),
                arguments, buildTypes(enumeration.type()), Nulls.stream(enumeration.functionDecl()).map(Nulls.nonNull(f -> buildFunction(f))).toList(),
                Nulls.stream(enumeration.enumConstant()).map(Nulls.nonNull(c -> pos(c.start))).toList());
    }
    private static Decl.ClassDecl buildClass(ClassDeclContext ctx) {
        final var parameters = new ArrayList<Property>();
        for (final var p : ctx.classParam()) {
            parameters.add(new Property(pos(p.start), pos(p.identifier().start), p.PRIVATE() != null, nameOf(p.identifier()),
                    buildType(p.type()), null, p.VAR() != null, buildAnnotations(p.annotation()), false));
        }
        final var properties = new ArrayList<Property>();
        final var methods = new ArrayList<Decl.Function>();
        final var constructors = new ArrayList<Decl.Constructor>();
        for (final var member : ctx.classMember()) {
            if (member instanceof ConstructorMemberContext member$1) {
                constructors.add(buildConstructor(member$1.constructorDecl()));
            } else if (member instanceof PropertyMemberContext member$2) {
                properties.add(new Property(pos(member$2.start), pos(member$2.identifier().start), member$2.PRIVATE() != null,
                        nameOf(member$2.identifier()), typeOrNull(member$2.type()), buildExpr(member$2.expression()), member$2.VAR() != null,
                        buildAnnotations(member$2.annotation()), false));
            } else if (member instanceof LateMemberContext member$3) {
                properties.add(buildLate(member$3));
            } else if (member instanceof MethodMemberContext member$4) {
                methods.add(buildFunction(member$4.functionDecl()));
            } else {
                throw new IllegalStateException("unknown member " + member.getClass());
            }
        }
        final @Nullable List<Expr> superArgs = (hasSuperArgs(ctx) ? unlabeled(ctx.arguments(), "the arguments of the class a class extends") : null);
        final var primary = ctx.primaryConstructor();
        return new ClassDecl(pos(ctx.start), pos(ctx.identifier().start), ctx.PRIVATE() != null, nameOf(ctx.identifier()),
                parameters, properties, methods, buildTypes(ctx.type()), buildAnnotations(ctx.annotation()), buildTypeParams(ctx.typeParams()),
                superArgs, constructors, (primary == null ? null : pos(primary.IDENTIFIER().getSymbol())),
                primary != null && primary.PRIVATE() != null,
                (primary == null ? List.of() : buildAnnotations(primary.annotation())));
    }
    /**
     * `late var spec: CommandSpec`: a Java field without a value, which a framework sets by reflection after the object is
     * made. A `val` is a final field, which only the constructor sets; a primitive is 0 or false from the start, which
     * would read as a value; a nullable type needs no `late`, since `null` already says that nothing is there.
     */
    private static Property buildLate(LateMemberContext ctx) {
        final var name = nameOf(ctx.identifier());
        final var written = ctx.type();
        final var example = "`late var " + name + ": " + ((written == null ? "Type" : written.getText().replace("?", ""))) + "`";
        if (ctx.VAL() != null) {
            throw new Rejected(pos(ctx.VAL().getSymbol()), "a late property is a `var`, which a framework sets after the object is made; " +
                    "a `val` is set only by the constructor: " +
                    example);
        }
        if (written == null) {
            throw new Rejected(pos(ctx.identifier().start), "a late property needs its type, since it has no value to tell it: " + example);
        }
        final var type = buildType(written);
        if (ctx.expression() != null) {
            throw new Rejected(pos(ctx.expression().start), "a late property has no value until something sets it; with a value, " +
                    "leave out `late`: `var " +
                    name +
                    ": " +
                    written.getText() +
                    " = ...`");
        }
        if (type.nullable()) {
            throw new Rejected(pos(written.start), "a late property is not nullable: reading it before it is set fails; a property " +
                    "that may stay empty is `var " +
                    name +
                    ": " +
                    written.getText() +
                    " = null`");
        }
        if (LATE_PRIMITIVES.contains(type.name())) {
            throw new Rejected(pos(written.start), "a late property needs a class type: `" + type.name() + "` is 0 or false before it " +
                    "is set, which reads as a value; give it one: `var " +
                    name +
                    ": " +
                    type.name() +
                    " = ...`");
        }
        return new Property(pos(ctx.start), pos(ctx.identifier().start), ctx.PRIVATE() != null, name, type, null, true,
                buildAnnotations(ctx.annotation()), true);
    }
    private static final Set<String> LATE_PRIMITIVES = Set.of("Int", "Long", "Boolean", "Double", "Float");
    /** `constructor(a: String) = this(a, 0)`: only a call of `this`, which Java makes the first statement of the constructor. */
    private static Decl.Constructor buildConstructor(ConstructorDeclContext ctx) {
        final var value = ctx.functionBody().expression();
        if (value == null) {
            throw new Rejected(pos(ctx.functionBody().start), "a constructor has no body: it passes its values on to the class's " +
                    "parameters, as in `constructor(name: String) = this(name, 0)`");
        }
        final var call = buildExpr(value);
        if (!(call instanceof Expr.Call call$1) || call$1.target() != null || !call$1.name().equals("this")) {
            throw new Rejected(pos(value.start), "a constructor passes its values on to the class's parameters with `this(...)`, " +
                    "as in `constructor(name: String) = this(name, 0)`");
        }
        if (call$1.spread()) {
            throw new Rejected(call$1.args().getLast().pos(), "`this(...)` passes values to the class's parameters, which take a list " +
                    "itself, not its elements with `*`");
        }
        final var label = Nulls.first(Nulls.nonNulls(Nulls.stream(call$1.labels()).filter(l -> l != null)).iterator());
        if (label != null) {
            throw new Rejected(label.pos(), "`this(...)` passes its values to the class's parameters in their order and takes no " +
                    "labels; leave out `" +
                    label.name() +
                    " =`");
        }
        return new Decl.Constructor(pos(ctx.start), pos(ctx.IDENTIFIER().getSymbol()), ctx.PRIVATE() != null, buildParams(ctx.param()),
                call$1.args(), call$1.pos(), buildAnnotations(ctx.annotation()), hasVararg(ctx.param()));
    }
    /** `: Thread(name)` or `: Thread()`: a `(` after the colon, as the class parameters' `(` comes before it. */
    private static boolean hasSuperArgs(ClassDeclContext ctx) {
        final var colon = ctx.COLON();
        if (colon == null) {
            return false;
        }
        return Nulls.stream(ctx.LPAREN()).anyMatch(paren -> paren.getSymbol().getTokenIndex() > colon.getSymbol().getTokenIndex());
    }
    private static List<Expr.Param> buildFields(List<FieldContext> contexts) {
        return contexts.stream().map(Nulls.nonNull(f -> new Param(pos(f.start), nameOf(f.identifier()), buildType(f.type()), buildAnnotations(f.annotation())))).toList();
    }
    private static List<TypeRef> buildTypes(List<TypeContext> contexts) {
        return contexts.stream().map(Nulls.nonNull(t -> buildType(t))).toList();
    }
    private static Decl.Function buildFunction(FunctionDeclContext ctx) {
        final var params = buildParams(ctx.param());
        final var body = ctx.functionBody();
        final var bodyExpr = body.expression();
        final var bodyBlock = body.block();
        final @Nullable Expr exprBody = (bodyExpr == null ? null : buildExpr(bodyExpr));
        final Stmt.@Nullable Block block = (bodyBlock == null ? null : buildBlock(bodyBlock));
        return new Function(pos(ctx.start), pos(ctx.identifier().start), ctx.PRIVATE() != null, nameOf(ctx.identifier()),
                params, typeOrNull(ctx.type()), exprBody, block, buildAnnotations(ctx.annotation()), buildTypeParams(ctx.typeParams()),
                hasVararg(ctx.param()));
    }
    private static List<Decl.TypeParam> buildTypeParams(@Nullable TypeParamsContext ctx) {
        if (ctx == null) {
            return List.of();
        }
        return Nulls.stream(ctx.typeParam()).map(Nulls.nonNull(p -> new Decl.TypeParam(pos(p.start), nameOf(p.identifier()), typeOrNull(p.type())))).toList();
    }
    /** A method of an interface: a function without a body, which each implementation writes, or a default method with one. */
    private static Decl.Function buildSignature(InterfaceMethodContext ctx) {
        final var body = ctx.functionBody();
        final var bodyExpr = Nulls.map(body, $n1 -> $n1.expression());
        final var bodyBlock = Nulls.map(body, $n2 -> $n2.block());
        return new Function(pos(ctx.start), pos(ctx.identifier().start), ctx.PRIVATE() != null, nameOf(ctx.identifier()),
                buildParams(ctx.param()), typeOrNull(ctx.type()), (bodyExpr == null ? null : buildExpr(bodyExpr)),
                (bodyBlock == null ? null : buildBlock(bodyBlock)), buildAnnotations(ctx.annotation()), buildTypeParams(ctx.typeParams()),
                hasVararg(ctx.param()));
    }
    /** A `vararg` parameter's type is the list its body reads. */
    private static List<Expr.Param> buildParams(List<ParamContext> contexts) {
        final var params = new ArrayList<Expr.Param>();
        for (final var p : contexts) {
            final var written = buildType(p.type());
            final var type = (p.IDENTIFIER() == null ? written : new TypeRef(written.pos(), "java.util.List", List.of(written), false, List.of()));
            params.add(new Param(pos(p.start), nameOf(p.identifier()), type, buildAnnotations(p.annotation())));
        }
        return params;
    }
    /** Whether the last parameter is `vararg`, which only the last can be, as in Java. */
    private static boolean hasVararg(List<ParamContext> contexts) {
        final var marked = contexts.stream().filter(p -> p.IDENTIFIER() != null).toList();
        if (marked.size() > 1) {
            throw new Rejected(pos(marked.get(1).start), "only one parameter can be `vararg`");
        }
        if (!marked.isEmpty() && contexts.getLast().IDENTIFIER() == null) {
            throw new Rejected(pos(marked.getFirst().start), "only the last parameter can be `vararg`: it takes all the values after the others");
        }
        return !marked.isEmpty();
    }
    private static List<Decl.Annotation> buildAnnotations(List<AnnotationContext> contexts) {
        return contexts.stream().map(Nulls.nonNull(a -> new Annotation(pos(a.start), a.qualifiedName().getText(), buildAnnotationArgs(a.annotationArg())))).toList();
    }
    private static List<Decl.AnnotationArg> buildAnnotationArgs(List<AnnotationArgContext> contexts) {
        return contexts.stream().map(Nulls.nonNull(arg -> annotationValue((arg.identifier() == null ? null : nameOf(arg.identifier())), arg.annotationValue()))).toList();
    }
    private static Decl.AnnotationArg annotationValue(@Nullable String name, AnnotationValueContext ctx) {
        final var expression = ctx.expression();
        if (expression != null) {
            return new AnnotationArg(name, buildExpr(expression), List.of());
        }
        final List<Decl.AnnotationArg> elements = Nulls.stream(ctx.annotationValue()).map(Nulls.nonNull(v -> annotationValue(null, v))).toList();
        return new AnnotationArg(name, null, elements);
    }
    private static Stmt.Block buildBlock(BlockContext ctx) {
        return new Block(pos(ctx.start), buildStatements(ctx.statement()), pos(Nulls.sure(ctx.stop)));
    }
    private static List<Stmt> buildStatements(List<StatementContext> contexts) {
        final var result = new ArrayList<Stmt>();
        for (final var ctx : contexts) {
            final var stmt = buildStatement(ctx);
            if (stmt != null) {
                result.add(stmt);
            }
        }
        return result;
    }
    private static @Nullable Stmt buildStatement(StatementContext ctx) {
        switch (ctx) {
            case ValStatementContext ctx$1 -> {
                return buildVal(ctx$1);
            }
            case VarStatementContext ctx$2 -> {
                final var decl = ctx$2.varDecl();
                return new Local(pos(decl.start), pos(decl.identifier().start), nameOf(decl.identifier()), typeOrNull(decl.type()),
                        buildExpr(decl.expression()), true);
            }
            case ReturnStatementContext ctx$3 -> {
                return buildReturn(ctx$3);
            }
            case UseStatementContext ctx$4 -> {
                return buildUse(ctx$4);
            }
            case BreakStatementContext ctx$5 -> {
                return new Stmt.Jump(pos(ctx$5.start), true);
            }
            case ContinueStatementContext ctx$6 -> {
                return new Stmt.Jump(pos(ctx$6.start), false);
            }
            case IfStatementAltContext ctx$7 -> {
                return buildIf(ctx$7.ifStatement());
            }
            case WhileStatementContext ctx$8 -> {
                return new While(pos(ctx$8.start), buildExpr(ctx$8.expression()), buildBlock(ctx$8.block()));
            }
            case ForStatementContext ctx$9 -> {
                return new For(pos(ctx$9.start), pos(ctx$9.identifier().start), nameOf(ctx$9.identifier()),
                        buildExpr(ctx$9.expression()), buildBlock(ctx$9.block()));
            }
            case CountStatementContext ctx$10 -> {
                return buildCount(ctx$10);
            }
            case AttemptExitStatementContext ctx$11 -> {
                return buildAttemptExit(ctx$11);
            }
            case AssignStatementContext ctx$12 -> {
                return buildAssign(ctx$12);
            }
            case ExpressionStatementContext ctx$13 -> {
                return expressionStatement(ctx$13.expression());
            }
            case EmptyStatementContext ctx$14 -> {
                return null;
            }
            default -> {
                throw new IllegalStateException("unknown statement " + ctx.getClass());
            }
        }
    }
    /** An expression on its own, or the `if` chain that a `when` without a subject stands for there. */
    private static Stmt expressionStatement(ExpressionContext ctx) {
        final var conditions = bareWhen(ctx);
        return (conditions == null ? new ExprStmt(pos(ctx.start), buildExpr(ctx)) : conditionsStatement(conditions));
    }
    /** The `when` without a subject that an expression consists of, or null. */
    private static @Nullable WhenExpressionContext bareWhen(ParserRuleContext ctx) {
        if (ctx instanceof WhenExpressionContext ctx$1) {
            return (ctx$1.LPAREN() == null ? ctx$1 : null);
        }
        final var only = (ctx.getChildCount() == 1 ? ctx.getChild(0) : null);
        return (only instanceof ParserRuleContext only$2 ? bareWhen(only$2) : null);
    }
    private static Stmt.Count buildCount(CountStatementContext ctx) {
        final var kind = ctx.countKind();
        final var dots = kind.DOT();
        if (!dots.isEmpty() && dots.get(1).getSymbol().getStartIndex() != dots.get(0).getSymbol().getStopIndex() + 1) {
            throw new Rejected(pos(kind.start), "write `..` without a space between the dots");
        }
        final var countStep = ctx.countStep();
        final @Nullable Expr step = (countStep == null ? null : buildExpr(countStep.expression()));
        return new Stmt.Count(pos(ctx.start), pos(ctx.identifier().start), nameOf(ctx.identifier()), buildExpr(ctx.expression(0)),
                kind.getText(), buildExpr(ctx.expression(1)), step, buildBlock(ctx.block()));
    }
    private static Stmt.Local buildVal(ValStatementContext ctx) {
        final var decl = ctx.valDecl();
        if (decl.PRIVATE() != null) {
            throw new Rejected(pos(ctx.start), "`private` is only allowed on top-level declarations");
        }
        return new Local(pos(decl.start), pos(decl.identifier().start), nameOf(decl.identifier()), typeOrNull(decl.type()),
                buildExpr(decl.expression()), false);
    }
    private static Stmt.Use buildUse(UseStatementContext ctx) {
        final var param = ctx.handlerParam();
        final @Nullable Expr handler = (ctx.expression().size() > 1 ? buildExpr(ctx.expression(1)) : null);
        final var exit = ctx.attemptExit();
        final var name = ctx.identifier();
        return new Stmt.Use(pos(ctx.start), (name == null ? null : pos(name.start)), (name == null ? null : nameOf(name)), typeOrNull(ctx.type()),
                buildExpr(ctx.expression(0)), buildBlock(ctx.block()), handlerName(param), handlerNamePos(param), handlerType(param), handler,
                (exit == null ? null : buildExit(exit)));
    }
    /** `e` of `else e ->` and `else e: IOException ->`; null without a name. */
    private static @Nullable String handlerName(@Nullable HandlerParamContext ctx) {
        return (ctx == null ? null : nameOf(ctx.identifier()));
    }
    private static @Nullable Pos handlerNamePos(@Nullable HandlerParamContext ctx) {
        return (ctx == null ? null : pos(ctx.identifier().start));
    }
    private static @Nullable TypeRef handlerType(@Nullable HandlerParamContext ctx) {
        return (ctx == null ? null : typeOrNull(ctx.type()));
    }
    private static Stmt.Return buildReturn(ReturnStatementContext ctx) {
        final var value = ctx.expression();
        final @Nullable Expr result = (value == null ? null : buildExpr(value));
        return new Return(pos(ctx.start), result);
    }
    private static Stmt.AttemptExit buildAttemptExit(AttemptExitStatementContext ctx) {
        final var param = ctx.handlerParam();
        return new Stmt.AttemptExit(pos(ctx.start), buildExpr(ctx.expression()), handlerName(param), handlerNamePos(param), handlerType(param),
                buildExit(ctx.attemptExit()));
    }
    private static Stmt buildExit(AttemptExitContext ctx) {
        if (ctx.RETURN() == null) {
            return new Stmt.Jump(pos(ctx.start), ctx.BREAK() != null);
        }
        final var value = ctx.expression();
        return new Return(pos(ctx.start), (value == null ? null : buildExpr(value)));
    }
    private static Stmt.Assign buildAssign(AssignStatementContext ctx) {
        return assignment(pos(ctx.start), ctx.postfixExpression(), ctx.assignOp(), ctx.expression());
    }
    private static Stmt.Assign assignment(Pos start, PostfixExpressionContext targetCtx, AssignOpContext op, ExpressionContext valueCtx) {
        final var target = buildPostfix(targetCtx);
        final var assignable = target instanceof Expr.Name target$1 || target instanceof Expr.Member target$2;
        if (!assignable) {
            throw new Rejected(target.pos(), "only a variable or a field can be assigned");
        }
        if (hasSafeStep(target)) {
            throw new Rejected(target.pos(), "cannot assign through `?.`; check for null first: `if (x != null) { x.f = v }`");
        }
        return new Assign(start, target, op.getText(), buildExpr(valueCtx));
    }
    private static Stmt.If buildIf(IfStatementContext ctx) {
        return new If(pos(ctx.start), buildExpr(ctx.expression()), buildBlock(ctx.block(0)), elseBranch(ctx));
    }
    private static @Nullable Stmt elseBranch(IfStatementContext ctx) {
        final var nested = ctx.ifStatement();
        if (nested != null) {
            return buildIf(nested);
        }
        if (ctx.block().size() > 1) {
            return buildBlock(ctx.block(1));
        }
        return null;
    }
    private static Expr buildExpr(ExpressionContext ctx) {
        final var source = buildDisjunction(ctx.disjunction());
        if (ctx.pipeStage().isEmpty()) {
            return source;
        }
        final var stages = Nulls.stream(ctx.pipeStage()).map(Nulls.asGiven(stage -> buildStage(stage))).toList();
        final var pipe = new Pipe(source.pos(), source, stages);
        final var fallback = ctx.additive();
        return (fallback == null ? pipe : new Elvis(pipe.pos(), pipe, buildAdditive(fallback)));
    }
    private static Expr.Stage buildStage(PipeStageContext stage) {
        final var lambdaCtx = stage.lambda();
        final Expr.@Nullable Lambda lambda = (lambdaCtx == null ? null : buildLambda(lambdaCtx));
        return new Stage(pos(stage.start), nameOf(stage.identifier()), unlabeled(stage.arguments(), "the arguments of a pipe stage"), lambda);
    }
    private static Expr buildDisjunction(DisjunctionContext ctx) {
        final var operands = Nulls.stream(ctx.conjunction()).map(Nulls.asGiven(c -> buildConjunction(c))).toList();
        return leftFold(ctx, operands);
    }
    private static Expr buildConjunction(ConjunctionContext ctx) {
        final var operands = Nulls.stream(ctx.equality()).map(Nulls.asGiven(c -> buildEquality(c))).toList();
        return leftFold(ctx, operands);
    }
    private static Expr buildEquality(EqualityContext ctx) {
        final var operands = Nulls.stream(ctx.comparison()).map(Nulls.asGiven(c -> buildComparison(c))).toList();
        return leftFold(ctx, operands);
    }
    private static Expr buildComparison(ComparisonContext ctx) {
        final var operands = Nulls.stream(ctx.isCheck()).map(Nulls.asGiven(c -> buildIsCheck(c))).toList();
        return leftFold(ctx, operands);
    }
    private static Expr buildIsCheck(IsCheckContext ctx) {
        final var target = buildElvis(ctx.elvis());
        if (ctx.IS() == null) {
            return target;
        }
        final var type = ctx.qualifiedName();
        return new Is(target.pos(), target, new TypeRef(pos(type.start), type.getText(), List.of(), false, List.of()), ctx.BANG() != null);
    }
    private static Expr buildElvis(ElvisContext ctx) {
        final var operands = Nulls.stream(ctx.additive()).map(Nulls.asGiven(a -> buildAdditive(a))).toList();
        var result = operands.getLast();
        var i = operands.size() - 2;
        while (i >= 0) {
            result = new Elvis(operands.get(i).pos(), operands.get(i), result);
            i -= 1;
        }
        return result;
    }
    private static Expr buildAdditive(AdditiveContext ctx) {
        final var operands = Nulls.stream(ctx.multiplicative()).map(Nulls.asGiven(m -> buildMultiplicative(m))).toList();
        return leftFold(ctx, operands);
    }
    private static Expr buildMultiplicative(MultiplicativeContext ctx) {
        final var operands = Nulls.stream(ctx.prefixExpression()).map(Nulls.asGiven(p -> buildPrefix(p))).toList();
        return leftFold(ctx, operands);
    }
    /** Operators are the terminal children between the operand subtrees. */
    private static Expr leftFold(ParserRuleContext ctx, List<Expr> operands) {
        final var operators = new ArrayList<String>();
        for (final var child : java.util.Objects.requireNonNull(ctx.children)) {
            if (child instanceof TerminalNode child$1) {
                operators.add(Nulls.sure(child$1.getText()));
            }
        }
        var result = operands.getFirst();
        var i = 1;
        while (i < operands.size()) {
            result = new Binary(result.pos(), operators.get(i - 1), result, operands.get(i));
            i += 1;
        }
        return result;
    }
    private static Expr buildPrefix(PrefixExpressionContext ctx) {
        switch (ctx) {
            case UnaryExpressionContext ctx$1 -> {
                return buildUnary(ctx$1);
            }
            case TryExpressionContext ctx$2 -> {
                return new Try(pos(ctx$2.start), buildPrefix(ctx$2.prefixExpression()));
            }
            case ThrowExpressionContext ctx$3 -> {
                return new Throw(pos(ctx$3.start), buildPrefix(ctx$3.prefixExpression()));
            }
            case AttemptExpressionContext ctx$4 -> {
                return buildAttempt(ctx$4);
            }
            case PostfixAltContext ctx$5 -> {
                return buildPostfix(ctx$5.postfixExpression());
            }
            default -> {
                throw new IllegalStateException("unknown expression " + ctx.getClass());
            }
        }
    }
    private static Expr buildUnary(UnaryExpressionContext ctx) {
        if (ctx.BANGBANG() != null) {
            return new Unary(pos(ctx.start), "!", new Unary(pos(ctx.start), "!", buildPrefix(ctx.prefixExpression())));
        }
        return new Unary(pos(ctx.start), Nulls.sure(ctx.start.getText()), buildPrefix(ctx.prefixExpression()));
    }
    private static Expr buildAttempt(AttemptExpressionContext ctx) {
        final var param = ctx.handlerParam();
        return new Attempt(pos(ctx.start), buildExpr(ctx.expression(0)), handlerName(param), handlerNamePos(param), handlerType(param),
                buildExpr(ctx.expression(1)));
    }
    private static boolean hasSafeStep(Expr e) {
        switch (e) {
            case Expr.Member e$1 -> {
                return e$1.safe() || hasSafeStep(e$1.target());
            }
            case Expr.Call e$2 -> {
                final var target = e$2.target();
                return e$2.safe() || (target != null && hasSafeStep(target));
            }
            default -> {
                return false;
            }
        }
    }
    private static Expr buildPostfix(PostfixExpressionContext ctx) {
        var current = buildPrimary(ctx.primary());
        final var suffixes = ctx.postfixSuffix();
        var i = 0;
        while (i < suffixes.size()) {
            final var suffix = suffixes.get(i);
            if (suffix instanceof MemberSuffixContext suffix$1) {
                final var call = callAfter(suffixes, i);
                final var member = nameOf(suffix$1.identifier());
                final var memberPos = pos(suffix$1.identifier().start);
                final var safe = suffix$1.SAFE_DOT() != null;
                if (call != null) {
                    current = new Call(memberPos, current, member, callArguments(call), safe, call.spread() != null, callLabels(call));
                    i += 1;
                } else {
                    current = new Member(memberPos, current, member, safe);
                }
            } else if (suffix instanceof CallSuffixContext suffix$2) {
                current = namedCall(current, suffix$2);
            } else if (suffix instanceof MethodRefSuffixContext suffix$3) {
                current = new MethodRef(pos(suffix$3.start), current, nameOf(suffix$3.identifier()));
            } else if (suffix instanceof NotNullSuffixContext suffix$4) {
                current = new NotNull(pos(suffix$4.start), current);
            } else if (suffix instanceof ClassSuffixContext suffix$5) {
                current = new ClassLiteral(pos(suffix$5.CLASS().getSymbol()), current);
            } else {
                throw new IllegalStateException("unknown suffix " + suffix.getClass());
            }
            i += 1;
        }
        return current;
    }
    private static @Nullable CallSuffixContext callAfter(List<PostfixSuffixContext> suffixes, int index) {
        if (index + 1 >= suffixes.size()) {
            return null;
        }
        final var next = suffixes.get(index + 1);
        if (next instanceof CallSuffixContext next$1) {
            return next$1;
        }
        return null;
    }
    private static Expr namedCall(Expr target, CallSuffixContext call) {
        if (!(target instanceof Expr.Name target$1)) {
            throw new Rejected(pos(call.start), "only a named function can be called");
        }
        return new Call(target$1.pos(), null, target$1.name(), callArguments(call), false, call.spread() != null, callLabels(call));
    }
    /** The label of each argument of a call, null for one without; the list after `*` has none. */
    private static List<Expr.@Nullable Label> callLabels(CallSuffixContext call) {
        final var labels = new ArrayList<Expr.@Nullable Label>(buildLabels(call.arguments()));
        if (call.spread() != null) {
            labels.add(null);
        }
        return labels;
    }
    private static List<Expr.@Nullable Label> buildLabels(@Nullable ArgumentsContext ctx) {
        final var labels = new ArrayList<Expr.@Nullable Label>();
        if (ctx == null) {
            return labels;
        }
        Expr.@Nullable Label pending = null;
        for (final var child : java.util.Objects.requireNonNull(ctx.children)) {
            if (child instanceof ArgumentLabelContext child$1) {
                pending = new Expr.Label(pos(child$1.start), nameOf(child$1.identifier()));
            } else if (child instanceof ExpressionContext child$2) {
                labels.add(pending);
                pending = null;
            }
        }
        return labels;
    }
    /** The arguments of what is not a call, which take no labels: the values of an enum constant or a superclass. */
    private static List<Expr> unlabeled(@Nullable ArgumentsContext ctx, String what) {
        final var label = (ctx == null ? null : Nulls.first(Nulls.stream(ctx.argumentLabel()).iterator()));
        if (label != null) {
            throw new Rejected(pos(label.start), "labels name the parameters of a function or a constructor that a call passes values " +
                    "to; " +
                    what +
                    " take none, so leave out `" +
                    nameOf(label.identifier()) +
                    " =`");
        }
        return buildArguments(ctx);
    }
    /** The arguments of a call, with the list of `*xs` last. */
    private static List<Expr> callArguments(CallSuffixContext call) {
        final var spread = call.spread();
        if (spread == null) {
            return buildArguments(call.arguments());
        }
        final var args = new ArrayList<Expr>(buildArguments(call.arguments()));
        args.add(buildExpr(spread.expression()));
        return args;
    }
    private static List<Expr> buildArguments(@Nullable ArgumentsContext ctx) {
        if (ctx == null) {
            return List.of();
        }
        return Nulls.stream(ctx.expression()).map(Nulls.nonNull(e -> buildExpr(e))).toList();
    }
    private static Expr buildPrimary(PrimaryContext ctx) {
        switch (ctx) {
            case LiteralPrimaryContext ctx$1 -> {
                return new Literal(pos(ctx$1.start), ctx$1.getText());
            }
            case NamePrimaryContext ctx$2 -> {
                return new Name(pos(ctx$2.start), nameOf(ctx$2.identifier()));
            }
            case ParenPrimaryContext ctx$3 -> {
                return new Paren(pos(ctx$3.start), buildExpr(ctx$3.expression()));
            }
            case LambdaPrimaryContext ctx$4 -> {
                return buildLambda(ctx$4.lambda());
            }
            case WhenPrimaryContext ctx$5 -> {
                return buildWhen(ctx$5.whenExpression());
            }
            case IfPrimaryContext ctx$6 -> {
                return buildConditional(ctx$6);
            }
            case GenericConstructorContext ctx$7 -> {
                return buildGenericNew(ctx$7);
            }
            default -> {
                throw new IllegalStateException("unknown primary " + ctx.getClass());
            }
        }
    }
    private static Expr buildConditional(IfPrimaryContext ctx) {
        return new Conditional(pos(ctx.start), buildExpr(ctx.expression()), branchValue(ctx.ifBranch(0)), branchValue(ctx.ifBranch(1)));
    }
    /** `a` or `{ a }`: braces hold the value alone, or an `if` statement whose braces do. */
    private static Expr branchValue(IfBranchContext ctx) {
        final var block = ctx.block();
        if (block == null) {
            final var value = buildExpr(ctx.expression());
            if (value instanceof Expr.Lambda value$1) {
                throw new Rejected(value$1.pos(), "a lambda as a branch of an `if` that gives a value goes in parentheses: " +
                        "`if (c) ({ x -> x }) else other`");
            }
            return value;
        }
        final var value = blockValue(block);
        if (value == null) {
            throw new Rejected(pos(block.start), "the braces of an `if` that gives a value hold the value alone, `if (c) { a } " +
                    "else { b }`; do the rest before the `if`, or in a branch of a `when`");
        }
        return value;
    }
    private static @Nullable Expr blockValue(BlockContext block) {
        final var statements = block.statement();
        final var only = (statements.size() == 1 ? statements.getFirst() : null);
        if (only instanceof ExpressionStatementContext only$1) {
            return buildExpr(only$1.expression());
        }
        return (only instanceof IfStatementAltContext only$2 ? ifValue(only$2.ifStatement()) : null);
    }
    private static @Nullable Expr ifValue(IfStatementContext ctx) {
        final var nested = ctx.ifStatement();
        final var then = blockValue(ctx.block(0));
        final var otherwise = (nested != null ? ifValue(nested) : Nulls.box((ctx.block().size() > 1 ? blockValue(ctx.block(1)) : null)));
        return (then == null || otherwise == null ? null : new Conditional(pos(ctx.start), buildExpr(ctx.expression()), then, otherwise));
    }
    private static Expr buildGenericNew(GenericConstructorContext ctx) {
        final var typeArgs = Nulls.stream(ctx.typeArgs().type()).map(Nulls.asGiven(t -> buildType(t))).toList();
        final var path = Nulls.stream(ctx.qualifiedName().identifier()).map(Nulls.asGiven(i -> nameOf(i))).toList();
        return new GenericNew(pos(ctx.start), String.join(".", path), typeArgs, buildArguments(ctx.arguments()), ctx.LBRACE() != null,
                buildLabels(ctx.arguments()));
    }
    private static Expr buildWhen(WhenExpressionContext ctx) {
        if (ctx.LPAREN() == null) {
            return conditionsValue(ctx);
        }
        final var arms = new ArrayList<Expr.Arm>();
        for (final var arm : ctx.whenArm()) {
            arms.add(buildArm(arm));
        }
        final var binding = ctx.identifier();
        final @Nullable String bindingName = (binding == null ? null : nameOf(binding));
        final @Nullable Pos bindingPos = (binding == null ? null : pos(binding.start));
        return new When(pos(ctx.start), bindingName, bindingPos, buildExpr(ctx.expression()), arms, pos(Nulls.sure(ctx.stop)));
    }
    private static Expr.Arm buildArm(WhenArmContext arm) {
        final var conditions = new ArrayList<Expr.Cond>();
        for (final var condition : arm.whenCondition()) {
            conditions.add(buildCondition(condition));
        }
        final var blockCtx = arm.block();
        final List<Stmt> body = (blockCtx != null ? buildStatements(blockCtx.statement()) : List.of(armStatement(arm)));
        return new Arm(pos(arm.start), conditions, body, blockCtx != null);
    }
    /** The one statement of an arm without braces: its value, or a jump, a `return` or an assignment, statements elsewhere too. */
    private static Stmt armStatement(WhenArmContext arm) {
        final var returnWord = arm.RETURN();
        if (returnWord != null) {
            final var value = arm.expression();
            return new Return(pos(returnWord.getSymbol()), (value == null ? null : buildExpr(value)));
        }
        final var breakWord = arm.BREAK();
        if (breakWord != null) {
            return new Stmt.Jump(pos(breakWord.getSymbol()), true);
        }
        final var continueWord = arm.CONTINUE();
        if (continueWord != null) {
            return new Stmt.Jump(pos(continueWord.getSymbol()), false);
        }
        final var op = arm.assignOp();
        if (op != null) {
            return assignment(pos(arm.postfixExpression().start), arm.postfixExpression(), op, arm.expression());
        }
        final var ifCtx = arm.ifStatement();
        if (ifCtx != null) {
            return buildIf(ifCtx);
        }
        return expressionStatement(arm.expression());
    }
    /**
     * `when { a > b -> ...; else -> ... }` where a statement stands: the `if` and `else if` chain it reads as, whose branches
     * narrow as an `if`'s do. As the last statement of a lambda or of a branch of a `when` that gives a value, its branches
     * end with the values, as those of such an `if` may.
     */
    private static Stmt conditionsStatement(WhenExpressionContext ctx) {
        return conditionsChain(conditionArms(ctx), 0);
    }
    private static Stmt conditionsChain(List<ConditionArmContext> arms, int index) {
        final var arm = arms.get(index);
        if (arm.ELSE() != null) {
            return conditionBlock(arm);
        }
        final @Nullable Stmt rest = (index + 1 < arms.size() ? conditionsChain(arms, index + 1) : null);
        return new If(pos(arm.start), buildExpr(arm.expression(0)), conditionBlock(arm), rest);
    }
    private static List<ConditionArmContext> conditionArms(WhenExpressionContext ctx) {
        final var arms = ctx.conditionArm();
        if (arms.isEmpty()) {
            throw new Rejected(pos(ctx.start), "this `when` has no branches; add one for each condition, or an `else ->` branch");
        }
        var i = 0;
        while (i < arms.size() - 1) {
            if (arms.get(i).ELSE() != null) {
                throw new Rejected(pos(arms.get(i).start), "`else` must be the last branch of a `when`");
            }
            i += 1;
        }
        return arms;
    }
    /** The statements of a branch, in braces or not. */
    private static Stmt.Block conditionBlock(ConditionArmContext arm) {
        final var block = arm.block();
        if (block != null) {
            return buildBlock(block);
        }
        final var stmt = conditionStatement(arm);
        return new Block(stmt.pos(), List.of(stmt), pos(Nulls.sure(arm.stop)));
    }
    /** The one statement of a branch without braces, as armStatement reads those of a `when` with a subject. */
    private static Stmt conditionStatement(ConditionArmContext arm) {
        final var body = (arm.ELSE() == null ? 1 : 0);
        final var value = (arm.expression().size() > body ? arm.expression(body) : null);
        final var returnWord = arm.RETURN();
        if (returnWord != null) {
            return new Return(pos(returnWord.getSymbol()), (value == null ? null : buildExpr(value)));
        }
        final var breakWord = arm.BREAK();
        if (breakWord != null) {
            return new Stmt.Jump(pos(breakWord.getSymbol()), true);
        }
        final var continueWord = arm.CONTINUE();
        if (continueWord != null) {
            return new Stmt.Jump(pos(continueWord.getSymbol()), false);
        }
        final var op = arm.assignOp();
        if (op != null) {
            return assignment(pos(arm.postfixExpression().start), arm.postfixExpression(), op, java.util.Objects.requireNonNull(value));
        }
        final var ifCtx = arm.ifStatement();
        if (ifCtx != null) {
            return buildIf(ifCtx);
        }
        return expressionStatement(java.util.Objects.requireNonNull(value));
    }
    /**
     * `when { a > b -> a; else -> b }` that gives a value: the `if` value it reads as, `if (a > b) a else b`, which needs the
     * `else` an `if` value needs, and whose branches each hold the value alone, as those of an `if` value do.
     */
    private static Expr conditionsValue(WhenExpressionContext ctx) {
        final var arms = conditionArms(ctx);
        if (arms.getLast().ELSE() == null) {
            throw new Rejected(pos(ctx.start), "a `when` without a subject that gives a value needs an `else` branch, as an `if` " +
                    "does: `else -> ...`");
        }
        var result = conditionValue(arms.getLast());
        var i = arms.size() - 2;
        while (i >= 0) {
            final var arm = arms.get(i);
            result = new Conditional((i == 0 ? pos(ctx.start) : pos(arm.start)), buildExpr(arm.expression(0)), conditionValue(arm), result);
            i -= 1;
        }
        return result;
    }
    private static Expr conditionValue(ConditionArmContext arm) {
        final var block = arm.block();
        final var ifCtx = arm.ifStatement();
        final var value = (block != null ? blockValue(block) : Nulls.box((ifCtx != null ? ifValue(ifCtx) : null)));
        if (block != null || ifCtx != null) {
            if (value == null) {
                throw new Rejected(pos(arm.ARROW().getSymbol()), "a branch of a `when` without a subject that gives a value holds the " +
                        "value alone, in braces or not, as a branch of an `if` value does; do the rest before the `when`");
            }
            return value;
        }
        final var jump = Nulls.or(arm.RETURN(), () -> Nulls.or(arm.BREAK(), () -> arm.CONTINUE()));
        if (jump != null || arm.assignOp() != null) {
            throw new Rejected(pos(arm.ARROW().getSymbol()), "each branch of a `when` without a subject that gives a value is a value, " +
                    "as a branch of an `if` value is; a `when` statement may jump or assign instead");
        }
        return buildExpr(arm.expression((arm.ELSE() == null ? 1 : 0)));
    }
    private static Expr.Cond buildCondition(WhenConditionContext condition) {
        if (condition.IS() != null) {
            final var type = condition.qualifiedName();
            return new Cond(pos(condition.start), new TypeRef(pos(type.start), type.getText(), List.of(), false, List.of()), null);
        }
        return new Cond(pos(condition.start), null, new Literal(pos(condition.start), condition.getText()));
    }
    private static Expr.Lambda buildLambda(LambdaContext ctx) {
        final var params = new ArrayList<Expr.Param>();
        for (final var p : ctx.lambdaParam()) {
            params.add(new Param(pos(p.start), nameOf(p.identifier()), typeOrNull(p.type()), List.of()));
        }
        return new Lambda(pos(ctx.start), params, ctx.ARROW() != null, buildStatements(ctx.statement()), pos(Nulls.sure(ctx.stop)));
    }
    private static @Nullable TypeRef typeOrNull(@Nullable TypeContext ctx) {
        if (ctx == null) {
            return null;
        }
        return buildType(ctx);
    }
    private static TypeRef buildType(TypeContext ctx) {
        final var args = Nulls.stream(ctx.typeArg()).map(Nulls.asGiven(t -> buildTypeArg(t))).toList();
        return new TypeRef(pos(ctx.start), ctx.qualifiedName().getText(), args, ctx.QUESTION() != null, List.of());
    }
    private static TypeRef buildTypeArg(TypeArgContext ctx) {
        final var type = ctx.type();
        if (type == null) {
            return new TypeRef(pos(ctx.start), TypeRef.ANY, List.of(), false, List.of());
        }
        final var built = buildType(type);
        return new TypeRef(built.pos(), built.name(), built.args(), built.nullable(), buildAnnotations(ctx.annotation()));
    }
    private static String nameOf(IdentifierContext ctx) {
        return ctx.getText();
    }
}

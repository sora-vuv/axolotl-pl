package org.axl.intellij.actions;

import com.intellij.codeInsight.ExceptionUtil;
import com.intellij.psi.CommonClassNames;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiAnnotationMemberValue;
import com.intellij.psi.PsiArrayInitializerMemberValue;
import com.intellij.psi.PsiArrayType;
import com.intellij.psi.PsiAssignmentExpression;
import com.intellij.psi.PsiBinaryExpression;
import com.intellij.psi.PsiBlockStatement;
import com.intellij.psi.PsiBreakStatement;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassObjectAccessExpression;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiCodeBlock;
import com.intellij.psi.PsiCaseLabelElement;
import com.intellij.psi.PsiComment;
import com.intellij.psi.PsiConditionalExpression;
import com.intellij.psi.PsiContinueStatement;
import com.intellij.psi.PsiDeclarationStatement;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiEllipsisType;
import com.intellij.psi.PsiEnumConstant;
import com.intellij.psi.PsiExpression;
import com.intellij.psi.PsiExpressionList;
import com.intellij.psi.PsiExpressionStatement;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiForStatement;
import com.intellij.psi.PsiForeachStatement;
import com.intellij.psi.PsiIfStatement;
import com.intellij.psi.PsiJavaCodeReferenceElement;
import com.intellij.psi.PsiImportStatement;
import com.intellij.psi.PsiImportStaticStatement;
import com.intellij.psi.PsiInstanceOfExpression;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiLambdaExpression;
import com.intellij.psi.PsiLiteralExpression;
import com.intellij.psi.PsiLocalVariable;
import com.intellij.psi.PsiMember;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiMethodCallExpression;
import com.intellij.psi.PsiMethodReferenceExpression;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.PsiModifierList;
import com.intellij.psi.PsiModifierListOwner;
import com.intellij.psi.PsiNameValuePair;
import com.intellij.psi.PsiNewExpression;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.PsiParenthesizedExpression;
import com.intellij.psi.PsiPatternVariable;
import com.intellij.psi.PsiPolyadicExpression;
import com.intellij.psi.PsiPrefixExpression;
import com.intellij.psi.PsiPrimitiveType;
import com.intellij.psi.PsiRecordComponent;
import com.intellij.psi.PsiReferenceExpression;
import com.intellij.psi.PsiResourceList;
import com.intellij.psi.PsiResourceListElement;
import com.intellij.psi.PsiResourceVariable;
import com.intellij.psi.PsiReturnStatement;
import com.intellij.psi.PsiStatement;
import com.intellij.psi.PsiSuperExpression;
import com.intellij.psi.PsiSwitchBlock;
import com.intellij.psi.PsiSwitchExpression;
import com.intellij.psi.PsiSwitchLabeledRuleStatement;
import com.intellij.psi.PsiSwitchStatement;
import com.intellij.psi.PsiThisExpression;
import com.intellij.psi.PsiThrowStatement;
import com.intellij.psi.PsiTryStatement;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiTypeParameter;
import com.intellij.psi.PsiTypeParameterListOwner;
import com.intellij.psi.PsiTypeTestPattern;
import com.intellij.psi.PsiTypes;
import com.intellij.psi.PsiUnaryExpression;
import com.intellij.psi.PsiVariable;
import com.intellij.psi.PsiWildcardType;
import com.intellij.psi.PsiWhileStatement;
import com.intellij.psi.PsiWhiteSpace;
import com.intellij.psi.JavaRecursiveElementVisitor;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.searches.ReferencesSearch;
import com.intellij.psi.util.InheritanceUtil;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.psi.util.PsiUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.Translator;

/**
 * Converts the subset of Java that maps one to one: a class with static methods and fields and
 * nested records, enums, interfaces and classes, or one record, enum, interface or class, with
 * their annotations and type parameters; a class may extend a Java class, a record or class have
 * constructors that call `this(...)`, a record have methods and an enum fields and methods. A method
 * may declare checked exceptions, which `@Throws` writes. Bodies use locals, `if`, `while`, `for` over
 * a collection or counting up to a bound that does not change, `break`, `continue`, `return`, `throw`,
 * `switch` with arrows, `try` with a resource and a `catch`, `instanceof`, `?:`, class literals,
 * lambdas and method references.
 */
final class JavaToAxolotl {

    /** Thrown for code outside the subset. */
    static final class Unsupported extends RuntimeException {
        Unsupported(String message) {
            super(message);
        }
    }

    private static final Map<String, String> PRIMITIVES = Map.of("int", "Int", "long", "Long", "boolean", "Boolean",
            "float", "Float", "double", "Double", "void", "");
    private static final Map<String, String> BOXED = Map.of("java.lang.Integer", "Int?", "java.lang.Long", "Long?",
            "java.lang.Boolean", "Boolean?", "java.lang.Float", "Float?", "java.lang.Double", "Double?");
    private static final Set<String> KEYWORDS = Set.of("package", "import", "fn", "val", "var", "private", "return",
            "if", "else", "while", "for", "is", "when", "class", "interface", "sealed", "try", "attempt", "true", "false",
            "null");
    private static final Set<String> OPERATORS = Set.of("+", "-", "*", "/", "%", "==", "!=", "<", "<=", ">", ">=",
            "&&", "||");
    private static final Set<String> ASSIGNMENTS = Set.of("=", "+=", "-=", "*=", "/=", "%=");
    // Nullness annotations other than `Nullable` say what Axolotl code says anyway.
    private static final Set<String> NULLNESS = Set.of("Nullable", "NonNull", "NotNull", "Nonnull", "NullMarked", "NullUnmarked");
    // Where nullness annotations come from, as the translator knows them; Bean Validation's `@NotNull` is a check at run
    // time, which `?` does not replace.
    private static final Set<String> NULLNESS_PACKAGES = Set.of("org.jspecify.annotations", "org.jetbrains.annotations",
            "javax.annotation", "jakarta.annotation", "org.checkerframework.checker.nullness.qual",
            "org.checkerframework.checker.nullness.compatqual", "android.annotation", "androidx.annotation",
            "android.support.annotation", "org.springframework.lang", "lombok", "edu.umd.cs.findbugs.annotations",
            "org.eclipse.jdt.annotation", "reactor.util.annotation");
    // Annotations whose framework sets the field after it makes the object, which Axolotl writes as a `late var`.
    private static final Set<String> INJECTING = Set.of("org.mockito.Mock", "org.springframework.beans.factory.annotation.Autowired",
            "jakarta.inject.Inject", "javax.inject.Inject", "com.google.inject.Inject",
            "org.springframework.boot.test.mock.mockito.MockBean",
            "org.springframework.test.context.bean.override.mockito.MockitoBean", "picocli.CommandLine.Spec",
            "picocli.CommandLine.ParentCommand");
    // JUnit's test and lifecycle methods, whose `throws` Axolotl writes for them.
    private static final Set<String> TEST_METHODS = Set.of("org.junit.jupiter.api.Test",
            "org.junit.jupiter.params.ParameterizedTest", "org.junit.jupiter.api.RepeatedTest", "org.junit.jupiter.api.TestFactory",
            "org.junit.jupiter.api.TestTemplate", "org.junit.jupiter.api.BeforeEach", "org.junit.jupiter.api.AfterEach",
            "org.junit.jupiter.api.BeforeAll", "org.junit.jupiter.api.AfterAll", "org.junit.Test", "org.junit.Before",
            "org.junit.After");

    private final StringBuilder out = new StringBuilder();
    private PsiJavaFile source;
    private String packageName;
    // Pattern variables, which Axolotl writes as the tested name: `o instanceof String s` makes `s` read `o`.
    private final Map<PsiVariable, String> renamed = new HashMap<>();
    // The nesting of the statement being converted, for the arms of a `when` inside an expression.
    private int depth;
    // Imported types by simple name: the file's imports and those the converted types need.
    private final Map<String, String> importedTypes = new HashMap<>();
    private final List<String> addedImports = new ArrayList<>();
    private final Set<PsiComment> keptComments = new HashSet<>();

    static String convert(PsiJavaFile file) {
        PsiClass[] classes = file.getClasses();
        if (classes.length != 1) {
            throw new Unsupported("the file must contain exactly one class");
        }
        JavaToAxolotl converter = new JavaToAxolotl();
        String axl = converter.file(file, classes[0]);
        converter.rejectLostComments(file);
        rejectErrors(file, axl);
        return axl;
    }

    /** Comments in places Axolotl has no counterpart for, such as inside an expression. */
    private void rejectLostComments(PsiJavaFile file) {
        for (PsiComment comment : PsiTreeUtil.findChildrenOfType(file, PsiComment.class)) {
            if (!keptComments.contains(comment)) {
                throw new Unsupported("a comment cannot be kept: " + comment.getText().lines().findFirst().orElse(""));
            }
        }
    }

    /** What the conversion cannot see, such as reserved names and the order of values, the translator checks. */
    private static void rejectErrors(PsiJavaFile file, String axl) {
        String name = file.getName().replaceFirst("\\.java$", ".axl");
        String sourcePath = file.getPackageName().replace('.', '/') + "/" + name;
        for (AxlDiagnostic diagnostic : Translator.translate(sourcePath, name, axl).diagnostics()) {
            if (diagnostic.isError()) {
                throw new Unsupported(diagnostic.message());
            }
        }
    }

    static boolean isConvertible(PsiJavaFile file) {
        try {
            convert(file);
            return true;
        } catch (Unsupported e) {
            return false;
        }
    }

    private String file(PsiJavaFile file, PsiClass cls) {
        if (file.getPackageName().isEmpty()) {
            throw new Unsupported("classes in the default package have no Axolotl form");
        }
        if (cls.getInitializers().length > 0) {
            throw new Unsupported("initializer blocks have no Axolotl form");
        }
        source = file;
        packageName = file.getPackageName();
        // Comments of the file and of the class describe the .axl file, so they go first.
        for (PsiElement child : file.getChildren()) {
            if (child instanceof PsiComment comment) {
                keep(comment);
                out.append(comment.getText()).append("\n");
            }
        }
        for (PsiElement child = cls.getFirstChild(); child != cls.getLBrace(); child = child.getNextSibling()) {
            if (child instanceof PsiComment comment) {
                keep(comment);
                out.append(comment.getText()).append("\n");
            }
        }
        out.append("package ").append(qualifiedName(packageName)).append("\n");
        if (file.getImportList() != null) {
            for (PsiImportStatement imp : file.getImportList().getImportStatements()) {
                if (imp.isOnDemand()) {
                    throw new Unsupported("on-demand imports have no Axolotl form");
                }
                if (isNullness(imp.getQualifiedName())) {
                    // The generated Java has its own: another `Nullable` would replace JSpecify's.
                    continue;
                }
                out.append("import ").append(qualifiedName(imp.getQualifiedName())).append("\n");
                importedTypes.put(imp.getQualifiedName().substring(imp.getQualifiedName().lastIndexOf('.') + 1),
                        imp.getQualifiedName());
            }
            for (PsiImportStaticStatement imp : file.getImportList().getImportStaticStatements()) {
                PsiClass target = imp.resolveTargetClass();
                if (imp.isOnDemand() || target == null) {
                    throw new Unsupported("on-demand static imports have no Axolotl form");
                }
                // An overloaded method does not resolve to a single element.
                String keyword = target.findMethodsByName(imp.getReferenceName(), true).length > 0 ? "fn" : "val";
                out.append("import ").append(keyword).append(" ").append(qualifiedName(target.getQualifiedName()))
                        .append(".").append(name(imp.getReferenceName())).append("\n");
            }
        }
        int importsEnd = out.length();
        if (isStaticHolder(cls)) {
            if (!annotations(cls, "").isEmpty()) {
                throw new Unsupported("the class of a file takes no annotations in Axolotl");
            }
            if (cls.hasTypeParameters()) {
                throw new Unsupported("the class of a file takes no type parameters in Axolotl");
            }
            staticMembers(cls, true);
        } else {
            typeDeclaration(cls);
            staticMembers(cls, false);
        }
        out.insert(importsEnd, addedImports.stream().map(name -> "import " + qualifiedName(name) + "\n")
                .collect(Collectors.joining()));
        return out.toString();
    }

    /** A class that only holds static members and nested types, which the file's class becomes. */
    private static boolean isStaticHolder(PsiClass cls) {
        if (cls.isInterface() || cls.isEnum() || cls.isRecord() || cls.getImplementsListTypes().length > 0 || explicitlyExtends(cls)) {
            return false;
        }
        boolean instanceFields = Arrays.stream(cls.getFields()).anyMatch(f -> !f.hasModifierProperty(PsiModifier.STATIC));
        boolean instanceMethods = Arrays.stream(cls.getMethods())
                .anyMatch(m -> !m.hasModifierProperty(PsiModifier.STATIC) && !isPrivateConstructor(m));
        return !instanceFields && !instanceMethods;
    }

    /** A constructor that only prevents instances. */
    private static boolean isPrivateConstructor(PsiMethod method) {
        return method.isConstructor() && method.getParameterList().isEmpty() && method.getBody() != null
                && method.getBody().isEmpty();
    }

    /**
     * The static fields and methods of a class, which become top-level values and functions; with
     * nested, also its nested types. The members of a type the file is named after stay in it.
     */
    private void staticMembers(PsiClass cls, boolean nested) {
        for (PsiElement member = cls.getLBrace(); member != null; member = member.getNextSibling()) {
            switch (member) {
                case PsiField field when field.hasModifierProperty(PsiModifier.STATIC) && !(field instanceof PsiEnumConstant) ->
                        field(field, cls);
                case PsiMethod method when method.hasModifierProperty(PsiModifier.STATIC) || isPrivateConstructor(method) && nested ->
                        function(method, 0);
                case PsiClass type when nested -> typeDeclaration(type);
                case PsiComment comment when nested -> {
                    keep(comment);
                    out.append("\n").append(comment.getText()).append("\n");
                }
                default -> { }
            }
        }
    }

    private void typeDeclaration(PsiClass type) {
        if (type.getInitializers().length > 0) {
            throw new Unsupported("initializer blocks have no Axolotl form");
        }
        if (type.getContainingClass() != null && !type.hasModifierProperty(PsiModifier.STATIC)) {
            throw new Unsupported("inner classes have no Axolotl form; make them static");
        }
        out.append("\n");
        leadingComments(type);
        out.append(annotations(type, "\n")).append(visibility(type));
        if (type.isRecord()) {
            record(type);
        } else if (type.isEnum()) {
            enumeration(type);
        } else if (type.isInterface()) {
            interfaceDeclaration(type);
        } else {
            classDeclaration(type);
        }
    }

    /** Records and enums extend `Record` and `Enum` without saying so. */
    private static boolean explicitlyExtends(PsiClass type) {
        return type.getExtendsList() != null && type.getExtendsList().getReferencedTypes().length > 0;
    }

    /**
     * A record is a data class; the methods of its body, written in the source, become the methods of the data class,
     * and its constructors that only call `this(...)` the constructors of its body.
     */
    private void record(PsiClass type) {
        if (!PsiTreeUtil.getChildrenOfAnyType(type, PsiField.class, PsiClass.class).isEmpty()) {
            throw new Unsupported("records with fields or nested types have no Axolotl form");
        }
        List<PsiMethod> methods = PsiTreeUtil.getChildrenOfTypeAsList(type, PsiMethod.class);
        for (PsiMethod method : methods) {
            if (method.hasModifierProperty(PsiModifier.STATIC)) {
                throw new Unsupported("records with static methods have no Axolotl form");
            }
            if (method.isConstructor() && delegation(method) == null) {
                throw new Unsupported("a constructor of a record only calls `this(...)` in Axolotl");
            }
        }
        out.append("data class ").append(name(type.getName())).append(typeParameters(type)).append("(");
        PsiRecordComponent[] components = type.getRecordComponents();
        for (int i = 0; i < components.length; i++) {
            out.append(i == 0 ? "" : ", ").append(annotations(components[i], " ")).append("val ").append(name(components[i].getName()))
                    .append(": ").append(withNullable(type(components[i].getType()), nullable(components[i])));
        }
        out.append(")").append(supertypes(type.getImplementsListTypes()));
        if (methods.isEmpty()) {
            out.append("\n");
            return;
        }
        out.append(" {\n");
        int body = out.length();
        for (PsiMethod method : methods) {
            if (method.isConstructor()) {
                delegatingConstructor(method, 1);
            } else {
                function(method, 1);
            }
        }
        // Each method starts with a blank line; the first follows the brace directly.
        out.deleteCharAt(body);
        out.append("}\n");
    }

    /**
     * An enum with constants, maybe with fields: `enum Planet(val mass: Double) { EARTH(5.97e24) }`.
     * Its one constructor sets each field from the parameter of the same name, and the constants
     * give the arguments. Its interfaces follow a colon and its methods the constants. Static methods,
     * nested types and constants with bodies have no Axolotl form.
     */
    private void enumeration(PsiClass type) {
        // The methods written in the source: `getMethods()` adds `values()` and `valueOf()` to every enum.
        List<PsiMethod> written = PsiTreeUtil.getChildrenOfTypeAsList(type, PsiMethod.class);
        if (type.getInnerClasses().length > 0 || written.stream().anyMatch(m -> !m.isConstructor() && m.hasModifierProperty(PsiModifier.STATIC))) {
            throw new Unsupported("enums with static methods or nested types have no Axolotl form");
        }
        List<PsiField> fields = constructorFields(type, "an enum");
        for (PsiField field : type.getFields()) {
            if (field instanceof PsiEnumConstant) {
                continue;
            }
            if (field.hasModifierProperty(PsiModifier.STATIC) || !fields.contains(field)) {
                throw new Unsupported("every field of an enum is set by its constructor in Axolotl: " + field.getName());
            }
            if (!field.hasModifierProperty(PsiModifier.FINAL) || field.hasModifierProperty(PsiModifier.PRIVATE)) {
                throw new Unsupported("the fields of an enum are public `val`s in Axolotl: " + field.getName());
            }
        }
        List<String> constants = new ArrayList<>();
        for (PsiField field : type.getFields()) {
            if (!(field instanceof PsiEnumConstant constant)) {
                continue;
            }
            if (constant.getInitializingClass() != null) {
                throw new Unsupported("enum constants with bodies have no Axolotl form");
            }
            if (!annotations(constant, " ").isEmpty()) {
                throw new Unsupported("enum constants take no annotations in Axolotl");
            }
            PsiExpressionList arguments = constant.getArgumentList();
            int given = arguments == null ? 0 : arguments.getExpressionCount();
            if (given != fields.size()) {
                throw new Unsupported("every constant of an enum gives a value for each field in Axolotl: " + constant.getName());
            }
            constants.add(name(constant.getName()) + (given == 0 ? "" : arguments(arguments)));
        }
        out.append("enum ").append(name(type.getName()));
        if (!fields.isEmpty()) {
            out.append(fields.stream().map(f -> annotations(f, " ") + "val " + name(f.getName()) + ": " + type(f, type))
                    .collect(Collectors.joining(", ", "(", ")")));
        }
        out.append(supertypes(type.getImplementsListTypes()));
        List<PsiMethod> methods = written.stream().filter(m -> !m.isConstructor()).toList();
        if (methods.isEmpty()) {
            out.append(" { ").append(String.join(", ", constants)).append(" }\n");
            return;
        }
        out.append(" {\n    ").append(String.join(", ", constants)).append(";\n");
        for (PsiMethod method : methods) {
            function(method, 1);
        }
        out.append("}\n");
    }

    /**
     * An interface whose methods take nothing and give a value, which its implementations provide, and whose other
     * methods are signatures or have a body: default and private methods.
     */
    private void interfaceDeclaration(PsiClass type) {
        boolean sealed = type.hasModifierProperty(PsiModifier.SEALED);
        for (PsiClassType permitted : type.getPermitsListTypes()) {
            PsiClass cls = permitted.resolve();
            if (cls == null || !Objects.equals(PsiUtil.getPackageName(cls), PsiUtil.getPackageName(type))) {
                throw new Unsupported("a sealed interface is implemented in its own package in Axolotl");
            }
        }
        out.append(sealed ? "sealed " : "").append("interface ").append(name(type.getName())).append(typeParameters(type))
                .append(supertypes(type.getExtendsList() == null ? PsiClassType.EMPTY_ARRAY : type.getExtendsList().getReferencedTypes()))
                .append(" {\n");
        for (PsiElement member : PsiTreeUtil.getChildrenOfAnyType(type, PsiMethod.class, PsiField.class, PsiClass.class)) {
            if (!(member instanceof PsiMethod method) || method.hasModifierProperty(PsiModifier.STATIC)) {
                throw new Unsupported("interfaces have only values and methods in Axolotl: "
                        + "no static methods, constants or nested types");
            }
            if (method.getBody() != null) {
                function(method, 1);
                continue;
            }
            leadingComments(method, "    ");
            String thrown = throwsAnnotation(method);
            // A method that takes nothing and gives a result is read as a value, which a property or such a method satisfies;
            // a value cannot carry `@Throws`.
            boolean value = method.getParameterList().isEmpty() && !PsiTypes.voidType().equals(method.getReturnType())
                    && !method.hasTypeParameters() && thrown.isEmpty();
            out.append("    ").append(annotations(method, " ")).append(thrown.isEmpty() ? "" : thrown + " ");
            if (value) {
                out.append("val ").append(name(method.getName())).append(": ")
                        .append(withNullable(type(method.getReturnType()), nullable(method))).append("\n");
            } else {
                abstractMethod(method);
            }
        }
        out.append("}\n");
    }

    /**
     * A class whose one constructor sets each field it takes from the parameter of the same name.
     * Those fields are the parameters of the Axolotl class, the others its properties. A class that
     * extends a Java class passes the arguments of its `super(...)` call after the colon.
     */
    private void classDeclaration(PsiClass type) {
        List<PsiField> parameters = constructorFields(type, "a class");
        PsiMethod primary = primaryConstructor(type);
        String thrown = primary == null ? "" : throwsAnnotation(primary);
        String modifiers = primary == null ? "" : annotations(primary, " ") + (thrown.isEmpty() ? "" : thrown + " ") + visibility(primary);
        out.append("class ").append(name(type.getName())).append(typeParameters(type));
        if (!modifiers.isEmpty()) {
            out.append(" ").append(modifiers).append("constructor");
        }
        for (int i = 0; i < parameters.size(); i++) {
            PsiField field = parameters.get(i);
            if (field.hasModifierProperty(PsiModifier.PRIVATE)) {
                throw new Unsupported("the fields a constructor sets are public in Axolotl: " + field.getName());
            }
            // The field and the constructor parameter are one declaration in Axolotl, which takes both their annotations.
            PsiParameter parameter = primary.getParameterList().getParameters()[i];
            out.append(i == 0 ? "(" : ", ").append(annotations(field, " ")).append(annotations(parameter, " "))
                    .append(field.hasModifierProperty(PsiModifier.FINAL) ? "val " : "var ")
                    .append(name(field.getName())).append(": ").append(type(field, type));
        }
        out.append(parameters.isEmpty() ? (modifiers.isEmpty() ? "" : "()") : ")").append(supertypes(type)).append(" {\n");
        for (PsiField field : type.getFields()) {
            if (field.hasModifierProperty(PsiModifier.STATIC)) {
                if (type.getContainingClass() != null) {
                    throw new Unsupported("static members of nested classes have no Axolotl form");
                }
            } else if (!parameters.contains(field)) {
                property(field, type);
            }
        }
        for (PsiMethod constructor : type.getConstructors()) {
            if (delegation(constructor) != null) {
                delegatingConstructor(constructor, 1);
            }
        }
        for (PsiMethod method : type.getMethods()) {
            if (method.hasModifierProperty(PsiModifier.STATIC) && type.getContainingClass() != null) {
                throw new Unsupported("static members of nested classes have no Axolotl form");
            }
            if (!method.isConstructor() && !method.hasModifierProperty(PsiModifier.STATIC)) {
                function(method, 1);
            }
        }
        out.append("}\n");
    }

    /**
     * A constructor that passes its values on, `constructor(a: Int) = this(a, 0)`; it has no other statement. In a class or
     * a data class, at depth 1.
     */
    private void delegatingConstructor(PsiMethod constructor, int depth) {
        String indent = "    ".repeat(depth);
        out.append("\n");
        leadingComments(constructor, indent);
        PsiTreeUtil.findChildrenOfType(constructor, PsiComment.class).forEach(this::keep);
        out.append(indent).append(annotations(constructor, "\n" + indent));
        String thrown = throwsAnnotation(constructor);
        out.append(thrown.isEmpty() ? "" : thrown + "\n" + indent).append(visibility(constructor)).append("constructor(");
        PsiParameter[] params = constructor.getParameterList().getParameters();
        for (int i = 0; i < params.length; i++) {
            out.append(i == 0 ? "" : ", ").append(parameter(params[i]));
        }
        out.append(") = this").append(arguments(delegation(constructor).getArgumentList())).append("\n");
    }

    /**
     * `: Thread(name), Runnable`: the Java class a class extends, with the arguments of the `super(...)`
     * call of its constructor, and the interfaces it implements.
     */
    private String supertypes(PsiClass type) {
        List<String> names = new ArrayList<>();
        PsiClassType[] extended = type.getExtendsListTypes();
        if (extended.length > 0) {
            PsiMethod primary = primaryConstructor(type);
            PsiMethodCallExpression call = primary == null ? null : superCall(primary);
            names.add(classType(extended[0]) + (call == null ? "()" : arguments(call.getArgumentList())));
        }
        Arrays.stream(type.getImplementsListTypes()).map(this::classType).forEach(names::add);
        return names.isEmpty() ? "" : " : " + String.join(", ", names);
    }

    /** The `super(...)` call that starts a constructor, or null. */
    private static PsiMethodCallExpression superCall(PsiMethod constructor) {
        PsiStatement[] statements = constructor.getBody() == null ? PsiStatement.EMPTY_ARRAY : constructor.getBody().getStatements();
        return statements.length == 0 ? null : superCall(statements[0]);
    }

    /** The `super(...)` call a statement makes, or null for other statements. */
    private static PsiMethodCallExpression superCall(PsiStatement statement) {
        return statement instanceof PsiExpressionStatement expr && expr.getExpression() instanceof PsiMethodCallExpression call
                && call.getMethodExpression().textMatches("super") ? call : null;
    }

    /** A constructor that only passes its values on: `this(...)` and nothing else; its call, or null. */
    private static PsiMethodCallExpression delegation(PsiMethod constructor) {
        PsiStatement[] statements = constructor.getBody() == null ? PsiStatement.EMPTY_ARRAY : constructor.getBody().getStatements();
        return statements.length == 1 && statements[0] instanceof PsiExpressionStatement expr
                && expr.getExpression() instanceof PsiMethodCallExpression call && call.getMethodExpression().textMatches("this") ? call : null;
    }

    /** The constructor whose parameters are the class's, or null for a class without one. */
    private static PsiMethod primaryConstructor(PsiClass type) {
        return Arrays.stream(type.getConstructors()).filter(c -> delegation(c) == null).findFirst().orElse(null);
    }

    /**
     * `@Throws(IOException.class)` for the checked exceptions a method or constructor declares, `@Throws({ A.class, B.class })`
     * for several; empty when it declares none. A JUnit test method declares none in Axolotl.
     */
    private String throwsAnnotation(PsiMethod method) {
        if (isTestMethod(method)) {
            return "";
        }
        List<String> classes = new ArrayList<>();
        for (PsiClassType thrown : method.getThrowsList().getReferencedTypes()) {
            if (ExceptionUtil.isUncheckedException(thrown)) {
                continue;
            }
            if (thrown.resolve() instanceof PsiTypeParameter) {
                throw new Unsupported("a type parameter in a throws clause has no Axolotl form: " + thrown.getPresentableText());
            }
            if (!(thrown.resolve() instanceof PsiClass exception)) {
                throw new Unsupported("unknown type: " + thrown.getPresentableText());
            }
            classes.add(className(exception) + ".class");
        }
        return classes.isEmpty() ? "" : classes.size() == 1 ? "@Throws(" + classes.getFirst() + ")"
                : "@Throws({ " + String.join(", ", classes) + " })";
    }

    private static boolean isTestMethod(PsiMethod method) {
        return Arrays.stream(method.getModifierList().getAnnotations()).anyMatch(a -> TEST_METHODS.contains(a.getQualifiedName()));
    }

    /**
     * The fields the constructor sets from its parameters, in the order of the parameters; a
     * `super(...)` call may come first. kind: what has the constructor, for the message.
     */
    private List<PsiField> constructorFields(PsiClass type, String kind) {
        PsiMethod[] constructors = type.getConstructors();
        List<PsiMethod> primary = Arrays.stream(constructors).filter(c -> delegation(c) == null).toList();
        // Only a class has constructors that call `this(...)`; one of its constructors makes its parameters.
        boolean delegating = primary.size() < constructors.length;
        if (primary.size() > 1 || delegating && (primary.isEmpty() || !kind.equals("a class"))
                || primary.size() == 1 && primary.getFirst().getBody() == null) {
            throw new Unsupported(kind + " has one constructor in Axolotl");
        }
        List<PsiField> fields = new ArrayList<>();
        if (primary.isEmpty()) {
            return fields;
        }
        PsiMethod constructor = primary.getFirst();
        Map<PsiParameter, PsiField> set = new HashMap<>();
        PsiStatement[] statements = constructor.getBody().getStatements();
        for (int i = superCall(constructor) == null ? 0 : 1; i < statements.length; i++) {
            PsiField field = fieldSetFromParameter(statements[i], type, constructor, set);
            if (field == null) {
                throw new Unsupported("a constructor only sets fields from its parameters in Axolotl");
            }
        }
        for (PsiParameter parameter : constructor.getParameterList().getParameters()) {
            if (!set.containsKey(parameter)) {
                throw new Unsupported("every parameter of a constructor sets a field in Axolotl");
            }
            fields.add(set.get(parameter));
        }
        PsiTreeUtil.findChildrenOfType(constructor, PsiComment.class).forEach(this::keep);
        return fields;
    }

    /** `this.name = name;`: the field, which is also recorded by its parameter; null for other statements. */
    private static PsiField fieldSetFromParameter(PsiStatement statement, PsiClass type, PsiMethod constructor,
                                                  Map<PsiParameter, PsiField> set) {
        if (!(statement instanceof PsiExpressionStatement expr) || !(expr.getExpression() instanceof PsiAssignmentExpression assign)
                || !assign.getOperationSign().getText().equals("=")
                || !(assign.getLExpression() instanceof PsiReferenceExpression target)
                || !(target.resolve() instanceof PsiField field) || field.getContainingClass() != type
                || field.hasModifierProperty(PsiModifier.STATIC) || field.getInitializer() != null
                || !(assign.getRExpression() instanceof PsiReferenceExpression value)
                || !(value.resolve() instanceof PsiParameter parameter) || parameter.getDeclarationScope() != constructor
                || !parameter.getName().equals(field.getName()) || set.containsKey(parameter)) {
            return null;
        }
        set.put(parameter, field);
        return field;
    }

    /**
     * A field with an initializer; Java runs initializers before the constructor, so they cannot read other fields. A field
     * that a framework sets, such as `@Mock private Foo foo;`, is a `late var`.
     */
    private void property(PsiField field, PsiClass type) {
        if (field.getInitializer() == null) {
            lateProperty(field, type);
            return;
        }
        boolean readsFields = PsiTreeUtil.findChildrenOfType(field.getInitializer(), PsiReferenceExpression.class).stream()
                .anyMatch(ref -> ref.resolve() instanceof PsiField other && !other.hasModifierProperty(PsiModifier.STATIC));
        if (readsFields) {
            throw new Unsupported("a field initializer that reads other fields has no Axolotl form");
        }
        leadingComments(field);
        out.append("    ").append(annotations(field, "\n    ")).append(visibility(field))
                .append(field.hasModifierProperty(PsiModifier.FINAL) ? "val " : "var ")
                .append(name(field.getName())).append(": ").append(type(field, type)).append(" = ")
                .append(expression(field.getInitializer())).append("\n");
    }

    private void lateProperty(PsiField field, PsiClass type) {
        String written = type(field, type);
        if (field.hasModifierProperty(PsiModifier.FINAL) || field.getType() instanceof PsiPrimitiveType || written.endsWith("?")
                || field.getModifierList() == null || Arrays.stream(field.getModifierList().getAnnotations())
                        .noneMatch(a -> INJECTING.contains(a.getQualifiedName()))) {
            throw new Unsupported("a field the constructor does not set needs an initializer");
        }
        leadingComments(field);
        out.append("    ").append(annotations(field, "\n    ")).append(visibility(field)).append("late var ")
                .append(name(field.getName())).append(": ").append(written).append("\n");
    }

    private String supertypes(PsiClassType[] types) {
        if (types.length == 0) {
            return "";
        }
        return Arrays.stream(types).map(this::classType).collect(Collectors.joining(", ", " : ", ""));
    }

    private void field(PsiField field, PsiClass cls) {
        if (!field.hasModifierProperty(PsiModifier.STATIC) || !field.hasModifierProperty(PsiModifier.FINAL)
                || field.getInitializer() == null) {
            throw new Unsupported("only static final fields are converted");
        }
        out.append("\n");
        leadingComments(field);
        out.append(annotations(field, "\n")).append(visibility(field)).append("val ")
                .append(name(field.getName())).append(": ").append(type(field, cls)).append(" = ")
                .append(expression(field.getInitializer())).append("\n");
    }

    /** The signature of a method an interface requires: `fn add(text: String) -> Int`. */
    private void abstractMethod(PsiMethod method) {
        out.append("fn ").append(name(method.getName())).append(typeParameters(method)).append("(");
        PsiParameter[] params = method.getParameterList().getParameters();
        for (int i = 0; i < params.length; i++) {
            out.append(i == 0 ? "" : ", ").append(parameter(params[i]));
        }
        out.append(")");
        String returns = type(method.getReturnType());
        if (!returns.isEmpty()) {
            out.append(" -> ").append(method.getReturnType() instanceof PsiPrimitiveType ? returns
                    : withNullable(returns, nullable(method)));
        }
        out.append("\n");
    }

    /** `name: Type`, or `vararg name: Type` for Java's `Type... name`, whose values the function reads as a list. */
    private String parameter(PsiParameter parameter) {
        PsiType type = parameter.getType();
        boolean vararg = parameter.isVarArgs() && type instanceof PsiEllipsisType;
        PsiType values = vararg ? ((PsiEllipsisType) type).getComponentType() : type;
        return annotations(parameter, " ") + (vararg ? "vararg " : "") + name(parameter.getName()) + ": "
                + withNullable(type(values), nullable(parameter));
    }

    /** A static method as a function, at depth 0; a method of a class, at depth 1. */
    private void function(PsiMethod method, int depth) {
        if (isPrivateConstructor(method)) {
            // A constructor that only prevents instances goes away, and with it what its comments say.
            PsiTreeUtil.findChildrenOfType(method, PsiComment.class).forEach(this::keep);
            return;
        }
        if (method.getBody() == null) {
            throw new Unsupported("abstract and native methods have no Axolotl form");
        }
        boolean test = isTestMethod(method);
        String thrown = throwsAnnotation(method);
        boolean main = method.getName().equals("main") && method.getParameterList().getParametersCount() == 1
                && method.getParameterList().getParameters()[0].getType().getCanonicalText().equals("java.lang.String[]");
        if (main && isUsed(method.getParameterList().getParameters()[0], method.getBody())) {
            throw new Unsupported("`fn main()` has no command-line arguments");
        }
        String indent = "    ".repeat(depth);
        out.append("\n");
        leadingComments(method, indent);
        // A method that overrides one of a Java class stays public, whatever Java allowed it: Axolotl overrides by name.
        // So does a test method, which JUnit does not run when it is private.
        String visibility = method.findSuperMethods().length > 0 || test ? "" : visibility(method);
        out.append(indent).append(annotations(method, "\n" + indent)).append(thrown.isEmpty() ? "" : thrown + "\n" + indent)
                .append(visibility).append("fn ")
                .append(name(method.getName())).append(typeParameters(method)).append("(");
        if (!main) {
            PsiParameter[] params = method.getParameterList().getParameters();
            for (int i = 0; i < params.length; i++) {
                out.append(i == 0 ? "" : ", ").append(parameter(params[i]));
            }
        }
        out.append(")");
        boolean nullable = nullable(method) || returnsNull(method);
        String returns = type(method.getReturnType());
        if (!returns.isEmpty() && !(method.getReturnType() instanceof PsiPrimitiveType)) {
            returns = withNullable(returns, nullable);
        }
        if (!returns.isEmpty()) {
            out.append(" -> ").append(returns);
        }
        out.append(" ");
        block(method.getBody(), depth);
        out.append("\n");
    }

    /**
     * `<T, U : Comparable<U>>` after the name of a generic type or method, nothing for others. Java's
     * plain `T` keeps its spelling, and `T extends @Nullable Object`, which is what Axolotl generates
     * for its own `T`, becomes that.
     */
    private String typeParameters(PsiTypeParameterListOwner owner) {
        List<String> parameters = new ArrayList<>();
        for (PsiTypeParameter parameter : owner.getTypeParameters()) {
            PsiClassType[] bounds = parameter.getExtendsListTypes();
            if (bounds.length > 1) {
                throw new Unsupported("a type parameter has one bound in Axolotl: " + parameter.getText());
            }
            String bound = bounds.length == 0 || isNullableObject(bounds[0]) ? "" : " : " + bound(bounds[0]);
            parameters.add(name(String.valueOf(parameter.getName())) + bound);
        }
        return parameters.isEmpty() ? "" : "<" + String.join(", ", parameters) + ">";
    }

    /** The bound of a type parameter, a class with type arguments; `Comparable<? super T>` has no Axolotl form. */
    private String bound(PsiClassType bound) {
        if (hasWildcard(bound)) {
            throw new Unsupported("a wildcard in the bound of a type parameter has no Axolotl form: " + bound.getPresentableText());
        }
        return classType(bound);
    }

    private static boolean hasWildcard(PsiType type) {
        return type instanceof PsiWildcardType
                || type instanceof PsiClassType classType && Arrays.stream(classType.getParameters()).anyMatch(JavaToAxolotl::hasWildcard);
    }

    private static boolean isNullableObject(PsiClassType bound) {
        return bound.getCanonicalText().equals("java.lang.Object")
                && Arrays.stream(bound.getAnnotations()).anyMatch(JavaToAxolotl::isNullable);
    }

    /**
     * The annotations of a declaration as Axolotl writes them, each followed by the separator: a
     * line break for members, a space in a parameter list. Nullness annotations are left out, since
     * the types say what they say.
     */
    private String annotations(PsiModifierListOwner owner, String separator) {
        StringBuilder result = new StringBuilder();
        PsiModifierList list = owner.getModifierList();
        for (PsiAnnotation annotation : list == null ? PsiAnnotation.EMPTY_ARRAY : list.getAnnotations()) {
            if (!isNullness(annotation)) {
                result.append(annotation(annotation)).append(separator);
            }
        }
        return result.toString();
    }

    /** `@Marker(value = "x", tags = {"a", "b"})` with the annotation by its simple name, imported when needed. */
    private String annotation(PsiAnnotation annotation) {
        PsiClass type = annotation.resolveAnnotationType();
        if (type == null) {
            throw new Unsupported("unknown annotation: " + annotation.getText());
        }
        StringBuilder result = new StringBuilder("@").append(className(type));
        PsiNameValuePair[] attributes = annotation.getParameterList().getAttributes();
        if (attributes.length == 0) {
            return result.toString();
        }
        result.append("(");
        for (int i = 0; i < attributes.length; i++) {
            result.append(i == 0 ? "" : ", ");
            if (attributes[i].getName() != null) {
                result.append(name(attributes[i].getName())).append(" = ");
            }
            result.append(annotationValue(attributes[i].getValue()));
        }
        return result.append(")").toString();
    }

    /** A constant, a class literal or a braced array; a nested annotation has no Axolotl form. */
    private String annotationValue(PsiAnnotationMemberValue value) {
        return switch (value) {
            case PsiArrayInitializerMemberValue array -> Arrays.stream(array.getInitializers()).map(this::annotationValue)
                    .collect(Collectors.joining(", ", "{", "}"));
            case PsiExpression expression -> expression(expression);
            case null, default -> throw new Unsupported("unsupported annotation argument: " + (value == null ? "" : value.getText()));
        };
    }

    /** Javadoc and the comments right before a declaration, which Java's PSI places inside it. */
    private void leadingComments(PsiMember member) {
        leadingComments(member, "");
    }

    private void leadingComments(PsiMember member, String indent) {
        for (PsiElement child : member.getChildren()) {
            if (child instanceof PsiComment comment) {
                keep(comment);
                out.append(indent).append(comment.getText()).append("\n");
            }
        }
    }

    private void block(PsiCodeBlock block, int depth) {
        block(block, depth, "{");
    }

    /** The block with what opens it: `{`, or `{ s ->` for a lambda. */
    private void block(PsiCodeBlock block, int depth, String open) {
        out.append(open).append("\n");
        for (PsiElement child = block.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof PsiStatement statement) {
                statement(statement, depth + 1);
                trailingComments(statement, depth + 1);
            } else if (child instanceof PsiComment comment) {
                comment(comment, depth + 1);
            }
        }
        out.append("    ".repeat(depth)).append("}");
    }

    /** A comment on its own line, or at the end of the line before it. */
    private void comment(PsiComment comment, int depth) {
        keep(comment);
        boolean trailing = !(comment.getPrevSibling() instanceof PsiWhiteSpace space) || !space.getText().contains("\n");
        if (trailing) {
            out.setLength(out.length() - 1);
            out.append(" ").append(comment.getText()).append("\n");
        } else {
            out.append("    ".repeat(depth)).append(comment.getText()).append("\n");
        }
    }

    /** A comment at the end of a statement's line, which Java's PSI may place inside the statement. */
    private void trailingComments(PsiStatement statement, int depth) {
        List<PsiComment> comments = new ArrayList<>();
        PsiElement leaf = PsiTreeUtil.getDeepestLast(statement);
        while (leaf instanceof PsiComment || leaf instanceof PsiWhiteSpace) {
            if (leaf instanceof PsiComment comment) {
                comments.addFirst(comment);
            }
            leaf = PsiTreeUtil.prevLeaf(leaf);
        }
        comments.forEach(comment -> comment(comment, depth));
    }

    private void keep(PsiComment comment) {
        keptComments.add(comment);
    }

    private void statement(PsiStatement statement, int depth) {
        String indent = "    ".repeat(depth);
        this.depth = depth;
        switch (statement) {
            case PsiDeclarationStatement declaration -> {
                for (PsiElement element : declaration.getDeclaredElements()) {
                    if (!(element instanceof PsiLocalVariable local) || local.getInitializer() == null) {
                        throw new Unsupported("locals need an initializer");
                    }
                    String keyword = local.hasModifierProperty(PsiModifier.FINAL) || !isReassigned(local, local.getParent().getParent())
                            ? "val " : "var ";
                    String type = type(local, local.getParent().getParent());
                    out.append(indent).append(keyword).append(name(local.getName())).append(": ").append(type)
                            .append(" = ").append(expression(local.getInitializer())).append("\n");
                }
            }
            case PsiReturnStatement ret -> out.append(indent).append("return")
                    .append(ret.getReturnValue() == null ? "" : " " + expression(ret.getReturnValue())).append("\n");
            case PsiExpressionStatement expr when expr.getExpression() instanceof PsiAssignmentExpression assignment ->
                    out.append(indent).append(assignment(assignment)).append("\n");
            case PsiExpressionStatement expr when expr.getExpression() instanceof PsiUnaryExpression step
                    && List.of("++", "--").contains(step.getOperationSign().getText()) ->
                    out.append(indent).append(expression(step.getOperand())).append(step.getOperationSign().getText().equals("++") ? " += 1" : " -= 1")
                            .append("\n");
            case PsiExpressionStatement expr when expr.getExpression() instanceof PsiMethodCallExpression ->
                    out.append(indent).append(expression(expr.getExpression())).append("\n");
            case PsiIfStatement ifStatement -> {
                out.append(indent);
                ifChain(ifStatement, depth);
                out.append("\n");
            }
            case PsiWhileStatement loop -> {
                out.append(indent).append("while (").append(expression(loop.getCondition())).append(") ");
                block(body(loop.getBody()), depth);
                out.append("\n");
            }
            case PsiForeachStatement loop -> {
                PsiParameter variable = loop.getIterationParameter();
                if (isReassigned(variable, loop)) {
                    throw new Unsupported("the variable of a `for` loop is a `val` in Axolotl");
                }
                out.append(indent).append("for (").append(name(variable.getName())).append(" in ")
                        .append(expression(loop.getIteratedValue())).append(") ");
                block(body(loop.getBody()), depth);
                out.append("\n");
            }
            case PsiForStatement loop -> counting(loop, depth);
            case PsiThrowStatement thrown -> out.append(indent).append("throw ").append(expression(thrown.getException())).append("\n");
            case PsiSwitchStatement select -> out.append(indent).append(when(select)).append("\n");
            case PsiBreakStatement jump -> out.append(indent).append(jump(jump, jump.getLabelIdentifier(), "break"));
            case PsiContinueStatement jump -> out.append(indent).append(jump(jump, jump.getLabelIdentifier(), "continue"));
            case PsiTryStatement tryStatement -> {
                out.append(indent);
                use(tryStatement, depth);
                out.append("\n");
            }
            default -> throw new Unsupported("unsupported statement: " + statement.getText());
        }
    }

    /** `break` or `continue` on a line of its own; Axolotl has no labels. */
    private static String jump(PsiStatement statement, PsiElement label, String keyword) {
        if (label != null) {
            throw new Unsupported("labels have no Axolotl form: " + statement.getText());
        }
        return keyword + "\n";
    }

    /**
     * `try (var r = open()) { ... } catch (IOException e) { throw new X(e); }` as
     * `use (val r = open()) { ... } else e -> throw X(e)`: one resource declared in the `try`, one
     * `catch` of an exception whose body is a call or a `throw`, and no `finally`.
     */
    private void use(PsiTryStatement tryStatement, int depth) {
        String form = "`use (val r = ...) { ... } else e -> handler`";
        PsiResourceList resources = tryStatement.getResourceList();
        if (resources == null) {
            throw new Unsupported("a `try` without resources has no Axolotl form; a failing call takes `attempt call() else e -> handler`");
        }
        List<PsiResourceListElement> declared = new ArrayList<>();
        resources.forEach(declared::add);
        if (declared.size() != 1 || !(declared.getFirst() instanceof PsiResourceVariable resource) || resource.getInitializer() == null) {
            throw new Unsupported("a try with resources declares one resource in Axolotl: " + form);
        }
        PsiCodeBlock[] handlers = tryStatement.getCatchBlocks();
        PsiParameter[] caught = tryStatement.getCatchBlockParameters();
        if (tryStatement.getTryBlock() == null || tryStatement.getFinallyBlock() != null || handlers.length != 1 || caught.length != 1) {
            throw new Unsupported("a try with resources has one catch and no finally in Axolotl: " + form);
        }
        if (!InheritanceUtil.isInheritor(caught[0].getType(), CommonClassNames.JAVA_LANG_EXCEPTION)) {
            throw new Unsupported("the `else` of `use` handles an Exception, not " + caught[0].getType().getPresentableText());
        }
        PsiStatement[] body = handlers[0].getStatements();
        String handler = switch (body.length == 1 ? body[0] : null) {
            case PsiExpressionStatement expr when expr.getExpression() instanceof PsiMethodCallExpression -> expression(expr.getExpression());
            case PsiThrowStatement thrown -> "throw " + expression(thrown.getException());
            case null, default -> throw new Unsupported("the catch of a try with resources holds one call or `throw` in Axolotl: " + form);
        };
        PsiTreeUtil.findChildrenOfType(handlers[0], PsiComment.class).forEach(this::keep);
        out.append("use (val ").append(name(resource.getName())).append(": ").append(type(resource, tryStatement)).append(" = ")
                .append(expression(resource.getInitializer())).append(") ");
        block(tryStatement.getTryBlock(), depth);
        out.append(" else ").append(name(caught[0].getName())).append(" -> ").append(handler);
    }

    private void ifChain(PsiIfStatement ifStatement, int depth) {
        out.append("if (").append(expression(ifStatement.getCondition())).append(") ");
        block(body(ifStatement.getThenBranch()), depth);
        PsiStatement elseBranch = ifStatement.getElseBranch();
        if (elseBranch instanceof PsiIfStatement elseIf) {
            out.append(" else ");
            ifChain(elseIf, depth);
        } else if (elseBranch != null) {
            out.append(" else ");
            block(body(elseBranch), depth);
        }
    }

    private static PsiCodeBlock body(PsiStatement statement) {
        if (statement instanceof PsiBlockStatement block) {
            return block.getCodeBlock();
        }
        throw new Unsupported("branches and loop bodies must be blocks");
    }

    private static boolean isReassigned(PsiVariable variable, PsiElement scope) {
        boolean[] assigned = {false};
        scope.accept(new JavaRecursiveElementVisitor() {
            @Override
            public void visitAssignmentExpression(PsiAssignmentExpression expression) {
                if (expression.getLExpression() instanceof PsiReferenceExpression ref && ref.isReferenceTo(variable)) {
                    assigned[0] = true;
                }
                super.visitAssignmentExpression(expression);
            }

            @Override
            public void visitUnaryExpression(PsiUnaryExpression expression) {
                if (expression.getOperand() instanceof PsiReferenceExpression ref && ref.isReferenceTo(variable)
                        && List.of("++", "--").contains(expression.getOperationSign().getText())) {
                    assigned[0] = true;
                }
                super.visitUnaryExpression(expression);
            }
        });
        return assigned[0];
    }

    /** `switch` with arrows as `when`; a pattern variable reads as the subject, which must be a name that does not change. */
    private String when(PsiSwitchBlock select) {
        String indent = "    ".repeat(depth);
        StringBuilder result = new StringBuilder("when (").append(expression(select.getExpression())).append(") {\n");
        for (PsiStatement rule : select.getBody().getStatements()) {
            if (!(rule instanceof PsiSwitchLabeledRuleStatement arm) || arm.getGuardExpression() != null) {
                throw new Unsupported("only `switch` with arrows and without guards has an Axolotl form");
            }
            result.append(indent).append("    ").append(conditions(arm, select.getExpression())).append(" -> ")
                    .append(armBody(arm.getBody())).append("\n");
        }
        return result.append(indent).append("}").toString();
    }

    private String conditions(PsiSwitchLabeledRuleStatement arm, PsiExpression subject) {
        if (arm.isDefaultCase()) {
            return "else";
        }
        List<String> conditions = new ArrayList<>();
        for (PsiCaseLabelElement element : arm.getCaseLabelElementList().getElements()) {
            switch (element) {
                case PsiTypeTestPattern pattern -> {
                    bind(pattern.getPatternVariable(), subject);
                    conditions.add("is " + testedType(pattern.getCheckType().getType()));
                }
                case PsiLiteralExpression literal when !isNull(literal) -> conditions.add(literal(literal));
                case PsiPrefixExpression negative when negative.getOperand() instanceof PsiLiteralExpression
                        && negative.getOperationSign().getText().equals("-") -> conditions.add(expression(negative));
                default -> throw new Unsupported("unsupported case: " + element.getText());
            }
        }
        return String.join(", ", conditions);
    }

    /** An expression, a `throw` or a block; a block that gives a value with `yield` has no Axolotl form. */
    private String armBody(PsiStatement body) {
        return switch (body) {
            case PsiExpressionStatement expr -> expression(expr.getExpression());
            case PsiThrowStatement thrown -> "throw " + expression(thrown.getException());
            case PsiBlockStatement block -> {
                int start = out.length();
                int outer = depth;
                block(block.getCodeBlock(), depth + 1);
                depth = outer;
                String text = out.substring(start);
                out.setLength(start);
                yield text;
            }
            default -> throw new Unsupported("unsupported case body: " + body.getText());
        };
    }

    /** A pattern variable reads as the name it tests, when neither of them changes. */
    private void bind(PsiPatternVariable variable, PsiExpression subject) {
        if (variable == null) {
            return;
        }
        PsiExpression tested = PsiUtil.skipParenthesizedExprDown(subject);
        if (!(tested instanceof PsiReferenceExpression ref) || ref.getQualifierExpression() != null
                || !(ref.resolve() instanceof PsiVariable name) || !(name instanceof PsiLocalVariable || name instanceof PsiParameter)
                || isReassigned(name, PsiTreeUtil.getParentOfType(name, PsiMethod.class)) || isReassigned(variable, variable.getDeclarationScope())) {
            throw new Unsupported("a pattern needs to test a local or parameter that does not change");
        }
        renamed.put(variable, name(name.getName()));
    }

    /** The type after `is`, which has no type arguments. */
    private String testedType(PsiType type) {
        if (!(type instanceof PsiClassType classType) || classType.getParameterCount() > 0) {
            throw new Unsupported("a type test needs a class without type arguments: " + type.getPresentableText());
        }
        return classType(classType);
    }

    private String instanceOf(PsiInstanceOfExpression test, boolean negated) {
        PsiType type;
        if (test.getPattern() == null) {
            type = test.getCheckType().getType();
        } else if (test.getPattern() instanceof PsiTypeTestPattern pattern) {
            bind(pattern.getPatternVariable(), test.getOperand());
            type = pattern.getCheckType().getType();
        } else {
            throw new Unsupported("record patterns have no Axolotl form");
        }
        return expression(test.getOperand()) + (negated ? " !is " : " is ") + testedType(type);
    }

    /** Whether a variable starts as or is set to `null` in a scope. */
    private static boolean holdsNull(PsiVariable variable, PsiElement scope) {
        return isNull(variable.getInitializer())
                || PsiTreeUtil.findChildrenOfType(scope, PsiAssignmentExpression.class).stream().anyMatch(assignment ->
                        assignment.getLExpression() instanceof PsiReferenceExpression ref && ref.isReferenceTo(variable)
                                && isNull(assignment.getRExpression()));
    }

    /** Whether a method returns `null` or a variable that may hold it. */
    private static boolean returnsNull(PsiMethod method) {
        return PsiTreeUtil.findChildrenOfType(method.getBody(), PsiReturnStatement.class).stream().anyMatch(ret -> {
            PsiExpression value = PsiUtil.skipParenthesizedExprDown(ret.getReturnValue());
            return isNull(value) || value instanceof PsiReferenceExpression ref && ref.resolve() instanceof PsiVariable variable
                    && holdsNull(variable, method.getContainingClass());
        });
    }

    private static boolean isNull(PsiExpression expression) {
        return PsiUtil.skipParenthesizedExprDown(expression) instanceof PsiLiteralExpression literal
                && literal.getType() == PsiTypes.nullType();
    }

    private static boolean isUsed(PsiParameter parameter, PsiElement scope) {
        return PsiTreeUtil.findChildrenOfType(scope, PsiReferenceExpression.class).stream()
                .anyMatch(ref -> ref.isReferenceTo(parameter));
    }

    /** Only as a statement: Axolotl assignments are not expressions. */
    private String assignment(PsiAssignmentExpression assignment) {
        String operator = assignment.getOperationSign().getText();
        if (!ASSIGNMENTS.contains(operator)) {
            throw new Unsupported("unsupported assignment: " + operator);
        }
        return expression(assignment.getLExpression()) + " " + operator + " " + expression(assignment.getRExpression());
    }

    /** Expressions that read the same in both languages, with `new` and `System.out.println` translated. */
    private String expression(PsiExpression expression) {
        return switch (expression) {
            case null -> "";
            case PsiLiteralExpression literal -> literal(literal);
            case PsiParenthesizedExpression paren -> "(" + expression(paren.getExpression()) + ")";
            case PsiMethodReferenceExpression reference -> methodReference(reference);
            case PsiReferenceExpression ref -> reference(ref);
            case PsiInstanceOfExpression test -> instanceOf(test, false);
            case PsiPrefixExpression not when not.getOperationSign().getText().equals("!")
                    && PsiUtil.skipParenthesizedExprDown(not.getOperand()) instanceof PsiInstanceOfExpression test -> instanceOf(test, true);
            case PsiConditionalExpression conditional -> "if (" + expression(conditional.getCondition()) + ") "
                    + expression(conditional.getThenExpression()) + " else " + expression(conditional.getElseExpression());
            case PsiSwitchExpression select -> when(select);
            case PsiLambdaExpression lambda -> lambda(lambda);
            case PsiClassObjectAccessExpression literal -> classLiteral(literal.getOperand().getType());
            case PsiMethodCallExpression call when call.getMethodExpression().getText().equals("System.out.println") ->
                    "println" + arguments(call.getArgumentList());
            case PsiMethodCallExpression call -> expression(call.getMethodExpression()) + arguments(call.getArgumentList());
            case PsiNewExpression created when created.getClassReference() != null && created.getArgumentList() != null
                    && created.getAnonymousClass() == null -> constructorCall(created);
            case PsiPolyadicExpression poly -> {
                StringBuilder sb = new StringBuilder(expression(poly.getOperands()[0]));
                PsiExpression previous = poly.getOperands()[0];
                for (PsiExpression operand : java.util.Arrays.copyOfRange(poly.getOperands(), 1, poly.getOperands().length)) {
                    String operator = poly.getTokenBeforeOperand(operand).getText();
                    if (!OPERATORS.contains(operator)) {
                        throw new Unsupported("unsupported operator: " + operator);
                    }
                    // Axolotl's `==` compares values, so Java's identity is `===`.
                    if ((operator.equals("==") || operator.equals("!=")) && isObject(previous) && isObject(operand)) {
                        operator = operator + "=";
                    }
                    previous = operand;
                    sb.append(" ").append(operator).append(" ").append(expression(operand));
                }
                yield sb.toString();
            }
            case PsiPrefixExpression prefix when List.of("!", "-", "+").contains(prefix.getOperationSign().getText()) ->
                    prefix.getOperationSign().getText() + expression(prefix.getOperand());
            default -> throw new Unsupported("unsupported expression: " + expression.getText());
        };
    }

    /**
     * `(a, b) -> a + b` as `{ a, b -> a + b }`, `() -> run()` as `{ -> run() }`; a block that is not one expression keeps
     * its lines. A parameter keeps its written type, `{ s: String -> ... }`.
     */
    private String lambda(PsiLambdaExpression lambda) {
        PsiParameter[] parameters = lambda.getParameterList().getParameters();
        boolean written = parameters.length > 0 && parameters[0].getTypeElement() != null && !parameters[0].getTypeElement().isInferredType();
        List<String> names = new ArrayList<>();
        for (PsiParameter parameter : parameters) {
            names.add(name(parameter.getName()) + (written ? ": " + withNullable(type(parameter.getType()), nullable(parameter)) : ""));
        }
        String header = "{ " + (names.isEmpty() ? "->" : String.join(", ", names) + " ->");
        PsiElement body = lambda.getBody();
        if (body instanceof PsiExpression expression) {
            return header + " " + expression(expression) + " }";
        }
        PsiCodeBlock block = (PsiCodeBlock) body;
        PsiStatement[] statements = block.getStatements();
        PsiElement only = statements.length == 1 ? statements[0] : null;
        PsiExpression value = only instanceof PsiReturnStatement ret ? ret.getReturnValue()
                : only instanceof PsiExpressionStatement expr && expr.getExpression() instanceof PsiMethodCallExpression call ? call : null;
        if (value != null && PsiTreeUtil.findChildrenOfType(block, PsiComment.class).isEmpty()) {
            return header + " " + expression(value) + " }";
        }
        int start = out.length();
        int outer = depth;
        block(block, depth, header);
        depth = outer;
        String text = out.substring(start);
        out.setLength(start);
        return text;
    }

    /** `String::length`, `System.out::println`; constructor references, `this::f` and `super::f` have no Axolotl form. */
    private String methodReference(PsiMethodReferenceExpression reference) {
        PsiExpression qualifier = reference.getQualifierExpression();
        if (reference.isConstructor() || qualifier == null || qualifier instanceof PsiThisExpression
                || qualifier instanceof PsiSuperExpression) {
            throw new Unsupported("unsupported method reference: " + reference.getText());
        }
        String owner = qualifier instanceof PsiReferenceExpression ref && ref.resolve() instanceof PsiClass cls && cls.getQualifiedName() != null
                ? className(cls) : expression(qualifier);
        return owner + "::" + name(reference.getReferenceName());
    }

    /**
     * `for (int i = 0; i < n; i++)` as `for (i in 0 until n)`, `<=` as `0..n`, when the bound is a literal, a constant or a
     * name that the loop does not change: Axolotl reads the bound once, and Java each round. The variable is an `Int`.
     */
    private void counting(PsiForStatement loop, int depth) {
        String form = "a loop `for (int i = a; i < n; i++)` with a bound that does not change";
        if (!(loop.getInitialization() instanceof PsiDeclarationStatement declaration) || declaration.getDeclaredElements().length != 1
                || !(declaration.getDeclaredElements()[0] instanceof PsiLocalVariable variable) || variable.getInitializer() == null
                || !PsiTypes.intType().equals(variable.getType())) {
            throw new Unsupported("a `for` loop needs " + form);
        }
        PsiExpression condition = PsiUtil.skipParenthesizedExprDown(loop.getCondition());
        boolean ends = condition instanceof PsiBinaryExpression test && test.getLOperand() instanceof PsiReferenceExpression ref
                && ref.isReferenceTo(variable) && List.of("<", "<=").contains(test.getOperationSign().getText());
        PsiStatement update = loop.getUpdate();
        boolean steps = update instanceof PsiExpressionStatement expr && expr.getExpression() instanceof PsiUnaryExpression step
                && step.getOperationSign().getText().equals("++") && step.getOperand() instanceof PsiReferenceExpression ref
                && ref.isReferenceTo(variable);
        if (!ends || !steps || !(loop.getBody() instanceof PsiBlockStatement body)) {
            throw new Unsupported("a `for` loop needs " + form);
        }
        PsiBinaryExpression test = (PsiBinaryExpression) condition;
        PsiExpression bound = test.getROperand();
        if (isReassigned(variable, body) || !PsiTypes.intType().equals(bound.getType()) || !isStable(bound, body)) {
            throw new Unsupported("a `for` loop needs " + form);
        }
        out.append("    ".repeat(depth)).append("for (").append(name(variable.getName())).append(" in ")
                .append(expression(variable.getInitializer())).append(test.getOperationSign().getText().equals("<") ? " until " : "..")
                .append(expression(bound)).append(") ");
        block(body.getCodeBlock(), depth);
        out.append("\n");
    }

    /** Whether an expression has the same value in every round of a loop: a literal, a constant, or a name the loop does not change. */
    private static boolean isStable(PsiExpression expression, PsiElement loop) {
        PsiExpression e = PsiUtil.skipParenthesizedExprDown(expression);
        return switch (e) {
            case PsiLiteralExpression literal -> true;
            case PsiReferenceExpression ref when ref.resolve() instanceof PsiField field ->
                    field.hasModifierProperty(PsiModifier.FINAL) && (ref.getQualifierExpression() == null
                            || ref.getQualifierExpression() instanceof PsiThisExpression || field.hasModifierProperty(PsiModifier.STATIC));
            case PsiReferenceExpression ref when ref.resolve() instanceof PsiVariable variable ->
                    ref.getQualifierExpression() == null && !isReassigned(variable, loop);
            case PsiPolyadicExpression poly -> List.of("+", "-", "*").contains(poly.getTokenBeforeOperand(poly.getOperands()[1]).getText())
                    && Arrays.stream(poly.getOperands()).allMatch(operand -> isStable(operand, loop));
            case null, default -> false;
        };
    }

    /** Whether the value is an object whose `==` Java takes for identity: not a primitive, `null` or an enum constant. */
    private static boolean isObject(PsiExpression e) {
        PsiType type = e.getType();
        if (type == null || type instanceof PsiPrimitiveType || PsiTypes.nullType().equals(type)) {
            return false;
        }
        PsiClass cls = type instanceof PsiClassType classType ? classType.resolve() : null;
        return type instanceof PsiArrayType || cls != null && !cls.isEnum();
    }

    /** A name, a pattern variable as the name it tests, or a field of this class without `this`. */
    private String reference(PsiReferenceExpression ref) {
        PsiExpression qualifier = ref.getQualifierExpression();
        if (qualifier == null) {
            String pattern = renamed.get(ref.resolve() instanceof PsiVariable variable ? variable : null);
            return pattern != null ? pattern : name(ref.getReferenceName());
        }
        if (qualifier instanceof PsiThisExpression self && self.getQualifier() == null) {
            return name(ref.getReferenceName());
        }
        // A varargs parameter is a list in Axolotl.
        if ("length".equals(ref.getReferenceName()) && qualifier instanceof PsiReferenceExpression values
                && values.resolve() instanceof PsiParameter parameter && parameter.isVarArgs()) {
            return expression(qualifier) + ".size()";
        }
        return expression(qualifier) + "." + name(ref.getReferenceName());
    }

    /** `String.class`, and `Integer.class` as `Int.class`; `int.class` is another class, which Axolotl cannot name. */
    private String classLiteral(PsiType type) {
        String boxed = BOXED.get(type.getCanonicalText());
        if (boxed != null) {
            return boxed.substring(0, boxed.length() - 1) + ".class";
        }
        if (!(type instanceof PsiClassType classType)) {
            throw new Unsupported("unsupported class literal: " + type.getPresentableText() + ".class");
        }
        return classType(classType) + ".class";
    }

    /** `Name<T>(...)` takes a simple name in Axolotl; the `<>` of Java is left out, as Axolotl takes the type arguments without it. */
    private String constructorCall(PsiNewExpression created) {
        PsiJavaCodeReferenceElement reference = created.getClassReference();
        if (reference.isQualified() && reference.getTypeParameters().length > 0) {
            throw new Unsupported("a generic class needs an import: " + reference.getText());
        }
        String name = reference.getText();
        return (name.endsWith("<>") ? name.substring(0, name.length() - 2) : name) + arguments(created.getArgumentList());
    }

    /** Numbers in the forms Axolotl reads: no binary or octal, digits on both sides of the point. */
    private static String literal(PsiLiteralExpression literal) {
        String text = literal.getText();
        String lower = text.toLowerCase(Locale.ROOT);
        Object value = literal.getValue();
        boolean floating = value instanceof Float || value instanceof Double;
        if (literal.isTextBlock() || floating && lower.startsWith("0x")) {
            throw new Unsupported("unsupported literal: " + text);
        }
        boolean binaryOrOctal = lower.startsWith("0b") || lower.length() > 1 && lower.charAt(0) == '0'
                && (Character.isDigit(lower.charAt(1)) || lower.charAt(1) == '_');
        if ((value instanceof Integer || value instanceof Long) && binaryOrOctal) {
            if (((Number) value).longValue() < 0) {
                throw new Unsupported("unsupported literal: " + text);
            }
            return value + (value instanceof Long ? "L" : "");
        }
        if (floating) {
            String number = text.replaceFirst("^\\.", "0.").replaceFirst("\\.(?![0-9])", ".0");
            return value instanceof Float ? number.replaceFirst("F$", "f") : number;
        }
        return text;
    }

    private String arguments(PsiExpressionList list) {
        return java.util.Arrays.stream(list.getExpressions()).map(this::expression)
                .collect(java.util.stream.Collectors.joining(", ", "(", ")"));
    }

    /** The type of a variable, nullable when it is annotated so or holds `null`. */
    private String type(PsiVariable variable, PsiElement scope) {
        String type = type(variable.getType());
        boolean nullable = nullable(variable) || holdsNull(variable, scope);
        return withNullable(type, nullable && !(variable.getType() instanceof PsiPrimitiveType));
    }

    private static String withNullable(String type, boolean nullable) {
        return nullable && !type.endsWith("?") ? type + "?" : type;
    }

    /** Whether a declaration's annotations say its value may be null; its other annotations are kept. */
    private static boolean nullable(PsiModifierListOwner owner) {
        return owner.getModifierList() != null
                && Arrays.stream(owner.getModifierList().getAnnotations()).anyMatch(JavaToAxolotl::isNullable);
    }

    private static boolean isNullable(PsiAnnotation annotation) {
        return simpleName(annotation).equals("Nullable") && isNullness(annotation);
    }

    private static boolean isNullness(PsiAnnotation annotation) {
        return isNullness(String.valueOf(annotation.getQualifiedName()));
    }

    /** A nullness annotation by its qualified name; one that does not resolve has no package to tell it by. */
    private static boolean isNullness(String qualifiedName) {
        int dot = qualifiedName.lastIndexOf('.');
        return NULLNESS.contains(qualifiedName.substring(dot + 1))
                && (dot < 0 || NULLNESS_PACKAGES.contains(qualifiedName.substring(0, dot)));
    }

    /** Whether the annotations of a type argument say it may be null; other annotations have no Axolotl form there. */
    private static boolean nullable(PsiAnnotation[] annotations) {
        boolean nullable = false;
        for (PsiAnnotation annotation : annotations) {
            if (!isNullness(annotation)) {
                throw new Unsupported("annotations of type arguments have no Axolotl form: @" + simpleName(annotation));
            }
            nullable |= isNullable(annotation);
        }
        return nullable;
    }

    private static String simpleName(PsiAnnotation annotation) {
        String name = String.valueOf(annotation.getQualifiedName());
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private String type(PsiType type) {
        if (type == null) {
            return "";
        }
        if (type instanceof PsiPrimitiveType primitive) {
            String mapped = PRIMITIVES.get(primitive.getCanonicalText());
            if (mapped == null) {
                throw new Unsupported("unsupported primitive type: " + primitive.getCanonicalText());
            }
            return mapped;
        }
        String boxed = BOXED.get(type.getCanonicalText());
        if (boxed != null) {
            return boxed;
        }
        if (type instanceof com.intellij.psi.PsiArrayType) {
            throw new Unsupported("arrays have no Axolotl form");
        }
        if (!(type instanceof PsiClassType classType)) {
            throw new Unsupported("wildcard types have no Axolotl form");
        }
        return classType(classType);
    }

    /** A class by its simple name with its type arguments, or a type parameter by its name; `?` is `*`. */
    private String classType(PsiClassType type) {
        PsiClass cls = type.resolve();
        if (cls instanceof PsiTypeParameter parameter) {
            return name(String.valueOf(parameter.getName()));
        }
        if (cls == null || cls.getQualifiedName() == null) {
            throw new Unsupported("unknown type: " + type.getPresentableText());
        }
        List<String> arguments = new ArrayList<>();
        for (PsiType argument : type.getParameters()) {
            if (argument instanceof PsiWildcardType wildcard) {
                if (wildcard.isBounded()) {
                    throw new Unsupported("bounded wildcards have no Axolotl form: " + wildcard.getPresentableText());
                }
                arguments.add("*");
                continue;
            }
            // A type argument keeps its class name: `Int?` there would declare nullable elements.
            String text = argument instanceof PsiClassType c ? classType(c) : type(argument);
            arguments.add(withNullable(text, nullable(argument.getAnnotations())));
        }
        return className(cls) + (arguments.isEmpty() ? "" : "<" + String.join(", ", arguments) + ">");
    }

    /** A class by its simple name; one that is not visible without an import gets one. */
    private String className(PsiClass cls) {
        String qualified = cls.getQualifiedName();
        if (qualified == null) {
            throw new Unsupported("unknown type: " + cls.getName());
        }
        String pkg = PsiUtil.getPackageName(cls);
        boolean declaredHere = cls.getContainingFile() == source;
        boolean visible = declaredHere || cls.getContainingClass() == null && ("java.lang".equals(pkg) || packageName.equals(pkg));
        String known = importedTypes.putIfAbsent(cls.getName(), qualified);
        if (known == null && !visible) {
            addedImports.add(qualified);
        } else if (known != null && !known.equals(qualified)) {
            throw new Unsupported("two types are named " + cls.getName());
        }
        return cls.getName();
    }

    private static String name(String name) {
        if (KEYWORDS.contains(name)) {
            throw new Unsupported("`" + name + "` is a keyword in Axolotl");
        }
        return name;
    }

    private static String qualifiedName(String name) {
        for (String segment : name.split("\\.")) {
            name(segment);
        }
        return name;
    }

    /**
     * Axolotl has only public and private: package-private and protected members become private
     * unless other files use them.
     */
    private static String visibility(PsiMember member) {
        if (member.hasModifierProperty(PsiModifier.PUBLIC)) {
            return "";
        }
        if (member.hasModifierProperty(PsiModifier.PRIVATE)) {
            return "private ";
        }
        var elsewhere = GlobalSearchScope.notScope(GlobalSearchScope.fileScope(member.getContainingFile()));
        return ReferencesSearch.search(member, elsewhere).findFirst() == null ? "private " : "";
    }
}

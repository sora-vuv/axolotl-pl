package org.axl.intellij.java;

import com.intellij.lang.java.JavaLanguage;
import com.intellij.openapi.application.ex.ApplicationManagerEx;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiConditionalExpression;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiExpression;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFileFactory;
import com.intellij.psi.PsiIntersectionType;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiLambdaExpression;
import com.intellij.psi.PsiLiteralExpression;
import com.intellij.psi.PsiLocalVariable;
import com.intellij.psi.PsiMember;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiMethodCallExpression;
import com.intellij.psi.PsiModifierListOwner;
import com.intellij.psi.PsiParenthesizedExpression;
import com.intellij.psi.PsiReferenceExpression;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiTypeParameter;
import com.intellij.psi.PsiVariable;
import com.intellij.psi.SmartPointerManager;
import com.intellij.psi.impl.source.resolve.FileContextUtil;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.axl.compiler.JavaTypes;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.Nullable;

/**
 * Types of top-level values from the IDE's Java model instead of javac, so no build is needed. The
 * results follow the build's javac version: the same type text and the same nullable marker, also in
 * strict null mode.
 */
public final class PsiJavaTypes implements JavaTypes {

    // As the build's messages write a Java type in Axolotl: `String?`, `Int`, `List<String>`, `ByteArray`.
    private static final Pattern NULLABLE_TYPE = Pattern.compile("@(?:org\\.jspecify\\.annotations\\.)?Nullable ([\\w.]+(?:<[^<>]*(?:<[^<>]*>[^<>]*)*>)?)");
    private static final Pattern QUALIFIED_TYPE = Pattern.compile("\\b(?:java\\.lang|axl\\.lang)\\.([A-Z]\\w*)");
    private static final Pattern PRIMITIVE = Pattern.compile("\\b(int|long|boolean|float|double|char|Integer)\\b");
    private static final Pattern BUFFER = Pattern.compile("\\b(byte|char)\\[]");

    private final AxlFile context;
    private final boolean strictNull;
    private final List<String> trusted;

    public PsiJavaTypes(AxlFile context) {
        this(context, false, List.of());
    }

    /**
     * strictNull: values from Java code without nullness annotations are typed nullable; trusted: the packages, classes
     * and members strict null mode trusts as if they were annotated non-null.
     */
    public PsiJavaTypes(AxlFile context, boolean strictNull, List<String> trusted) {
        this.context = context;
        this.strictNull = strictNull;
        this.trusted = List.copyOf(trusted);
    }

    /**
     * The translator calls this on a thread of its own while the caller holds the read lock, so the
     * PSI is read in a read action of this thread. It cannot wait for a pending write action, which
     * waits for the caller, so the caller is canceled instead.
     */
    @Override
    public Map<String, String> localTypes(String qualifiedClassName, String javaSource) {
        Map<String, String> types = new LinkedHashMap<>();
        Runnable read = () -> types.putAll(readTypes(qualifiedClassName, javaSource));
        if (!ApplicationManagerEx.getApplicationEx().tryRunReadAction(read)) {
            throw new ProcessCanceledException();
        }
        return types;
    }

    private Map<String, String> readTypes(String qualifiedClassName, String javaSource) {
        String name = qualifiedClassName.substring(qualifiedClassName.lastIndexOf('.') + 1) + ".java";
        PsiJavaFile java = (PsiJavaFile) PsiFileFactory.getInstance(context.getProject())
                .createFileFromText(name, JavaLanguage.INSTANCE, javaSource);
        java.putUserData(FileContextUtil.INJECTED_IN_ELEMENT, SmartPointerManager.createPointer(context));
        Map<String, String> types = new LinkedHashMap<>();
        for (PsiClass cls : java.getClasses()) {
            for (PsiMethod probe : cls.findMethodsByName(PROBE_METHOD, false)) {
                // For a later local initialized from a nullable one.
                Set<PsiVariable> nullableLocals = new HashSet<>();
                for (PsiLocalVariable local : PsiTreeUtil.findChildrenOfType(probe, PsiLocalVariable.class)) {
                    String type = text(local.getType());
                    if (type == null) {
                        continue;
                    }
                    boolean nullable = isNullable(local.getInitializer(), nullableLocals);
                    if (nullable) {
                        nullableLocals.add(local);
                    }
                    String unannotated = nullable ? unannotatedMember(local.getInitializer()) : null;
                    types.put(local.getName(), unannotated != null
                            ? UNANNOTATED + unannotated + ":" + axlType(type) + ":" + NULLABLE + type
                            : nullable ? NULLABLE + type : type);
                }
            }
        }
        return types;
    }

    /** Java source text for a type as javac writes it, or null when it has none (intersections). */
    private static String text(PsiType type) {
        if (!type.isValid() || type instanceof PsiIntersectionType) {
            return null;
        }
        String text = type.getCanonicalText(true);
        if (text.contains("&")) {
            return null;
        }
        return text.replace("@org.jspecify.annotations.", "@").replaceAll("\\bjava\\.lang\\.(?=[@A-Z])", "");
    }

    /** Whether an initializer may be null as far as its declarations say, as the javac version decides. */
    private boolean isNullable(PsiExpression expression, Set<PsiVariable> nullableLocals) {
        return switch (expression) {
            case PsiParenthesizedExpression p -> isNullable(p.getExpression(), nullableLocals);
            case PsiConditionalExpression c -> isNullable(c.getThenExpression(), nullableLocals)
                    || isNullable(c.getElseExpression(), nullableLocals);
            case PsiLiteralExpression l -> l.textMatches("null");
            case PsiMethodCallExpression call -> isNullableCall(call, nullableLocals) || hasNullableType(call);
            case PsiReferenceExpression ref -> {
                PsiElement target = ref.resolve();
                yield nullableLocals.contains(target) || target instanceof PsiModifierListOwner owner && declaredNullable(owner)
                        || hasNullableType(ref);
            }
            case null, default -> false;
        };
    }

    private boolean isNullableCall(PsiMethodCallExpression call, Set<PsiVariable> nullableLocals) {
        PsiMethod method = call.resolveMethod();
        if (method == null) {
            return false;
        }
        PsiClass owner = method.getContainingClass();
        PsiExpression[] arguments = call.getArgumentList().getExpressions();
        // `a ?: b` is Nulls.or(a, () -> b): null only when the fallback may be.
        if (owner != null && "axl.lang.Nulls".equals(owner.getQualifiedName()) && method.getName().equals("or")
                && arguments.length == 2 && arguments[1] instanceof PsiLambdaExpression lambda
                && lambda.getBody() instanceof PsiExpression body) {
            return isNullable(body, nullableLocals);
        }
        // `getProperty("k", "d")` gives the default when the property is missing.
        if (strictNull && PsiPlatformValues.returnsDefault(method) && arguments.length > 0 && method.getReturnType() != null
                && !PsiPlatformValues.isNullable(method, method.getReturnType())) {
            return isNullable(arguments[arguments.length - 1], nullableLocals);
        }
        if (returnsWrittenTypeArgument(call, method)) {
            return PsiPlatformValues.isNullable(method, method.getReturnType()) || PsiPlatformValues.returnsNullByContract(method);
        }
        return declaredNullable(method);
    }

    /**
     * `Map.entry("k", 1).getKey()`: a JDK class gives back what went in, so a method that returns a type variable of its
     * class is as nullable as the type argument the receiver's type writes there, as the javac version takes it. A
     * wildcard or a raw type says nothing.
     */
    private static boolean returnsWrittenTypeArgument(PsiMethodCallExpression call, PsiMethod method) {
        PsiExpression receiver = call.getMethodExpression().getQualifierExpression();
        if (!(method.getReturnType() instanceof PsiClassType result) || !(result.resolve() instanceof PsiTypeParameter variable)
                || method.getContainingClass() == null || !method.getContainingClass().equals(variable.getOwner())
                || !PsiPlatformValues.isJdk(method) || receiver == null
                || receiver instanceof PsiReferenceExpression ref && ref.resolve() instanceof PsiClass
                || receiver.getType() instanceof PsiClassType declared && declared.isRaw()) {
            return false;
        }
        return call.getType() instanceof PsiClassType;
    }

    private boolean declaredNullable(PsiModifierListOwner owner) {
        PsiType type = owner instanceof PsiMethod method ? method.getReturnType()
                : owner instanceof PsiVariable variable ? variable.getType() : null;
        return owner.getModifierList() != null && hasNullable(owner.getModifierList().getAnnotations())
                || type != null && (hasNullable(type.getAnnotations()) || PsiPlatformValues.isNullable(owner, type))
                || strictNull && PsiPlatformValues.isPlatform(owner, trusted)
                || owner instanceof PsiMethod method && PsiPlatformValues.returnsNullByContract(method);
    }

    /**
     * The name of the method or field of Java code without nullness annotations whose value the initializer is, when
     * only strict null mode makes it nullable; null otherwise.
     */
    private @Nullable String unannotatedMember(PsiExpression expression) {
        if (expression instanceof PsiParenthesizedExpression p) {
            return unannotatedMember(p.getExpression());
        }
        PsiElement member = expression instanceof PsiMethodCallExpression call ? call.resolveMethod()
                : expression instanceof PsiReferenceExpression ref && ref.getQualifierExpression() != null ? ref.resolve() : null;
        if (expression instanceof PsiMethodCallExpression call && member instanceof PsiMethod method
                && PsiPlatformValues.returnsDefault(method) && call.getArgumentList().getExpressionCount() > 0) {
            PsiExpression[] arguments = call.getArgumentList().getExpressions();
            return unannotatedMember(arguments[arguments.length - 1]);
        }
        if (!strictNull || hasNullableType(expression) || !(member instanceof PsiMember named) || !PsiPlatformValues.isPlatform(member, trusted)) {
            return null;
        }
        PsiType type = member instanceof PsiMethod method ? method.getReturnType() : ((PsiField) member).getType();
        boolean declared = type != null && PsiPlatformValues.isNullable(named, type)
                || member instanceof PsiMethod method && PsiPlatformValues.returnsNullByContract(method);
        return declared ? null : named.getName();
    }

    /** A Java type as the build's messages write it in Axolotl. */
    static String axlType(String javaType) {
        String type = NULLABLE_TYPE.matcher(javaType.strip()).replaceAll("$1?");
        type = QUALIFIED_TYPE.matcher(type).replaceAll("$1").replaceAll("\\b[a-z]\\w*(?:\\.[a-z]\\w*)*\\.(?=[A-Z])", "");
        type = BUFFER.matcher(type).replaceAll(m -> m.group(1).equals("byte") ? "ByteArray" : "CharArray");
        return PRIMITIVE.matcher(type).replaceAll(m -> switch (m.group(1)) {
            case "int", "Integer" -> "Int";
            case "char" -> "Character";
            default -> Character.toUpperCase(m.group(1).charAt(0)) + m.group(1).substring(1);
        }).replace(",", ", ").replace(",  ", ", ");
    }

    /** `xs.get(0)` on a `List<String?>`: the type argument's annotation reaches the result. */
    private static boolean hasNullableType(PsiExpression expression) {
        PsiType type = expression.getType();
        return type != null && hasNullable(type.getAnnotations());
    }

    private static boolean hasNullable(PsiAnnotation[] annotations) {
        return Arrays.stream(annotations).anyMatch(a -> a.getQualifiedName() != null
                && (a.getQualifiedName().equals("Nullable") || a.getQualifiedName().endsWith(".Nullable")));
    }
}

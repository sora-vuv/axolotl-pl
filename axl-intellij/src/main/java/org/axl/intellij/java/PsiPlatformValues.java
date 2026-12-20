package org.axl.intellij.java;

import com.intellij.codeInsight.daemon.impl.analysis.JavaModuleGraphUtil;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiCompiledElement;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiEnumConstant;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiJavaCodeReferenceElement;
import com.intellij.psi.PsiJavaModule;
import com.intellij.psi.PsiMember;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.PsiModifierList;
import com.intellij.psi.PsiModifierListOwner;
import com.intellij.psi.PsiPackage;
import com.intellij.psi.PsiPrimitiveType;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiTypeParameter;
import com.intellij.psi.util.InheritanceUtil;
import com.intellij.psi.util.PsiUtil;
import com.intellij.psi.util.PsiUtilCore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.axl.compiler.JavaNullness;
import org.jetbrains.annotations.Nullable;

/**
 * Which members of the IDE's Java model say nothing about null, for strict null mode, as the build decides it with
 * javac: their values may be null, as if they had the type `T?`.
 */
final class PsiPlatformValues {

    private PsiPlatformValues() {}

    /**
     * A method or field whose result says nothing about null; locals, classes and constants are not. trusted holds the
     * packages, classes and members the build trusts, whose results are not null unless annotated so.
     */
    static boolean isPlatform(PsiElement element, Collection<String> trusted) {
        if (!(element instanceof PsiMethod || element instanceof PsiField) || element instanceof PsiEnumConstant
                || element instanceof PsiMethod method && method.isConstructor()) {
            return false;
        }
        PsiMember member = (PsiMember) element;
        // JDK constants like `System.out` are set once at class init; flagging them would bury real problems.
        if (member instanceof PsiField field && field.hasModifierProperty(PsiModifier.STATIC) && field.hasModifierProperty(PsiModifier.FINAL)
                && (isJdk(field) || field.computeConstantValue() != null || field.getContainingClass() != null
                && JavaNullness.neverNullConstant(String.valueOf(field.getContainingClass().getQualifiedName())))) {
            return false;
        }
        PsiType type = typeOf(member);
        if (type == null || type instanceof PsiPrimitiveType || neverNull(member) || fluent(member)
                || member instanceof PsiMethod && JavaNullness.returnsOptional(qualifiedName(type))) {
            return false;
        }
        return !trusted(member) && !trustedLibrary(member) && !argumentMatcher(member) && !named(trusted, member) && !ownCode(member)
                && !annotated(member, type, Set.of("NonNull", "NotNull", "Nonnull", "Nullable"));
    }

    /**
     * Java of the project's own source roots, in this module or another, rather than of a library: strict mode trusts it
     * as the default mode does, as the build does for the Java it compiles and the class directories of its projects.
     */
    private static boolean ownCode(PsiMember member) {
        VirtualFile file = member instanceof PsiCompiledElement ? null : PsiUtilCore.getVirtualFile(member);
        return file != null && ProjectFileIndex.getInstance(member.getProject()).isInSourceContent(file);
    }

    /** Whether a declaration states that it accepts or returns null, or NullAway's models say it returns null. */
    static boolean isNullable(PsiModifierListOwner owner, PsiType type) {
        return annotated(owner, type, Set.of("Nullable")) || owner instanceof PsiMethod method && method.getContainingClass() != null
                && JavaNullness.modeledNullable(hierarchy(method.getContainingClass()), method.getName(),
                        method.getParameterList().getParametersCount());
    }

    /** `poll` of a `Queue<String>` returns null when the queue is empty, although `String` has no `?`. */
    static boolean returnsNullByContract(PsiMethod method) {
        return !(method.getReturnType() instanceof PsiPrimitiveType) && method.getContainingClass() != null
                && JavaNullness.nullByContract(hierarchy(method.getContainingClass()), method.getName(),
                        method.getParameterList().getParametersCount(),
                        index -> qualifiedName(method.getParameterList().getParameters()[index].getType()));
    }

    /** The member, the classes around it, its package and its Java module: where `@NullMarked` may stand. */
    static List<PsiModifierListOwner> scopes(PsiMember member) {
        List<PsiModifierListOwner> result = new ArrayList<>();
        PsiClass outermost = null;
        for (PsiMember m = member; m != null; m = m.getContainingClass()) {
            result.add(m);
            if (m instanceof PsiClass cls) {
                outermost = cls;
            }
        }
        if (outermost != null) {
            PsiPackage pkg = JavaPsiFacade.getInstance(member.getProject()).findPackage(PsiUtil.getPackageName(outermost));
            if (pkg != null) {
                result.add(pkg);
            }
        }
        PsiJavaModule module = JavaModuleGraphUtil.findDescriptorByElement(member);
        if (module != null) {
            result.add(module);
        }
        return result;
    }

    /** Whether one of the annotations has one of the simple names, which is told without resolving it. */
    static boolean named(PsiAnnotation[] annotations, Set<String> names) {
        for (PsiAnnotation annotation : annotations) {
            PsiJavaCodeReferenceElement reference = annotation.getNameReferenceElement();
            if (reference != null && reference.getReferenceName() != null && names.contains(reference.getReferenceName())) {
                return true;
            }
        }
        return false;
    }

    static PsiAnnotation[] annotationsOn(PsiModifierListOwner owner) {
        PsiModifierList modifiers = owner.getModifierList();
        return modifiers == null ? PsiAnnotation.EMPTY_ARRAY : modifiers.getAnnotations();
    }

    static boolean annotated(PsiModifierListOwner owner, PsiType type, Set<String> names) {
        return named(annotationsOn(owner), names) || named(type.getAnnotations(), names);
    }

    /**
     * `builder.addModule(m)`, `reader.with(schema)`, `assertThat(x).isEqualTo(y)`: an instance method that returns its
     * own class, or the type parameter a builder or an assertion declares for itself (`B extends Builder<B>`), gives back
     * the receiver or a changed copy. Getters and finders of the same class may give null and are not counted.
     */
    private static boolean fluent(PsiMember member) {
        if (!(member instanceof PsiMethod method) || method.hasModifierProperty(PsiModifier.STATIC) || method.getContainingClass() == null
                || method.getName().startsWith("get") || method.getName().startsWith("find")
                || !(method.getReturnType() instanceof PsiClassType result)) {
            return false;
        }
        PsiClass owner = method.getContainingClass();
        PsiClass returned = result.resolve();
        if (returned instanceof PsiTypeParameter variable) {
            if (variable.getOwner() != owner) {
                return false;
            }
            PsiClassType[] bounds = variable.getExtendsListTypes();
            PsiClass bound = bounds.length == 0 ? null : bounds[0].resolve();
            // A self type bounded by a class the builder extends, as grpc's `ForwardingChannelBuilder2<T extends ManagedChannelBuilder<T>>`.
            boolean self = bounds.length > 0 && Arrays.stream(bounds[0].getParameters())
                    .anyMatch(p -> p instanceof PsiClassType c && method.getManager().areElementsEquivalent(c.resolve(), variable));
            return bound != null && (method.getManager().areElementsEquivalent(bound, owner)
                    || self && hierarchy(owner).contains(String.valueOf(bound.getQualifiedName())));
        }
        return returned != null && method.getManager().areElementsEquivalent(returned, owner);
    }

    /** A JDK method that never returns null although nothing says so; see {@link JavaNullness#neverNull}. */
    private static boolean neverNull(PsiMember member) {
        if (!(member instanceof PsiMethod method) || method.getContainingClass() == null) {
            return false;
        }
        PsiClass owner = method.getContainingClass();
        return JavaNullness.neverNull(hierarchy(owner), PsiUtil.getPackageName(owner) == null ? "" : PsiUtil.getPackageName(owner),
                method.getName(), method.getParameterList().getParametersCount(), method.hasModifierProperty(PsiModifier.STATIC),
                method.hasModifierProperty(PsiModifier.DEFAULT),
                index -> qualifiedName(method.getParameterList().getParameters()[index].getType()))
                || JavaNullness.antlrListAccessor(hierarchy(owner), owner.getContainingClass() == null ? List.of()
                        : hierarchy(owner.getContainingClass()), method.getParameterList().getParametersCount(),
                        qualifiedName(method.getReturnType()));
    }

    /** `System.getProperty("k", "d")` gives its last argument when it has nothing else to give. */
    static boolean returnsDefault(PsiMethod method) {
        return method.getContainingClass() != null && JavaNullness.returnsDefault(hierarchy(method.getContainingClass()),
                method.getName(), method.getParameterList().getParametersCount());
    }

    private static String qualifiedName(@Nullable PsiType type) {
        PsiClass resolved = type instanceof PsiClassType classType ? classType.resolve() : null;
        return resolved == null || resolved.getQualifiedName() == null ? "" : resolved.getQualifiedName();
    }

    /**
     * Axolotl's runtime, `Objects.requireNonNull`, code in a `@NullMarked` scope (but not in a `@NullUnmarked` one inside
     * it), and the stream operations pipes expand to state or guarantee their nullness. So do the methods of a package
     * with Spring's `@NonNullApi` and the fields of one with `@NonNullFields`, which make what is not `@Nullable` non-null.
     */
    private static boolean trusted(PsiMember member) {
        PsiClass owner = member.getContainingClass();
        String pkg = owner == null ? null : PsiUtil.getPackageName(owner);
        if ("axl.lang".equals(pkg) || "java.util.stream".equals(pkg)) {
            return true;
        }
        for (PsiClass c = owner; c != null; c = c.getContainingClass()) {
            if ("java.util.Objects".equals(c.getQualifiedName()) && String.valueOf(member.getName()).startsWith("requireNonNull")
                    || "java.util.Collection".equals(c.getQualifiedName()) && "stream".equals(member.getName())) {
                return true;
            }
        }
        String nonNull = member instanceof PsiField ? "org.springframework.lang.NonNullFields" : "org.springframework.lang.NonNullApi";
        for (PsiModifierListOwner scope : scopes(member)) {
            if (named(annotationsOn(scope), Set.of("NullUnmarked"))) {
                return false;
            }
            if (named(annotationsOn(scope), Set.of("NullMarked"))
                    || scope instanceof PsiPackage && Arrays.stream(annotationsOn(scope)).anyMatch(a -> a.hasQualifiedName(nonNull))) {
                return true;
            }
        }
        return false;
    }

    /** Whether the member is in a `@NullMarked` scope: the innermost `@NullMarked` or `@NullUnmarked` decides. */
    static boolean nullMarked(PsiMember member) {
        for (PsiModifierListOwner scope : scopes(member)) {
            if (named(annotationsOn(scope), Set.of("NullUnmarked"))) {
                return false;
            }
            if (named(annotationsOn(scope), Set.of("NullMarked"))) {
                return true;
            }
        }
        return false;
    }

    private static boolean trustedLibrary(PsiMember member) {
        PsiClass owner = member.getContainingClass();
        return owner != null && owner.getQualifiedName() != null && member.getName() != null
                && JavaNullness.trustedLibrary(owner.getQualifiedName(), member.getName());
    }

    private static boolean argumentMatcher(PsiMember member) {
        PsiClass owner = member.getContainingClass();
        return owner != null && owner.getQualifiedName() != null && member.getName() != null
                && JavaNullness.argumentMatcher(owner.getQualifiedName(), member.getName());
    }

    private static boolean named(Collection<String> names, PsiMember member) {
        PsiClass owner = member.getContainingClass();
        return owner != null && owner.getQualifiedName() != null && member.getName() != null
                && JavaNullness.named(names, owner.getQualifiedName(), member.getName());
    }

    static boolean isJdk(PsiMember member) {
        PsiClass owner = member.getContainingClass();
        String pkg = owner == null ? null : PsiUtil.getPackageName(owner);
        return pkg != null && (pkg.startsWith("java.") || pkg.startsWith("javax."));
    }

    /** The canonical names of a class and of all its supertypes, through which the tables find overrides. */
    private static List<String> hierarchy(PsiClass cls) {
        Set<String> names = new LinkedHashSet<>();
        names.add(String.valueOf(cls.getQualifiedName()));
        Set<PsiClass> supers = new LinkedHashSet<>();
        InheritanceUtil.getSuperClasses(cls, supers, true);
        for (PsiClass parent : supers) {
            if (parent.getQualifiedName() != null) {
                names.add(parent.getQualifiedName());
            }
        }
        return new ArrayList<>(names);
    }

    private static @Nullable PsiType typeOf(PsiMember member) {
        return member instanceof PsiMethod method ? method.getReturnType() : ((PsiField) member).getType();
    }
}

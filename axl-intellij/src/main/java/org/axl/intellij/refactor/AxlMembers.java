package org.axl.intellij.refactor;

import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiManager;
import com.intellij.psi.PsiMember;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.search.FilenameIndex;
import com.intellij.psi.search.GlobalSearchScope;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.axl.intellij.java.AxlLightClasses;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlFunction;
import org.axl.intellij.psi.AxlNamedElement;
import org.axl.intellij.psi.AxlType;
import org.axl.intellij.psi.AxlTypeDeclaration;
import org.axl.intellij.psi.AxlVariable;
import org.jetbrains.annotations.Nullable;

/**
 * The members of .axl types that find usages and rename treat as one, as the language server does: the members of the
 * same name in the types connected through supertypes, such as an interface's `val name` and the `name` fields of the
 * data classes that implement it; and the Java methods they override.
 */
final class AxlMembers {

    private AxlMembers() {}

    /** Whether an element is a field, value or method of an .axl type. */
    static boolean isMember(PsiElement element) {
        return (element instanceof AxlFunction || element instanceof AxlVariable) && element.getParent() instanceof AxlTypeDeclaration;
    }

    /** The member and the members of its name in the .axl types connected to its type through supertypes that declare the name. */
    static List<AxlNamedElement> related(AxlNamedElement member) {
        List<AxlNamedElement> result = new ArrayList<>(List.of(member));
        String name = member.getName();
        if (!isMember(member) || name == null) {
            return result;
        }
        List<AxlTypeDeclaration> declaring = new ArrayList<>();
        for (AxlTypeDeclaration type : projectTypes(member.getProject())) {
            if (memberNamed(type, name) != null) {
                declaring.add(type);
            }
        }
        AxlTypeDeclaration start = (AxlTypeDeclaration) member.getParent();
        Set<AxlTypeDeclaration> seen = new LinkedHashSet<>(List.of(start));
        Deque<AxlTypeDeclaration> waiting = new ArrayDeque<>(List.of(start));
        while (!waiting.isEmpty()) {
            AxlTypeDeclaration type = waiting.removeFirst();
            List<AxlTypeDeclaration> connected = new ArrayList<>(supertypes(type));
            declaring.stream().filter(other -> supertypes(other).contains(type)).forEach(connected::add);
            for (AxlTypeDeclaration next : connected) {
                AxlNamedElement other = memberNamed(next, name);
                if (other != null && seen.add(next)) {
                    waiting.add(next);
                    result.add(other);
                }
            }
        }
        return result;
    }

    /** The field, value or method of a name that a type declares; null if it declares none. */
    static @Nullable AxlNamedElement memberNamed(AxlTypeDeclaration type, String name) {
        for (AxlVariable field : type.fields()) {
            if (name.equals(field.getName())) {
                return field;
            }
        }
        for (AxlFunction method : type.methods()) {
            if (name.equals(method.getName())) {
                return method;
            }
        }
        return null;
    }

    /** The .axl types among the supertypes of a type. */
    static List<AxlTypeDeclaration> supertypes(AxlTypeDeclaration type) {
        List<AxlTypeDeclaration> result = new ArrayList<>();
        for (AxlType supertype : type.supertypes()) {
            if (axlType(target(supertype)) instanceof AxlTypeDeclaration declaration) {
                result.add(declaration);
            }
        }
        return result;
    }

    /** The Java classes among the supertypes of a type, and Object, which its members may override. */
    static List<PsiClass> javaSupertypes(AxlTypeDeclaration type) {
        List<PsiClass> result = new ArrayList<>();
        PsiClass light = AxlLightClasses.classOf(type);
        if (light == null) {
            return result;
        }
        for (PsiClass supertype : light.getSupers()) {
            if (axlType(supertype) == null) {
                result.add(supertype);
            }
        }
        return result;
    }

    /** The Java class, or Object, that declares a method of a name a member of the type would override; null if none does. */
    static @Nullable String javaDeclaring(AxlTypeDeclaration type, String name) {
        for (PsiClass supertype : javaSupertypes(type)) {
            for (PsiMethod method : supertype.findMethodsByName(name, true)) {
                if (method.getContainingClass() != null && axlType(method.getContainingClass()) == null) {
                    return method.getContainingClass().getQualifiedName();
                }
            }
        }
        return null;
    }

    /** The Java class that declares a method a member overrides, through its light methods; null if it overrides none. */
    static @Nullable String overriddenJava(AxlNamedElement member) {
        List<PsiMember> light = switch (member) {
            case AxlFunction function -> AxlLightClasses.methodOf(function) == null ? List.of() : List.of(AxlLightClasses.methodOf(function));
            case AxlVariable variable -> AxlLightClasses.membersOf(variable);
            default -> List.of();
        };
        for (PsiMember lightMember : light) {
            if (lightMember instanceof PsiMethod method) {
                for (PsiMethod overridden : method.findSuperMethods()) {
                    PsiClass owner = overridden.getContainingClass();
                    if (owner != null && axlType(owner) == null) {
                        return owner.getQualifiedName();
                    }
                }
            }
        }
        return null;
    }

    private static @Nullable PsiElement target(AxlType type) {
        return type.reference() == null || type.reference().getReference() == null ? null : type.reference().getReference().resolve();
    }

    /** The .axl type an element is or stands for in Java; null for other elements. */
    private static @Nullable AxlTypeDeclaration axlType(@Nullable PsiElement element) {
        if (element instanceof AxlTypeDeclaration declaration) {
            return declaration;
        }
        return element instanceof PsiClass cls && cls.getNavigationElement() instanceof AxlTypeDeclaration declaration ? declaration : null;
    }

    private static List<AxlTypeDeclaration> projectTypes(Project project) {
        List<AxlTypeDeclaration> result = new ArrayList<>();
        PsiManager manager = PsiManager.getInstance(project);
        for (var file : FilenameIndex.getAllFilesByExt(project, "axl", GlobalSearchScope.projectScope(project))) {
            if (manager.findFile(file) instanceof AxlFile axl) {
                result.addAll(axl.typeDeclarations());
            }
        }
        return result;
    }
}

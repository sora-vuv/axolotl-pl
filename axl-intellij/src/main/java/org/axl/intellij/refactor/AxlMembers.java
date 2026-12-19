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
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.axl.intellij.java.AxlLightClasses;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlFunction;
import org.axl.intellij.psi.AxlNamedElement;
import org.axl.intellij.psi.AxlType;
import org.axl.intellij.psi.AxlTypeDeclaration;
import org.axl.intellij.psi.AxlVariable;
import org.jetbrains.annotations.Nullable;

/** Members that implement the same interface method or value, and the Java methods they override. */
final class AxlMembers {

    private AxlMembers() {}

    /** Whether an element is a field, value or method of an .axl type. */
    static boolean isMember(PsiElement element) {
        return (element instanceof AxlFunction || element instanceof AxlVariable) && element.getParent() instanceof AxlTypeDeclaration;
    }

    /** Follow implementations both ways, keeping overloads apart even when a class implements several interfaces. */
    static List<AxlNamedElement> related(AxlNamedElement member) {
        String name = member.getName();
        if (!isMember(member) || name == null) {
            return List.of(member);
        }
        Map<AxlTypeDeclaration, List<AxlNamedElement>> children = new HashMap<>();
        for (AxlTypeDeclaration type : projectTypes(member.getProject())) {
            List<AxlNamedElement> named = membersNamed(type, name);
            if (!named.isEmpty()) {
                for (AxlTypeDeclaration parent : supertypes(type)) {
                    children.computeIfAbsent(parent, key -> new ArrayList<>()).addAll(named);
                }
            }
        }
        Set<AxlNamedElement> seen = new LinkedHashSet<>(List.of(member));
        Deque<AxlNamedElement> waiting = new ArrayDeque<>(seen);
        while (!waiting.isEmpty()) {
            AxlNamedElement current = waiting.removeFirst();
            AxlTypeDeclaration type = (AxlTypeDeclaration) current.getParent();
            for (AxlTypeDeclaration parent : supertypes(type)) {
                membersNamed(parent, name).stream().filter(other -> implementsMember(current, other))
                        .filter(seen::add).forEach(waiting::add);
            }
            children.getOrDefault(type, List.of()).stream().filter(other -> implementsMember(other, current))
                    .filter(seen::add).forEach(waiting::add);
        }
        return List.copyOf(seen);
    }

    /** The light method knows which overload it overrides, including the type arguments of a generic interface. */
    private static boolean implementsMember(AxlNamedElement child, AxlNamedElement parent) {
        if (child instanceof AxlFunction method && parent instanceof AxlFunction) {
            PsiMethod light = AxlLightClasses.methodOf(method);
            return light != null && Arrays.stream(light.findSuperMethods()).anyMatch(m -> m.getNavigationElement() == parent);
        }
        // An interface value may be computed by a method. A data class field supplies a no-argument method.
        if (child instanceof AxlFunction method) {
            return !method.isPrivate() && method.parameters().isEmpty();
        }
        if (parent instanceof AxlFunction method) {
            return !method.isPrivate() && method.parameters().isEmpty() && ((AxlTypeDeclaration) child.getParent()).isDataClass();
        }
        return true;
    }

    static List<AxlNamedElement> membersNamed(AxlTypeDeclaration type, String name) {
        List<AxlNamedElement> result = new ArrayList<>();
        type.fields().stream().filter(field -> name.equals(field.getName())).forEach(result::add);
        type.methods().stream().filter(method -> name.equals(method.getName())).forEach(result::add);
        return result;
    }

    /** All .axl supertypes, including through an interface that inherits the member without declaring it. */
    private static Set<AxlTypeDeclaration> supertypes(AxlTypeDeclaration type) {
        Set<AxlTypeDeclaration> seen = new LinkedHashSet<>(List.of(type));
        Deque<AxlTypeDeclaration> waiting = new ArrayDeque<>(seen);
        while (!waiting.isEmpty()) {
            for (AxlType supertype : waiting.removeFirst().supertypes()) {
                AxlTypeDeclaration parent = axlType(target(supertype));
                if (parent != null && seen.add(parent)) {
                    waiting.add(parent);
                }
            }
        }
        seen.remove(type);
        return seen;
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

package org.axl.intellij.java;

import com.intellij.lang.java.JavaLanguage;
import com.intellij.openapi.application.ex.ApplicationManagerEx;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtilCore;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.IndexNotReadyException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.roots.ProjectRootModificationTracker;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.CommonClassNames;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiAnnotationMemberValue;
import com.intellij.psi.PsiArrayInitializerMemberValue;
import com.intellij.psi.PsiArrayType;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.LambdaUtil;
import com.intellij.psi.PsiElementFinder;
import com.intellij.psi.PsiEnumConstant;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.PsiModifierList;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.PsiPrimitiveType;
import com.intellij.psi.PsiRecordComponent;
import com.intellij.psi.PsiReferenceExpression;
import com.intellij.psi.PsiSubstitutor;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiTypeParameter;
import com.intellij.psi.PsiTypeParameterListOwner;
import com.intellij.psi.PsiTypes;
import com.intellij.psi.PsiWildcardType;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.util.CachedValue;
import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;
import com.intellij.psi.util.InheritanceUtil;
import com.intellij.psi.util.MethodSignatureUtil;
import com.intellij.psi.util.PsiModificationTracker;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.psi.util.PsiUtil;
import com.intellij.psi.util.TypeConversionUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.ReflectedClasses;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.Nullable;

/**
 * The classes of a module's classpath from the IDE's Java model, as the build reads them with javac: the
 * libraries, the Java sources of the module and of the modules it depends on, and the module's JDK. A class
 * the model does not have, as in a module without a JDK, is read from the IDE's own JDK. One instance per
 * module serves all its files and keeps the answers until a Java file or the module's roots change.
 */
public final class PsiJavaClasses implements JavaClasses {

    private static final Key<CachedValue<PsiJavaClasses>> PRODUCTION = Key.create("axl.productionClasses");
    private static final Key<CachedValue<PsiJavaClasses>> TESTS = Key.create("axl.testClasses");

    private final Project project;
    private final GlobalSearchScope scope;
    // An empty Optional is a null answer, which the maps cannot hold.
    private final Map<String, Optional<ClassShape>> shapes = new ConcurrentHashMap<>();
    private final Map<String, Optional<Boolean>> functionalInterfaces = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<MethodShape>>> methods = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<Signature>>> signatures = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<List<TypeTerm>>>> lambdaParameters = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<Integer>>> lambdaResultTypeParameters = new ConcurrentHashMap<>();
    private final Map<String, Optional<TypeTerm>> resultTerms = new ConcurrentHashMap<>();
    private final Map<String, Optional<GenericResult>> staticResultTerms = new ConcurrentHashMap<>();
    private final Map<String, Optional<String>> fields = new ConcurrentHashMap<>();
    private final Map<String, Optional<String>> results = new ConcurrentHashMap<>();
    private final Map<String, Optional<String>> validated = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<String>>> annotations = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<String>>> targets = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<String>>> thrown = new ConcurrentHashMap<>();
    private final Map<String, Optional<List<OverridableMethod>>> overridable = new ConcurrentHashMap<>();

    private PsiJavaClasses(Module module, boolean tests) {
        this.project = module.getProject();
        this.scope = GlobalSearchScope.moduleWithDependenciesAndLibrariesScope(module, tests);
    }

    /** The classes the file's module reads, with its test classpath for a test file; the JDK alone outside a module or while indexing. */
    public static JavaClasses of(AxlFile file) {
        Project project = file.getProject();
        Module module = ModuleUtilCore.findModuleForPsiElement(file);
        VirtualFile own = file.getOriginalFile().getVirtualFile();
        if (module == null || own == null || DumbService.isDumb(project)) {
            return ReflectedClasses.JDK;
        }
        boolean tests = ProjectFileIndex.getInstance(project).isInTestSourceContent(own);
        return CachedValuesManager.getManager(project).getCachedValue(module, tests ? TESTS : PRODUCTION,
                () -> CachedValueProvider.Result.create(new PsiJavaClasses(module, tests), ProjectRootModificationTracker.getInstance(project),
                        PsiModificationTracker.getInstance(project).forLanguage(JavaLanguage.INSTANCE)), false);
    }

    @Override
    public boolean functionalInterface(String qualifiedName) {
        return Boolean.TRUE.equals(answer(functionalInterfaces, qualifiedName, qualifiedName,
                cls -> cls.isInterface() && !cls.isAnnotationType() && !cls.hasModifierProperty(PsiModifier.SEALED)
                        && LambdaUtil.getFunctionalInterfaceMethod(cls) != null,
                jdk -> jdk.functionalInterface(qualifiedName)));
    }

    @Override
    public @Nullable ClassShape shape(String qualifiedName) {
        return answer(shapes, qualifiedName, qualifiedName, PsiJavaClasses::shapeOf, jdk -> jdk.shape(qualifiedName));
    }

    @Override
    public List<MethodShape> methods(String qualifiedName) {
        return answer(methods, qualifiedName, qualifiedName, PsiJavaClasses::methodsOf, jdk -> jdk.methods(qualifiedName));
    }

    @Override
    public List<Signature> signatures(String qualifiedName, String name) {
        return signatures(qualifiedName, name, false);
    }

    @Override
    public List<Signature> signatures(String qualifiedName, String name, boolean staticOnly) {
        return answer(signatures, qualifiedName + "#" + name + (staticOnly ? "#static" : ""), qualifiedName,
                cls -> signaturesOf(cls, name, staticOnly), jdk -> jdk.signatures(qualifiedName, name, staticOnly));
    }

    @Override
    public List<Signature> importedSignatures(String qualifiedName, String name, String packageName) {
        return answer(signatures, qualifiedName + "#" + name + "#import#" + packageName, qualifiedName,
                cls -> members(cls, name).stream().filter(m -> accessible(cls, m, packageName, true))
                        .map(PsiJavaClasses::signature).toList(),
                jdk -> jdk.importedSignatures(qualifiedName, name, packageName));
    }

    @Override
    public List<Signature> inheritedSignatures(String qualifiedName, String name, String packageName) {
        return answer(signatures, qualifiedName + "#" + name + "#inherit#" + packageName, qualifiedName,
                cls -> members(cls, name).stream().filter(m -> accessible(cls, m, packageName, false))
                        .map(PsiJavaClasses::signature).toList(),
                jdk -> jdk.inheritedSignatures(qualifiedName, name, packageName));
    }

    @Override
    public List<List<TypeTerm>> lambdaParameters(String qualifiedName, String name, int arity, int index, int count) {
        return answer(lambdaParameters, qualifiedName + "#" + name + "#" + arity + "#" + index + "#" + count, qualifiedName,
                cls -> lambdaParametersOf(cls, name, arity, index, count), jdk -> jdk.lambdaParameters(qualifiedName, name, arity, index, count));
    }

    @Override
    public List<Integer> lambdaResultTypeParameters(String qualifiedName, String name, int arity,
                                                    int index, int count, int typeArguments) {
        String key = qualifiedName + "#" + name + "#" + arity + "#" + index + "#" + count + "#" + typeArguments;
        return answer(lambdaResultTypeParameters, key, qualifiedName,
                cls -> lambdaResultTypeParametersOf(cls, name, arity, index, count, typeArguments),
                jdk -> jdk.lambdaResultTypeParameters(qualifiedName, name, arity, index, count, typeArguments));
    }

    @Override
    public TypeTerm resultTerm(String qualifiedName, String name, int arity) {
        TypeTerm term = answer(resultTerms, qualifiedName + "#" + name + "#" + arity, qualifiedName, cls -> resultTermOf(cls, name, arity),
                jdk -> jdk.resultTerm(qualifiedName, name, arity));
        return term == null ? TypeTerm.UNKNOWN : term;
    }

    @Override
    public @Nullable GenericResult staticResultTerm(String qualifiedName, String name, int arity) {
        return answer(staticResultTerms, qualifiedName + "#" + name + "#" + arity, qualifiedName, cls -> staticResultTermOf(cls, name, arity),
                jdk -> jdk.staticResultTerm(qualifiedName, name, arity));
    }

    @Override
    public @Nullable String fieldType(String qualifiedName, String name) {
        return answer(fields, qualifiedName + "#" + name, qualifiedName, cls -> {
            PsiField field = cls.findFieldByName(name, false);
            if (field == null || field instanceof PsiEnumConstant || !field.hasModifierProperty(PsiModifier.PUBLIC)) { return null; }
            PsiType type = field.getType();
            if (type instanceof PsiClassType ref && ref.resolve() instanceof PsiTypeParameter) { return null; }
            return erasedName(TypeConversionUtil.erasure(type));
        }, jdk -> jdk.fieldType(qualifiedName, name));
    }

    @Override
    public @Nullable String result(String qualifiedName, String name, int arity) {
        return answer(results, qualifiedName + "#" + name + "#" + arity, qualifiedName, cls -> resultOf(cls, name, arity),
                jdk -> jdk.result(qualifiedName, name, arity));
    }

    @Override
    public @Nullable String validated(String qualifiedName, String name, int arity) {
        return answer(validated, qualifiedName + "#" + name + "#" + arity, qualifiedName, cls -> validatedOf(cls, name, arity),
                jdk -> jdk.validated(qualifiedName, name, arity));
    }

    @Override
    public List<String> annotations(String qualifiedName) {
        return answer(annotations, qualifiedName, qualifiedName, PsiJavaClasses::annotationsOf, jdk -> jdk.annotations(qualifiedName));
    }

    @Override
    public @Nullable List<String> targets(String qualifiedName) {
        return answer(targets, qualifiedName, qualifiedName, PsiJavaClasses::targetsOf, jdk -> jdk.targets(qualifiedName));
    }

    @Override
    public @Nullable List<String> thrown(String qualifiedName, String name, int arity) {
        return answer(thrown, qualifiedName + "#" + name + "#" + arity, qualifiedName, cls -> thrownOf(cls, name, arity),
                jdk -> jdk.thrown(qualifiedName, name, arity));
    }

    @Override
    public List<OverridableMethod> overridable(String qualifiedName) {
        return answer(overridable, qualifiedName, qualifiedName, PsiJavaClasses::overridableOf, jdk -> jdk.overridable(qualifiedName));
    }

    /**
     * The answer kept under the key, or read from the class in the model, or from the IDE's JDK when the model does
     * not have it. While the indexes are being built it is read from the JDK and not kept.
     */
    private <T> @Nullable T answer(Map<String, Optional<T>> answers, String key, String qualifiedName,
                                   Function<PsiClass, T> fromModel, Function<JavaClasses, T> fromJdk) {
        Optional<T> known = answers.get(key);
        if (known != null) {
            return known.orElse(null);
        }
        Optional<T> read = read(() -> {
            PsiClass cls = find(qualifiedName);
            return Optional.ofNullable(cls == null ? fromJdk.apply(ReflectedClasses.JDK) : fromModel.apply(cls));
        });
        if (read == null) {
            return fromJdk.apply(ReflectedClasses.JDK);
        }
        answers.put(key, read);
        return read.orElse(null);
    }

    /**
     * The translator asks on a thread of its own while its caller holds the read lock, so the model is read
     * in a read action of this thread; it cannot wait for a pending write action, which waits for the caller,
     * so the caller is canceled instead. Null while the indexes are being built: the answer is not kept then.
     */
    private <T> @Nullable T read(Supplier<T> question) {
        List<T> answer = new ArrayList<>(1);
        boolean[] indexing = {false};
        Runnable run = () -> {
            try {
                answer.add(question.get());
            } catch (IndexNotReadyException e) {
                indexing[0] = true;
            }
        };
        if (!ApplicationManagerEx.getApplicationEx().tryRunReadAction(run)) {
            throw new ProcessCanceledException();
        }
        return indexing[0] ? null : answer.getFirst();
    }

    /** The class of the classpath, without the classes of .axl files, whose translation may ask for this one. */
    private @Nullable PsiClass find(String qualifiedName) {
        for (PsiElementFinder finder : PsiElementFinder.EP.getExtensions(project)) {
            if (!(finder instanceof AxlClassFinder)) {
                PsiClass found = finder.findClass(qualifiedName, scope);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static ClassShape shapeOf(PsiClass cls) {
        List<String> typeParameters = Arrays.stream(cls.getTypeParameters()).map(PsiTypeParameter::getName).toList();
        List<Supertype> supertypes = new ArrayList<>();
        for (PsiClassType type : cls.isInterface() ? cls.getExtendsListTypes() : cls.getImplementsListTypes()) {
            supertypes.add(supertype(type, typeParameters));
        }
        if (!cls.isInterface() && !"java.lang.Object".equals(cls.getQualifiedName())) {
            PsiClassType[] extended = cls.getExtendsListTypes();
            String implicit = cls.isEnum() ? "java.lang.Enum" : cls.isRecord() ? "java.lang.Record" : "java.lang.Object";
            supertypes.add(extended.length > 0 ? supertype(extended[0], typeParameters) : new Supertype(implicit, List.of()));
        }
        List<String> components = Arrays.stream(cls.getRecordComponents()).map(PsiRecordComponent::getName).toList();
        List<String> constants = Arrays.stream(cls.getFields()).filter(f -> f instanceof PsiEnumConstant).map(PsiField::getName).toList();
        return new ClassShape(cls.isInterface(), typeParameters, supertypes, components, permitted(cls), constants);
    }

    private static List<String> annotationsOf(PsiClass cls) {
        PsiModifierList modifiers = cls.getModifierList();
        return modifiers == null ? List.of()
                : Arrays.stream(modifiers.getAnnotations()).map(PsiAnnotation::getQualifiedName).filter(Objects::nonNull).toList();
    }

    /** The supertype with, where it is written with a type parameter of the class, the name of that parameter. */
    private static Supertype supertype(PsiClassType type, List<String> typeParameters) {
        List<String> arguments = new ArrayList<>();
        for (PsiType argument : type.getParameters()) {
            String name = argument instanceof PsiClassType written && !written.hasParameters() ? written.getClassName() : null;
            arguments.add(name != null && typeParameters.contains(name) ? name : "");
        }
        return new Supertype(qualifiedName(type), arguments);
    }

    /** What a sealed class permits: the classes it names, or without a `permits` clause those of its file that extend it. */
    private static List<String> permitted(PsiClass cls) {
        if (!cls.hasModifierProperty(PsiModifier.SEALED)) {
            return List.of();
        }
        PsiClassType[] named = cls.getPermitsListTypes();
        if (named.length > 0) {
            return Arrays.stream(named).map(PsiJavaClasses::qualifiedName).toList();
        }
        return PsiTreeUtil.findChildrenOfType(cls.getContainingFile(), PsiClass.class).stream()
                .filter(c -> c.isInheritor(cls, false) && c.getQualifiedName() != null).map(PsiClass::getQualifiedName).toList();
    }

    private static List<MethodShape> methodsOf(PsiClass cls) {
        if (!cls.isInterface()) {
            return List.of();
        }
        List<MethodShape> shapes = new ArrayList<>();
        for (PsiMethod method : cls.getAllMethods()) {
            PsiClass owner = method.getContainingClass();
            // The methods of Object are among those of an interface as well.
            if (owner == null || !owner.isInterface() || method.hasModifierProperty(PsiModifier.STATIC) || method.isConstructor()) {
                continue;
            }
            List<Boolean> parameters = Arrays.stream(method.getParameterList().getParameters())
                    .map(p -> typeParameter(p.getType(), owner) != null).toList();
            PsiType result = method.getReturnType();
            boolean typeVariable = result != null && (typeParameter(result, owner) != null || typeParameter(result, method) != null);
            shapes.add(new MethodShape(method.getName(), parameters, typeVariable));
        }
        return shapes;
    }

    private static List<Signature> signaturesOf(PsiClass cls, String name, boolean staticOnly) {
        boolean constructors = name.equals("<init>");
        List<Signature> found = new ArrayList<>();
        if (constructors && staticOnly) { return List.of(); }
        // A class without a constructor has the default one, public like the class.
        if (constructors && cls.getConstructors().length == 0 && !cls.isInterface() && !cls.isEnum() && cls.hasModifierProperty(PsiModifier.PUBLIC)) {
            found.add(new Signature(List.of(), false, false));
        }
        for (PsiMethod method : constructors ? Arrays.asList(cls.getConstructors()) : members(cls, name)) {
            if (method.hasModifierProperty(PsiModifier.PUBLIC) && (!staticOnly || method.hasModifierProperty(PsiModifier.STATIC))) {
                found.add(signature(method));
            }
        }
        return found;
    }

    private static Signature signature(PsiMethod method) {
        List<String> parameters = Arrays.stream(method.getParameterList().getParameters())
                .map(p -> erased(p.getType(), method)).toList();
        return new Signature(parameters, method.isVarArgs(), !method.isConstructor() && PsiTypes.voidType().equals(method.getReturnType()));
    }

    private static boolean accessible(PsiClass cls, PsiMethod method, String packageName, boolean staticOnly) {
        PsiClass owner = method.getContainingClass();
        if (staticOnly) {
            if (!method.hasModifierProperty(PsiModifier.STATIC) || method.hasModifierProperty(PsiModifier.PRIVATE)) { return false; }
        } else if (!inherited(method) || cls.isInterface() && owner != null && !owner.isInterface()) {
            return false;
        }
        if (method.hasModifierProperty(PsiModifier.PUBLIC) || !staticOnly && method.hasModifierProperty(PsiModifier.PROTECTED)) {
            return true;
        }
        if (owner == null || !packageName.equals(PsiUtil.getPackageName(owner))) {
            return false;
        }
        if (method.hasModifierProperty(PsiModifier.PROTECTED) || owner == cls) {
            return true;
        }
        // Package-private methods are lost at the first subclass in another package.
        Set<PsiClass> seen = new HashSet<>();
        for (PsiClass type = cls; type != null && seen.add(type); type = type.getSuperClass()) {
            if (type == owner) { return true; }
            if (!packageName.equals(PsiUtil.getPackageName(type))) { return false; }
        }
        return false;
    }

    /**
     * The parameter types of the functional interface at that position of the public instance methods of that name, as javac
     * reads them: seen from the class, with the type arguments of the interface that are wildcards read as their bounds.
     */
    private static List<List<TypeTerm>> lambdaParametersOf(PsiClass cls, String name, int arity, int index, int count) {
        boolean constructors = name.equals("<init>");
        List<List<TypeTerm>> found = new ArrayList<>();
        for (PsiMethod method : constructors ? Arrays.asList(cls.getConstructors()) : members(cls, name)) {
            PsiClass owner = method.getContainingClass();
            if (!method.hasModifierProperty(PsiModifier.PUBLIC) || method.hasModifierProperty(PsiModifier.STATIC) || method.isVarArgs()
                    || method.getParameterList().getParametersCount() != arity || index < 0 || index >= arity || owner == null) {
                continue;
            }
            PsiSubstitutor seen = owner == cls ? PsiSubstitutor.EMPTY : TypeConversionUtil.getMaybeSuperClassSubstitutor(owner, cls, PsiSubstitutor.EMPTY);
            if (seen == null) {
                continue;
            }
            List<TypeTerm> parameters = functionParameters(seen.substitute(method.getParameterList().getParameters()[index].getType()), cls, count);
            if (parameters != null) {
                found.add(parameters);
            }
        }
        return found;
    }

    private record FunctionType(PsiMethod method, PsiSubstitutor substitutor, boolean raw) {}

    private static @Nullable FunctionType functionType(PsiType functional, int count) {
        PsiClass element = functional instanceof PsiClassType classType ? classType.resolve() : null;
        if (element == null || !element.isInterface()) {
            return null;
        }
        PsiMethod function = LambdaUtil.getFunctionalInterfaceMethod(element);
        PsiClass declaring = function == null ? null : function.getContainingClass();
        if (declaring == null || function.getParameterList().getParametersCount() != count || function.hasTypeParameters()) {
            return null;
        }
        // `Predicate<? super T>` is the type of a lambda that takes a `T`.
        PsiType[] written = ((PsiClassType) functional).getParameters();
        PsiTypeParameter[] parameters = element.getTypeParameters();
        boolean raw = written.length != parameters.length;
        PsiSubstitutor substitutor = PsiSubstitutor.EMPTY;
        for (int i = 0; i < parameters.length && !raw; i++) {
            substitutor = substitutor.put(parameters[i], written[i] instanceof PsiWildcardType wildcard ? wildcardBound(wildcard, element) : written[i]);
        }
        PsiSubstitutor seen = TypeConversionUtil.getMaybeSuperClassSubstitutor(declaring, element, substitutor);
        if (seen == null) {
            return null;
        }
        return new FunctionType(function, seen, raw);
    }

    /** The parameters of the one abstract method of a functional interface, or null when the type is not one that has count. */
    private static @Nullable List<TypeTerm> functionParameters(PsiType functional, PsiClass owner, int count) {
        FunctionType function = functionType(functional, count);
        if (function == null) { return null; }
        List<TypeTerm> terms = new ArrayList<>();
        for (PsiParameter parameter : function.method().getParameterList().getParameters()) {
            terms.add(term(function.raw() ? TypeConversionUtil.erasure(parameter.getType(), function.substitutor())
                    : function.substitutor().substitute(parameter.getType()), owner));
        }
        return terms;
    }

    private static List<Integer> lambdaResultTypeParametersOf(PsiClass cls, String name, int arity,
                                                              int index, int count, int typeArguments) {
        if (index < 0 || index >= arity || typeArguments <= 0) { return List.of(); }
        List<Integer> found = new ArrayList<>();
        for (PsiMethod method : members(cls, name)) {
            if (!method.hasModifierProperty(PsiModifier.PUBLIC) || method.isVarArgs()
                    || method.getParameterList().getParametersCount() != arity || method.getTypeParameters().length != typeArguments) { continue; }
            // Method variables are recovered; receiver-only variables deliberately remain unknown.
            PsiParameter parameter = method.getParameterList().getParameters()[index];
            // Source parameter stubs may omit nested type-use annotations until the
            // type element is loaded. Read its qualified type before SAM substitution.
            var syntax = parameter.getTypeElement();
            FunctionType function = functionType(syntax == null ? parameter.getType() : syntax.getType(), count);
            if (function == null) { continue; }
            PsiType declared = function.method().getReturnType();
            PsiType result = declared == null ? null : function.raw() ? TypeConversionUtil.erasure(declared, function.substitutor())
                    : function.substitutor().substitute(declared);
            Set<String> nullable = Set.of("Nullable", "CheckForNull");
            boolean mayBeNull = declared == null || result == null
                    || PsiPlatformValues.annotated(function.method(), declared, nullable)
                    || PsiPlatformValues.annotated(function.method(), result, nullable);
            TypeTerm returned = mayBeNull ? TypeTerm.UNKNOWN : term(result, method);
            found.add(returned.parameter());
        }
        return List.copyOf(found);
    }

    private static PsiType wildcardBound(PsiWildcardType wildcard, PsiClass place) {
        return wildcard.getBound() != null ? wildcard.getBound() : PsiType.getJavaLangObject(place.getManager(), place.getResolveScope());
    }

    /** A type in terms of the type parameters of the class or method, see {@link TypeTerm}. */
    private static TypeTerm term(@Nullable PsiType type, PsiTypeParameterListOwner owner) {
        if (type instanceof PsiWildcardType wildcard) {
            return wildcard.getBound() == null ? TypeTerm.UNKNOWN : term(wildcard.getBound(), owner);
        }
        if (!(type instanceof PsiClassType classType)) {
            return TypeTerm.UNKNOWN;
        }
        PsiClass cls = classType.resolve();
        if (cls instanceof PsiTypeParameter parameter) {
            boolean ofOwner = parameter.getOwner() != null && owner.getManager().areElementsEquivalent(parameter.getOwner(), owner);
            return ofOwner ? new TypeTerm("", parameter.getIndex(), List.of()) : TypeTerm.UNKNOWN;
        }
        if (cls == null || cls.getQualifiedName() == null) {
            return TypeTerm.UNKNOWN;
        }
        return new TypeTerm(cls.getQualifiedName(), -1, Arrays.stream(classType.getParameters()).map(a -> term(a, owner)).toList());
    }

    /**
     * The result of the public instance methods of that name that may take that many arguments, as javac reads it: seen from the
     * class, unknown for varargs and when the methods differ.
     */
    private static TypeTerm resultTermOf(PsiClass cls, String name, int arity) {
        TypeTerm found = null;
        for (PsiMethod method : members(cls, name)) {
            int count = method.getParameterList().getParametersCount();
            PsiClass owner = method.getContainingClass();
            if (!method.hasModifierProperty(PsiModifier.PUBLIC) || method.hasModifierProperty(PsiModifier.STATIC) || owner == null
                    || count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                continue;
            }
            PsiSubstitutor seen = owner == cls ? PsiSubstitutor.EMPTY : TypeConversionUtil.getMaybeSuperClassSubstitutor(owner, cls, PsiSubstitutor.EMPTY);
            PsiType returned = method.getReturnType();
            TypeTerm term = method.isVarArgs() || seen == null || returned == null ? TypeTerm.UNKNOWN : term(seen.substitute(returned), cls);
            if (found != null && !found.equals(term)) {
                return TypeTerm.UNKNOWN;
            }
            found = term;
        }
        return found == null ? TypeTerm.UNKNOWN : found;
    }

    /** The one public static method of that name and arity, when it has type parameters and no varargs; null otherwise. */
    private static @Nullable GenericResult staticResultTermOf(PsiClass cls, String name, int arity) {
        PsiMethod found = null;
        for (PsiMethod method : members(cls, name)) {
            int count = method.getParameterList().getParametersCount();
            if (!method.hasModifierProperty(PsiModifier.PUBLIC) || !method.hasModifierProperty(PsiModifier.STATIC)
                    || count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = method;
        }
        if (found == null || found.isVarArgs() || !found.hasTypeParameters()) {
            return null;
        }
        PsiMethod generic = found;
        List<TypeTerm> parameters = Arrays.stream(generic.getParameterList().getParameters()).map(p -> term(p.getType(), generic)).toList();
        return new GenericResult(term(generic.getReturnType(), generic), parameters, generic.getTypeParameters().length);
    }

    /** As javac reads it: the one result type of the public methods that may take that many arguments. */
    private static @Nullable String resultOf(PsiClass cls, String name, int arity) {
        String result = null;
        for (PsiMethod method : members(cls, name)) {
            int count = method.getParameterList().getParametersCount();
            if (!method.hasModifierProperty(PsiModifier.PUBLIC) || count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                continue;
            }
            PsiType returned = method.getReturnType();
            if (returned == null || method.isVarArgs() || isTypeVariable(returned, method)) {
                return null;
            }
            String found = erased(returned, method);
            if (result != null && !result.equals(found)) {
                return null;
            }
            result = found;
        }
        return result;
    }

    private static @Nullable String validatedOf(PsiClass cls, String name, int arity) {
        String result = null;
        for (PsiMethod method : members(cls, name)) {
            int count = method.getParameterList().getParametersCount();
            if (!method.hasModifierProperty(PsiModifier.PUBLIC) || !method.hasModifierProperty(PsiModifier.STATIC)
                    || count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                continue;
            }
            String found = count == 0 ? null : validatedType(method);
            if (found == null || result != null && !result.equals(found)) {
                return null;
            }
            result = found;
        }
        return result;
    }

    /** The class a method returns when that is the type of its first parameter, "" for a type variable, or null. */
    private static @Nullable String validatedType(PsiMethod method) {
        PsiParameter first = method.getParameterList().getParameters()[0];
        PsiType taken = first.getType();
        PsiType returned = method.getReturnType();
        // In a null-marked scope a parameter without @Nullable does not take null.
        boolean takesNull = PsiPlatformValues.annotated(first, taken, Set.of("Nullable", "CheckForNull"))
                || !PsiPlatformValues.annotated(first, taken, Set.of("NonNull", "NotNull", "Nonnull"))
                && !PsiPlatformValues.nullMarked(method);
        if (!takesNull || returned == null || PsiPlatformValues.annotated(method, returned, Set.of("Nullable"))
                || !(taken instanceof PsiClassType takenType) || !(returned instanceof PsiClassType returnedType)) {
            return null;
        }
        PsiClass takenClass = takenType.resolve();
        if (takenClass == null || !method.getManager().areElementsEquivalent(takenClass, returnedType.resolve())) {
            return null;
        }
        return takenClass instanceof PsiTypeParameter ? "" : takenClass.getQualifiedName();
    }


    /** The constants of the annotation type's `@Target`, every declaration without one; null for another class. */
    private static @Nullable List<String> targetsOf(PsiClass cls) {
        if (!cls.isAnnotationType()) {
            return null;
        }
        PsiModifierList modifiers = cls.getModifierList();
        PsiAnnotation target = modifiers == null ? null : modifiers.findAnnotation("java.lang.annotation.Target");
        if (target == null) {
            return DECLARATIONS;
        }
        // `@Target(FIELD)` holds one constant, `@Target({FIELD, METHOD})` a list of them.
        PsiAnnotationMemberValue value = target.findDeclaredAttributeValue(null);
        PsiAnnotationMemberValue[] constants = value instanceof PsiArrayInitializerMemberValue list ? list.getInitializers()
                : value == null ? PsiAnnotationMemberValue.EMPTY_ARRAY : new PsiAnnotationMemberValue[] {value};
        List<String> result = new ArrayList<>();
        for (PsiAnnotationMemberValue constant : constants) {
            if (constant instanceof PsiReferenceExpression reference && reference.getReferenceName() != null) {
                result.add(reference.getReferenceName());
            }
        }
        return result;
    }

    /**
     * The checked exceptions that all the overridable methods of that name and arity declare, without one whose
     * superclass is among them; null when there is no such method.
     */
    private static @Nullable List<String> thrownOf(PsiClass cls, String name, int arity) {
        List<PsiClass> common = null;
        for (PsiMethod method : members(cls, name)) {
            if (method.getParameterList().getParametersCount() != arity || method.hasModifierProperty(PsiModifier.STATIC)
                    || method.hasModifierProperty(PsiModifier.PRIVATE) || method.hasModifierProperty(PsiModifier.FINAL)) {
                continue;
            }
            List<PsiClass> checked = Arrays.stream(method.getThrowsList().getReferencedTypes()).map(PsiClassType::resolve)
                    .filter(c -> c != null && !(c instanceof PsiTypeParameter) && c.getQualifiedName() != null
                            && !InheritanceUtil.isInheritor(c, CommonClassNames.JAVA_LANG_RUNTIME_EXCEPTION)
                            && !InheritanceUtil.isInheritor(c, CommonClassNames.JAVA_LANG_ERROR))
                    .toList();
            // An override may only throw what each method it may override declares.
            common = common == null ? checked : common.stream().filter(c -> sameNamed(checked, c)).toList();
        }
        if (common == null) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (PsiClass exception : common) {
            boolean covered = common.stream().anyMatch(o -> !Objects.equals(o.getQualifiedName(), exception.getQualifiedName())
                    && exception.isInheritor(o, true));
            if (!covered && !result.contains(exception.getQualifiedName())) {
                result.add(exception.getQualifiedName());
            }
        }
        return result;
    }

    /** The public and protected instance methods a subclass can override, without those of `Object` and those overridden. */
    private static List<OverridableMethod> overridableOf(PsiClass cls) {
        List<PsiMethod> all = Arrays.stream(cls.getAllMethods())
                .filter(m -> !m.isConstructor() && !m.hasModifierProperty(PsiModifier.STATIC)
                        && (m.hasModifierProperty(PsiModifier.PUBLIC) || m.hasModifierProperty(PsiModifier.PROTECTED))
                        && m.getContainingClass() != null
                        && !CommonClassNames.JAVA_LANG_OBJECT.equals(m.getContainingClass().getQualifiedName()) && !(cls.isRecord() && isRecordMethod(m)))
                .toList();
        List<OverridableMethod> result = new ArrayList<>();
        for (PsiMethod method : all) {
            // A final method is not overridable, but it hides the method it overrides.
            if (method.hasModifierProperty(PsiModifier.FINAL) || all.stream().anyMatch(o -> o != method && overrides(o, method))) {
                continue;
            }
            PsiParameter[] parameters = method.getParameterList().getParameters();
            var found = new OverridableMethod(method.getName(),
                    Arrays.stream(parameters).map(p -> erased(p.getType(), method)).toList(),
                    Arrays.stream(parameters).map(p -> !(p.getType() instanceof PsiArrayType) && isTypeVariable(p.getType(), method)).toList(),
                    method.getReturnType() == null ? "" : erasedName(TypeConversionUtil.erasure(method.getReturnType())),
                    Arrays.stream(parameters).map(p -> wildcards(p.getType(), method)).toList());
            if (!result.contains(found)) {
                result.add(found);
            }
        }
        return result;
    }

    /** The abstract `equals`, `hashCode` and `toString` of `Record`, which every record implements as final methods. */
    private static boolean isRecordMethod(PsiMethod method) {
        return method.getContainingClass() != null && "java.lang.Record".equals(method.getContainingClass().getQualifiedName())
                && Set.of("equals", "hashCode", "toString").contains(method.getName());
    }

    private static boolean sameNamed(List<PsiClass> classes, PsiClass cls) {
        return classes.stream().anyMatch(c -> Objects.equals(c.getQualifiedName(), cls.getQualifiedName()));
    }

    /**
     * The methods of that name a class declares or inherits, as javac lists its members: without those another of them
     * overrides or hides, the private ones of its supertypes and the static ones of the interfaces it extends.
     */
    private static List<PsiMethod> members(PsiClass cls, String name) {
        List<PsiMethod> all = Arrays.stream(cls.findMethodsByName(name, true))
                .filter(m -> !m.isConstructor() && (m.getContainingClass() == cls || inherited(m))).toList();
        return all.stream().filter(m -> all.stream().noneMatch(o -> o != m && overrides(o, m))).toList();
    }

    private static boolean inherited(PsiMethod method) {
        PsiClass owner = method.getContainingClass();
        return !method.hasModifierProperty(PsiModifier.PRIVATE)
                && !(method.hasModifierProperty(PsiModifier.STATIC) && owner != null && owner.isInterface());
    }

    private static boolean overrides(PsiMethod method, PsiMethod other) {
        PsiClass owner = method.getContainingClass();
        PsiClass otherOwner = other.getContainingClass();
        return owner != null && otherOwner != null && method.getName().equals(other.getName()) && owner.isInheritor(otherOwner, true)
                && (MethodSignatureUtil.areErasedParametersEqual(method.getSignature(PsiSubstitutor.EMPTY),
                        other.getSignature(PsiSubstitutor.EMPTY)) ||Arrays.asList(method.findSuperMethods(otherOwner)).contains(other));
    }

    /** Whether a type names a type parameter of the method or of a class around it. */
    private static boolean isTypeVariable(PsiType type, PsiMethod method) {
        for (PsiTypeParameterListOwner owner = method; owner != null; owner = owner.getContainingClass()) {
            if (typeParameter(type, owner) != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * The type parameter of the owner a type names. Only a name such a parameter has is resolved: resolving
     * another one may translate an .axl file, which may be the one asking.
     */
    private static @Nullable PsiTypeParameter typeParameter(PsiType type, PsiTypeParameterListOwner owner) {
        if (!(type instanceof PsiClassType classType) || classType.hasParameters()) {
            return null;
        }
        Set<String> names = Arrays.stream(owner.getTypeParameters()).map(PsiTypeParameter::getName).collect(Collectors.toSet());
        if (!names.contains(classType.getClassName())) {
            return null;
        }
        return classType.resolve() instanceof PsiTypeParameter parameter && parameter.getOwner() == owner ? parameter : null;
    }

    /** As javac erases a parameter, `java.lang.String[]`, but with the name of a type variable, `T[]`. */
    private static String erased(PsiType type, PsiMethod method) {
        if (type instanceof PsiArrayType array) {
            return erased(array.getComponentType(), method) + "[]";
        }
        if (type instanceof PsiClassType classType) {
            if (isTypeVariable(type, method)) {
                return classType.getClassName();
            }
            return qualifiedName(classType);
        }
        return type.getCanonicalText();
    }

    /** The erased type as javac names it: `int`, `void`, `java.util.Map.Entry`, `java.lang.String[]`. */
    private static String erasedName(PsiType type) {
        if (type instanceof PsiArrayType array) {
            return erasedName(array.getComponentType()) + "[]";
        }
        return type instanceof PsiClassType classType ? qualifiedName(classType) : type.getCanonicalText();
    }

    /** The type arguments of a parameter as OverridableMethod gives its wildcards; empty when none is one. */
    private static List<String> wildcards(PsiType type, PsiMethod method) {
        if (!(type instanceof PsiClassType classType) || Arrays.stream(classType.getParameters()).noneMatch(a -> a instanceof PsiWildcardType)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (PsiType argument : classType.getParameters()) {
            if (!(argument instanceof PsiWildcardType wildcard)) {
                result.add("");
            } else if (wildcard.isSuper()) {
                result.add(("super " + canonical(wildcard.getBound(), method)).strip());
            } else if (wildcard.getBound() == null) {
                result.add("?");
            } else {
                result.add(("extends " + canonical(wildcard.getBound(), method)).strip());
            }
        }
        return result;
    }

    /** The type as Java source names it, `java.util.List<java.lang.String>`; empty when it has a type variable. */
    private static String canonical(PsiType type, PsiMethod method) {
        return switch (type) {
            case PsiArrayType array -> {
                String component = canonical(array.getComponentType(), method);
                yield component.isEmpty() ? "" : component + "[]";
            }
            case PsiClassType classType when isTypeVariable(classType, method) -> "";
            case PsiClassType classType -> {
                List<String> arguments = Arrays.stream(classType.getParameters()).map(a -> canonical(a, method)).toList();
                String raw = qualifiedName(classType);
                yield arguments.contains("") ? "" : arguments.isEmpty() ? raw : raw + "<" + String.join(", ", arguments) + ">";
            }
            case PsiWildcardType wildcard when wildcard.isSuper() -> {
                String bound = canonical(wildcard.getBound(), method);
                yield bound.isEmpty() ? "" : "? super " + bound;
            }
            case PsiWildcardType wildcard -> {
                String bound = wildcard.getBound() == null ? "?" : canonical(wildcard.getBound(), method);
                yield bound.equals("?") ? bound : bound.isEmpty() ? "" : "? extends " + bound;
            }
            case PsiPrimitiveType primitive -> primitive.getCanonicalText();
            default -> "";
        };
    }

    private static String qualifiedName(PsiClassType type) {
        PsiClass cls = type.resolve();
        String name = cls == null ? null : cls.getQualifiedName();
        return name != null ? name : type.rawType().getCanonicalText();
    }
}

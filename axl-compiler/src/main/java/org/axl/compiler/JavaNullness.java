package org.axl.compiler;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * What the JDK and the libraries nearly every project uses say about null where their declarations do not, for strict
 * null mode and for results that are null by contract. A member is named by its class, given with its supertypes
 * through which overrides are found, its name and its number of parameters; javac and IntelliJ's Java model read the
 * rest from the declarations.
 */
public final class JavaNullness {

    // JDK methods that NullAway's library models treat as returning null, by name and parameter count.
    private static final Set<String> MODELED_NULLABLE = Set.of("java.util.Map.get/1", "java.lang.ref.Reference.get/0");
    // JDK methods that return null by contract, for an empty collection, a missing key, no previous value or
    // anything else their documentation names, which NullAway's models leave out. Overrides are found through
    // the supertypes.
    private static final Set<String> NULL_BY_CONTRACT = Set.of("java.util.Queue.poll/0", "java.util.Queue.peek/0",
            "java.util.Deque.pollFirst/0", "java.util.Deque.pollLast/0", "java.util.Deque.peekFirst/0",
            "java.util.Deque.peekLast/0", "java.util.concurrent.BlockingQueue.poll/2",
            "java.util.Map.put/2", "java.util.Map.remove/1", "java.util.Map.putIfAbsent/2", "java.util.Map.replace/2",
            "java.util.Map.computeIfPresent/2",
            "java.util.NavigableMap.lowerKey/1", "java.util.NavigableMap.floorKey/1",
            "java.util.NavigableMap.ceilingKey/1", "java.util.NavigableMap.higherKey/1",
            "java.util.NavigableMap.lowerEntry/1", "java.util.NavigableMap.floorEntry/1",
            "java.util.NavigableMap.ceilingEntry/1", "java.util.NavigableMap.higherEntry/1",
            "java.util.NavigableMap.firstEntry/0", "java.util.NavigableMap.lastEntry/0",
            "java.util.NavigableMap.pollFirstEntry/0", "java.util.NavigableMap.pollLastEntry/0",
            "java.util.NavigableSet.lower/1", "java.util.NavigableSet.floor/1", "java.util.NavigableSet.ceiling/1",
            "java.util.NavigableSet.higher/1", "java.util.NavigableSet.pollFirst/0", "java.util.NavigableSet.pollLast/0",
            "java.util.concurrent.atomic.AtomicReference.get/0", "java.util.concurrent.atomic.AtomicReference.getAndSet/1",
            "java.util.concurrent.atomic.AtomicReference.getAcquire/0", "java.util.concurrent.atomic.AtomicReference.getPlain/0",
            "java.util.concurrent.atomic.AtomicReference.getOpaque/0", "java.util.concurrent.atomic.AtomicReference.getAndUpdate/1",
            "java.util.concurrent.atomic.AtomicReference.getAndAccumulate/2",
            "java.util.concurrent.atomic.AtomicReference.compareAndExchange/2",
            "java.util.concurrent.atomic.AtomicReference.compareAndExchangeAcquire/2",
            "java.util.concurrent.atomic.AtomicReference.compareAndExchangeRelease/2",
            "java.lang.ThreadLocal.get/0", "java.lang.ref.ReferenceQueue.poll/0", "java.lang.ref.ReferenceQueue.remove/1",
            "java.util.concurrent.CompletionService.poll/0", "java.util.concurrent.CompletionService.poll/2",
            // A setting, a line, a resource, a file or a part of a name that is not there, which no type tells.
            "java.lang.System.getenv/1", "java.lang.System.getProperty/1", "java.lang.System.console/0",
            "java.lang.Integer.getInteger/1", "java.lang.Long.getLong/1",
            "java.util.Properties.getProperty/1", "java.io.BufferedReader.readLine/0", "java.io.Console.readLine/0",
            "java.io.Console.readLine/2", "java.io.Console.readPassword/0", "java.io.Console.readPassword/2",
            "java.util.Scanner.findInLine/1", "java.util.Scanner.findWithinHorizon/2",
            "java.lang.Class.getResource/1", "java.lang.Class.getResourceAsStream/1", "java.lang.ClassLoader.getResource/1",
            "java.lang.ClassLoader.getResourceAsStream/1", "java.lang.ClassLoader.getSystemResource/1",
            "java.lang.ClassLoader.getSystemResourceAsStream/1", "java.lang.Class.getSuperclass/0",
            "java.lang.Class.getComponentType/0", "java.lang.Class.getEnumConstants/0", "java.lang.Class.getRecordComponents/0",
            "java.lang.Class.getDeclaringClass/0", "java.lang.Class.getEnclosingClass/0",
            "java.lang.reflect.AnnotatedElement.getAnnotation/1", "java.lang.reflect.AnnotatedElement.getDeclaredAnnotation/1",
            "java.lang.Package.getImplementationVersion/0", "java.lang.Package.getImplementationTitle/0",
            "java.lang.Package.getImplementationVendor/0", "java.lang.Package.getSpecificationVersion/0",
            "java.io.File.list/0", "java.io.File.list/1", "java.io.File.listFiles/0", "java.io.File.listFiles/1",
            "java.io.File.getParent/0", "java.io.File.getParentFile/0", "java.nio.file.Path.getFileName/0",
            "java.nio.file.Path.getParent/0", "java.nio.file.Path.getRoot/0", "java.nio.file.Files.probeContentType/1",
            "java.net.URI.getScheme/0", "java.net.URI.getHost/0", "java.net.URI.getUserInfo/0", "java.net.URI.getRawUserInfo/0",
            "java.net.URI.getAuthority/0", "java.net.URI.getRawAuthority/0", "java.net.URI.getQuery/0",
            "java.net.URI.getRawQuery/0", "java.net.URI.getFragment/0", "java.net.URI.getRawFragment/0",
            "java.net.URL.getQuery/0", "java.net.URL.getRef/0", "java.net.URL.getUserInfo/0",
            "java.net.URLConnection.getHeaderField/1", "java.net.URLConnection.getContentType/0",
            "java.net.URLConnection.getContentEncoding/0", "com.sun.net.httpserver.Headers.getFirst/1",
            "java.util.zip.ZipFile.getEntry/1", "java.util.zip.ZipInputStream.getNextEntry/0",
            "java.util.jar.JarInputStream.getNextJarEntry/0", "java.util.jar.JarFile.getManifest/0",
            "java.util.jar.Attributes.getValue/1", "java.sql.ResultSet.getString/1", "java.sql.ResultSet.getObject/1",
            "java.sql.ResultSet.getObject/2", "java.sql.ResultSet.getBigDecimal/1", "java.sql.ResultSet.getDate/1",
            "java.sql.ResultSet.getTime/1", "java.sql.ResultSet.getTimestamp/1", "java.sql.ResultSet.getBytes/1",
            // An exception made without a message or a cause has none.
            "java.lang.Throwable.getMessage/0", "java.lang.Throwable.getLocalizedMessage/0", "java.lang.Throwable.getCause/0");

    // JDK classes none of whose methods return null: strings, numbers, immutable values, factories and
    // helpers. A method of one that does return null is listed in NULLABLE_IN_TRUSTED.
    private static final Set<String> NEVER_NULL_CLASSES = Set.of(
            "java.lang.String", "java.lang.StringBuilder", "java.lang.StringBuffer", "java.lang.CharSequence",
            "java.lang.Math", "java.lang.StrictMath", "java.lang.Object", "java.lang.Enum", "java.lang.Record",
            "java.lang.Runtime", "java.lang.Process", "java.lang.StackTraceElement", "java.lang.StackWalker",
            "java.util.Arrays", "java.util.Collections", "java.util.Objects", "java.util.Optional", "java.util.OptionalInt",
            "java.util.OptionalLong", "java.util.OptionalDouble", "java.util.UUID", "java.util.Locale", "java.util.Random",
            "java.util.Scanner", "java.util.StringJoiner", "java.util.StringTokenizer", "java.util.BitSet", "java.util.HexFormat",
            "java.util.Currency", "java.util.Formatter", "java.util.ServiceLoader", "java.util.Base64", "java.util.Base64.Encoder",
            "java.util.Base64.Decoder", "java.util.concurrent.Executors", "java.util.concurrent.TimeUnit",
            "java.util.concurrent.CompletableFuture", "java.util.concurrent.Executor", "java.util.concurrent.ExecutorService",
            "java.util.concurrent.ScheduledExecutorService", "java.util.concurrent.AbstractExecutorService",
            "java.util.concurrent.ThreadPoolExecutor", "java.util.concurrent.ScheduledThreadPoolExecutor",
            "java.util.concurrent.ForkJoinPool", "java.util.concurrent.CountDownLatch", "java.util.concurrent.Semaphore",
            "java.util.concurrent.locks.Lock", "java.util.concurrent.locks.ReadWriteLock", "java.util.concurrent.locks.ReentrantLock",
            "java.util.concurrent.locks.ReentrantReadWriteLock", "java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock",
            "java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock", "java.util.concurrent.locks.StampedLock",
            "java.util.regex.Pattern", "java.util.regex.Matcher", "java.util.regex.MatchResult",
            "java.io.PrintStream", "java.io.PrintWriter", "java.io.StringWriter", "java.io.StringReader",
            "java.io.ByteArrayOutputStream", "java.io.ByteArrayInputStream", "java.io.InputStream", "java.io.OutputStream",
            "java.io.Reader", "java.io.Writer", "java.io.BufferedReader", "java.io.BufferedWriter", "java.io.InputStreamReader",
            "java.io.OutputStreamWriter", "java.io.File",
            "java.nio.file.Files", "java.nio.file.Path", "java.nio.file.Paths", "java.nio.file.FileSystems", "java.nio.file.FileSystem",
            "java.nio.charset.Charset", "java.nio.charset.StandardCharsets", "java.net.URLEncoder", "java.net.URLDecoder");
    // Packages none of whose methods return null: values of java.time and java.math, formats of java.text.
    private static final Set<String> NEVER_NULL_PACKAGES = Set.of("java.time", "java.time.format", "java.time.temporal",
            "java.time.chrono", "java.time.zone", "java.text", "java.math", "java.net.http");
    // The methods of those classes and packages that do return null when there is nothing to give.
    private static final Set<String> NULLABLE_IN_TRUSTED = Set.of(
            "java.util.Scanner.findInLine", "java.util.Scanner.findWithinHorizon",
            "java.util.regex.Matcher.group", "java.util.regex.MatchResult.group", "java.io.BufferedReader.readLine",
            "java.io.File.getParent", "java.io.File.getParentFile", "java.io.File.list", "java.io.File.listFiles",
            "java.nio.file.Files.probeContentType", "java.nio.file.Files.getAttribute", "java.nio.file.Path.getFileName",
            "java.nio.file.Path.getParent", "java.nio.file.Path.getRoot", "java.util.concurrent.ForkJoinPool.getUncaughtExceptionHandler",
            "java.time.format.DateTimeFormatter.getZone", "java.time.format.DateTimeFormatter.getResolverFields",
            "java.time.chrono.Chronology.getCalendarType", "java.time.zone.ZoneRules.getTransition",
            "java.time.zone.ZoneRules.nextTransition", "java.time.zone.ZoneRules.previousTransition");
    // Collection views, iterators and copies, which every implementation gives; found through the supertypes.
    private static final Set<String> NEVER_NULL_MEMBERS = Set.of("java.util.Map.entrySet/0", "java.util.Map.keySet/0",
            "java.util.Map.values/0", "java.lang.Iterable.iterator/0", "java.lang.Iterable.spliterator/0",
            "java.util.Collection.toArray/0", "java.util.Collection.toArray/1", "java.util.Collection.stream/0",
            "java.util.Collection.parallelStream/0", "java.util.List.subList/2", "java.util.List.listIterator/0",
            "java.util.List.listIterator/1", "java.util.SequencedCollection.reversed/0", "java.util.SequencedMap.reversed/0",
            "java.util.SequencedMap.sequencedKeySet/0", "java.util.SequencedMap.sequencedValues/0",
            "java.util.SequencedMap.sequencedEntrySet/0", "java.util.SortedMap.headMap/1", "java.util.SortedMap.tailMap/1",
            "java.util.SortedMap.subMap/2", "java.util.NavigableMap.headMap/2", "java.util.NavigableMap.tailMap/2",
            "java.util.NavigableMap.subMap/4", "java.util.NavigableMap.descendingMap/0", "java.util.NavigableMap.navigableKeySet/0",
            "java.util.NavigableMap.descendingKeySet/0", "java.util.SortedSet.headSet/1", "java.util.SortedSet.tailSet/1",
            "java.util.SortedSet.subSet/2", "java.util.NavigableSet.headSet/2", "java.util.NavigableSet.tailSet/2",
            "java.util.NavigableSet.subSet/4", "java.util.NavigableSet.descendingSet/0", "java.util.NavigableSet.descendingIterator/0",
            "java.util.Deque.descendingIterator/0");
    // The getters of Class and the reflection classes that the specification makes non-null; the others,
    // such as getAnnotation, getSuperclass, getEnumConstants or getRecordComponents, return null for a class
    // that has no such thing.
    private static final Set<String> CLASS_GETTERS = Set.of("getName", "getSimpleName", "getTypeName", "getPackageName",
            "descriptorString", "toGenericString", "getMethods", "getDeclaredMethods", "getFields", "getDeclaredFields",
            "getConstructors", "getDeclaredConstructors", "getInterfaces", "getGenericInterfaces", "getTypeParameters",
            "getAnnotations", "getDeclaredAnnotations", "getAnnotationsByType", "getDeclaredAnnotationsByType", "getMethod",
            "getDeclaredMethod", "getField", "getDeclaredField", "getConstructor", "getDeclaredConstructor", "arrayType",
            "getNestHost", "getNestMembers", "getModule", "asSubclass");
    private static final Set<String> REFLECTION_GETTERS = Set.of("getName", "getType", "getGenericType", "getReturnType",
            "getGenericReturnType", "getParameterTypes", "getGenericParameterTypes", "getExceptionTypes",
            "getGenericExceptionTypes", "getDeclaringClass", "getAccessor", "getParameters", "getParameterizedType",
            "getAnnotations", "getDeclaredAnnotations", "getAnnotationsByType", "getDeclaredAnnotationsByType",
            "getTypeParameters", "newInstance", "toGenericString", "getActualTypeArguments", "getRawType", "getBounds",
            "getUpperBounds", "getLowerBounds", "getGenericComponentType");

    // Libraries nearly every JVM project uses, whose documentation says these never return null: SLF4J's
    // loggers, AssertJ's assertions, Mockito's mocks, stubs and verifications (not its argument matchers,
    // which return null by design), and the JUnit assertions that return the exception or value they checked.
    private static final Set<String> TRUSTED_LIBRARIES = Set.of("org.slf4j.LoggerFactory", "org.assertj.core.api",
            "org.mockito.Mockito", "org.mockito.BDDMockito", "org.junit.jupiter.api.Assertions.assertThrows",
            "org.junit.jupiter.api.Assertions.assertThrowsExactly", "org.junit.jupiter.api.Assertions.assertInstanceOf");

    private JavaNullness() {}

    /**
     * JDK methods that never return null although nothing says so: string, number and time values,
     * collection views and factories, files, executors and locks, and reflection getters that the
     * specification makes non-null. Without them strict mode would flag `s.trim().length()`,
     * `for (e in m.entrySet())` and `pool.submit({ -> ... })`.
     * Methods that return null for a missing value stay untrusted: `Map.get`, `Queue.poll`,
     * `System.getProperty`, `Class.getAnnotation`, `BufferedReader.readLine`, `Matcher.group`...
     *
     * @param hierarchy the class that declares the method, then its supertypes
     * @param pkg       the package of that class
     */
    public static boolean neverNull(List<String> hierarchy, String pkg, String name, int arity, boolean isStatic, boolean isDefault) {
        String type = hierarchy.getFirst();
        if (name.equals("toString") && arity == 0) {
            return true;
        }
        if (NULLABLE_IN_TRUSTED.contains(type + "." + name)) {
            return false;
        }
        if (NEVER_NULL_PACKAGES.contains(pkg)) {
            // `TemporalAccessor.query` gives what the query finds, and a format parsed at a position gives null when it fails.
            return !(pkg.startsWith("java.time") && name.equals("query")) && !(pkg.equals("java.text") && name.startsWith("parse") && arity == 2);
        }
        if (NEVER_NULL_CLASSES.contains(type) || listed(NEVER_NULL_MEMBERS, hierarchy, name + "/" + arity)) {
            return true;
        }
        return switch (type) {
            // Integer.getInteger and Long.getLong read system properties and return null when one is missing.
            case "java.lang.Integer", "java.lang.Long", "java.lang.Double", "java.lang.Boolean", "java.lang.Character",
                 "java.lang.Short", "java.lang.Byte", "java.lang.Float" -> !name.startsWith("get");
            // `List.of`, `Map.copyOf`, `Map.entry` and the like.
            case "java.util.List", "java.util.Set", "java.util.Map", "java.net.URI", "java.net.URL" -> isStatic;
            // `wrap` and `allocate`, which reach the elements of a `CharArray` or `ByteArray`.
            case "java.nio.ByteBuffer", "java.nio.CharBuffer", "java.nio.ShortBuffer", "java.nio.IntBuffer", "java.nio.LongBuffer",
                 "java.nio.FloatBuffer", "java.nio.DoubleBuffer" -> isStatic;
            // Comparators and functions are made and combined, never null; what they compute is their own business.
            case "java.util.Comparator", "java.util.Map.Entry" -> isStatic || isDefault;
            case "java.lang.Class" -> CLASS_GETTERS.contains(name);
            case "java.lang.System" -> Set.of("lineSeparator", "getProperties", "getLogger").contains(name);
            case "java.lang.Thread" -> Set.of("currentThread", "getName", "getStackTrace", "ofPlatform", "ofVirtual",
                    "startVirtualThread").contains(name);
            case "java.lang.Throwable" -> Set.of("getStackTrace", "getSuppressed", "fillInStackTrace", "initCause").contains(name);
            default -> pkg.equals("java.util.function") && (isStatic || isDefault)
                    || pkg.equals("java.lang.reflect") && REFLECTION_GETTERS.contains(name);
        };
    }

    /** A method that NullAway's models treat as returning null, such as `Map.get`. */
    public static boolean modeledNullable(List<String> hierarchy, String name, int arity) {
        return listed(MODELED_NULLABLE, hierarchy, name + "/" + arity);
    }

    /** `poll` of a `Queue<String>` returns null when the queue is empty, although `String` has no `?`. */
    public static boolean nullByContract(List<String> hierarchy, String name, int arity) {
        return listed(NULL_BY_CONTRACT, hierarchy, name + "/" + arity);
    }

    /** A member of a library whose documentation says it never returns null: SLF4J, AssertJ, Mockito, JUnit. */
    public static boolean trustedLibrary(String owner, String name) {
        // AssertJ's `catchThrowable` gives null when nothing is thrown, and `actual()` the value under test.
        return !name.startsWith("catch") && !name.equals("actual") && named(TRUSTED_LIBRARIES, owner, name);
    }

    /**
     * Whether a member is named by one of these: its package or a package above it, its class or a class
     * around it, or the member itself as `Class.member`.
     */
    public static boolean named(Collection<String> names, String owner, String member) {
        String qualified = owner + "." + member;
        for (String name : names) {
            if (qualified.equals(name) || owner.equals(name) || owner.startsWith(name + ".")) {
                return true;
            }
        }
        return false;
    }

    private static boolean listed(Set<String> methods, List<String> hierarchy, String method) {
        return hierarchy.stream().anyMatch(type -> methods.contains(type + "." + method));
    }
}

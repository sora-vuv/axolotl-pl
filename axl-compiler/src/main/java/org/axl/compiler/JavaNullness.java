package org.axl.compiler;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.Stream;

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
            // An absent time component, a failed parse or fields that do not determine a date.
            "java.time.temporal.TemporalQuery.queryFrom/1", "java.time.format.DateTimeFormatter.parseUnresolved/2",
            "java.time.format.DateTimeFormatter.getChronology/0", "java.time.zone.ZoneOffsetTransitionRule.getDayOfWeek/0",
            "java.time.chrono.Chronology.resolveDate/2", "java.time.temporal.TemporalField.resolve/3",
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
            // A node that has no text, a list without that index, an attribute that is not there.
            "org.w3c.dom.Node.getTextContent/0", "org.w3c.dom.Node.getNodeValue/0", "org.w3c.dom.Node.getParentNode/0",
            "org.w3c.dom.Node.getFirstChild/0", "org.w3c.dom.Node.getLastChild/0", "org.w3c.dom.Node.getPreviousSibling/0",
            "org.w3c.dom.Node.getNextSibling/0", "org.w3c.dom.Node.getAttributes/0", "org.w3c.dom.Node.getNamespaceURI/0",
            "org.w3c.dom.Node.getPrefix/0", "org.w3c.dom.Node.getLocalName/0", "org.w3c.dom.NodeList.item/1",
            "org.w3c.dom.NamedNodeMap.item/1", "org.w3c.dom.NamedNodeMap.getNamedItem/1", "org.w3c.dom.NamedNodeMap.getNamedItemNS/2",
            "org.w3c.dom.Element.getAttributeNode/1", "org.w3c.dom.Element.getAttributeNodeNS/2",
            "org.w3c.dom.Document.getDocumentElement/0", "org.w3c.dom.Document.getDoctype/0",
            "org.w3c.dom.Document.getElementById/1", "org.w3c.dom.Attr.getOwnerElement/0",
            // An exception made without a message or a cause has none.
            "java.lang.Throwable.getMessage/0", "java.lang.Throwable.getLocalizedMessage/0", "java.lang.Throwable.getCause/0");

    // JDK classes none of whose methods return null: strings, numbers, immutable values, factories and
    // helpers. A method of one that does return null is listed in NULLABLE_IN_TRUSTED. A method is named by the
    // class that declares it, so the package-private AbstractStringBuilder stands for the `substring` and
    // `subSequence` that StringBuilder and StringBuffer inherit from it.
    private static final Set<String> NEVER_NULL_CLASSES = Set.of(
            "java.lang.String", "java.lang.StringBuilder", "java.lang.StringBuffer", "java.lang.AbstractStringBuilder",
            "java.lang.CharSequence",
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
    // Packages trusted by default, with exceptions below.
    private static final Set<String> NEVER_NULL_PACKAGES = Set.of("java.time", "java.time.format", "java.time.temporal",
            "java.time.chrono", "java.time.zone", "java.text", "java.math", "java.net.http", "javax.xml.parsers", "org.w3c.dom");
    // The methods of those classes and packages that do return null when there is nothing to give, by name or by
    // name and number of parameters: a numbered or named group may match nothing, the whole match `group()` may not;
    // a closed reader has no encoding, a frame may have no file, and a default given to `Objects.toString` may be null.
    private static final Set<String> NULLABLE_IN_TRUSTED = Set.of(
            "java.util.Scanner.findInLine", "java.util.Scanner.findWithinHorizon",
            "java.util.regex.Matcher.group/1", "java.util.regex.MatchResult.group/1", "java.io.BufferedReader.readLine",
            "java.io.File.getParent", "java.io.File.getParentFile", "java.io.File.list", "java.io.File.listFiles",
            "java.nio.file.Files.probeContentType", "java.nio.file.Files.getAttribute", "java.nio.file.Path.getFileName",
            "java.nio.file.Path.getParent", "java.nio.file.Path.getRoot", "java.util.concurrent.ForkJoinPool.getUncaughtExceptionHandler",
            "java.time.format.DateTimeFormatter.getZone", "java.time.format.DateTimeFormatter.getResolverFields",
            "java.time.format.DateTimeFormatter.parseBest",
            "java.time.chrono.Chronology.getCalendarType", "java.time.zone.ZoneRules.getTransition",
            "java.time.zone.ZoneRules.nextTransition", "java.time.zone.ZoneRules.previousTransition",
            "java.io.InputStreamReader.getEncoding", "java.io.OutputStreamWriter.getEncoding", "java.util.Scanner.ioException",
            "java.util.Formatter.ioException", "java.util.Locale.getExtension", "java.util.Locale.getUnicodeLocaleType",
            "java.lang.StackTraceElement.getFileName", "java.lang.StackTraceElement.getModuleName",
            "java.lang.StackTraceElement.getModuleVersion", "java.lang.StackTraceElement.getClassLoaderName",
            "java.nio.file.Files.getFileAttributeView", "java.text.AttributedCharacterIterator.getAttribute",
            "java.util.Objects.toString/2", "java.nio.charset.Charset.forName/2",
            // The schema and the settings of a JAXP factory or parser may not have been set. In the DOM, a node has no value,
            // parent, siblings, attributes, namespace or document when its kind has none; `getTextContent` is null for a
            // document or a document type, `item` for an index out of range, and `getAttributeNode` for an absent attribute.
            "javax.xml.parsers.DocumentBuilderFactory.getSchema", "javax.xml.parsers.SAXParserFactory.getSchema",
            "javax.xml.parsers.DocumentBuilder.getSchema", "javax.xml.parsers.SAXParser.getSchema",
            "javax.xml.parsers.DocumentBuilderFactory.getAttribute", "javax.xml.parsers.SAXParser.getProperty",
            "org.w3c.dom.Node.getNodeValue", "org.w3c.dom.Node.getParentNode", "org.w3c.dom.Node.getFirstChild",
            "org.w3c.dom.Node.getLastChild", "org.w3c.dom.Node.getPreviousSibling", "org.w3c.dom.Node.getNextSibling",
            "org.w3c.dom.Node.getAttributes", "org.w3c.dom.Node.getOwnerDocument", "org.w3c.dom.Node.getNamespaceURI",
            "org.w3c.dom.Node.getPrefix", "org.w3c.dom.Node.getLocalName", "org.w3c.dom.Node.getBaseURI",
            "org.w3c.dom.Node.getTextContent", "org.w3c.dom.Node.getUserData", "org.w3c.dom.Node.getFeature",
            "org.w3c.dom.NodeList.item", "org.w3c.dom.NamedNodeMap.item", "org.w3c.dom.NamedNodeMap.getNamedItem",
            "org.w3c.dom.NamedNodeMap.getNamedItemNS", "org.w3c.dom.Element.getAttributeNode",
            "org.w3c.dom.Element.getAttributeNodeNS", "org.w3c.dom.Attr.getOwnerElement",
            "org.w3c.dom.Document.getDocumentElement", "org.w3c.dom.Document.getDoctype", "org.w3c.dom.Document.getElementById",
            "org.w3c.dom.Document.getInputEncoding", "org.w3c.dom.Document.getXmlEncoding", "org.w3c.dom.Document.getDocumentURI",
            "org.w3c.dom.Document.adoptNode", "org.w3c.dom.DocumentType.getPublicId", "org.w3c.dom.DocumentType.getSystemId",
            "org.w3c.dom.DocumentType.getInternalSubset");
    // Collection views, iterators and copies, which every implementation gives, and what the documentation of the
    // others promises: the keys of a Properties, a newly allocated buffer, the columns of a result set, the type of an
    // annotation, the random generator of the current thread, and the URL of a URI and its stream, which throw instead.
    // Found through the supertypes.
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
            "java.util.Deque.descendingIterator/0", "java.util.Properties.propertyNames/0",
            "java.util.Properties.stringPropertyNames/0", "java.nio.charset.CharsetEncoder.encode/1",
            "java.nio.charset.CharsetDecoder.decode/1", "java.sql.ResultSet.getMetaData/0",
            // These JDBC factories return an object or throw; column values and getResultSet still need checks.
            "java.sql.DriverManager.getConnection/1", "java.sql.Connection.createStatement/0",
            "java.sql.Connection.prepareStatement/1", "java.sql.PreparedStatement.executeQuery/0",
            "java.lang.annotation.Annotation.annotationType/0", "java.util.concurrent.ThreadLocalRandom.current/0",
            "java.net.URI.toURL/0", "java.net.URL.openStream/0",
            // The thread a builder makes, started or not, and its factory.
            "java.lang.Thread.Builder.start/1", "java.lang.Thread.Builder.unstarted/1", "java.lang.Thread.Builder.factory/0",
            "java.lang.ProcessBuilder.start/0",
            // Archive enumeration and entry names always exist; lookup, streams and comments may be absent.
            "java.util.zip.ZipFile.entries/0", "java.util.zip.ZipEntry.getName/0",
            // What the specification of the Java Cryptography Architecture makes non-null, as the result of a signing, a MAC
            // or a key generation, which throw for a failure. `Cipher.update` is not here: it gives null for input too short
            // to make a block. A key's `getEncoded` is null for a key that has no encoding and stays untrusted.
            "java.security.Signature.sign/0", "javax.crypto.Mac.doFinal/0", "javax.crypto.Mac.doFinal/1",
            "java.security.KeyPairGenerator.generateKeyPair/0", "java.security.KeyPairGenerator.genKeyPair/0",
            "java.security.KeyFactory.generatePublic/1", "java.security.KeyFactory.generatePrivate/1",
            "java.security.interfaces.ECKey.getParams/0",
            // The array that backs a buffer, which `array()` throws for when there is none, and a Date as an Instant.
            "java.nio.ByteBuffer.array/0", "java.nio.CharBuffer.array/0", "java.nio.ShortBuffer.array/0",
            "java.nio.IntBuffer.array/0", "java.nio.LongBuffer.array/0", "java.nio.FloatBuffer.array/0",
            "java.nio.DoubleBuffer.array/0", "java.util.Date.toInstant/0");
    // The factories of the Java Cryptography Architecture, which throw for an algorithm, type or provider they do not have.
    private static final Set<String> NEVER_NULL_FACTORIES = factories("java.security.MessageDigest", "java.security.Signature",
            "java.security.KeyFactory", "java.security.KeyPairGenerator", "java.security.KeyStore", "java.security.SecureRandom",
            "java.security.AlgorithmParameters", "java.security.cert.CertificateFactory", "javax.crypto.Cipher", "javax.crypto.Mac",
            "javax.crypto.KeyGenerator", "javax.crypto.SecretKeyFactory", "javax.crypto.KeyAgreement");
    // Trusted members whose result holds no null although its type says nothing of the elements, as the
    // `Enumeration<?>` of the keys of a Properties, which a Hashtable never has null. Found through the supertypes.
    private static final Set<String> NEVER_NULL_ELEMENTS = Set.of("java.util.Properties.propertyNames/0",
            "java.util.zip.ZipFile.entries/0");
    // Methods that give their last argument, a default, when they have nothing else to give: `getProperty("k", "d")`
    // is not null, `getProperty("k", null)` may be. Jackson's `asText("?")` and `asString("?")` give the default for a
    // missing node or a JSON null. Found through the supertypes.
    private static final Set<String> DEFAULT_LAST = Set.of("java.lang.System.getProperty/2",
            "java.util.Properties.getProperty/2", "java.lang.Integer.getInteger/2", "java.lang.Long.getLong/2",
            "java.util.Objects.toString/2", "java.nio.charset.Charset.forName/2",
            "io.javalin.validation.Validator.getOrDefault/1", "com.fasterxml.jackson.databind.JsonNode.asText/1",
            "com.fasterxml.jackson.databind.JsonNode.asString/1", "tools.jackson.databind.JsonNode.asText/1",
            "tools.jackson.databind.JsonNode.asString/1");
    // A method declared to return an Optional gives an empty one for nothing: "a variable whose type is Optional should
    // never itself be null", says the documentation of Optional.
    private static final Set<String> OPTIONAL_TYPES = Set.of("java.util.Optional", "java.util.OptionalInt",
            "java.util.OptionalLong", "java.util.OptionalDouble");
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
            "getUpperBounds", "getLowerBounds", "getGenericComponentType", "getTypeName");

    // Jackson 3 (`tools.jackson`) and 2 (`com.fasterxml.jackson`), named from below the package root, whose
    // documentation says these never return null: the tree accessors that give a missing node instead, the coercions
    // to text, the views and copies of a node, and the mapper's factories and serializers. `JsonNode.get`, `findValue`
    // and `stringValue` give null for a missing field or a JSON null, `readValue`, `treeToValue` and `convertValue` for
    // the JSON `null`, and `readTree` for empty content; they stay untrusted. So do the elements of `readValues` and
    // `readAll`, which are null for a JSON `null`, but the iterator and the list they give are not, as CSV's schemas and
    // builder are not. Overrides are found through the supertypes.
    private static final Set<String> NEVER_NULL_IN_JACKSON = Set.of("databind.JsonNode.path/1",
            "databind.JsonNode.at/1", "databind.JsonNode.findPath/1", "databind.JsonNode.required/1",
            "databind.JsonNode.requiredAt/1", "databind.JsonNode.require/0", "databind.JsonNode.requireNonNull/0",
            "databind.JsonNode.deepCopy/0", "databind.JsonNode.asText/0", "databind.JsonNode.asString/0",
            "databind.JsonNode.asArray/0", "databind.JsonNode.asObject/0", "databind.JsonNode.toPrettyString/0",
            "databind.JsonNode.values/0", "databind.JsonNode.properties/0", "databind.JsonNode.propertyNames/0",
            "databind.JsonNode.valueStream/0", "databind.JsonNode.propertyStream/0", "databind.JsonNode.elements/0",
            "databind.JsonNode.fields/0", "databind.JsonNode.fieldNames/0", "databind.JsonNode.optional/1",
            "databind.JsonNode.asOptional/0", "databind.JsonNode.findValues/1", "databind.JsonNode.findValuesAsString/1",
            "databind.JsonNode.findValuesAsText/1", "databind.JsonNode.findParents/1", "databind.JsonNode.withObject/1",
            "databind.JsonNode.withArray/1", "databind.JsonNode.withObjectProperty/1", "databind.JsonNode.withArrayProperty/1",
            "databind.ObjectMapper.getTypeFactory/0", "databind.ObjectMapper.getNodeFactory/0",
            "databind.ObjectMapper.constructType/1", "databind.ObjectMapper.createObjectNode/0",
            "databind.ObjectMapper.createArrayNode/0", "databind.ObjectMapper.valueToTree/1",
            "databind.ObjectMapper.writeValueAsString/1", "databind.ObjectMapper.writeValueAsBytes/1",
            "databind.ObjectMapper.reader/0", "databind.ObjectMapper.reader/1", "databind.ObjectMapper.readerFor/1",
            "databind.ObjectMapper.readerForListOf/1", "databind.ObjectMapper.readerForMapOf/1",
            "databind.ObjectMapper.readerForArrayOf/1", "databind.ObjectMapper.readerForUpdating/1",
            "databind.ObjectMapper.readerWithView/1", "databind.ObjectMapper.writer/0", "databind.ObjectMapper.writer/1",
            "databind.ObjectMapper.writerFor/1", "databind.ObjectMapper.writerWithView/1",
            "databind.ObjectMapper.writerWithDefaultPrettyPrinter/0", "databind.ObjectMapper.rebuild/0",
            "databind.ObjectWriter.writeValueAsString/1", "databind.ObjectWriter.writeValueAsBytes/1",
            "databind.json.JsonMapper.builder/0", "databind.json.JsonMapper.builder/1", "databind.json.JsonMapper.shared/0",
            "databind.cfg.MapperBuilder.build/0", "databind.type.TypeFactory.defaultInstance/0",
            "databind.type.TypeFactory.createDefaultInstance/0", "databind.ObjectReader.readValues/1",
            "databind.ObjectReader.readValues/3", "databind.MappingIterator.readAll/0", "databind.MappingIterator.readAll/1",
            "dataformat.csv.CsvMapper.builder/0", "dataformat.csv.CsvMapper.builder/1", "dataformat.csv.CsvMapper.schemaFor/1",
            "dataformat.csv.CsvMapper.typedSchemaFor/1", "dataformat.csv.CsvMapper.schemaWithHeader/0",
            "dataformat.csv.CsvMapper.schema/0");
    private static final List<String> JACKSON_ROOTS = List.of("tools.jackson.", "com.fasterxml.jackson.");
    // The Servlet API, whose specification says these never return null. `getHeader`, `getParameter`,
    // `getParameterValues`, `getQueryString`, `getPathInfo`, `getCookies`, `getAttribute`, `getContentType`,
    // `getSession(false)` and the like give null for what the request does not have, and a container may refuse
    // `getHeaders` and `getHeaderNames` of a request with null; they stay untrusted.
    private static final Set<String> NEVER_NULL_IN_SERVLET = Set.of("jakarta.servlet.ServletRequest.getParameterNames/0",
            "jakarta.servlet.ServletRequest.getParameterMap/0", "jakarta.servlet.ServletRequest.getAttributeNames/0",
            "jakarta.servlet.ServletRequest.getInputStream/0", "jakarta.servlet.ServletRequest.getReader/0",
            "jakarta.servlet.ServletRequest.getProtocol/0", "jakarta.servlet.ServletRequest.getScheme/0",
            "jakarta.servlet.ServletRequest.getServerName/0", "jakarta.servlet.ServletRequest.getRemoteAddr/0",
            "jakarta.servlet.ServletRequest.getRemoteHost/0", "jakarta.servlet.ServletRequest.getLocalName/0",
            "jakarta.servlet.ServletRequest.getLocalAddr/0", "jakarta.servlet.ServletRequest.getLocale/0",
            "jakarta.servlet.ServletRequest.getLocales/0", "jakarta.servlet.ServletRequest.getServletContext/0",
            "jakarta.servlet.ServletRequest.getDispatcherType/0", "jakarta.servlet.ServletRequest.getRequestId/0",
            "jakarta.servlet.ServletRequest.getProtocolRequestId/0", "jakarta.servlet.ServletRequest.getServletConnection/0",
            "jakarta.servlet.ServletRequest.startAsync/0", "jakarta.servlet.ServletRequest.startAsync/2",
            "jakarta.servlet.ServletRequest.getAsyncContext/0",
            "jakarta.servlet.http.HttpServletRequest.getMethod/0", "jakarta.servlet.http.HttpServletRequest.getRequestURI/0",
            "jakarta.servlet.http.HttpServletRequest.getRequestURL/0", "jakarta.servlet.http.HttpServletRequest.getContextPath/0",
            "jakarta.servlet.http.HttpServletRequest.getServletPath/0", "jakarta.servlet.http.HttpServletRequest.getSession/0",
            "jakarta.servlet.http.HttpServletRequest.changeSessionId/0", "jakarta.servlet.http.HttpServletRequest.getParts/0",
            "jakarta.servlet.http.HttpServletRequest.getHttpServletMapping/0",
            "jakarta.servlet.http.HttpServletRequest.getTrailerFields/0",
            "jakarta.servlet.ServletResponse.getCharacterEncoding/0", "jakarta.servlet.ServletResponse.getOutputStream/0",
            "jakarta.servlet.ServletResponse.getWriter/0", "jakarta.servlet.ServletResponse.getLocale/0",
            "jakarta.servlet.http.HttpServletResponse.encodeURL/1", "jakarta.servlet.http.HttpServletResponse.encodeRedirectURL/1",
            "jakarta.servlet.http.HttpServletResponse.getHeaders/1", "jakarta.servlet.http.HttpServletResponse.getHeaderNames/0",
            "jakarta.servlet.http.HttpSession.getId/0", "jakarta.servlet.http.HttpSession.getServletContext/0",
            "jakarta.servlet.http.HttpSession.getAttributeNames/0");

    // The JDK's HTTP server, whose documentation says these always have a value: the server and contexts it makes, and
    // what an exchange holds for the request it was made for. `HttpServer.getAddress` is null for a server not yet
    // bound, `getExecutor`, `HttpContext.getHandler`, `getAuthenticator` and `HttpExchange.getPrincipal` are null when
    // none was set, and `getAttribute` and `Headers.getFirst` for a name that is not there; they stay untrusted.
    // Found through the supertypes, so `HttpsServer` and `HttpsExchange` are covered.
    private static final Set<String> NEVER_NULL_IN_HTTPSERVER = Set.of("com.sun.net.httpserver.HttpServer.create/0",
            "com.sun.net.httpserver.HttpServer.create/2", "com.sun.net.httpserver.HttpServer.create/5",
            "com.sun.net.httpserver.HttpServer.createContext/1", "com.sun.net.httpserver.HttpServer.createContext/2",
            "com.sun.net.httpserver.HttpExchange.getRequestHeaders/0", "com.sun.net.httpserver.HttpExchange.getResponseHeaders/0",
            "com.sun.net.httpserver.HttpExchange.getRequestURI/0", "com.sun.net.httpserver.HttpExchange.getRequestMethod/0",
            "com.sun.net.httpserver.HttpExchange.getHttpContext/0", "com.sun.net.httpserver.HttpExchange.getRequestBody/0",
            "com.sun.net.httpserver.HttpExchange.getResponseBody/0", "com.sun.net.httpserver.HttpExchange.getRemoteAddress/0",
            "com.sun.net.httpserver.HttpExchange.getLocalAddress/0", "com.sun.net.httpserver.HttpExchange.getProtocol/0",
            "com.sun.net.httpserver.HttpContext.getPath/0", "com.sun.net.httpserver.HttpContext.getServer/0",
            "com.sun.net.httpserver.HttpContext.getAttributes/0", "com.sun.net.httpserver.HttpContext.getFilters/0",
            "com.sun.net.httpserver.SimpleFileServer.createFileServer/3",
            "com.sun.net.httpserver.SimpleFileServer.createFileHandler/1",
            "com.sun.net.httpserver.SimpleFileServer.createOutputFilter/2");

    // Members of libraries that their documentation or their code makes non-null, named with the number of parameters
    // or, for every overload, without it, and found through the supertypes. A trusted method is also trusted to pass
    // non-null values to the functions it is given.
    //   picocli: the writers and the color scheme, which default to System.out, System.err and the default scheme.
    //     `CommandSpec.commandLine()` is null for a spec that no CommandLine wraps and stays untrusted.
    //   Micronaut (statics of HttpResponse in `neverNull`): the name of a method, whose `@NonNull` getName gives it; an
    //     introspection, which throws when there is none; the blocking client and its full responses, which throw
    //     HttpClientResponseException for an error status, and the response of that exception. `retrieve` gives null
    //     for an empty body and stays untrusted.
    //   Spring Boot's TestRestTemplate, whose package has no `@NonNullApi`: the entities of RestTemplate, which it gives
    //     on. `getForObject` and the like stay untrusted, as in RestTemplate.
    //   Javalin: the application and what it passes to its configuration, its SSE and WebSocket handlers and its
    //     listeners; a body read with the JSON mapper, whose Kotlin type is not null; the value a Validator checks, which
    //     it checks only when present; the server and client of javalin-testtools. Kotlin's `@NotNull` already covers
    //     the rest; a function type's parameters and a result of a type variable say nothing in bytecode.
    //   JDBI: the Jdbi, its handles, statements and extensions, what it passes to callbacks and row mappers, and the
    //     results of a query as a list, set or stream; a callback's result is what the callback returns. `one()` and
    //     `mapTo` stay untrusted: a SQL NULL gives a null row.
    //   ANTLR: the first token of a context, the token of a leaf, the text of a context, which is "" without children,
    //     and the children of one rule or token type, an empty list without them. `stop` is null for a rule that
    //     matched nothing at the start of the input, and a leaf's `getText` for a token without text.
    private static final Set<String> NEVER_NULL_IN_LIBRARIES = Set.of("picocli.CommandLine.getOut/0",
            "picocli.CommandLine.getErr/0", "picocli.CommandLine.getColorScheme/0",
            "io.micronaut.inject.MethodReference.getMethodName/0", "io.micronaut.core.beans.BeanIntrospection.getIntrospection/1",
            "io.micronaut.http.client.HttpClient.toBlocking/0", "io.micronaut.http.client.BlockingHttpClient.exchange",
            "io.micronaut.http.client.exceptions.HttpClientResponseException.getResponse/0",
            "org.springframework.boot.test.web.client.TestRestTemplate.getForEntity",
            "org.springframework.boot.test.web.client.TestRestTemplate.postForEntity",
            "org.springframework.boot.test.web.client.TestRestTemplate.exchange",
            "io.javalin.Javalin.create", "io.javalin.Javalin.createAndStart/1", "io.javalin.Javalin.events/1",
            "io.javalin.router.JavalinDefaultRoutingApi.sse", "io.javalin.router.JavalinDefaultRoutingApi.ws",
            "io.javalin.http.Context.bodyAsClass/1", "io.javalin.http.Context.bodyStreamAsClass/1",
            "io.javalin.validation.Validator.check/2", "io.javalin.validation.BodyValidator.check",
            "io.javalin.testtools.JavalinTest.test", "io.javalin.testtools.TestTool.test",
            "org.jdbi.v3.core.Jdbi.create", "org.jdbi.v3.core.Jdbi.onDemand/1", "org.jdbi.v3.core.Jdbi.withHandle/1",
            "org.jdbi.v3.core.Jdbi.useHandle/1", "org.jdbi.v3.core.Jdbi.inTransaction", "org.jdbi.v3.core.Jdbi.useTransaction",
            "org.jdbi.v3.core.Jdbi.withExtension/2", "org.jdbi.v3.core.Jdbi.useExtension/2",
            "org.jdbi.v3.core.Handle.inTransaction", "org.jdbi.v3.core.Handle.useTransaction",
            "org.jdbi.v3.core.Handle.createQuery/1", "org.jdbi.v3.core.Handle.createUpdate/1",
            "org.jdbi.v3.core.Handle.createBatch/0", "org.jdbi.v3.core.Handle.prepareBatch/1",
            "org.jdbi.v3.core.Handle.createCall/1", "org.jdbi.v3.core.Handle.select/2",
            "org.jdbi.v3.core.result.ResultBearing.map/1", "org.jdbi.v3.core.statement.Update.executeAndReturnGeneratedKeys/1",
            "org.jdbi.v3.core.result.ResultIterable.list/0", "org.jdbi.v3.core.result.ResultIterable.set/0",
            "org.jdbi.v3.core.result.ResultIterable.stream/0",
            "org.antlr.v4.runtime.ParserRuleContext.getStart/0", "org.antlr.v4.runtime.tree.TerminalNode.getSymbol/0",
            "org.antlr.v4.runtime.RuleContext.getText/0", "org.antlr.v4.runtime.ParserRuleContext.getRuleContexts/1",
            "org.antlr.v4.runtime.ParserRuleContext.getTokens/1");

    // Quarkus and the APIs around it, which declare no nullness at all, where their documentation or their code makes a
    // result non-null; named and found as in NEVER_NULL_IN_LIBRARIES.
    //   Panache: the queries and lists of entities and repositories, the steps of a query that give the query again, and
    //     the session. `findById`, `firstResult`, `singleResult`, `page()` of a query paged by key, `findByIds`, whose
    //     list holds null for a missing id, and the field `PanacheEntity.id`, null until the entity is persisted, stay
    //     untrusted; `count`, `persist` and `delete` give a number or nothing.
    //   JAX-RS (statics of Response in `neverNull`): what UriInfo always has, the request's path and URIs and their
    //     parameters, an empty map or list without them.
    private static final Set<String> NEVER_NULL_IN_QUARKUS = Set.of(
            "io.quarkus.hibernate.orm.panache.PanacheEntityBase.find", "io.quarkus.hibernate.orm.panache.PanacheEntityBase.findAll",
            "io.quarkus.hibernate.orm.panache.PanacheEntityBase.list", "io.quarkus.hibernate.orm.panache.PanacheEntityBase.listAll",
            "io.quarkus.hibernate.orm.panache.PanacheEntityBase.stream",
            "io.quarkus.hibernate.orm.panache.PanacheEntityBase.streamAll",
            "io.quarkus.hibernate.orm.panache.PanacheEntityBase.getEntityManager/0",
            "io.quarkus.hibernate.orm.panache.PanacheEntityBase.getSession/0",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.find",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.findAll",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.list",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.listAll",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.stream",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.streamAll",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.getEntityManager/0",
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase.getSession/0",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.project/1", "io.quarkus.hibernate.orm.panache.PanacheQuery.page/1",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.page/2", "io.quarkus.hibernate.orm.panache.PanacheQuery.nextPage/0",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.previousPage/0",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.firstPage/0", "io.quarkus.hibernate.orm.panache.PanacheQuery.lastPage/0",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.range/2", "io.quarkus.hibernate.orm.panache.PanacheQuery.withLock/1",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.withHint/2", "io.quarkus.hibernate.orm.panache.PanacheQuery.filter",
            "io.quarkus.hibernate.orm.panache.PanacheQuery.list/0", "io.quarkus.hibernate.orm.panache.PanacheQuery.stream/0",
            "jakarta.ws.rs.core.UriInfo.getPath", "jakarta.ws.rs.core.UriInfo.getPathSegments",
            "jakarta.ws.rs.core.UriInfo.getRequestUri/0", "jakarta.ws.rs.core.UriInfo.getRequestUriBuilder/0",
            "jakarta.ws.rs.core.UriInfo.getAbsolutePath/0", "jakarta.ws.rs.core.UriInfo.getAbsolutePathBuilder/0",
            "jakarta.ws.rs.core.UriInfo.getBaseUri/0", "jakarta.ws.rs.core.UriInfo.getBaseUriBuilder/0",
            "jakarta.ws.rs.core.UriInfo.getPathParameters", "jakarta.ws.rs.core.UriInfo.getQueryParameters",
            "jakarta.ws.rs.core.UriInfo.getMatchedURIs", "jakarta.ws.rs.core.UriInfo.getMatchedResources/0",
            "jakarta.ws.rs.core.UriInfo.resolve/1", "jakarta.ws.rs.core.UriInfo.relativize/1");
    // Builders none of whose methods return null, since each gives the builder again or what it builds: Panache's sorts,
    // pages and parameters, the response and URI builders of JAX-RS and Quarkus REST, RestAssured's request
    // specification and the steps of its `then()`, and Hamcrest's matcher factories. RestAssured's `extract().path(...)`
    // gives null for a missing field and stays untrusted.
    private static final Set<String> NEVER_NULL_BUILDERS = Set.of("io.quarkus.panache.common.Sort",
            "io.quarkus.panache.common.Page", "io.quarkus.panache.common.Parameters", "jakarta.ws.rs.core.Response.ResponseBuilder",
            "jakarta.ws.rs.core.UriBuilder", "org.jboss.resteasy.reactive.RestResponse.ResponseBuilder",
            "io.restassured.specification.RequestSpecification", "io.restassured.specification.RequestSenderOptions",
            "io.restassured.response.Validatable", "io.restassured.response.ValidatableResponseOptions",
            "org.hamcrest.Matchers", "org.hamcrest.CoreMatchers", "io.grpc.ManagedChannelBuilder", "io.grpc.ServerBuilder",
            "io.grpc.ForwardingChannelBuilder", "io.grpc.ForwardingChannelBuilder2", "io.grpc.ForwardingServerBuilder",
            "io.grpc.inprocess.InProcessChannelBuilder", "io.grpc.inprocess.InProcessServerBuilder",
            "io.grpc.netty.NettyChannelBuilder", "io.grpc.netty.NettyServerBuilder",
            "io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder", "io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder",
            "io.grpc.okhttp.OkHttpChannelBuilder", "com.google.protobuf.util.Timestamps", "com.google.protobuf.util.Durations",
            "com.google.protobuf.util.JsonFormat.Printer", "com.google.protobuf.util.JsonFormat.Parser");

    // grpc-java and protobuf-java-util, which annotate what may be null with JSR-305's `@Nullable`, which strict mode
    // reads, but not what their documentation says is never null: `Status` and what makes or changes one, the status of
    // its exceptions, the current context and its keys, the metadata keys, a channel's calls, the interceptors and
    // their helpers, the factories of builders; and protobuf-java-util's `Timestamps`, `Durations` and `JsonFormat`.
    // `Context.getDeadline`, `cancellationCause`, `Contexts.statusFromCancelled` and `Context.Key.get` give null
    // without saying so (outside a call, or for a key without a default) and stay untrusted. Named as in
    // NEVER_NULL_IN_LIBRARIES; the builders are in NEVER_NULL_BUILDERS and Status's constants in NEVER_NULL_CONSTANTS.
    private static final Set<String> NEVER_NULL_IN_GRPC = Set.of("io.grpc.Status.fromCode/1", "io.grpc.Status.fromCodeValue/1",
            "io.grpc.Status.fromThrowable/1", "io.grpc.Status.withCause/1", "io.grpc.Status.withDescription/1",
            "io.grpc.Status.augmentDescription/1", "io.grpc.Status.getCode/0", "io.grpc.Status.asRuntimeException",
            "io.grpc.Status.asException", "io.grpc.StatusRuntimeException.getStatus/0", "io.grpc.StatusException.getStatus/0",
            "io.grpc.Context.current/0", "io.grpc.Context.key/1", "io.grpc.Context.keyWithDefault/2", "io.grpc.Context.withValue/2",
            "io.grpc.Context.withValues", "io.grpc.Context.withCancellation/0", "io.grpc.Context.withDeadline/2",
            "io.grpc.Context.withDeadlineAfter/3", "io.grpc.Context.fork/0", "io.grpc.Context.attach/0", "io.grpc.Context.wrap/1",
            "io.grpc.Context.fixedContextExecutor/1", "io.grpc.Context.currentContextExecutor/1",
            "io.grpc.Contexts.interceptCall/4", "io.grpc.Metadata.Key.of/2", "io.grpc.Metadata.Key.name/0",
            "io.grpc.Metadata.Key.originalName/0", "io.grpc.Channel.newCall/2", "io.grpc.Channel.authority/0",
            "io.grpc.ServerInterceptors.intercept", "io.grpc.ServerInterceptors.interceptForward",
            "io.grpc.ClientInterceptors.intercept", "io.grpc.ClientInterceptors.interceptForward",
            "io.grpc.Grpc.newChannelBuilder", "io.grpc.Grpc.newChannelBuilderForAddress/3", "io.grpc.Grpc.newServerBuilderForPort/2",
            "io.grpc.stub.MetadataUtils.newAttachHeadersInterceptor/1", "io.grpc.stub.MetadataUtils.newCaptureMetadataInterceptor/2",
            "com.google.protobuf.util.JsonFormat.printer/0", "com.google.protobuf.util.JsonFormat.parser/0");
    // Classes whose `static final` fields are all set, as grpc's `Status.NOT_FOUND` and `Context.ROOT`.
    private static final Set<String> NEVER_NULL_CONSTANTS = Set.of("io.grpc.Status", "io.grpc.Context", "io.grpc.CallOptions",
            "io.grpc.Attributes", "io.grpc.Metadata");

    // Functional interfaces that their library calls only with values, never with null, so that a lambda of one gets
    // parameters without `?` wherever it is written, also in a `val`. A TemporalQuery receives a non-null
    // TemporalAccessor even when the query itself can return null.
    private static final Set<String> CALLED_WITH_VALUES = Set.of("com.sun.net.httpserver.HttpHandler", "java.time.temporal.TemporalQuery",
            "org.jdbi.v3.core.mapper.RowMapper",
            "org.jdbi.v3.core.mapper.ColumnMapper", "org.jdbi.v3.core.mapper.RowViewMapper", "org.jdbi.v3.core.HandleCallback",
            "org.jdbi.v3.core.HandleConsumer", "org.jdbi.v3.core.extension.ExtensionCallback",
            "org.jdbi.v3.core.extension.ExtensionConsumer");

    // Libraries nearly every JVM project uses, whose documentation says these never return null: SLF4J's
    // loggers, AssertJ's assertions, Mockito's mocks, stubs and verifications (not its argument matchers,
    // which return null by design), and the JUnit assertions that return the exception or value they checked. Also
    // JUnit 4's `ExpectedException.none()` rule, Mockito's `ArgumentCaptor.forClass` (`getValue()` is null when the
    // mock was called with null and stays untrusted) and the first token of an ANTLR context, which the parser sets
    // for every context it builds.
    private static final Set<String> TRUSTED_LIBRARIES = Set.of("org.slf4j.LoggerFactory", "org.assertj.core.api",
            "org.mockito.Mockito", "org.mockito.BDDMockito", "org.junit.jupiter.api.Assertions.assertThrows",
            "org.junit.jupiter.api.Assertions.assertThrowsExactly", "org.junit.jupiter.api.Assertions.assertInstanceOf",
            "org.junit.Assert.assertThrows", "org.junit.rules.ExpectedException.none",
            "org.mockito.ArgumentCaptor.forClass",
            "org.antlr.v4.runtime.ParserRuleContext.start");

    private JavaNullness() {}

    /**
     * JDK methods that never return null although nothing says so: string, number and time values,
     * collection views and factories, files, executors and locks, and reflection getters that the
     * specification makes non-null. Without them strict mode would flag `s.trim().length()`,
     * `for (e in m.entrySet())` and `pool.submit({ -> ... })`.
     * Methods that return null for a missing value stay untrusted: `Map.get`, `Queue.poll`,
     * `System.getProperty`, `Class.getAnnotation`, `BufferedReader.readLine`, `Matcher.group(1)`...
     * The same goes for what Jackson, the Servlet API, the JDK's HTTP server, the libraries of NEVER_NULL_IN_LIBRARIES
     * and the Quarkus stack document or make non-null, such as `JsonNode.path`, `HttpServletRequest.getRequestURI`,
     * `HttpExchange.getRequestURI`, `HttpResponse.ok` and Panache's `list`, while `JsonNode.get`, `getHeader`,
     * `Headers.getFirst`, `BlockingHttpClient.retrieve` and `firstResult` stay untrusted.
     *
     * @param hierarchy the class that declares the method, then its supertypes
     * @param pkg       the package of that class
     */
    public static boolean neverNull(List<String> hierarchy, String pkg, String name, int arity, boolean isStatic, boolean isDefault) {
        return neverNull(hierarchy, pkg, name, arity, isStatic, isDefault, index -> "");
    }

    /** Ask for a parameter's qualified type name only when name and arity cannot distinguish the overloads. */
    public static boolean neverNull(List<String> hierarchy, String pkg, String name, int arity, boolean isStatic, boolean isDefault,
                                    IntFunction<String> parameterType) {
        String type = hierarchy.getFirst();
        if (name.equals("toString") && arity == 0) {
            return true;
        }
        if (NULLABLE_IN_TRUSTED.contains(type + "." + name) || NULLABLE_IN_TRUSTED.contains(type + "." + name + "/" + arity)) {
            return false;
        }
        if (currencyLookup(hierarchy, name, arity)) {
            return "java.lang.String".equals(parameterType.apply(0));
        }
        // What the compiler gives every enum: `valueOf` throws for a name that is not one of the constants.
        if (isStatic && hierarchy.contains("java.lang.Enum") && (name.equals("valueOf") && arity == 1 || name.equals("values") && arity == 0)) {
            return true;
        }
        if (NEVER_NULL_PACKAGES.contains(pkg)) {
            if (pkg.startsWith("java.time")) {
                // JDK 21 passes a query's result through even when it is null, including in parseBest.
                // The ParsePosition overload of parse resolves the input or throws.
                if (type.equals("java.time.format.DateTimeFormatter") && name.equals("parse") && arity == 2) {
                    return "java.text.ParsePosition".equals(parameterType.apply(1));
                }
                return !name.equals("query") && !nullByContract(hierarchy, name, arity);
            }
            if (pkg.equals("java.text")) {
                return !(name.startsWith("parse") && arity == 2) && !nullByContract(hierarchy, name, arity);
            }
            return true;
        }
        if (NEVER_NULL_CLASSES.contains(type) || listed(NEVER_NULL_MEMBERS, hierarchy, name + "/" + arity)
                || listed(NEVER_NULL_FACTORIES, hierarchy, name + "/" + arity)
                || listed(NEVER_NULL_IN_SERVLET, hierarchy, name + "/" + arity) || neverNullInJackson(hierarchy, name, arity)
                || listed(NEVER_NULL_IN_HTTPSERVER, hierarchy, name + "/" + arity)
                || listed(NEVER_NULL_IN_LIBRARIES, hierarchy, name + "/" + arity) || listed(NEVER_NULL_IN_LIBRARIES, hierarchy, name)
                || NEVER_NULL_BUILDERS.contains(type) || listed(NEVER_NULL_IN_QUARKUS, hierarchy, name + "/" + arity)
                || listed(NEVER_NULL_IN_QUARKUS, hierarchy, name) || listed(NEVER_NULL_IN_GRPC, hierarchy, name + "/" + arity)
                || listed(NEVER_NULL_IN_GRPC, hierarchy, name)) {
            return true;
        }
        return switch (type) {
            // Integer.getInteger and Long.getLong read system properties and return null when one is missing.
            case "java.lang.Integer", "java.lang.Long", "java.lang.Double", "java.lang.Boolean", "java.lang.Character",
                 "java.lang.Short", "java.lang.Byte", "java.lang.Float" -> !name.startsWith("get");
            // `List.of`, `Map.copyOf`, `Map.entry` and the like.
            case "java.util.List", "java.util.Set", "java.util.Map", "java.net.URI", "java.net.URL" -> isStatic;
            // `EnumSet.of` and `noneOf` make a set, `Logger.getLogger` finds or makes a logger.
            case "java.util.EnumSet", "java.util.logging.Logger" -> isStatic;
            // `HttpResponse.ok()`, `created(body)` and `status(code)` make a response.
            case "io.micronaut.http.HttpResponse" -> isStatic;
            // The response builders of JAX-RS and Quarkus REST, `Response.status(404)` and `RestResponse.ok(body)`, JBoss
            // Logging's `Logger.getLogger`, which finds or makes a logger, and RestAssured's `given()`, `when()` and `get(...)`.
            case "jakarta.ws.rs.core.Response", "org.jboss.resteasy.reactive.RestResponse", "org.jboss.logging.Logger",
                 "io.restassured.RestAssured" -> isStatic;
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

    /**
     * A package whose members this class describes, such as Jackson's, the Servlet API's or the JDK's HTTP server: what
     * strict mode does not trust there returns null, so trusting the whole package would be wrong.
     */
    public static boolean described(String pkg) {
        if (JACKSON_ROOTS.stream().anyMatch(root -> (pkg + ".").startsWith(root))) {
            return true;
        }
        return Stream.of(NULL_BY_CONTRACT, NEVER_NULL_IN_HTTPSERVER, NEVER_NULL_IN_SERVLET, NEVER_NULL_IN_LIBRARIES,
                        NEVER_NULL_IN_QUARKUS, NEVER_NULL_BUILDERS, NEVER_NULL_IN_GRPC, NEVER_NULL_CONSTANTS, CALLED_WITH_VALUES,
                        TRUSTED_LIBRARIES).flatMap(Set::stream)
                .anyMatch(member -> member.startsWith(pkg + ".") && Character.isUpperCase(member.charAt(pkg.length() + 1)));
    }

    /** A `static final` field of one of these classes, which are all set when the class is loaded, as `Status.NOT_FOUND`. */
    public static boolean neverNullConstant(String owner) {
        return NEVER_NULL_CONSTANTS.contains(owner);
    }

    /**
     * `book.getTagsOrDefault("series", null)`: protoc's accessor of a map field gives its last argument for a missing key,
     * so it gives null for a null default, although generated code is trusted.
     */
    public static boolean protobufMapDefault(List<String> hierarchy, String name, int arity) {
        return arity == 2 && name.startsWith("get") && name.endsWith("OrDefault") && hierarchy.contains("com.google.protobuf.MessageOrBuilder");
    }

    /** `System.getProperty("k", "d")`, which gives its last argument when the property is missing. */
    public static boolean returnsDefault(List<String> hierarchy, String name, int arity) {
        return listed(DEFAULT_LAST, hierarchy, name + "/" + arity);
    }

    /** A method declared to return `Optional`, `OptionalInt`, `OptionalLong` or `OptionalDouble`. */
    public static boolean returnsOptional(String resultType) {
        return OPTIONAL_TYPES.contains(resultType);
    }

    /**
     * `ctx.expr()` and `ctx.ID()` of a context class that ANTLR generates inside its parser: a rule or token that may
     * occur more than once gets a method without parameters that gives `getRuleContexts` or `getTokens`, an empty list
     * when there is none. The methods for a single child, `expr(i)` and `ID(i)`, give null when it is missing.
     *
     * @param hierarchy the class that declares the method, then its supertypes
     * @param outer     the class around it, then its supertypes
     */
    public static boolean antlrListAccessor(List<String> hierarchy, List<String> outer, int arity, String resultType) {
        return arity == 0 && resultType.equals("java.util.List") && hierarchy.contains("org.antlr.v4.runtime.ParserRuleContext")
                && outer.contains("org.antlr.v4.runtime.Parser");
    }

    /** `RowMapper`, whose `map` JDBI calls with the result set and the statement context. */
    public static boolean calledWithValues(String functionalInterface) {
        return CALLED_WITH_VALUES.contains(functionalInterface);
    }

    /** Trusted enumerations whose wildcard elements are never null, although their Java types do not say so. */
    public static boolean neverNullElements(List<String> hierarchy, String name, int arity) {
        return listed(NEVER_NULL_ELEMENTS, hierarchy, name + "/" + arity);
    }

    /** A method that NullAway's models treat as returning null, such as `Map.get`. */
    public static boolean modeledNullable(List<String> hierarchy, String name, int arity) {
        return listed(MODELED_NULLABLE, hierarchy, name + "/" + arity);
    }

    /** {@code poll} of a {@code Queue<String>} returns null when the queue is empty, although {@code String} has no {@code ?}. */
    public static boolean nullByContract(List<String> hierarchy, String name, int arity) {
        // A format can have a symbol without a valid currency code. Check the declaring class
        // so a custom override can give a stronger guarantee than NumberFormat.
        if (name.equals("getCurrency") && arity == 0 && !hierarchy.isEmpty()) {
            return switch (hierarchy.getFirst()) {
                case "java.text.NumberFormat", "java.text.DecimalFormat", "java.text.DecimalFormatSymbols" -> true;
                default -> false;
            };
        }
        return listed(NULL_BY_CONTRACT, hierarchy, name + "/" + arity);
    }

    /** A country can have no currency. An invalid currency code throws instead. */
    public static boolean nullByContract(List<String> hierarchy, String name, int arity, IntFunction<String> parameterType) {
        return currencyLookup(hierarchy, name, arity)
                ? "java.util.Locale".equals(parameterType.apply(0))
                : nullByContract(hierarchy, name, arity);
    }

    private static boolean currencyLookup(List<String> hierarchy, String name, int arity) {
        return name.equals("getInstance") && arity == 1 && hierarchy.contains("java.util.Currency");
    }

    /** A member of a library whose documentation says it never returns null: SLF4J, AssertJ, Mockito, JUnit, ANTLR's `start`. */
    public static boolean trustedLibrary(String owner, String name) {
        // AssertJ's `catchThrowable` gives null when nothing is thrown, and `actual()` the value under test.
        return !name.startsWith("catch") && !name.equals("actual") && named(TRUSTED_LIBRARIES, owner, name);
    }

    /**
     * Mockito's argument matchers, `any()`, `eq(x)`, `anyString()` or `argThat(m)`, and `ArgumentCaptor.capture()`
     * return null by design: they only register a matcher for the stub or verification they are passed to, whose
     * call the mock records without running it. `!!` would throw, so strict mode takes their results as not null, as
     * the default mode does. The functions given to `argThat` still get every argument, null too.
     */
    public static boolean argumentMatcher(String owner, String member) {
        return owner.equals("org.mockito.ArgumentMatchers") || owner.equals("org.mockito.AdditionalMatchers")
                || owner.equals("org.mockito.hamcrest.MockitoHamcrest")
                || owner.equals("org.mockito.ArgumentCaptor") && member.equals("capture");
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

    /** `node.path("a")` and `mapper.getTypeFactory()`; the `construct` methods of `TypeFactory` build the type they name. */
    private static boolean neverNullInJackson(List<String> hierarchy, String name, int arity) {
        for (String type : hierarchy) {
            for (String root : JACKSON_ROOTS) {
                if (type.startsWith(root) && (NEVER_NULL_IN_JACKSON.contains(type.substring(root.length()) + "." + name + "/" + arity)
                        || type.equals(root + "databind.type.TypeFactory") && name.startsWith("construct"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** `getInstance` of those classes, with an algorithm and a provider or parameters, and `SecureRandom.getInstanceStrong`. */
    private static Set<String> factories(String... classes) {
        Set<String> names = new HashSet<>();
        for (String type : classes) {
            for (int arity = 1; arity <= 3; arity++) {
                names.add(type + ".getInstance/" + arity);
            }
        }
        names.add("java.security.SecureRandom.getInstanceStrong/0");
        return Set.copyOf(names);
    }

    private static boolean listed(Set<String> methods, List<String> hierarchy, String method) {
        return hierarchy.stream().anyMatch(type -> methods.contains(type + "." + method));
    }
}

package org.axl.javac;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.TypeVariable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.gen.Generator;

/** Rewrites javac messages that have a clearer explanation in Axolotl terms. */
final class Messages {

    record Translated(ErrorCode code, String message) {}

    // `d.nick()` and `d.inner().nick()`: reads of record components, which Java writes as calls.
    private static final Pattern ACCESSOR_CHAIN = Pattern.compile("^\\w+(?:\\.\\w+(?:\\(\\))?)*\\.\\w+\\(\\)$");
    private static final Pattern DEREFERENCE = Pattern.compile("^\\[NullAway] dereferenced expression '(.+?)' is @Nullable");
    private static final Pattern NULLAWAY_LINK = Pattern.compile(";? ?\\(see http://t\\.uber\\.com/nullaway ?\\)");
    private static final Pattern IMPORTED_CLASS = Pattern.compile("^import ([\\w.]+);$");
    private static final Pattern STATIC_IMPORT = Pattern.compile("^import static ([\\w.]+)\\.\\w+;$");
    private static final Pattern CONSTRAINTS = Pattern.compile("incompatible equality constraints (.+)$");
    private static final Pattern TEMPORARY = Pattern.compile("\\$t\\d+");
    private static final Pattern TRY_CHECK = Pattern.compile("^if \\((\\$t\\d+)\\.isErr\\(\\)\\) return Attempts\\.propagate\\(\\1\\);$");
    private static final Pattern NO_IS_ERR = Pattern.compile("^cannot find symbol; symbol: method isErr\\(\\); location: variable \\$t\\d+ of type (.+)$");
    private static final Pattern MAP_RESULT_ELEMENT = Pattern.compile(
            "^incompatible types: (?:axl\\.lang\\.)?Result<(.+?),.+> cannot be converted to (?:axl\\.lang\\.)?Result<(.+),\\?>$");
    private static final Pattern METHOD = Pattern.compile(
            "^(?:@\\w+ )*(?:(?:public|private|protected|static|final|default) )+(?!(?:record|class|interface|enum) )([^=]+?) [\\w$]+\\(.*\\) \\{$");
    // javac reports a second assignment of a final field both ways, once from the plugin's own pass.
    private static final Pattern FINAL_FIELD = Pattern.compile(
            "^(?:cannot assign a value to final variable (\\w+)|variable (\\w+) might already have been assigned)$");
    private static final Pattern NULLABLE_SELECTOR = Pattern.compile("^switch selector expression '(.+?)' is @Nullable");
    private static final Pattern NULLABLE_ITERABLE = Pattern.compile("^enhanced-for expression '?(.+?)'? is @Nullable");
    private static final Pattern GENERATED_OR_SUBJECT = Pattern.compile("\\w*\\$e\\d+");
    private static final Pattern METHOD_TYPE_VARIABLE = Pattern.compile(
            "^Method type variable (\\w+) has a @Nullable upper bound, but corresponding type variable of overridden method ([\\w.$]+) has a non-null upper bound");
    private static final Pattern HANDLER_RUNTIME_EXCEPTION = Pattern.compile("^incompatible types: cannot infer type-variable\\(s\\) "
            + "[\\w, ]+; \\(argument mismatch; bad return type in lambda expression; ([\\w.$]+) cannot be converted to (?:java\\.lang\\.)?RuntimeException\\)");
    private static final Pattern UNTYPED_ATTEMPT_VALUE = Pattern.compile("(?:final )?var (\\w+) = Attempts\\.orThrow\\(");
    private static final Pattern THROWS_CLASSES = Pattern.compile("@Throws\\(([^(){}]*)\\)");
    private static final Pattern THROWS_LIST = Pattern.compile("@Throws\\(\\s*[\\w.$]+\\.class\\s*,");
    private static final Pattern OVERRIDE_TYPE_ARGUMENTS = Pattern.compile("^(?:Method returns (.+), but overridden method returns (.+)"
            + "|Parameter has type (.+), but overridden method has parameter type (.+)), which has mismatched type parameter nullability");
    private static final Pattern NULLABLE_ARGUMENT = Pattern.compile("^\\[NullAway] passing @Nullable parameter '(.+?)' where @NonNull is required");
    private static final Pattern LAMBDA_RETURN = Pattern.compile("^incompatible types: bad return type in lambda expression; (.+) cannot be converted to (.+)$");
    // In the reason of a candidate, the parenthesis that closes the reason ends the message.
    private static final Pattern NO_INSTANCE = Pattern.compile(
            "no instance\\(s\\) of type variable\\(s\\) ([\\w,]+) exist so that ([\\w.$]+(?:<.*>)?) conforms to (.+?)\\)?$");
    private static final Pattern LOSSY = Pattern.compile("^incompatible types: possible lossy conversion from (\\w+) to (\\w+)$");
    private static final Pattern INCOMPATIBLE = Pattern.compile(
            "^incompatible types: (?:bad type in conditional expression; )?(.+) cannot be converted to (.+?)(?: \\(.+ is a subtype of .+\\))?$");
    // The bounds end the message, or the reason of a candidate in parentheses within it.
    private static final Pattern BOUNDS = Pattern.compile(
            "inference variable \\w+ has incompatible bounds; (?:equality constraints|upper bounds): (.+?); lower bounds: ([^;)]+)");
    private static final Pattern UNKNOWN = Pattern.compile("^cannot find symbol; symbol: (variable|method|class) (.+?); location: (.+)$");
    private static final Pattern UNKNOWN_VARIABLE = Pattern.compile("^cannot find symbol; symbol: variable (\\w+)(?:;.*)?$");
    // An arm of `when (this)`, which binds the case to a name the code does not use.
    private static final Pattern CASE_OF_THIS = Pattern.compile("^\\s*case (?:[\\w$]+\\.)*([\\w$]+) \\$s\\d+ ->");
    // javac names no location for the annotation of a class.
    private static final Pattern UNKNOWN_ANNOTATION = Pattern.compile("^cannot find symbol; symbol: class (\\w+)$");
    private static final Pattern UNKNOWN_STATIC = Pattern.compile("^cannot find symbol; symbol: static (\\w+); location: \\w+ (.+)$");
    // javac names no location for a method `super.m()` does not find.
    private static final Pattern SUPER_METHOD = Pattern.compile("^cannot find symbol; symbol: method (\\w+)\\(.*\\)$");
    private static final Pattern EXTENDING_CLASS = Pattern.compile("\\bclass (\\w+)(?:<.*?>)? extends ([\\w.]+(?:<.*?>)?)(?: implements .*)? \\{$");
    private static final Pattern NOT_APPLICABLE = Pattern.compile(
            "^(?:method|constructor) (\\w+) in \\w+ .+? cannot be applied to given types;+ required: (.+?); found: (.+?); reason");
    private static final Pattern RECORD_COMPONENT = Pattern.compile("^(\\w+)" + RecordComponents.COMPONENT + "([\\w.$]+)$");
    private static final Pattern PRIVATE_ACCESS = Pattern.compile("^(\\w+)(\\(.*\\))? has private access in ([\\w.$]+)$");
    private static final Pattern NO_SUITABLE = Pattern.compile("^no suitable (?:method|constructor) found for (\\w+)\\((.*?)\\);");
    private static final Pattern CANDIDATE = Pattern.compile(
            "(?:method|constructor) ([\\w.$<>]+?)\\.(?:<[^>]*>)?(\\w+)\\(([^)]*)\\) is not applicable");
    private static final Pattern BAD_METHOD_REFERENCE = Pattern.compile(
            "^invalid method reference; cannot find symbol; symbol: method (\\w+)\\(.*?\\); location: \\w+ (.+)$");
    private static final Pattern INFERRED = Pattern.compile("inferred: (.+?); upper bound\\(s\\): (.+)$");
    private static final Pattern TRY_AFTER_OPERATOR = Pattern.compile("(&&|\\|\\|)\\s*(?:!\\s*)?try\\b");
    private static final Pattern TRY_BEFORE_OPERATOR = Pattern.compile("\\btry\\b[^&|]*?(&&|\\|\\|)");
    // javac prints a lambda as `(String w)->w.length()`, or `(String w)[...]gth()` when the text is long.
    private static final Pattern LAMBDA_ARGUMENT_TYPE = Pattern.compile("^(?:\\(([^()]*)\\)|(\\w+))(?:->|\\[\\.\\.\\.\\]).*$");
    private static final Pattern SUPPLIER_MISMATCH = Pattern.compile(
            "argument mismatch; ([\\w.$]+(?:<.*?>)?) cannot be converted to java\\.util\\.function\\.Supplier<");
    private static final Pattern EQUALITY_AND_UPPER = Pattern.compile(
            "inference variable \\w+ has incompatible bounds; equality constraints: (.+?); upper bounds: ([^;)]+)");
    // `it` of a mapResult loop and the translator's temporaries, which the author never wrote.
    private static final Pattern UNUSED_LOCAL = Pattern.compile(
            "^\\[UnusedVariable] The (?:local variable|parameter) '(\\w+)' is never read");
    private static final Pattern STRING_LITERAL = Pattern.compile("\"(?:[^\"\\\\\\n]|\\\\.)*\"");
    private static final Pattern UNUSED_GENERATED = Pattern.compile("'(?:it|\\$\\w+|\\w+\\$[es]?\\d+)'");
    private static final Pattern IGNORED_RESULT = Pattern.compile("^\\[ReturnValueIgnored] Return value of '(\\w+)' must be used");
    private static final Pattern CHECK_RETURN_VALUE = Pattern.compile("^\\[CheckReturnValue] The result of `(.+?)` must be used");
    private static final Pattern ERROR_PRONE_LINK = Pattern.compile("\\.?;? ?\\(see https://errorprone\\.info/\\S+\\)");
    private static final Pattern NOT_DEREFERENCED = Pattern.compile("^(\\w+) cannot be dereferenced$");
    // Kotlin's `n.toLong()` and the methods of Java's boxed numbers, `n.longValue()`.
    private static final Pattern CONVERSION = Pattern.compile("\\.(?:to(Double|Float|Int|Long)|(double|float|int|long)Value)\\(\\)");
    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d[\\d_]*(?![\\w.])");
    private static final Pattern PATTERN_VARIABLE = Pattern.compile("[A-Za-z]\\w*\\$\\d+(?![\\w.(])");
    private static final Pattern NUMBERS_FACTORY = Pattern.compile(
            "\\b((?:List|Set|Stream)\\.of|Arrays\\.asList)\\((\\s*\\d[\\d_]*\\s*(?:,\\s*\\d[\\d_]*\\s*)*)\\)");
    private static final Pattern TO_TEXT = Pattern.compile("\\.toString\\(\\)");
    private static final Pattern BAD_OPERANDS = Pattern.compile("^bad operand types for binary operator '(.+?)'; first type: (.+?); second type: (.+)$");
    private static final Pattern BIG_OPERANDS = Pattern.compile("^(\\w+)\\s*([-+*/%]|[<>]=?)\\s*(\\w+)");
    private static final Pattern DUPLICATE_METHOD = Pattern.compile("^method (\\w+)\\(.*\\) is already defined in class .+$");
    private static final Pattern DUPLICATE_CONSTRUCTOR = Pattern.compile("^constructor (\\w+)\\(.*\\) is already defined in class .+$");
    // `this(...)` of a constructor runs before the fields are set, so it cannot read them.
    private static final Pattern BEFORE_CONSTRUCTOR = Pattern.compile("^cannot reference (\\w+)(?:\\(\\))? before supertype constructor has been called$");
    // The reason javac gives for a constructor that the code cannot reach.
    private static final Pattern PRIVATE_CANDIDATE = Pattern.compile("\\((\\w+)\\(([^)]*)\\) has private access in [\\w.$]+\\)");
    private static final Pattern PRIVATE_REASON = Pattern.compile("; reason: \\w+\\([^)]*\\) has private access in [\\w.$]+$");
    private static final Pattern NAME_CLASH = Pattern.compile("^name clash: (\\w+)\\((.*?)\\) and (\\w+)\\((.*)\\) have the same erasure$");
    private static final Pattern VAR_INITIALIZER = Pattern.compile("^cannot infer type for local variable (\\w+); \\(variable initializer is '(void|null)'\\)$");
    private static final Pattern WRONG_TRY_ARGUMENT = Pattern.compile("^wrong arguments for `(?:propagate|unwrap)`: expected \\(.*\\), got \\((.+)\\)$");
    private static final Pattern LAMBDA_INITIALIZER = Pattern.compile("^cannot infer type for local variable (\\w+); \\((lambda expression|method reference) needs an explicit target-type\\)$");
    // A function that declares what its body throws, referred to where an interface that does not declare it is expected.
    private static final Pattern INCOMPATIBLE_THROWN = Pattern.compile("^incompatible thrown types ([\\w.$, ]+) in functional expression$");
    private static final Pattern UNREPORTED = Pattern.compile("^unreported exception ([\\w.$]+); must be caught or declared to be thrown$");
    // Only the `close()` of the resource of a `use` throws; javac names the resource variable after the plain message.
    private static final Pattern UNREPORTED_CLOSE = Pattern.compile("^unreported exception ([\\w.$]+); must be caught or declared "
            + "to be thrown; exception thrown from implicit call to close\\(\\) on resource variable '([\\w$]+)'$");
    private static final Pattern CLASS_DECLARATION = Pattern.compile("\\bclass (\\w+)");
    // The type of a file that is an interface, an enumeration or a record has no `class` before its name.
    private static final Pattern FILE_TYPE_DECLARATION = Pattern.compile("\\b(?:class|interface|enum|record) (\\w+)");
    private static final Pattern IDENTIFIER = Pattern.compile("^[A-Za-z_$][\\w$]*$");
    private static final Pattern QUALIFIED_TYPE = Pattern.compile("\\b(?:java\\.lang|axl\\.lang)\\.([A-Z]\\w*)");
    // `*` is written `? extends @Nullable Object` in the Java the translator makes.
    private static final Pattern ANY_TYPE = Pattern.compile(
            "(?:capture#\\d+ of )?\\? extends (?:java\\.lang\\.)?@(?:org\\.jspecify\\.annotations\\.)?Nullable (?:java\\.lang\\.)?Object\\b");
    private static final Pattern NULLABLE_TYPE = Pattern.compile("@(?:org\\.jspecify\\.annotations\\.)?Nullable ([\\w.]+(?:<[^<>]*(?:<[^<>]*>[^<>]*)*>)?)");
    // Axolotl names only these; `short` and `byte` keep Java's names, since `Short` would mean the boxed class.
    private static final Pattern PRIMITIVE = Pattern.compile("\\b(int|long|boolean|float|double|char|Integer)\\b");
    // The arrays Axolotl creates with `ByteArray(n)` and `CharArray(n)`.
    private static final Pattern BUFFER = Pattern.compile("\\b(byte|char)\\[]");
    private static final Pattern GENERATED = Pattern.compile(
            "\\$(?:t|n|c|p|ex)\\d+|\\bNulls\\.|\\bAttempts\\.(?:unwrap|propagate|attempt)\\b|^(?:unwrap|propagate)\\(\\)$|requireNonNull");
    private static final Pattern SUGGESTION = Pattern.compile(";? ?(?:Did you mean |\\(Note: ).*$");
    // `is` becomes a type pattern in a switch or after instanceof.
    private static final Pattern TYPE_PATTERN = Pattern.compile("\\bcase [\\w.<>]+(?:<[?, ]+>)? \\w+(?:\\$\\d+)? ->|\\binstanceof\\b");
    // A chain of names and calls that ends in a call, such as `first$1.value()` or `m.get("k")`.
    private static final String CALL_CHAIN = "(?:[\\w$]+(?:\\([^()]*\\))?\\.)*[\\w$]+\\([^()]*\\)";
    // `first$1` of a type test or record pattern, which stands for what the author tested.
    private static final Pattern GENERATED_BINDING = Pattern.compile("\\w+\\$\\d+");
    private static final Pattern PRIMITIVE_ARGUMENT = Pattern.compile("[<,]\\s*(int|long|float|double|boolean|char)\\s*[,>]");
    private static final Pattern SELF_REFERENCE = Pattern.compile(
            "^cannot infer type for local variable (\\w+); \\(cannot use 'var' on self-referencing variable\\)$");
    private static final Pattern UNINITIALIZED = Pattern.compile("^variable (\\w+) might not have been initialized$");
    private static final Pattern NON_STATIC = Pattern.compile("^non-static (method|variable) (\\w+)(\\(.*\\))? cannot be referenced from a static context$");
    // One line with several uses of the parameter gets the message once.
    private static final String STATIC_TYPE_PARAMETER = "is a type parameter of the type of this file";
    private static final Pattern FINAL_PARENT = Pattern.compile("^cannot inherit from final ([\\w.$]+)$");
    private static final Pattern STATIC_TYPE_VARIABLE = Pattern.compile("^non-static type variable (\\w+) cannot be referenced from a static context$");
    private static final Pattern FOR_EACH = Pattern.compile("^for-each not applicable to expression type; required: array or java\\.lang\\.Iterable; found: (.+)$");
    private static final Pattern UNARY = Pattern.compile("^bad operand type (.+) for unary operator '(.+)'$");
    // javac qualifies the class of a file, `app.Worker`, and names a nested one plainly.
    private static final Pattern MISSING_METHOD = Pattern.compile(
            "^([\\w.$]+) is not abstract and does not override abstract method (\\w+)\\((.*)\\) in ([\\w.$]+)$");
    private static final Pattern RESULT_CLASH = Pattern.compile("^(\\w+)\\((.*)\\) in ([\\w.$]+) cannot (?:implement|override) "
            + "\\1\\(.*\\) in ([\\w.$]+); return type (\\S+) is not compatible with (\\S+)$");
    // The declaration of a method of a class, as generated: `public int next() {`.
    private static final Pattern CLASS_METHOD = Pattern.compile("^\\s+public (?:static )?(?:final )?([\\w.]+(?:<.*>)?(?:\\[\\])?) (\\w+)\\((.*)\\) \\{$");
    private static final Pattern IMPLEMENTS = Pattern.compile("\\bimplements (.+?) \\{$");
    private static final Pattern BOXED_PARAMETER = Pattern.compile("^(?:java\\.lang\\.)?(Integer|Long|Float|Double|Boolean|Character|Short|Byte)$");
    private static final Pattern BOXED_NUMBER = Pattern.compile("(?:^|,)\\s*java\\.lang\\.(Long|Float|Double|Boolean)\\s*(?=,|$)");
    private static final String GENERIC_INTERFACE = "a Java generic interface takes and gives `Integer`, the class behind `Int`";
    static final String OVERRIDES_NOTHING = "this method overrides no method of a supertype: methods override by name and "
            + "parameter types, so check both against the method it should replace";
    private static final Pattern METHOD_DECLARATION = Pattern.compile(
            "^\\s*(?:public |private )?(?:static )?(?!new )[\\w<>?,. @\\[\\]]+ (\\w+)\\([^()]*\\) \\{$");
    private static final Pattern VOID_METHOD = Pattern.compile("\\bstatic void (\\w+)\\(|^\\s*public void (\\w+)\\(");
    private static final Pattern RECEIVER = Pattern.compile("\\b([A-Z]\\w*)\\.(\\w+)\\b");
    private static final Pattern NON_NULL_LOCAL = Pattern.compile(
            ", but `(\\w+)` (?:is not nullable|has the type of its first value, `[^`]+`, which is not nullable);");
    // A lambda where the type is not an interface: `fn f() -> Int = { return 1 }`.
    private static final Pattern NOT_FUNCTIONAL = Pattern.compile("^incompatible types: [\\w.<>, ]+ is not a functional interface$");
    private static final Pattern TYPE_ARITY = Pattern.compile("^wrong number of type arguments; required (\\d+)$");
    private static final Pattern OUT_OF_BOUNDS = Pattern.compile("^type argument (.+?) is not within bounds of type-variable (\\w+)$");
    private static final String WITHIN_BOUND = "; use a type within the bound";
    private static final Pattern IMPORTED_TWICE = Pattern.compile(
            "^a type with the same simple name is already defined by the single-type-import of ([\\w.]+)$");
    private static final Pattern CALL_WITH_NULL = Pattern.compile("(?:new )?([\\w.]+)\\(([^()]*\\bnull\\b[^()]*)\\)");
    private static final Pattern OK_NULL = Pattern.compile("\\bOk(?:<[^()]*>)?\\(null\\)");
    // What other languages call the chaining of results, which Axolotl writes with `try`.
    private static final Set<String> RESULT_CHAINS = Set.of("andThen", "bind", "then");
    private static final Pattern UNBOXED = Pattern.compile("^unboxing of a @Nullable expression '(.+)'");
    private static final Pattern GENERIC_TYPE = Pattern.compile("\\b((?:[a-z]\\w*\\.)*[A-Z]\\w*)<");
    private static final Pattern NEVER_READ = Pattern.compile("^`(\\w+)` is never read$");
    private static final Pattern USED_BEFORE = Pattern.compile("^`(\\w+)` is used before it has a value$");
    private static final Pattern ABSTRACT = Pattern.compile("^([\\w.$]+) is abstract; cannot be instantiated$");
    private static final Pattern ELVIS_FALLBACK = Pattern.compile("\\?:\\s*(\\S)");
    private static final Pattern ATTEMPT_FALLBACK = Pattern.compile("\\belse\\s+(?:\\w+\\s*->\\s*)?(\\S)");
    private static final Pattern ATTEMPT = Pattern.compile("\\battempt\\b");
    // How to get the value of an `attempt` rather than its `Result`.
    private static final String ATTEMPT_VALUE = "; for the value itself, throw in the `else`, as in `else e -> throw "
            + "IllegalStateException(e)`, or give a value for a failure with `getOrElse`: `(attempt ... else e -> e).getOrElse(fallback)`";
    private static final String ATTEMPT_STATEMENT = "`attempt` around a call that returns nothing is a statement, not a value; ";
    private static final Pattern IMPORTED_NESTED = Pattern.compile("^import (?:[a-z]\\w*\\.)*([A-Z]\\w*)\\.([A-Z]\\w*);$");
    private static final Pattern IMPORTED_MEMBER = Pattern.compile("^`[\\w.]+` has no function or value `(\\w+)`$");
    private static final Pattern PIPE = Pattern.compile("(\"(?:[^\"\\\\]|\\\\.)*\"|[\\w.()]+)\\s*\\|>");
    private static final Pattern RETURN = Pattern.compile("\\breturn\\b");
    private static final Pattern TRY = Pattern.compile("\\btry\\b");
    private static final Pattern FIELD_ASSIGNMENT = Pattern.compile("^\\s*(?:[\\w.]+\\.)?(\\w+)\\s*=\\s*(.+);$");
    private static final Pattern ASSIGNMENT = Pattern.compile("^\\s*(\\w+)\\s*[-+*/%]?=(?!=)");
    // The messages of an import that failed, with the name it would have brought in.
    private static final Pattern FAILED_IMPORT = Pattern.compile("^(?:`[\\w.]+` has no function or value `(\\w+)`"
            + "|unknown type `(?:\\w+\\.)*(\\w+)`; check the spelling$|unknown type `(?:\\w+\\.)+(\\w+)`; (?:`[\\w.]+` is on the "
            + "classpath: |the classpath has )|`(\\w+)` is declared in |`(\\w+)` is private to "
            + "|`[\\w.]+\\.(\\w+)` is not a type: |`(?:\\w+\\.)*(\\w+)` is the type of the file )");
    private static final Pattern UNKNOWN_USE = Pattern.compile("^unknown (?:function|name|type) `(\\w+)");
    private static final String UNKNOWN_TYPE = "unknown type `";
    private static final Pattern OBJECT_MISMATCH = Pattern.compile("^type mismatch: expected `[^`]+`, found `Object`");
    private static final Pattern OBJECT_MEMBER = Pattern.compile("^`[\\w.]+(?:\\(\\))?` of type `Object` has no (?:method|field) ");
    private static final Pattern NO_FIELD_OF = Pattern.compile("^`[^`]+` has no field `(\\w+)`");
    private static final String UNKNOWN_NAME = "unknown name `";
    private static final String ADD_IMPORT = "`; add `import ";
    // The build adds where a type of another file is declared, to an unknown type and to an unknown name alike.
    static final String DECLARED_IN = "`; it is declared in ";
    // What the resource of a `use` throws, which a `use` is told once.
    static final String RESOURCE_THROWS = "opening or closing this resource can throw `";
    static final String CLOSE_THROWS = "`close()` of ";
    // A call that throws a checked exception which nothing handles.
    static final String CALL_THROWS = "this call can throw `";
    static final String NOT_PASSED_ON = ", which Axolotl functions cannot pass on; wrap it in `attempt ... else ...` to turn it "
            + "into a `Result`";
    // `Level.LOW` with `Level` unknown: javac reads `Level` as a package and points after the dot.
    private static final Pattern UNKNOWN_PACKAGE = Pattern.compile("^unknown package `(\\w+)`");
    private static final Pattern OPEN_TYPE_PARAMETER = Pattern.compile("\\b(\\w+) extends @Nullable Object\\b");
    private static final Pattern CLASS_HEADER = Pattern.compile("\\b(?:class|record|interface) \\w+<");
    private static final Pattern PRIMITIVE_ARRAY = Pattern.compile("^(?:int|long|double|float|short|byte|char|boolean)\\[\\]$");
    // A varargs parameter, as javac names it in a candidate or in the parameters a method requires.
    private static final Pattern VARARGS = Pattern.compile("\\.\\.\\.\\)|required: [^;]*\\[]");
    // The buffers of `java.nio` that read the elements of an array of a primitive type in place.
    private static final Map<String, String> BUFFERS = Map.of("byte", "ByteBuffer", "char", "CharBuffer", "short", "ShortBuffer",
            "int", "IntBuffer", "long", "LongBuffer", "float", "FloatBuffer", "double", "DoubleBuffer");
    private static final Pattern SIMPLE_NAME = Pattern.compile("^[a-z_]\\w*$");
    private static final Pattern ATTEMPT_HANDLER = Pattern.compile("\\belse\\s+(\\w+)\\s*->");
    private static final Pattern USE_HANDLER = Pattern.compile("\\s*}\\s*else\\b");
    // `else e: IOException ->`: the name and the class a handler catches.
    private static final Pattern TYPED_HANDLER = Pattern.compile("\\belse\\s+(\\w+)\\s*:\\s*([\\w.]+)\\s*->");
    private static final Pattern TYPED_CATCH = Pattern.compile("^\\s*\\} catch \\((?!Exception )([\\w.]+) (\\w+)\\) \\{$");
    private static final Pattern SINGLE_FORMAT_VALUE = Pattern.compile(
            "(?:\\.(?:format|printf)\\(\\s*\"(?:[^\"\\\\]|\\\\.)*\"\\s*,|\\.formatted\\()\\s*([A-Za-z_]\\w*)\\s*\\)");
    private static final Pattern COLLECTION_TYPE = Pattern.compile("(?:^|\\.)(?:\\w*List|\\w*Set|Collection)(?:\\.of)?$");
    private static final Pattern NUMBER_STREAM = Pattern.compile("^java\\.util\\.stream\\.(?:Int|Long|Double)Stream$");
    private static final Pattern PIPE_SOURCE = Pattern.compile("^(?:(?:val|var)\\s+\\w+(?:\\s*:[^=]+)?\\s*=\\s*|return\\s+)?(.+)$");
    private static final String PIPE_SUBJECT = "`|>` needs a collection or a stream";
    private static final String COUNT_BOUND = "a counting `for` counts with `Int` or `Long` values; this is a `";
    // `final var $t1 = Nulls.bound(d);`: the bound of a counting `for`, which the .axl line writes the same way.
    private static final Pattern COUNT_BOUND_VALUE = Pattern.compile("= Nulls\\.bound\\((.*)\\);$");
    private static final String SORTED_ARITY = "`sorted` takes a comparator with two parameters: "
            + "`sorted { a, b -> a.compareTo(b) }`";
    private static final Pattern RECORD = Pattern.compile("\\brecord (\\w+)(\\(.*\\))");
    private static final Pattern NEW_TYPE = Pattern.compile("\\bnew ([\\w.]+)(<[^(]*>)?\\(");
    private static final Pattern VALUE_NAME = Pattern.compile("\\bvar (\\w+) = new ");
    private static final Pattern LAMBDA_ARGUMENT = Pattern.compile("^(?:\\(([\\w\\s,]*)\\)|(\\w+)) ->");

    private static final Pattern MUST_GIVE = Pattern.compile("^`(\\w+)` must give `fn ");
    private static final Pattern GENERIC_INTERFACE_CLASS = Pattern.compile("^`fn [^`]*` of `(\\w+)` does not implement `");
    private static final Pattern NO_PACKAGE = Pattern.compile("^package ([\\w.]+) does not exist$");
    private static final String LAMBDA_PARAMETERS = " parameters; name them, as in `{ ";
    private static final Pattern TYPED_LAMBDA = Pattern.compile("\\b([A-Z]\\w*)(?:<.*>)? \\w+ = (\\(\\)|it|\\([^()]*\\)|\\w+) ->");
    private static final String LAMBDA_RETURN_VALUE = "`return` in a lambda ends only the lambda, not ";
    private static final String LAMBDA_VALUE = "the lambda returns a value, but nothing is expected here; "
            + "use the value in a call, such as `println(...)`, or remove it";
    private static final String MISSING_RETURN_VALUE = "bad return type in lambda expression; missing return value";
    private static final String LAMBDA_BLOCK_VALUE = "a lambda with several statements gives its value with `return`";
    private static final Pattern LAMBDA_OPEN = Pattern.compile("(\\{)[\\w\\s,]*->\\s*$");
    private static final Pattern SAFE_CALL_TEMPORARY = Pattern.compile("final var (\\$n\\d+) = .*;");
    // `final var $e1 = f(x);` or `final var v$e1 = ...;`: the subject of a `when`, which its switch reads.
    private static final Pattern SUBJECT_TEMPORARY = Pattern.compile("final var \\w*\\$e\\d+ = .*;");
    private static final String UNKNOWN_IMPORTED_CLASS = "` in this import; check the spelling";
    private static final Pattern RETURNED_NAME = Pattern.compile("^\\s*return (\\w+);$");
    private static final String GENERATED_VALUE = "the result of `value()` may be null: its type is a type argument written with `?`";
    private static final String NO_RESULT_TYPE = "a function that returns nothing has no result type; remove ";
    static final Pattern RESULT_TYPE = Pattern.compile("->\\s*(?:Void|Unit)\\b");

    private Messages() {}

    /**
     * Where a message belongs in its .axl line. operator: at the operator javac points at, for messages about
     * an operator rather than the whole expression. anchor: the part of the line to use when javac points into
     * code generated for it, such as the lambda of `?:`; its group 1, if present, marks the exact place.
     * anchorFirst: the anchor is better than any place javac points at, which is code generated for it.
     */
    record Placement(boolean operator, Pattern anchor, boolean anchorFirst) {}

    static Placement placement(String translated, String javaText) {
        boolean operator = translated.contains("` cannot be applied to `") || translated.equals(ErrorProneMessages.BOXED_EQUALITY)
                || translated.equals(ErrorProneMessages.BOXED_CHARACTER_EQUALITY)
                || translated.equals(ErrorProneMessages.REFERENCE_EQUALITY) || translated.equals("division by zero")
                || translated.startsWith("both sides of this expression") || translated.startsWith(TextPlus.START);
        Pattern anchor = anchor(translated, javaText);
        return new Placement(operator, anchor, anchor != null && anchor != TRY);
    }

    private static Pattern anchor(String translated, String javaText) {
        if (translated.startsWith(PIPE_SUBJECT)) {
            return PIPE;
        }
        Matcher bound = COUNT_BOUND_VALUE.matcher(javaText);
        if (translated.startsWith(COUNT_BOUND) && bound.find()) {
            return Pattern.compile("(?<![\\w$])" + Pattern.quote(bound.group(1)) + "(?![\\w$])");
        }
        Matcher member = IMPORTED_MEMBER.matcher(translated);
        if (member.find()) {
            return Pattern.compile("\\.(" + Pattern.quote(member.group(1)) + ")\\b");
        }
        Matcher mustGive = MUST_GIVE.matcher(translated);
        if (mustGive.find()) {
            return Pattern.compile("\\bclass\\s+(" + Pattern.quote(mustGive.group(1)) + ")\\b");
        }
        Matcher genericInterface = GENERIC_INTERFACE_CLASS.matcher(translated);
        if (genericInterface.find()) {
            return Pattern.compile("\\bclass\\s+(" + Pattern.quote(genericInterface.group(1)) + ")\\b");
        }
        if (translated.startsWith(NO_RESULT_TYPE)) {
            return RESULT_TYPE;
        }
        if (translated.contains("` has no result type, so it cannot return a value")
                || translated.startsWith(LAMBDA_RETURN_VALUE)) {
            return RETURN;
        }
        if (translated.startsWith(ATTEMPT_STATEMENT)) {
            return ATTEMPT;
        }
        if (translated.startsWith(LAMBDA_BLOCK_VALUE)) {
            return LAMBDA_OPEN;
        }
        Matcher unknownPackage = UNKNOWN_PACKAGE.matcher(translated);
        if (unknownPackage.find()) {
            return Pattern.compile("\\b(" + Pattern.quote(unknownPackage.group(1)) + ")\\.");
        }
        if (!translated.startsWith("type mismatch")) {
            return null;
        }
        if (javaText.contains("Nulls.or(")) {
            return ELVIS_FALLBACK;
        }
        if (javaText.contains("Attempts.attempt(")) {
            return ATTEMPT_FALLBACK;
        }
        return javaText.contains("Attempts.unwrap(") || javaText.contains("Attempts.propagate(") ? TRY : null;
    }

    /** The Java line of a translated message: javac reports a missing `return` at the end of the function, not at `-> Void`. */
    static int javaLine(String translated, String[] javaLines, int javaLine) {
        if (!translated.startsWith(NO_RESULT_TYPE)) {
            return javaLine;
        }
        for (int i = Math.min(javaLine, javaLines.length) - 1; i >= 0; i--) {
            if (METHOD.matcher(javaLines[i].strip()).find()) {
                return i + 1;
            }
        }
        return javaLine;
    }

    /**
     * An unknown type, or a name that another file of the build declares, is reported where it is first used
     * in a file, with the number of its other uses; each of them would repeat the same message and the same
     * import to add. sorted is in file order.
     */
    static List<AxlDiagnostic> unknownTypesOnce(List<AxlDiagnostic> sorted) {
        Map<String, Long> uses = new HashMap<>();
        for (AxlDiagnostic d : sorted) {
            if (oncePerFile(d.message())) {
                uses.merge(onceKey(d), 1L, Long::sum);
            }
        }
        List<AxlDiagnostic> result = new ArrayList<>();
        for (AxlDiagnostic d : sorted) {
            Long count = uses.remove(onceKey(d));
            if (!oncePerFile(d.message()) || count != null && count == 1) {
                result.add(d);
            } else if (count != null) {
                String more = " (and " + (count - 1) + " more use" + (count == 2 ? "" : "s") + " in this file)";
                result.add(new AxlDiagnostic(d.file(), d.line(), d.column(), d.severity(), d.code(),
                        d.message().replaceFirst("^(unknown (?:type|name) `[^`]*`)", "$1" + Matcher.quoteReplacement(more))));
            }
        }
        return result;
    }

    private static boolean oncePerFile(String message) {
        return message.startsWith(UNKNOWN_TYPE)
                || message.startsWith(UNKNOWN_NAME) && (message.contains(DECLARED_IN) || message.contains(ADD_IMPORT));
    }

    /** A type used as a type and as a value, `Map<K, V>` and `Map.of()`, needs the same import, so the uses count as one. */
    private static String onceKey(AxlDiagnostic d) {
        String message = d.message().startsWith(UNKNOWN_NAME) ? UNKNOWN_TYPE + d.message().substring(UNKNOWN_NAME.length()) : d.message();
        return d.file() + "\n" + message;
    }

    /** Whether the error only follows from another error of the same file, which already explains the mistake. */
    static boolean followsFrom(AxlDiagnostic effect, List<AxlDiagnostic> all) {
        return all.stream().anyMatch(cause -> cause != effect && cause.file().equals(effect.file())
                && (cause.isError() && causes(cause, effect) || cause.line() == effect.line() && repeats(cause, effect)));
    }

    /** Warnings of two Error Prone checks about the same mistake, of which the second says less. */
    private static boolean repeats(AxlDiagnostic first, AxlDiagnostic second) {
        Matcher neverRead = NEVER_READ.matcher(first.message());
        if (neverRead.find()) {
            return second.message().equals("`" + neverRead.group(1) + "`" + ErrorProneMessages.FILLED_NOT_READ);
        }
        return ErrorProneMessages.isObsoleteClass(first.message()) && second.message().startsWith(ErrorProneMessages.CLASS_TYPE);
    }

    private static boolean causes(AxlDiagnostic cause, AxlDiagnostic effect) {
        // A method that cannot override, as with another result type, is not taken as overriding either.
        if (effect.message().equals(OVERRIDES_NOTHING)) {
            return cause.line() == effect.line();
        }
        // A raw new object passed to a generic method makes the method's result raw too.
        if (effect.message().contains(" has the raw type `") && cause.message().contains("` needs its type arguments, such as `")) {
            return cause.line() == effect.line();
        }
        boolean sameLine = cause.line() == effect.line() && cause.column() <= effect.column();
        if (sameLine && (cause.message().startsWith(PIPE_SUBJECT) || cause.message().equals(SORTED_ARITY))) {
            return true;
        }
        // javac reports a method that gives `int` for a generic interface's `Integer` at the class and at the method.
        if (cause.message().contains(GENERIC_INTERFACE) && cause.message().equals(effect.message())) {
            return cause.line() > effect.line();
        }
        // The names the lambda uses are unknown because its parameters are not declared.
        if (cause.line() == effect.line() && cause.message().contains(LAMBDA_PARAMETERS)) {
            return effect.message().startsWith("unknown name `");
        }
        if (effect.message().startsWith(NO_RESULT_TYPE + "`-> Unit`")) {
            return cause.message().startsWith("unknown type `Unit`");
        }
        // Java takes a value of an unknown type, and a lambda parameter that comes from one, for an `Object`.
        if (cause.message().startsWith(UNKNOWN_TYPE) && OBJECT_MEMBER.matcher(effect.message()).find()) {
            return true;
        }
        // The result of a call on a value of an unknown type is an `Object` to Java, which then fits no other type.
        if (cause.message().startsWith(UNKNOWN_TYPE) && cause.line() <= effect.line() && OBJECT_MISMATCH.matcher(effect.message()).find()) {
            return true;
        }
        // The same for a class that is used as a value, `List.of(args)`, and is not imported: the values made from its result.
        boolean missingImport = cause.message().startsWith(UNKNOWN_NAME) && cause.message().contains(ADD_IMPORT);
        if (missingImport && cause.line() <= effect.line()
                && (OBJECT_MEMBER.matcher(effect.message()).find() || OBJECT_MISMATCH.matcher(effect.message()).find())) {
            return true;
        }
        // Java reads `List.copyOf(xs)` of a class that is not imported as a variable too, and reports that name a second time.
        Matcher noField = NO_FIELD_OF.matcher(effect.message());
        if (noField.find() && cause.line() == effect.line() && cause.column() == effect.column()
                && (cause.message().startsWith(UNKNOWN_TYPE + noField.group(1) + "`")
                || cause.message().startsWith(UNKNOWN_NAME + noField.group(1) + "`"))) {
            return true;
        }
        // A pipe stage whose lambda gives no value leaves Java without the type of its parameter.
        if (cause.message().startsWith(LAMBDA_BLOCK_VALUE) && cause.line() < effect.line()
                && OBJECT_MEMBER.matcher(effect.message()).find()) {
            return true;
        }
        Matcher nonNullLocal = NON_NULL_LOCAL.matcher(cause.message());
        if (nonNullLocal.find() && cause.line() < effect.line()) {
            String name = nonNullLocal.group(1);
            // NullAway follows the value that was stored, not the declared type of the local.
            return effect.message().startsWith("value `" + name + "` may be null")
                    || effect.message().startsWith("`" + name + "` may be null, but the parameter")
                    || effect.message().startsWith("`" + name + "` may be null, but the result type");
        }
        Matcher usedBefore = USED_BEFORE.matcher(effect.message());
        if (usedBefore.find()) {
            return cause.message().startsWith("`" + usedBefore.group(1) + "` is used in its own value");
        }
        Matcher failedImport = FAILED_IMPORT.matcher(cause.message());
        Matcher unknownUse = UNKNOWN_USE.matcher(effect.message());
        if (cause.line() >= effect.line() || !failedImport.find() || !unknownUse.find()) {
            return false;
        }
        for (int group = 1; group <= failedImport.groupCount(); group++) {
            if (failedImport.group(group) != null) {
                return failedImport.group(group).equals(unknownUse.group(1));
            }
        }
        return false;
    }

    /** Whether the lambda around the Java line is the argument of a stage of a pipe, `xs.stream().forEach(it -> {`. */
    private static boolean inPipeStage(String[] javaLines, int javaLine) {
        if (javaLine < 1) {
            return true;
        }
        for (int line = Math.min(javaLine, javaLines.length); line >= 1; line--) {
            if (javaLines[line - 1].contains("->")) {
                return javaLines[line - 1].contains(".stream()");
            }
        }
        return false;
    }

    /** `s.length` for `s.length()`: a method of a JDK class without its parentheses. */
    private static String methodHint(String location, String name) {
        int ofType = location.indexOf(" of type ");
        String type = (ofType > 0 ? location.substring(ofType + " of type ".length()) : location.substring(location.indexOf(' ') + 1))
                .replaceAll("@\\S+ ", "").replaceAll("<.*", "");
        if (type.equals("axl.lang.Result")) {
            String variant = name.equals("error") ? "Err" : "Ok";
            return "; a `Result` holds " + (name.equals("error") ? "an error" : "a value") + " only when it is `" + variant
                    + "`: read `" + name + "` where an `is " + variant + "` test of a `val` or parameter holds (a `var` is not narrowed),"
                    + " or use `try`";
        }
        try {
            boolean method = Arrays.stream(Class.forName(type, false, Messages.class.getClassLoader()).getMethods())
                    .anyMatch(m -> m.getName().equals(name) && m.getParameterCount() == 0);
            return method ? "; `" + name + "` is a method: `" + name + "()`" : "";
        } catch (ClassNotFoundException | LinkageError e) {
            return "";
        }
    }

    /**
     * `n.toString()`, `n.toDouble()`, `Math.round(d).intValue()` and `c.equals("a")` on a primitive value,
     * which Kotlin and Java's boxed numbers allow. The value is taken from the .axl line axlText when it
     * has the call, else from the Java line text.
     */
    private static String primitiveHint(String javaType, String text, String axlText) {
        String textLine = TO_TEXT.matcher(axlText).find() ? axlText : text;
        Matcher toText = TO_TEXT.matcher(textLine);
        String shown = toText.find() ? expressionBefore(textLine, toText.start()) : "";
        if (!shown.isEmpty()) {
            return "; for its text, write `String.valueOf(" + shown + ")`";
        }
        String line = CONVERSION.matcher(axlText).find() ? axlText : text;
        Matcher conversion = CONVERSION.matcher(line);
        String value = conversion.find() ? expressionBefore(line, conversion.start()) : "";
        if (!value.isEmpty()) {
            String target = conversion.group(1) != null ? conversion.group(1) : conversion.group(2);
            return switch (target.toLowerCase(Locale.ROOT) + " of " + javaType) {
                // `Double.valueOf` of a `Long` draws Error Prone's LongDoubleConversion, which asks for a cast.
                case "double of int", "double of long" -> "; for a `Double`, write `1.0 * " + value + "`";
                case "int of double" -> "; for an `Int`, write `Double.valueOf(" + value + ").intValue()`, which drops the fraction, "
                        + "or `Math.toIntExact(Math.round(" + value + "))`, which rounds";
                case "int of long" -> "; for an `Int`, write `Math.toIntExact(" + value + ")`";
                case "long of double" -> "; for a `Long`, write `Double.valueOf(" + value + ").longValue()`, which drops the fraction, "
                        + "or `Math.round(" + value + ")`, which rounds";
                case "long of int" -> "; an `Int` fits a `Long` as it is: `val l: Long = " + value + "`";
                case "float of int", "float of long" -> "; it fits a `Float` as it is: `val f: Float = " + value + "`";
                case "float of double" -> "; for a `Float`, write `Double.valueOf(" + value + ").floatValue()`";
                case "double of float" -> "; a `Float` fits a `Double` as it is: `val d: Double = " + value + "`";
                case "int of float" -> "; for an `Int`, write `Float.valueOf(" + value + ").intValue()`, which drops the fraction, "
                        + "or `Math.round(" + value + ")`, which rounds";
                case "long of float" -> "; for a `Long`, write `Float.valueOf(" + value + ").longValue()`, which drops the fraction";
                default -> "";
            };
        }
        return javaType.equals("char") && text.contains(".equals(") ? "; compare it with `==`, as in `c == 'a'`" : "";
    }

    /**
     * The value that ends before the index of the line: a name, a number such as `3.7`, or a chain of
     * names and calls such as `rnd.nextInt(10)`; empty when there is none.
     */
    private static String expressionBefore(String line, int end) {
        int start = end;
        int depth = 0;
        while (start > 0) {
            char c = line.charAt(start - 1);
            if (c == ')') {
                depth++;
            } else if (c == '(') {
                if (depth == 0) {
                    break;
                }
                depth--;
            } else if (depth == 0 && !Character.isJavaIdentifierPart(c) && c != '.') {
                break;
            }
            start--;
        }
        return line.substring(start, end);
    }

    /**
     * `s.lenght()` for `s.length()`: a Kotlin name, or a method of the class one or two letters away. A
     * class of the build is looked for in the generated file.
     */
    private static String similarMethod(String location, String name, String[] javaLines) {
        String kotlin = Names.methodHint(name);
        if (kotlin != null) {
            return "; " + kotlin;
        }
        int ofType = location.indexOf(" of type ");
        String type = (ofType > 0 ? location.substring(ofType + " of type ".length()) : location.substring(location.indexOf(' ') + 1))
                .replaceAll("@\\S+ ", "").replaceAll("<.*", "");
        List<String> methods;
        try {
            methods = Arrays.stream(Class.forName(type, false, Messages.class.getClassLoader()).getMethods())
                    .map(Method::getName).distinct().toList();
        } catch (ClassNotFoundException | LinkageError e) {
            String similar = Names.similar(name, javaLines);
            return similar == null ? "" : "; did you mean `" + similar + "`?";
        }
        String similar = Names.closest(name, methods);
        return similar == null ? "" : "; did you mean `" + similar + "`?";
    }

    /** Kotlin's `p.copy(...)`: a data class has a method for each field that returns a copy with that field changed. */
    private static String copyHint(String location, String type, String[] javaLines) {
        Pattern wither = Pattern.compile("^\\s+public " + Pattern.quote(type) + "(?:<[^(]*>)? (with\\w+)\\(");
        List<String> withers = Arrays.stream(javaLines).map(wither::matcher).filter(Matcher::find).map(m -> m.group(1)).limit(2).toList();
        if (withers.isEmpty()) {
            return ": a data class has no `copy`, but each field `name` has a method `withName(value)` that returns a copy with that "
                    + "field changed";
        }
        int ofType = location.indexOf(" of type ");
        String receiver = location.startsWith("variable ") && ofType > 0 ? location.substring("variable ".length(), ofType) : "p";
        String example = withers.stream().map(w -> "." + w + "(...)").collect(Collectors.joining("", "`" + receiver, "`"));
        return ": a data class has no `copy`, but each of its fields has a method that returns a copy with that field changed, as in "
                + example;
    }

    /** `Pointt` for `Point`: a type of the file, then a type Axolotl or the JDK has. */
    private static String unknownType(String symbol, String text, String[] javaLines) {
        if (symbol.equals("Array") && text.contains("static void main(")) {
            return "unknown type `Array`; `fn main()` takes no parameters and already has `args`, a Java array of `String`: "
                    + "read it as a list with `List.of(args)`";
        }
        List<String> types = nestedTypes(javaLines);
        String similar = types.stream().filter(t -> t.equalsIgnoreCase(symbol)).findFirst()
                .orElse(Names.closest(symbol, types));
        return similar == null ? Names.unknownType(symbol) : "unknown type `" + symbol + "`; did you mean `" + similar + "`?";
    }

    /** `nmae` for `name`: a name of the generated file one or two letters away. */
    private static String unknownName(String symbol, String text, String[] javaLines) {
        // `ArrayList<String()` reads as the comparison `ArrayList < String()`.
        Matcher unclosed = Pattern.compile("\\b" + Pattern.quote(symbol) + "\\s*<\\s*(?:new )?([\\w.]+)\\s*\\(").matcher(text);
        if (unclosed.find()) {
            return "`" + symbol + "` is a type; to create one, close its type arguments: `" + symbol + "<"
                    + unclosed.group(1) + ">()`";
        }
        Pattern imported = Pattern.compile("^import [\\w.]+\\." + Pattern.quote(symbol) + ";$");
        String hint = Names.typeHint(symbol) != null && Arrays.stream(javaLines).noneMatch(l -> imported.matcher(l.strip()).find())
                ? Names.typeHint(symbol) : Names.nameHint(symbol);
        if (hint != null) {
            return "unknown name `" + symbol + "`; " + hint;
        }
        String similar = Names.similar(symbol, javaLines);
        return "unknown name `" + symbol + "`; " + (similar != null ? "did you mean `" + similar + "`?"
                : "check the spelling or add an import");
    }

    private static String unknownFunction(String symbol, String name, String[] javaLines) {
        String hint = Names.functionHint(name);
        String similar = hint == null ? Names.similar(name, javaLines) : null;
        return "unknown function `" + withoutLambdas(symbol) + "`; " + (hint != null ? hint : similar != null ? "did you mean `" + similar + "`?"
                : "check the spelling or add `import fn`");
    }

    /** Messages that javac reports twice for one mistake, at different columns of the same line. */
    static boolean oncePerLine(String translated) {
        return translated.equals(LAMBDA_VALUE) || translated.endsWith(UNKNOWN_IMPORTED_CLASS)
                || translated.endsWith(ErrorProneMessages.NEVER_NULL)
                || translated.endsWith(Names.NO_TYPE_PARAMETERS) || translated.contains(STATIC_TYPE_PARAMETER);
    }

    /**
     * Also warnings about what Axolotl gives no way to avoid, judged by the Java line javaText, and
     * warnings that follow from another one about the .axl file axlSource.
     */
    static boolean ignored(String message, String javaText, String axlSource) {
        // `@Throws(A.class, B.class)` is reported once, for the missing value.
        if (message.equals("annotation values must be of the form 'name=value'") && THROWS_LIST.matcher(javaText).find()) {
            return true;
        }
        // Error Prone also warns about `a || b ? x : y` with a Boolean value, which the generated code has for an `if`
        // of Booleans; the source mixes the two operators only where one level of parentheses holds both.
        if (message.startsWith("[OperatorPrecedence]") && !mixesConditions(javaText)) {
            return true;
        }
        // The error about the overloads of `Nulls.sum` says it for a pipe's `sum`.
        if (message.startsWith("incompatible types: invalid method reference") && message.contains("found for plus(")
                && javaText.contains(".reduce(Nulls::plus), 0)")) {
            return true;
        }
        Matcher unused = UNUSED_LOCAL.matcher(message);
        if (!unused.find()) {
            return ignored(message);
        }
        String name = Pattern.quote(unused.group(1));
        // A loop that only counts has no use for its variable.
        boolean loopVariable = Pattern.compile("^\\s*for \\([^:]*\\b" + name + " :").matcher(javaText).find();
        // The warning about the Kotlin template already explains why the name is not read.
        Pattern template = Pattern.compile("\\$(?:" + name + "\\b|\\{[^}]*\\b" + name + "\\b)");
        boolean inTemplate = STRING_LITERAL.matcher(axlSource).results().anyMatch(m -> template.matcher(m.group()).find());
        return loopVariable || inTemplate || ignored(message);
    }

    /** Whether a line has `&&` and `||` within one level of parentheses, as in `a || b && c`. */
    private static boolean mixesConditions(String javaText) {
        Deque<boolean[]> outer = new ArrayDeque<>();
        boolean[] level = new boolean[2];
        for (int i = 0; i < javaText.length(); i++) {
            char c = javaText.charAt(i);
            if (c == '"' || c == '\'') {
                for (i++; i < javaText.length() && javaText.charAt(i) != c; i++) {
                    i += javaText.charAt(i) == '\\' ? 1 : 0;
                }
            } else if (c == '(') {
                outer.push(level);
                level = new boolean[2];
            } else if (c == ')') {
                level = outer.isEmpty() ? new boolean[2] : outer.pop();
            } else if (c == ',' || c == '?' || c == ':') {
                level[0] = false;
                level[1] = false;
            } else if ((c == '&' || c == '|') && i + 1 < javaText.length() && javaText.charAt(i + 1) == c) {
                level[c == '&' ? 0 : 1] = true;
                i++;
            }
            if (level[0] && level[1]) {
                return true;
            }
        }
        return false;
    }

    /**
     * Also an unreported exception inside the call of `attempt`: javac gives up on the call because it
     * returns nothing, which the error about the `attempt` itself already explains. javaColumn is where
     * javac points in javaText, if known.
     */
    static boolean ignored(String message, String javaText, String axlSource, long javaColumn) {
        Attempt attempt = Attempt.in(javaText);
        if (attempt != null && UNREPORTED.matcher(message).find() && attempt.inValue(javaColumn)) {
            return true;
        }
        return ignored(message, javaText, axlSource);
    }

    /**
     * Error Prone's finding that a call always fails is only a warning, so that `attempt`, which handles
     * the failure, compiles; anywhere else it is the error it would have been.
     */
    static boolean alwaysFailsUnhandled(String message, String javaText) {
        return message.startsWith("[" + ErrorProneMessages.ALWAYS_THROWS + "]") && Attempt.in(javaText) == null;
    }

    /**
     * Whether javac points at a type test: `is` becomes `x instanceof T x$1`, reported at `x`, or a
     * `case T x$1 ->` label, reported at `T`. Without a position, any type test on the line counts.
     */
    private static boolean pointsAtTypeTest(String javaText, long javaColumn) {
        if (javaColumn <= 0 || javaColumn > javaText.length()) {
            return TYPE_PATTERN.matcher(javaText).find();
        }
        String rest = javaText.substring((int) javaColumn - 1);
        return rest.matches("^(?:[\\w.$]+|\\([^()]*\\)) instanceof\\b.*") || rest.matches("^(?:case )?[\\w.<>]+(?:<[?, ]+>)? \\w+(?:\\$\\d+)? ->.*");
    }

    /** Whether javac points at the name itself, as at `e` of `new UncheckedIOException(e)`. */
    private static boolean pointsAtName(String javaText, long javaColumn, String name) {
        return javaColumn > 0 && javaColumn <= javaText.length() && Pattern.compile(Pattern.quote(name) + "\\b").matcher(javaText)
                .region((int) javaColumn - 1, javaText.length()).lookingAt();
    }

    /**
     * NullAway reports a lambda of `attempt` that may return null as a method returning null. The
     * value or the error side is named, with its type argument when the `Result` type is written.
     */
    private static String attemptSideNullable(Attempt attempt, boolean error, String resultType) {
        List<String> arguments = resultType == null ? List.of() : splitTopLevel(typeArgumentList(resultType));
        String type = arguments.size() == 2 && !arguments.get(error ? 1 : 0).contains("@Nullable") ? axlType(arguments.get(error ? 1 : 0)) : null;
        String expression = (error ? attempt.error() : attempt.value()).replaceFirst("^new ", "");
        if (error && expression.equals("null")) {
            String written = type == null ? "write the error type with `?`"
                    : "write the error type with `?`: `Result<" + axlType(arguments.get(0)) + ", " + type + "?>`";
            return "the `else` of `attempt` gives the error of the `Result` and cannot be `null`; give it the exception, "
                    + "`else e -> e`, or " + written;
        }
        String side = error ? "the error of `attempt` may be null: `" + expression + "`"
                : "the value of `attempt` may be null: `" + expression + "`";
        if (type == null) {
            return side + " may be null, but the " + (error ? "error" : "value") + " type has no `?`; give a fallback with `?:`";
        }
        String fallback = type.equals("String") && error ? "give a fallback with `?:`, as in `" + expression + " ?: \"unknown error\"`"
                : "give a fallback with `?:`, or write `" + type + "?` as the " + (error ? "error" : "value") + " type";
        return side + " gives a `" + type + "?`, but the " + (error ? "error" : "value") + " type is `" + type + "`; " + fallback;
    }

    /** The `Result` type a line's `attempt` must fit: of the local it is stored in, or of the function it is returned from. */
    private static String resultTypeOf(String text, String[] javaLines, int javaLine) {
        Matcher declared = Pattern.compile("^\\s*(?:final )?(Result<.+>) \\w+ = ").matcher(text);
        if (declared.find()) {
            return declared.group(1);
        }
        String returned = text.strip().startsWith("return ") ? enclosingReturnType(javaLines, javaLine) : null;
        return returned != null && returned.startsWith("Result<") ? returned : null;
    }

    /**
     * `Attempts.attempt(() -> value, e -> error)` or `Attempts.orThrow(...)` in a Java line, with the text of
     * both lambda bodies and where the value, the comma, the error and the closing parenthesis are (0-based).
     * The class of `else e: IOException ->` follows the error as a third argument, which the error ends before.
     */
    record Attempt(String value, String error, int valueStart, int comma, int errorStart, int end) {

        private static final Pattern CALL = Pattern.compile("\\bAttempts\\.(?:<[^>]*>)?(?:attempt|orThrow)\\(\\(\\) -> ");
        private static final Pattern ERROR_LAMBDA = Pattern.compile("^\\s*\\(?(\\w+)\\)? -> ");

        static Attempt in(String javaText) {
            Matcher call = CALL.matcher(javaText);
            if (!call.find()) {
                return null;
            }
            int valueStart = call.end();
            int comma = -1;
            int depth = 0;
            int i = valueStart;
            for (; i < javaText.length(); i++) {
                char c = javaText.charAt(i);
                Matcher literal = c == '"' ? STRING_LITERAL.matcher(javaText).region(i, javaText.length()) : null;
                if (literal != null && literal.lookingAt()) {
                    i = literal.end() - 1;
                } else if (c == '(' || c == '[' || c == '{') {
                    depth++;
                } else if (c == ')' || c == ']' || c == '}') {
                    if (depth == 0) {
                        break;
                    }
                    depth--;
                } else if (c == ',' && depth == 0 && comma >= 0) {
                    break;
                } else if (c == ',' && depth == 0) {
                    comma = i;
                }
            }
            if (comma < 0 || i >= javaText.length()) {
                return null;
            }
            Matcher error = ERROR_LAMBDA.matcher(javaText.substring(comma + 1, i));
            int errorStart = error.find() ? comma + 1 + error.end() : comma + 1;
            return new Attempt(javaText.substring(valueStart, comma).strip(), javaText.substring(errorStart, i).strip(),
                    valueStart, comma, errorStart, i);
        }

        /** Whether a 1-based column of the line is inside the call `attempt` tries. */
        boolean inValue(long javaColumn) {
            return javaColumn > valueStart && javaColumn <= comma;
        }

        /** Whether a 1-based column of the line is inside the `else` branch, from its lambda on. */
        boolean inError(long javaColumn) {
            return javaColumn > comma + 1 && javaColumn <= end;
        }
    }

    /** The type of the arm of a `when (this)` that the line is in, or null when it is in none. */
    private static String caseOfThis(String[] javaLines, int javaLine) {
        String type = null;
        for (int i = Math.min(javaLine, javaLines.length) - 1; i >= 0; i--) {
            String line = javaLines[i];
            Matcher arm = CASE_OF_THIS.matcher(line);
            if (type == null && arm.find()) {
                type = arm.group(1);
            }
            if (line.contains("switch (this)")) {
                return type;
            }
            if (METHOD_DECLARATION.matcher(line).find()) {
                return null;
            }
        }
        return null;
    }

    /** Warnings about the shape of generated code, which the author cannot change. */
    static boolean ignored(String message) {
        // javac reports an unknown type a second time when it is thrown.
        return message.startsWith("unreported exception <any>;")
                || message.startsWith("[UnnecessaryParentheses]") || message.startsWith("[RefactorSwitch]")
                || message.startsWith("[StatementSwitchToExpressionSwitch]")
                // It asks for a `Locale` at every `toUpperCase()`, which ordinary code has no reason to give.
                || message.startsWith("[StringCaseLocaleUsage]")
                // Axolotl has no @Override; the generated methods cannot carry one the author could write.
                || message.startsWith("[MissingOverride]")
                || message.startsWith("[UnusedVariable]") && UNUSED_GENERATED.matcher(message).find();
    }

    /**
     * @param javaLines the generated file
     * @param javaLine  1-based line of the diagnostic
     */
    static Translated translate(String message, String[] javaLines, int javaLine) {
        return translate(message, javaLines, javaLine, -1);
    }

    /** @param javaColumn 1-based column javac points at in the line, or a non-positive value if unknown */
    static Translated translate(String message, String[] javaLines, int javaLine, long javaColumn) {
        return translate(message, javaLines, javaLine, javaColumn, "");
    }

    /** @param axlText the .axl line the diagnostic is about, or an empty string if unknown */
    static Translated translate(String message, String[] javaLines, int javaLine, long javaColumn, String axlText) {
        Translated translated = rewrite(withoutFileClass(message, javaLines), javaLines, javaLine, javaColumn, axlText);
        String text = javaLine >= 1 && javaLine <= javaLines.length ? javaLines[javaLine - 1] : "";
        if (translated.message().contains("`Comparable<") && text.contains("Comparator.naturalOrder()")) {
            return new Translated(translated.code(), "`sorted` needs elements that can be compared, and these cannot; "
                    + "say how to order them: `sorted { a, b -> ... }`");
        }
        return new Translated(translated.code(), hideGenerated(resultBindings(translated.message(), javaLines, javaLine)));
    }

    /**
     * `r$1` of `r instanceof Err(var r$1)` stands for the author's `r.error()`, and of `Ok(var r$1)` for `r.value()`; the
     * nearest such test before the line binds it.
     */
    private static String resultBindings(String message, String[] javaLines, int javaLine) {
        Matcher bindings = GENERATED_BINDING.matcher(message);
        String result = message;
        while (bindings.find()) {
            String binding = bindings.group();
            Pattern test = Pattern.compile("\\b(Ok|Err)\\b[^()]*\\(var " + Pattern.quote(binding) + "\\)");
            for (int i = Math.min(javaLine, javaLines.length) - 1; i >= 0; i--) {
                Matcher found = test.matcher(javaLines[i]);
                if (found.find()) {
                    String accessor = found.group(1).equals("Ok") ? ".value()" : ".error()";
                    result = result.replaceAll(Pattern.quote(binding) + "(?![\\w$])",
                            Matcher.quoteReplacement(binding.substring(0, binding.indexOf('$')) + accessor));
                    break;
                }
            }
        }
        return result;
    }

    private static final Pattern NESTED_TYPE = Pattern.compile("^\\s*(?:(?:public|private|sealed|non-sealed|static|final)\\s+)*"
            + "(?:record|interface|class|enum)\\s+(\\w+)");

    private static List<String> nestedTypes(String[] javaLines) {
        List<String> names = new ArrayList<>();
        for (String line : javaLines) {
            Matcher nested = NESTED_TYPE.matcher(line);
            if (line.startsWith("    ") && !line.startsWith("     ") && nested.find()) {
                names.add(nested.group(1));
            }
        }
        return names;
    }

    /** The data classes and interfaces of a file are nested in its class, but written without it. */
    private static String withoutFileClass(String message, String[] javaLines) {
        String generated = generatedClass(javaLines);
        String fileClass = generated.substring(generated.lastIndexOf('.') + 1);
        String result = message;
        for (String line : javaLines) {
            Matcher nested = NESTED_TYPE.matcher(line);
            if (line.startsWith("    ") && !line.startsWith("     ") && nested.find() && !nested.group(1).equals(fileClass)) {
                result = result.replaceAll("\\b(?:[a-z]\\w*\\.)*" + Pattern.quote(fileClass) + "\\." + nested.group(1) + "\\b",
                        nested.group(1));
            }
            // A type of another file is written as imported: `Circle` for `import model.Shapes.Circle`.
            Matcher imported = IMPORTED_NESTED.matcher(line);
            if (imported.find()) {
                result = result.replaceAll("\\b(?:[a-z]\\w*\\.)*" + Pattern.quote(imported.group(1)) + "\\."
                        + imported.group(2) + "\\b", imported.group(2));
            }
        }
        return result;
    }

    private static Translated rewrite(String message, String[] javaLines, int javaLine, long javaColumn, String axlText) {
        String text = javaLine >= 1 && javaLine <= javaLines.length ? javaLines[javaLine - 1] : "";
        if (message.startsWith(NullChecker.STRICT_PREFIX)) {
            return new Translated(ErrorCode.STRICT_NULL, message.substring(NullChecker.STRICT_PREFIX.length()));
        }
        if (message.startsWith(RawTypes.PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(RawTypes.PREFIX.length()));
        }
        if (message.startsWith(PrivateAccess.PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(PrivateAccess.PREFIX.length()));
        }
        if (message.startsWith(ProxiedFields.PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(ProxiedFields.PREFIX.length()));
        }
        if (message.startsWith(LateProperties.PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(LateProperties.PREFIX.length()));
        }
        if (message.startsWith(ListAsValues.PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(ListAsValues.PREFIX.length()));
        }
        if (message.startsWith(TextPlus.PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(TextPlus.PREFIX.length()));
        }
        if (message.startsWith(InitCycles.PREFIX)) {
            return new Translated(ErrorCode.INIT_ORDER, message.substring(InitCycles.PREFIX.length()));
        }
        if (message.startsWith(NullChecker.PREFIX)) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, generatedValue(message.substring(NullChecker.PREFIX.length()), text));
        }
        if (message.startsWith(NullChecker.RAW_PREFIX)) {
            return new Translated(ErrorCode.JAVAC, message.substring(NullChecker.RAW_PREFIX.length()));
        }
        if (text.contains("Attempts.propagate(") || text.contains("Attempts.unwrap(") || text.contains("Attempts.<")) {
            Translated tryProblem = tryProblem(message, text, javaLines, javaLine);
            if (tryProblem != null) {
                return tryProblem;
            }
        }
        String returnType = enclosingReturnType(javaLines, javaLine);
        if (message.equals("missing return statement") && ("Void".equals(returnType) || "Unit".equals(returnType))) {
            return new Translated(ErrorCode.JAVAC, NO_RESULT_TYPE + "`-> " + returnType + "`");
        }
        if (message.startsWith("[NullAway] ")) {
            return nullAway(message, text, javaLines, javaLine, javaColumn, axlText);
        }
        if (message.startsWith("annotation @axl.lang.Throws is missing a default value")) {
            Matcher classes = THROWS_CLASSES.matcher(axlText);
            return new Translated(ErrorCode.JAVAC, "`@Throws` takes one array of classes: write `@Throws({ "
                    + (classes.find() && !classes.group(1).isBlank() ? classes.group(1).strip() : "IOException.class, SQLException.class")
                    + " })`");
        }
        Matcher handlerThrows = HANDLER_RUNTIME_EXCEPTION.matcher(message);
        Matcher untypedValue = UNTYPED_ATTEMPT_VALUE.matcher(text);
        if (handlerThrows.find() && untypedValue.find()) {
            String name = untypedValue.group(1);
            return new Translated(ErrorCode.JAVAC, "`attempt` in a `val` without a type can throw only a `RuntimeException`, and `"
                    + axlType(handlerThrows.group(1)) + "` is not one; write the type of `" + name + "`, as in `val " + name
                    + ": String = attempt ...`, or throw `IllegalStateException(e)`");
        }
        if (message.equals("constant string too long")) {
            // Java joins constant strings at compile time, so `+` does not get past the limit.
            return new Translated(ErrorCode.JAVAC, "this string is too long for Java, which allows 65535 bytes of UTF-8 "
                    + "in a string constant, also when joined with `+`; read long text from a file instead");
        }
        Matcher finalField = FINAL_FIELD.matcher(message);
        if (finalField.find()) {
            String name = finalField.group(1) != null ? finalField.group(1) : finalField.group(2);
            String dataClass = dataClassWith(javaLines, name);
            if (dataClass != null && text.contains("." + name + " ")) {
                return new Translated(ErrorCode.ASSIGN_TO_VAL, "a data class cannot change; create a new `" + dataClass
                        + "` with the new value of `" + name + "`");
            }
            return new Translated(ErrorCode.ASSIGN_TO_VAL, "cannot assign to the `val` property `" + name + "`; declare it with `var`");
        }
        if (message.startsWith("[ReturnValueIgnored] Return value of 'toList' must be used")) {
            return new Translated(ErrorCode.JAVAC, "the list this pipe builds is not used; end the pipe with `forEach`, "
                    + "or keep the list in a `val`");
        }
        Matcher mustUse = CHECK_RETURN_VALUE.matcher(message);
        if (mustUse.find()) {
            // Error Prone's advice is Java's, `var unused = ...` and an annotation on a method the caller does not own.
            return new Translated(ErrorCode.JAVAC, "the result of `" + mustUse.group(1) + "` must be used: its library marks it "
                    + "so, as for a method that gives a new value instead of changing the one it is called on; keep it in a "
                    + "`val` or pass it on");
        }
        Matcher ignoredResult = IGNORED_RESULT.matcher(message);
        if (ignoredResult.find()) {
            return new Translated(ErrorCode.JAVAC, "the result of `" + ignoredResult.group(1)
                    + "()` is not used; keep it in a `val` or remove the call");
        }
        if (message.startsWith("[")) {
            String plain = SUGGESTION.matcher(ERROR_PRONE_LINK.matcher(message).replaceAll("")).replaceAll("");
            String translated = ErrorProneMessages.translate(plain, text);
            return new Translated(ErrorCode.JAVAC, translated + listAsFormatValue(translated, text, javaLines, javaLine));
        }
        Matcher unknownVariable = UNKNOWN_VARIABLE.matcher(message);
        String narrowedCase = unknownVariable.find() ? caseOfThis(javaLines, javaLine) : null;
        if (narrowedCase != null) {
            String field = unknownVariable.group(1);
            return new Translated(ErrorCode.JAVAC, "`when (this)` does not narrow `this`, so `" + field + "` of `" + narrowedCase
                    + "` is unknown here; name the value to narrow it: `when (val e = this) { is " + narrowedCase + " -> e."
                    + field + " ... }`");
        }
        Matcher imported = IMPORTED_CLASS.matcher(text.strip());
        if (imported.find() && message.startsWith("cannot find symbol; symbol: class ")) {
            String name = imported.group(1);
            String owner = name.substring(0, Math.max(0, name.lastIndexOf('.')));
            String ownerSimple = owner.substring(owner.lastIndexOf('.') + 1);
            if (ownerSimple.isEmpty() || !Character.isUpperCase(ownerSimple.charAt(0))) {
                return new Translated(ErrorCode.JAVAC, "unknown type `" + name + "`; check the spelling");
            }
            // `import jobs.Job.Job`: a file whose only type has the file's name is that type, not a holder of it.
            if (name.endsWith("." + ownerSimple)) {
                return new Translated(ErrorCode.JAVAC, "`" + owner + "` is the type of the file " + ownerSimple
                        + ".axl and needs no import in its package; elsewhere write `import " + owner + "`");
            }
            return new Translated(ErrorCode.IMPORT_MEMBER, "`" + name + "` is not a type: for a function write `import fn "
                    + name + "`, for a value `import val " + name + "`");
        }
        Matcher staticImport = STATIC_IMPORT.matcher(text.strip());
        if (staticImport.find() && (message.equals("static import only from classes and interfaces")
                || message.startsWith("cannot find symbol; symbol: class "))) {
            return new Translated(ErrorCode.JAVAC, "unknown class `" + staticImport.group(1) + UNKNOWN_IMPORTED_CLASS);
        }
        Matcher duplicate = DUPLICATE_METHOD.matcher(message);
        if (duplicate.find()) {
            return new Translated(ErrorCode.DUPLICATE_NAME, "`" + duplicate.group(1)
                    + "` is already declared with the same parameter types");
        }
        Matcher duplicateConstructor = DUPLICATE_CONSTRUCTOR.matcher(message);
        if (duplicateConstructor.find()) {
            return new Translated(ErrorCode.DUPLICATE_NAME, "`" + duplicateConstructor.group(1)
                    + "` already has a constructor with the same parameter types");
        }
        Matcher clash = NAME_CLASH.matcher(message);
        if (clash.find()) {
            return new Translated(ErrorCode.DUPLICATE_NAME, "`" + clash.group(1) + "(" + argumentList(clash.group(2)) + ")` and `"
                    + clash.group(3) + "(" + argumentList(clash.group(4)) + ")` differ only in type arguments, which Java "
                    + "does not keep at run time; give one of them another name");
        }
        String blockValue = message.contains(MISSING_RETURN_VALUE) ? blockLambdaValue(text, javaLines, javaLine) : null;
        if (blockValue != null) {
            return new Translated(ErrorCode.JAVAC, blockValue);
        }
        Matcher unreported = UNREPORTED.matcher(message);
        Matcher useCatch = unreported.find() && !TYPED_HANDLER.matcher(axlText).find() ? typedUseCatch(javaLines, javaLine) : null;
        if (useCatch != null && !text.strip().startsWith("throw ")) {
            return new Translated(ErrorCode.JAVAC, notCaught(unreported.group(1), useCatch.group(2), useCatch.group(1)));
        }
        String lambda = unreported.find(0) && !text.strip().startsWith("throw ") && !text.strip().startsWith("try (")
                && Attempt.in(text) == null ? EnclosingLambda.interfaceAt(javaLines, javaLine, javaColumn) : null;
        if (lambda != null && !TYPED_HANDLER.matcher(axlText).find()) {
            String method = lambda.isEmpty() ? "the method of the interface that the lambda implements"
                    : "`" + EnclosingLambda.method(lambda, javaLines) + "`, which the lambda implements,";
            return new Translated(ErrorCode.JAVAC, CALL_THROWS + axlType(unreported.group(1)) + "`, but " + method
                    + " does not declare it; handle it in the lambda with `attempt ... else e -> ...`, such as "
                    + "`else e -> throw IllegalStateException(e)`");
        }
        return new Translated(ErrorCode.JAVAC, SUGGESTION.matcher(javacMessage(message, text, javaLines, javaColumn, axlText, javaLine)).replaceAll(""));
    }

    /**
     * `value()` of the code that `?:` becomes is the author's value, not a call they wrote, and its type
     * argument is the translator's, not a reason to give them.
     */
    private static String generatedValue(String message, String text) {
        if (!message.startsWith(GENERATED_VALUE)) {
            return message;
        }
        String subject = text.contains("Nulls.or(") ? "the fallback of `?:`" : "this value";
        return subject + " may be null" + message.substring(GENERATED_VALUE.length());
    }

    private static Translated nullAway(String message, String text, String[] javaLines, int javaLine, long javaColumn,
                                       String axlText) {
        Matcher dereference = DEREFERENCE.matcher(message);
        if (dereference.find()) {
            String value = dereference.group(1);
            if (GENERATED.matcher(value).find() && text.contains(value + ".isErr()")) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "the `Result` given to `try` may be null; "
                        + "check it for null first or give a default with `?:`");
            }
            if (GENERATED.matcher(value).find()) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "this value may be null: use `?.`, `?:` or a null check");
            }
            if (text.contains(value + ".stream()")) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`" + value + "` may be null, but `|>` needs a "
                        + "collection; check it for null first or give a default with `?:`");
            }
            String fieldRead = fieldRead(value, axlText);
            if (fieldRead != null) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`" + fieldRead + "` may be null: a null check narrows it, "
                        + "as in `if (" + fieldRead + " != null) { ... }`, or use `?.`, `?:` or `!!`");
            }
            if (!narrowable(value, javaLines)) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`" + axlValue(value) + "` may be null: copy it to a "
                        + "`val` and check that, or use `?.`, `?:` or `!!`");
            }
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "value `" + value
                    + "` may be null: use `?.`, `?:` or check `if (" + value + " != null)`");
        }
        Matcher nullableArgument = NULLABLE_ARGUMENT.matcher(message);
        if (nullableArgument.find()) {
            String value = nullableArgument.group(1);
            if (value.equals("null") && OK_NULL.matcher(text).find()) {
                String resultType = resultTypeOf(text, javaLines, javaLine);
                List<String> arguments = resultType == null ? List.of() : splitTopLevel(typeArgumentList(resultType));
                String written = arguments.size() != 2 ? "" : ": `Result<" + simpleNames(axlType(arguments.get(0))) + "?, "
                        + simpleNames(axlType(arguments.get(1))) + ">`";
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`Ok(null)` holds null, so the value type of the `Result` "
                        + "needs `?`" + written);
            }
            if (value.equals("null")) {
                String parameter = parameterGivenNull(text, javaLines);
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, parameter == null
                        ? "`null` is passed where null is not accepted; make the type nullable with `?`"
                        : "`null` is passed for `" + parameter + "`, which does not accept null; make its type nullable with `?`");
            }
            boolean name = IDENTIFIER.matcher(value).matches() && !GENERATED.matcher(value).find();
            // `a ?: b` and `a?.b()` are passed as the values of `Nulls.or` and `Nulls.map`.
            boolean elvis = value.contains("Nulls.or(");
            String subject = name ? "`" + value + "`" : elvis ? "the value of `?:`" : value.contains("Nulls.map(") ? "the value of `?.`"
                    : "the argument";
            if (text.contains("Nulls.stream(" + value + ")")) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, (name ? "`" + value + "`" : "the value") + " may be null, but "
                        + "`|>` needs a collection; check it for null first or give a default with `?:`");
            }
            String check = name ? "check `if (" + value + " != null)`" : "a null check";
            String open = name ? openTypeOf(value, javaLines, javaLine) : null;
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, elvis
                    ? subject + " may be null, since its fallback may be null, but the parameter does not accept null: use a "
                    + "fallback that is not null or a null check"
                    : subject + " may be null, but the parameter does not accept null: use `?:` or " + check
                    + (open == null ? "" : ", or `" + open + " : Object` on the declaration to rule null out"));
        }
        String plain = NULLAWAY_LINK.matcher(message.substring("[NullAway] ".length())).replaceAll("");
        Matcher selector = NULLABLE_SELECTOR.matcher(plain);
        if (selector.find()) {
            String subject = GENERATED_OR_SUBJECT.matcher(selector.group(1)).matches() ? "the subject of this `when`"
                    : "`" + selector.group(1) + "`";
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, subject + " may be null, but no branch takes null; "
                    + "add a `null ->` branch or check it for null first");
        }
        Matcher iterated = NULLABLE_ITERABLE.matcher(plain);
        if (iterated.find()) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`" + iterated.group(1) + "` may be null, but `for` "
                    + "needs something to go through; use `?:`, a null check or `!!`");
        }
        if (plain.startsWith("returning @Nullable expression from method with @NonNull return type")) {
            Attempt attempt = Attempt.in(text);
            if (attempt != null && (attempt.inValue(javaColumn) || attempt.inError(javaColumn))) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, attemptSideNullable(attempt, attempt.inError(javaColumn),
                        resultTypeOf(text, javaLines, javaLine)));
            }
            if (text.contains("Nulls.or(")) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "the fallback of `?:` may be null, but the value "
                        + "is not nullable; give a fallback that is not null or add `?` to the type");
            }
            if (text.contains("Nulls.nonNull(")) {
                return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`map` may produce null here, but the list it builds "
                        + "cannot hold nulls; filter them out first or give a default with `?:`");
            }
            Matcher returned = RETURNED_NAME.matcher(text);
            String value = returned.find() && !GENERATED.matcher(returned.group(1)).find() ? "`" + returned.group(1) + "`"
                    : "the returned value";
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, value + " may be null, but the result type has no `?`; "
                    + "add `?` to the result type or return a value that is not null");
        }
        Matcher typeVariable = METHOD_TYPE_VARIABLE.matcher(plain);
        if (typeVariable.find()) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, methodTypeVariable(typeVariable, axlText));
        }
        Matcher override = OVERRIDE_TYPE_ARGUMENTS.matcher(plain);
        if (override.find()) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, overrideTypeArguments(override));
        }
        if (plain.startsWith("assigning @Nullable expression to @NonNull field")) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, nullableToField(text, javaLines));
        }
        if (plain.startsWith("unboxing of a @Nullable value") || plain.startsWith("unboxing of a @Nullable expression")) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, unboxing(plain, text));
        }
        if (plain.startsWith("incompatible types: ") && text.contains(">unwrap(")) {
            return new Translated(ErrorCode.NULLABLE_DEREFERENCE, "`mapResult` may produce null values here, but the list "
                    + "it builds cannot hold nulls; add `?` to the element type or return values that are not null");
        }
        return new Translated(plain.startsWith("incompatible types: ") ? ErrorCode.NULLABLE_DEREFERENCE : ErrorCode.JAVAC,
                javacMessage(plain, text, javaLines, javaColumn));
    }

    /**
     * `fn items<T>(...)` implementing a Java `<T> List<T> items(Class<T>)` of a null-marked scope: its `T` does not take
     * null, and an Axolotl type variable without a bound does.
     */
    private static String methodTypeVariable(Matcher bound, String axlText) {
        String variable = bound.group(1);
        String overridden = bound.group(2);
        String method = overridden.substring(overridden.lastIndexOf('.') + 1);
        String problem = "`" + method + "` implements a method whose type variable " + variable + " does not take null: write ";
        Matcher header = Pattern.compile("\\bfn\\s+" + Pattern.quote(method) + "\\s*<((?:[^<>]|<[^<>]*>)*)>").matcher(axlText);
        if (!header.find()) {
            return problem + "`" + variable + " : Object`";
        }
        List<String> parameters = splitTopLevel(header.group(1));
        parameters.replaceAll(p -> p.equals(variable) ? variable + " : Object" : p);
        return problem + "`fn " + method + "<" + String.join(", ", parameters) + ">`";
    }

    /**
     * An override whose type arguments differ in `?` from those of a null-marked Java method; Java code
     * without nullness annotations takes either, see NullAwayReports.
     */
    private static String overrideTypeArguments(Matcher override) {
        boolean result = override.group(1) != null;
        String own = simpleNames(axlType(result ? override.group(1) : override.group(3)));
        String inherited = simpleNames(axlType(result ? override.group(2) : override.group(4)));
        String problem = (result ? "the result type `" : "the parameter type `") + own + "` does not match `" + inherited
                + "` of the method it overrides, whose type arguments say whether they may be null; write `" + inherited + "`";
        return own.chars().filter(c -> c == '?').count() > inherited.chars().filter(c -> c == '?').count()
                ? problem + ", or mark the type argument `@Nullable` in the Java code" : problem;
    }

    /** `n + 1` and `if (b)` with a nullable `n` or `b`, which Java unboxes. */
    private static String unboxing(String plain, String text) {
        Matcher unboxed = UNBOXED.matcher(plain);
        if (!unboxed.find() || GENERATED.matcher(unboxed.group(1)).find()) {
            return "a value that may be null is used as a number or boolean; give a default with `?:`";
        }
        String java = unboxed.group(1).replaceAll("^\\((.*)\\)$", "$1");
        String value = axlValue(java);
        if (Pattern.compile(Pattern.quote(java) + "\\s*[!=]=|[!=]=\\s*" + Pattern.quote(java)).matcher(text).find()) {
            return "`" + value + "` may be null, but `==` would compare it as a number; " + ErrorProneMessages.NULLABLE_EQUALITY
                    + ", as in `(" + value + " ?: 0)`";
        }
        Pattern condition = Pattern.compile("(?:\\b(?:if|while) \\(|!|&&|\\|\\|)\\s*" + Pattern.quote(java) + "\\s*(?:\\)|&&|\\|\\||$)");
        boolean flag = condition.matcher(text).find();
        return "`" + value + "` may be null, but it is used as a " + (flag ? "boolean" : "number") + "; give a default with "
                + "`?:`, as in `(" + value + (flag ? " ?: false)`" : " ?: 0)`");
    }

    /** A value as the author wrote it, which javac prints as the generated Java: `Int.class`, not `Integer.class`. */
    private static String axlValue(String java) {
        return java.replaceAll("\\bInteger\\.class\\b", "Int.class").replaceAll("\\bnew (?=[A-Z])", "");
    }

    /** `b.label = a`, with the property's name and declared type. */
    private static String nullableToField(String text, String[] javaLines) {
        Matcher assigned = FIELD_ASSIGNMENT.matcher(text);
        if (!assigned.find()) {
            return "the value may be null, but the property has no `?` in its type; add `?` to its type or give a default "
                    + "with `?:`";
        }
        String name = assigned.group(1);
        String value = IDENTIFIER.matcher(assigned.group(2)).matches() ? "`" + assigned.group(2) + "`" : "the value";
        Pattern declaration = Pattern.compile("^\\s+public (final )?([\\w.<>?, ]+) " + Pattern.quote(name) + "(?: =.*)?;$");
        Matcher found = Arrays.stream(javaLines).map(declaration::matcher).filter(Matcher::find).findFirst().orElse(null);
        String type = found == null ? "Type" : simpleNames(axlType(found.group(2)));
        String keyword = found != null && found.group(1) != null ? "val" : "var";
        String declared = "`" + name + "` is declared as `" + type + "`";
        String fix = "declare it `" + keyword + " " + name + ": " + type + "?`";
        return value.equals("`null`") ? declared + ", which does not allow null; " + fix
                : value + " may be null, but " + declared + "; " + fix + " or use `?:`";
    }

    /**
     * The type parameter without a bound, `T`, that the named value has or whose collection it goes through,
     * which stands for nullable types as well; null if the value is of another type or the declaration is not found.
     */
    private static String openTypeOf(String value, String[] javaLines, int javaLine) {
        int last = Math.min(javaLine, javaLines.length);
        int header = last - 1;
        while (header > 0 && !METHOD_DECLARATION.matcher(javaLines[header]).find()) {
            header--;
        }
        Set<String> open = new HashSet<>();
        for (int i = 0; i < last; i++) {
            boolean enclosing = i == header || CLASS_HEADER.matcher(javaLines[i]).find();
            Matcher parameter = OPEN_TYPE_PARAMETER.matcher(javaLines[i]);
            while (enclosing && parameter.find()) {
                open.add(parameter.group(1));
            }
        }
        if (open.isEmpty()) {
            return null;
        }
        Pattern declared = Pattern.compile("(?:[(,] ?|final )([A-Z]\\w*) " + Pattern.quote(value) + "\\b");
        Pattern iterated = Pattern.compile("\\bfor \\((?:final )?var " + Pattern.quote(value) + " : (\\w+)\\)");
        for (int i = last - 1; i >= Math.max(header, 0); i--) {
            Matcher direct = declared.matcher(javaLines[i]);
            if (direct.find()) {
                return open.contains(direct.group(1)) ? direct.group(1) : null;
            }
            Matcher loop = iterated.matcher(javaLines[i]);
            if (loop.find()) {
                int parametersStart = javaLines[header].indexOf('(');
                int parametersEnd = javaLines[header].lastIndexOf(')');
                if (parametersStart < 0 || parametersEnd < parametersStart) {
                    return null;
                }
                String parameters = javaLines[header].substring(parametersStart + 1, parametersEnd);
                String collection = splitTopLevel(parameters).stream().filter(p -> p.endsWith(" " + loop.group(1))).findFirst().orElse("");
                int from = collection.indexOf('<');
                int to = collection.lastIndexOf('>');
                return from < 0 || to < from ? null : splitTopLevel(collection.substring(from + 1, to)).stream()
                        .filter(open::contains).findFirst().orElse(null);
            }
        }
        return null;
    }

    /** A null check narrows locals, parameters and `val` properties, but not a call or a `var` property. */
    /**
     * `d.nick` as the .axl line writes it: the reads of data class fields that Java calls, `d.nick()`, written without
     * parentheses; null when the line writes the value otherwise.
     */
    private static String fieldRead(String value, String axlText) {
        if (!ACCESSOR_CHAIN.matcher(value).matches()) {
            return null;
        }
        String written = value.replace("()", "");
        return Pattern.compile("(?<![\\w.])" + Pattern.quote(written) + "(?![\\w(])").matcher(axlText).find() ? written : null;
    }

    private static boolean narrowable(String value, String[] javaLines) {
        if (value.contains("(")) {
            return false;
        }
        String name = value.substring(value.lastIndexOf('.') + 1);
        Pattern varField = Pattern.compile("^\\s+public (?!final )[\\w.<>?, @]+ " + Pattern.quote(name) + ";$");
        // A method reads a `var` property of its class by its bare name.
        return Arrays.stream(javaLines).noneMatch(l -> varField.matcher(l).find());
    }

    // The private types of an interface's file are in a class beside it, `final class Shape$Private {`.
    private static final Pattern PRIVATE_TYPES_CLASS = Pattern.compile("^(?:@.*? )?(?:final )?class (\\w+)"
            + Pattern.quote(Generator.PRIVATE_TYPES) + " \\{");

    /**
     * A private member used from the other side of an interface's file: the public types and functions are members of the
     * interface, which are all public, so the private types are kept in a class beside it, and Java lets only the
     * classes nested in one class use each other's private members. Null when the file has no such class, or the member
     * and the code that uses it are on the same side. Without a member the constructor of the owner is meant.
     */
    private static String privateAcrossInterface(String[] javaLines, int javaLine, String owner, String member) {
        int holder = -1;
        String file = null;
        for (int i = 0; i < javaLines.length && holder < 0; i++) {
            Matcher found = PRIVATE_TYPES_CLASS.matcher(javaLines[i]);
            if (found.find()) {
                holder = i;
                file = found.group(1);
            }
        }
        if (holder < 0 || javaLine < 1) {
            return null;
        }
        Pattern declaration = Pattern.compile("\\b(?:record|interface|class|enum)\\s+" + Pattern.quote(owner) + "\\b");
        int declared = -1;
        for (int i = 0; i < javaLines.length && declared < 0; i++) {
            declared = declaration.matcher(javaLines[i]).find() ? i : -1;
        }
        if (declared < 0 || (javaLine - 1 >= holder) == (declared >= holder)) {
            return null;
        }
        String what = member == null ? "the constructor of `" + owner + "` is private" : "`" + member + "` is private to `" + owner + "`";
        String remedy = member == null ? "write the constructor" : "write `" + member + "`";
        return what + ", but it is used from the other side of the interface `" + file + "`: its public types and functions are "
                + "members of the interface, its private types are kept beside it, and neither can use the private members of "
                + "the other; " + remedy + " without `private`, or use it from a type on the same side";
    }

    private static String javacMessage(String message, String text, String[] javaLines) {
        return javacMessage(message, text, javaLines, -1);
    }

    private static String javacMessage(String message, String text, String[] javaLines, long javaColumn) {
        return javacMessage(message, text, javaLines, javaColumn, "");
    }

    private static String javacMessage(String message, String text, String[] javaLines, long javaColumn, String axlText) {
        return javacMessage(message, text, javaLines, javaColumn, axlText, -1);
    }

    /**
     * Plain javac errors, in Axolotl's words and type names; javaColumn is where javac points in text, if
     * known, and axlText is the .axl line, if known.
     */
    private static String javacMessage(String message, String text, String[] javaLines, long javaColumn, String axlText,
                                       int javaLine) {
        Matcher lambdaReturn = LAMBDA_RETURN.matcher(message);
        if (lambdaReturn.find()) {
            return "the lambda returns `" + axlType(lambdaReturn.group(1)) + "`, but `" + axlType(lambdaReturn.group(2))
                    + "` is expected";
        }
        boolean voidResult = message.contains("lambda body is not compatible with a void functional interface")
                || message.contains("void cannot be converted to") || message.contains("lower bounds: void");
        if (voidResult && text.contains("Nulls.map(")) {
            return "a lambda whose body is a `?.` call returns that call's value, but nothing is expected here; "
                    + "write it with a null check: `{ -> if (x != null) { x.m() } }`";
        }
        // javac reports a value where nothing is expected twice, once as a missing return value.
        boolean missingReturnValue = message.equals("incompatible types: bad return type in lambda expression; missing return value");
        if (missingReturnValue && text.strip().equals("return;")) {
            return "this lambda must return a value; give `return` one";
        }
        if (missingReturnValue || message.startsWith("incompatible types: lambda body is not compatible with a void functional interface")) {
            return LAMBDA_VALUE;
        }
        Attempt attempt = Attempt.in(text);
        if (voidResult && attempt != null) {
            return ATTEMPT_STATEMENT + "write it on a line of its own: `attempt " + attemptedCall(attempt, axlText) + " else e -> ...`";
        }
        if (text.contains("Nulls.or(") && message.endsWith(" is not a functional interface)")) {
            return "the right side of `?:` returns nothing, so it cannot be the value when the left side is null";
        }
        // `xs |> map { n -> { -> f(n) } }`: Java types the inner lambda by the outer one's result, which is still unknown.
        if (message.endsWith("(argument mismatch; bad return type in lambda expression; java.lang.Object is not a functional interface)")) {
            return "a lambda gives a lambda here, and Java cannot tell which interface the inner one is for; make it in a "
                    + "function whose result type names the interface, such as `fn job(n: Int) -> Callable<Int> = { -> ... }`, "
                    + "and call that in the lambda";
        }
        String lambdaBody = NOT_FUNCTIONAL.matcher(message).find() ? returnsLambdaOnly(text, javaLines) : null;
        if (lambdaBody != null) {
            return "a function body in braces comes without `=`: `fn " + lambdaBody + "(...) -> Type { ... }`; after `=`, "
                    + "braces make a lambda";
        }
        if (message.equals("incompatible types: incompatible parameter types in lambda expression") && text.contains(".sorted(")) {
            return SORTED_ARITY;
        }
        if (message.equals("incompatible types: incompatible parameter types in lambda expression")) {
            return lambdaArity(text, javaLines);
        }
        Matcher equalityAndUpper = EQUALITY_AND_UPPER.matcher(message);
        if (equalityAndUpper.find() && equalityAndUpper.group(2).equals("java.lang.Throwable") && TYPED_HANDLER.matcher(axlText).find()) {
            return notException(equalityAndUpper.group(1));
        }
        if (equalityAndUpper.find(0)) {
            String expected = splitTopLevel(equalityAndUpper.group(2)).stream().filter(t -> !t.equals("java.lang.Object"))
                    .findFirst().orElse(equalityAndUpper.group(2));
            return mismatch(expected, equalityAndUpper.group(1), text, javaColumn, axlText);
        }
        Matcher bounds = BOUNDS.matcher(message);
        Matcher typedAttempt = TYPED_HANDLER.matcher(axlText);
        if (bounds.find() && attempt != null && typedAttempt.find() && !attempt.inError(javaColumn)) {
            // The call throws a checked exception besides the class it catches: the class bounds the thrown type.
            String caught = bounds.group(1);
            String other = splitTopLevel(bounds.group(2)).stream().filter(t -> !t.equals(caught)).findFirst().orElse(caught);
            return notCaught(other, typedAttempt);
        }
        if (bounds.find(0)) {
            String expected = splitTopLevel(bounds.group(1)).stream().filter(t -> !t.equals("java.lang.Object"))
                    .findFirst().orElse(bounds.group(1));
            String found = splitTopLevel(bounds.group(2)).getFirst();
            return mismatch(expected, found, text, javaColumn, axlText) + listForValues(expected, found, message);
        }
        if (message.startsWith("incompatible types: inferred type does not conform to upper bound(s)")) {
            Matcher inferred = INFERRED.matcher(message);
            if (inferred.find() && text.contains("Attempts.unwrap(")) {
                return tryOperand(splitTopLevel(inferred.group(2)).stream().filter(t -> !t.equals("java.lang.Object"))
                        .findFirst().orElse(inferred.group(2)), inferred.group(1), axlText);
            }
            return text.contains("Nulls.or(") ? "the two sides of `?:` have different types" : "the types in this expression do not fit together";
        }
        Matcher noInstance = NO_INSTANCE.matcher(message);
        if (noInstance.find()) {
            String expected = axlType(noInstance.group(3));
            if (noInstance.group(2).startsWith("axl.lang.Result") && text.contains("Attempts.attempt(")) {
                return "`attempt` gives a `Result`, but `" + expected + "` is expected" + ATTEMPT_VALUE;
            }
            List<String> variables = List.of(noInstance.group(1).split(","));
            List<String> foundArguments = splitTopLevel(typeArgumentList(noInstance.group(2)));
            List<String> expectedArguments = splitTopLevel(typeArgumentList(noInstance.group(3)));
            String base = noInstance.group(2).replaceFirst("<.*", "");
            if (foundArguments.isEmpty() || foundArguments.size() != expectedArguments.size()
                    || !base.equals(noInstance.group(3).replaceFirst("<.*", ""))) {
                return "type mismatch: expected `" + expected + "`, found `" + axlType(base) + "`";
            }
            // The type the code leaves open is the one expected; the other arguments are what tells them apart.
            List<String> shown = new ArrayList<>();
            for (int i = 0; i < foundArguments.size(); i++) {
                shown.add(variables.contains(foundArguments.get(i)) ? expectedArguments.get(i) : foundArguments.get(i));
            }
            String found = base + "<" + String.join(",", shown) + ">";
            return "type mismatch: expected `" + expected + "`, found `" + axlType(found) + "`" + resultError(noInstance.group(3), found);
        }
        Matcher lossy = LOSSY.matcher(message);
        if (lossy.find()) {
            return lossyConversion(lossy.group(1), lossy.group(2));
        }
        if (message.startsWith("incompatible types: try-with-resources not applicable to variable type")) {
            return "`use` needs a value with a `close()` method, an `AutoCloseable` such as a reader, a stream or a connection";
        }
        Matcher incompatible = INCOMPATIBLE.matcher(message);
        if (incompatible.find() && pointsAtTypeTest(text, javaColumn)) {
            // `is List` tests a `List<?>`.
            return "a value of type `" + axlType(incompatible.group(1)) + "` can never be `"
                    + axlType(incompatible.group(2).replaceFirst("<[?, ]+>$", "")) + "`; remove the `is` test";
        }
        if (incompatible.find(0) && incompatible.group(1).equals("void")) {
            return "this gives no value: the call returns nothing, but `" + axlType(incompatible.group(2)) + "` is expected";
        }
        Matcher handler = ATTEMPT_HANDLER.matcher(axlText);
        boolean inHandler = attempt != null ? javaColumn > attempt.comma() : handler.find() && pointsAtName(text, javaColumn, handler.group(1));
        if (incompatible.find(0) && incompatible.group(1).equals("java.lang.Exception") && inHandler) {
            String e = handler.find(0) ? handler.group(1) : "e";
            String expected = axlType(incompatible.group(2));
            String fix = expected.matches("\\w*(?:Exception|Error)") ? "catch only an `" + expected + "` with `else " + e + ": "
                    + expected + " ->`" : "wrap it in `IllegalStateException(" + e + ")`";
            // The statement forms are a `catch` in Java; `} else e ->` closes the block of a `use`.
            String keyword = attempt == null && USE_HANDLER.matcher(axlText).lookingAt() ? "use" : "attempt";
            return mismatch(incompatible.group(2), incompatible.group(1), text, javaColumn, axlText) + "; `" + e
                    + "` of `" + keyword + "` is any `Exception`; " + fix;
        }
        if (incompatible.find(0) && incompatible.group(2).equals("java.lang.Throwable") && TYPED_HANDLER.matcher(axlText).find()) {
            return notException(incompatible.group(1));
        }
        if (incompatible.find(0)) {
            return mismatch(incompatible.group(2), incompatible.group(1), text, javaColumn, axlText);
        }
        if (message.equals("incompatible types: missing return value")) {
            return "this function returns a value; give `return` one";
        }
        Matcher badReference = BAD_METHOD_REFERENCE.matcher(message);
        if (badReference.find()) {
            return "`" + axlType(badReference.group(2)) + "` has no method `" + badReference.group(1) + "` for this reference";
        }
        if (message.startsWith("method main in class") || message.matches("^method main in \\w+ .+ cannot be applied.*")) {
            return "`main` starts the program and cannot be called; move its code into a function and call that";
        }
        if (message.equals("not a statement")) {
            return "this expression does nothing on its own; use its value, for example in a `val`, or remove it";
        }
        if (message.matches("the switch (statement|expression) does not cover all possible input values")) {
            boolean sealed = Arrays.stream(javaLines).anyMatch(l -> l.contains("sealed interface "));
            return "this `when` does not cover every case; add an `else ->` branch"
                    + (sealed ? ", or a branch for each class of the sealed interface" : "");
        }
        if (message.equals("this case label is dominated by a preceding case label")) {
            return "this branch is never chosen: an earlier branch already matches everything it matches";
        }
        if (message.equals("switch has both an unconditional pattern and a default label")) {
            return "this `else` is never chosen: an earlier branch matches every value";
        }
        if (message.matches("duplicate case label")) {
            return "this value is already handled by an earlier branch of the `when`";
        }
        if (message.equals("missing return statement")) {
            return "the function does not return a value on every path; add a `return` at the end";
        }
        Matcher notApplicable = NOT_APPLICABLE.matcher(message);
        if (notApplicable.find()) {
            // The only constructor that takes that many values is private, as `class Parser private constructor(...)` makes it.
            if (message.startsWith("constructor ") && PRIVATE_REASON.matcher(message).find()) {
                String split = privateAcrossInterface(javaLines, javaLine, notApplicable.group(1), null);
                if (split != null) {
                    return split;
                }
                return "`" + notApplicable.group(1) + "(" + argumentList(notApplicable.group(2)) + ")` is private to `"
                        + notApplicable.group(1) + "`; only the code of `" + notApplicable.group(1) + "` can use it";
            }
            return "wrong arguments for `" + notApplicable.group(1) + "`: expected (" + expectedArguments(notApplicable.group(2),
                    message.contains("reason: varargs mismatch")) + "), got (" + argumentList(notApplicable.group(3)) + ")";
        }
        Matcher beforeConstructor = BEFORE_CONSTRUCTOR.matcher(message);
        if (beforeConstructor.find() && text.strip().startsWith("this(")) {
            return "`this(...)` runs before the object has its fields, so it cannot use `" + beforeConstructor.group(1)
                    + "`; pass the constructor's parameters or other values";
        }
        // Constructors that take as many values call each other by type, which the checker cannot follow.
        if (message.equals("recursive constructor invocation")) {
            return "this constructor leads back to itself through `this(...)`, so the class's parameters are never set; let "
                    + "one of the constructors it reaches pass its values to the class's parameters";
        }
        Matcher component = RECORD_COMPONENT.matcher(message);
        if (component.find()) {
            String name = component.group(1);
            return "read the field `" + name + "` of `" + simpleNames(component.group(2)) + "` with parentheses, `" + name
                    + "()`, or import `" + component.group(2) + "` so that the translator knows its fields";
        }
        Matcher privateAccess = PRIVATE_ACCESS.matcher(message);
        if (privateAccess.find()) {
            String name = privateAccess.group(1);
            String owner = simpleNames(axlType(privateAccess.group(3)));
            boolean constructor = privateAccess.group(2) != null && (owner.equals(name) || owner.endsWith("." + name));
            if (privateAccess.group(2) == null && isLibraryRecordField(privateAccess.group(3), name)) {
                return "read the field `" + name + "` of `" + owner + "` with parentheses: `" + name + "()`";
            }
            String split = privateAcrossInterface(javaLines, javaLine, owner.substring(owner.lastIndexOf('.') + 1),
                    constructor ? null : name);
            if (split != null) {
                return split;
            }
            return constructor ? "`" + owner + "` cannot be created here: its constructor is private"
                    : "`" + name + "` is private to `" + owner + "` and can only be used in that file";
        }
        Matcher noSuitable = NO_SUITABLE.matcher(message);
        if (noSuitable.find() && noSuitable.group(1).matches("println|print") && splitTopLevel(noSuitable.group(2)).size() > 1) {
            return "`" + noSuitable.group(1) + "` takes one value; join them with `+`, as in `println(a + \" \" + b)`";
        }
        // `|> sum` is `Nulls.sum(stream.reduce(Nulls::plus), 0)`, whose overloads take Integer, Long and Double elements.
        if (noSuitable.find(0) && noSuitable.group(1).equals("sum") && text.contains(".reduce(Nulls::plus), 0)")
                && noSuitable.group(2).contains("Optional<")) {
            String total = noSuitable.group(2);
            String elements = simpleNames(axlType(total.substring(total.indexOf("Optional<") + "Optional<".length(), total.lastIndexOf('>'))));
            return "`sum` adds `Int`, `Long` or `Double` elements, and these are `" + elements + "`; for others, reduce the "
                    + "stream, as in `xs.stream().reduce(BigDecimal.ZERO, { a, b -> a.add(b) })`";
        }
        // The source of a pipe whose type the translator does not know is passed to Nulls.stream.
        if (noSuitable.find(0) && noSuitable.group(1).equals("stream") && message.contains("axl.lang.Nulls.")
                && splitTopLevel(noSuitable.group(2)).size() == 1) {
            return pipeSubject(noSuitable.group(2), axlText);
        }
        // A bound of a counting `for` whose type the translator does not know is passed to Nulls.bound.
        if (noSuitable.find(0) && noSuitable.group(1).equals("bound") && message.contains("axl.lang.Nulls.")
                && splitTopLevel(noSuitable.group(2)).size() == 1) {
            String type = noSuitable.group(2);
            return COUNT_BOUND + axlType(type) + "`";
        }
        if (noSuitable.find(0)) {
            Set<String> hidden = new HashSet<>();
            Matcher privateCandidate = PRIVATE_CANDIDATE.matcher(message);
            while (privateCandidate.find()) {
                hidden.add(privateCandidate.group(2));
            }
            List<String> candidates = new ArrayList<>();
            Matcher candidate = CANDIDATE.matcher(message);
            while (candidate.find()) {
                String parameters = candidate.group(3);
                if (!hidden.contains(parameters) && !isPrivate(candidate.group(1), candidate.group(2), parameters)) {
                    candidates.add("(" + argumentList(parameters.isEmpty() ? "no arguments" : parameters) + ")");
                }
            }
            String got = noSuitable.group(2).isEmpty() ? "" : argumentList(noSuitable.group(2));
            if (hidden.contains(noSuitable.group(2))) {
                return "`" + noSuitable.group(1) + "(" + got + ")` is private to `" + noSuitable.group(1) + "`; outside the class it takes "
                        + String.join(", ", candidates);
            }
            String takes = candidates.size() > 4
                    ? String.join(", ", candidates.subList(0, 4)) + " and " + (candidates.size() - 4) + " more"
                    : String.join(", ", candidates);
            Matcher supplier = SUPPLIER_MISMATCH.matcher(message);
            String created = supplier.find() ? supplier.group(1) : null;
            String simple = created == null ? "" : created.replaceAll("<.*", "").replaceAll("^.*\\.", "");
            return "wrong arguments for `" + noSuitable.group(1) + "`: got (" + got + "); it takes " + takes
                    + (created == null || isInterface(created.replaceAll("<.*", ""), simple, javaLines) ? ""
                    : "; a `Supplier` is a lambda that creates the value: `{ -> " + axlType(created) + "() }`");
        }
        Matcher superMethod = SUPER_METHOD.matcher(message);
        if (superMethod.find() && text.contains("super." + superMethod.group(1) + "(")) {
            Matcher parent = superclass(javaLines, Arrays.asList(javaLines).lastIndexOf(text));
            String owner = parent == null ? "the Java class this class extends"
                    : "`" + simpleNames(axlType(parent.group(2))) + "`, the class `" + parent.group(1) + "` extends";
            return "`" + superMethod.group(1) + "` is not a method of " + owner + "; `super` calls only the methods of that "
                    + "class, not those of interfaces";
        }
        Matcher unknownStatic = UNKNOWN_STATIC.matcher(message);
        if (unknownStatic.find()) {
            return "`" + simpleNames(axlType(unknownStatic.group(2))) + "` has no function or value `" + unknownStatic.group(1) + "`";
        }
        Matcher unknown = UNKNOWN.matcher(message);
        if (unknown.find()) {
            String symbol = axlType(unknown.group(2));
            String location = unknown.group(3);
            // A name written alone in a method of a class of the file is looked for in that class first.
            String name = symbol.contains("(") ? symbol.substring(0, symbol.indexOf('(')) : symbol;
            boolean alone = !text.contains("." + name);
            boolean inThisFile = location.equals("class " + generatedClass(javaLines))
                    || location.equals("interface " + generatedClass(javaLines)) || location.equals("enum " + generatedClass(javaLines))
                    || alone && location.startsWith("class ") && nestedTypes(javaLines).contains(location.substring("class ".length()));
            if (symbol.equals("stream()") && text.contains(".stream().")) {
                int ofType = location.indexOf(" of type ");
                String type = ofType > 0 ? location.substring(ofType + " of type ".length()) : location.substring(location.indexOf(' ') + 1);
                return pipeSubject(type, axlText);
            }
            int ofType = location.indexOf(" of type ");
            String owner = ofType > 0 ? location.substring(ofType + " of type ".length()) : location.substring(location.indexOf(' ') + 1);
            if (!inThisFile && owner.endsWith("[]")) {
                String member = unknown.group(1).equals("method") ? "method `" + withoutLambdas(symbol) + "`"
                        : "field `" + symbol + "`";
                return arrayMember(owner.substring(0, owner.length() - 2), member, location, text);
            }
            String constants = unknown.group(1).equals("variable") ? enumConstants(javaLines, simpleNames(axlType(owner))) : null;
            if (!inThisFile && constants != null) {
                return "`" + simpleNames(axlType(owner)) + "` has no constant `" + symbol + "`; its constants are " + constants;
            }
            // `r.value` after `is Ok`: the narrowing took the record apart, so the whole `r` is still a Result.
            boolean resultMember = location.contains("axl.lang.Result") && (name.equals("value") || name.equals("error"));
            boolean resultField = unknown.group(1).equals("variable") && resultMember;
            Tested tested = inThisFile || resultField ? null : testedWithoutNarrowing(location, text, javaLines, axlText);
            if (tested != null) {
                return notNarrowed(tested);
            }
            if (unknown.group(1).equals("method") && resultMember && symbol.equals(name + "()")) {
                String filtered = filteredSide(location, name, axlText);
                return filtered != null ? filtered : resultSide(location, name, axlText, javaLines, javaLine);
            }
            if (unknown.group(1).equals("method") && location.contains("axl.lang.Result") && RESULT_CHAINS.contains(name)) {
                return memberOwner(location) + " has no method `" + withoutLambdas(symbol) + "`" + resultChain(name, axlText);
            }
            String property = unknown.group(1).equals("method") && symbol.equals(name + "()") && !inThisFile
                    ? propertyType(javaLines, simpleNames(axlType(owner)).replaceAll("<.*", ""), name) : null;
            if (property != null) {
                return memberOwner(location) + " has no method `" + symbol + "`" + propertyHint(location, name, simpleNames(axlType(owner)));
            }
            if (unknown.group(1).equals("method") && name.equals("copy") && !inThisFile) {
                return memberOwner(location) + " has no method `" + withoutLambdas(symbol) + "`"
                        + copyHint(location, simpleNames(axlType(owner)).replaceAll("<.*", ""), javaLines);
            }
            String parameterHint = unknown.group(1).equals("method") && !inThisFile
                    ? untypedParameterHint(location, text, name, symbol.equals(name + "()"), javaLines) : null;
            if (parameterHint != null) {
                return memberOwner(location) + " has no method `" + withoutLambdas(symbol) + "`" + parameterHint;
            }
            return switch (unknown.group(1)) {
                case "variable" -> inThisFile ? unknownName(symbol, text, javaLines)
                        : memberOwner(location) + " has no field `" + symbol + "`" + methodHint(location, symbol);
                case "method" -> inThisFile ? unknownFunction(symbol, name, javaLines)
                        : staticOwner(location, text) + " has no method `" + withoutLambdas(symbol) + "`"
                        + similarMethod(location, name, javaLines);
                default -> unknownType(symbol, text, javaLines);
            };
        }
        Matcher unknownAnnotation = UNKNOWN_ANNOTATION.matcher(message);
        if (unknownAnnotation.find()) {
            return unknownType(unknownAnnotation.group(1), text, javaLines);
        }
        Matcher notDereferenced = NOT_DEREFERENCED.matcher(message);
        if (notDereferenced.find() && text.contains(".stream().")) {
            return pipeSubject(notDereferenced.group(1), axlText);
        }
        if (notDereferenced.find(0)) {
            // A `Character` is a class in the docs, but its value has no methods to call.
            String description = notDereferenced.group(1).equals("char")
                    ? "a `Character` such as `'a'` has no members; its functions belong to the class, as in `Character.isDigit(c)`"
                    : "`" + axlType(notDereferenced.group(1)) + "` is a primitive value and has no members";
            return description + primitiveHint(notDereferenced.group(1), text, axlText);
        }
        Matcher badOperands = BAD_OPERANDS.matcher(message);
        if (badOperands.find()) {
            String left = axlType(badOperands.group(2));
            String right = axlType(badOperands.group(3));
            boolean result = left.startsWith("Result<") || right.startsWith("Result<");
            return "`" + badOperands.group(1) + "` cannot be applied to `" + left + "` and `" + right + "`"
                    + (result ? "; a `Result` holds the value or the error" + ATTEMPT_VALUE
                    : operatorMethod(badOperands.group(1), simpleNames(left), simpleNames(right), text, javaColumn));
        }
        if (message.equals("'void' type not allowed here")) {
            return "this function returns nothing, so its result cannot be used as a value";
        }
        Matcher lambdaInitializer = LAMBDA_INITIALIZER.matcher(message);
        if (lambdaInitializer.find()) {
            String kind = lambdaInitializer.group(2).equals("lambda expression") ? "lambda" : "method reference";
            return "write the type of `" + lambdaInitializer.group(1) + "`, since a " + kind + " takes its type from "
                    + "there: `val " + lambdaInitializer.group(1) + ": Type = ...`, with a functional interface such as "
                    + "`Supplier<R>` or `Function<T, R>`";
        }
        if (message.startsWith("unexpected type; required: reference; found: ")) {
            String javaType = message.substring("unexpected type; required: reference; found: ".length());
            Matcher argument = PRIMITIVE_ARGUMENT.matcher(text);
            if (argument.find() && argument.group(1).equals(javaType)) {
                return "a type argument cannot be `" + javaType + "`; write `" + axlType(javaType) + "`, as in `List<"
                        + axlType(javaType) + ">`";
            }
            return "a value of type `" + axlType(javaType) + "` can never be another type; remove the `is` test";
        }
        Matcher varInitializer = VAR_INITIALIZER.matcher(message);
        if (varInitializer.find()) {
            String name = varInitializer.group(1);
            return varInitializer.group(2).equals("void") ? "`" + name + "` cannot hold the result of a function that returns nothing"
                    : "`" + name + "` needs a type to hold `null`: `val " + name + ": Type? = null`";
        }
        Matcher assignment = ASSIGNMENT.matcher(text);
        if (message.equals("local variables referenced from a lambda expression must be final or effectively final")
                && assignment.find()) {
            return "a lambda cannot change `" + assignment.group(1) + "`; use a `for` loop, or compute the value with a "
                    + "pipe, such as `|> count`" + (inPipeStage(javaLines, javaLine) ? "" : "; a counter that other threads "
                    + "share is an `AtomicInteger` (or `AtomicLong`, `LongAdder`)");
        }
        if (message.equals("local variables referenced from a lambda expression must be final or effectively final")) {
            return "a lambda uses a `var` that changes; copy it to a `val` first";
        }
        Matcher unreportedClose = UNREPORTED_CLOSE.matcher(message);
        if (unreportedClose.find()) {
            String resource = resourceType(unreportedClose.group(2), text);
            // `use (open(path))` names no resource; the generated name starts with `$`.
            String of = resource.startsWith("$") ? "the resource" : "`" + resource + "`";
            return CLOSE_THROWS + of + " can throw `" + axlType(unreportedClose.group(1)) + "`; add `else e -> ...` to the `use`";
        }
        Matcher unreported = UNREPORTED.matcher(message);
        Matcher typedHandler = TYPED_HANDLER.matcher(axlText);
        if (unreported.find() && !text.strip().startsWith("throw ") && typedHandler.find()) {
            return notCaught(unreported.group(1), typedHandler);
        }
        if (unreported.find(0) && text.strip().startsWith("throw ")) {
            return "`" + axlType(unreported.group(1)) + "` is a checked exception and cannot be thrown here; throw a "
                    + "`RuntimeException`, such as `IllegalStateException`, or return an `Err`";
        }
        if (unreported.find(0) && text.strip().startsWith("try (")) {
            return RESOURCE_THROWS + axlType(unreported.group(1)) + "`; handle it after the block: "
                    + "`use (val r = ...) { ... } else e -> ...`";
        }
        if (unreported.find(0)) {
            String throwsIt = CALL_THROWS + axlType(unreported.group(1)) + "`";
            // Inside `attempt` the call is already wrapped; javac only gives up on it because the call returns nothing.
            if (Attempt.in(text) != null) {
                return throwsIt + "; `attempt` catches it only around a call that returns a value";
            }
            return throwsIt + NOT_PASSED_ON + (functionCanDeclare(javaLines, javaLine, javaColumn)
                    ? ", or annotate the function with `@Throws(" + axlType(unreported.group(1)) + ".class)` to declare it" : "");
        }
        Matcher thrownTypes = INCOMPATIBLE_THROWN.matcher(message);
        if (thrownTypes.find()) {
            String thrown = Stream.of(thrownTypes.group(1).split(",")).map(t -> "`" + axlType(t.strip()) + "`")
                    .collect(Collectors.joining(" and "));
            return "the function referred to here can throw " + thrown + ", which the interface expected here does not "
                    + "declare; call it in a lambda that handles it with `attempt ... else e -> ...`";
        }
        if (message.equals("static methods cannot be annotated with @Override")) {
            return "`@Override` goes on a method of a class that overrides one, such as `toString`; a function of a file overrides nothing";
        }
        if (message.equals("method does not override or implement a method from a supertype")) {
            return OVERRIDES_NOTHING;
        }
        if (message.equals("unreachable statement")) {
            return "this statement is never run: the code before it always returns, throws or loops forever; remove it";
        }
        Matcher noPackage = NO_PACKAGE.matcher(message);
        if (noPackage.find()) {
            return noPackage.group(1).startsWith("kotlin") ? "Axolotl uses Java's library, not Kotlin's; import Java's "
                    + "classes, such as `java.util.List`" : "unknown package `" + noPackage.group(1) + "`; check the spelling, or "
                    + "add the library that has it: a dependency of the build, or `-cp` on the command line";
        }
        Matcher importedTwice = IMPORTED_TWICE.matcher(message);
        if (importedTwice.find()) {
            String type = importedTwice.group(1);
            return "`" + type.substring(type.lastIndexOf('.') + 1) + "` is already imported from `"
                    + type.substring(0, type.lastIndexOf('.')) + "`; use the other one by its full name instead";
        }
        Matcher arity = TYPE_ARITY.matcher(message);
        if (arity.find()) {
            return typeArity(Integer.parseInt(arity.group(1)), text);
        }
        Matcher outOfBounds = OUT_OF_BOUNDS.matcher(message);
        if (outOfBounds.find()) {
            return outOfBounds(simpleNames(axlType(outOfBounds.group(1))), outOfBounds.group(2), text, javaLines);
        }
        if (message.equals("illegal forward reference")) {
            return "a top-level value is used before it is declared; move its declaration up";
        }
        String structural = structuralMessage(message, text, javaLines);
        return structural != null ? structural : message;
    }

    /** `else e: String ->`: the class after the name must be one of exceptions. */
    private static String notException(String type) {
        return "`" + axlType(type) + "` is not an exception; write the class of the exceptions to catch, such as `IOException`";
    }

    /** A checked exception that the class of `else e: IOException ->` does not take, and that a function cannot pass on. */
    private static String notCaught(String exception, Matcher handler) {
        return notCaught(exception, handler.group(1), handler.group(2));
    }

    private static String notCaught(String exception, String name, String caught) {
        return "this call can throw `" + axlType(exception) + "`, which `else " + name + ": " + axlType(caught)
                + " ->` does not catch and Axolotl functions cannot pass on; catch every exception with `else " + name + " ->`";
    }

    /**
     * The `catch (IOException e)` of the `use` whose block holds a Java line, when it catches one class: the block
     * is in the `try (...)` above at a smaller indentation, and the `catch` closes it at that indentation.
     */
    private static Matcher typedUseCatch(String[] javaLines, int javaLine) {
        int indent = javaLine >= 1 && javaLine <= javaLines.length ? indentation(javaLines[javaLine - 1]) : 0;
        for (int i = javaLine - 2; i >= 0; i--) {
            String line = javaLines[i];
            int own = indentation(line);
            if (line.isBlank() || own >= indent) {
                continue;
            }
            indent = own;
            if (METHOD_DECLARATION.matcher(line).find() || line.endsWith("-> {")) {
                return null;
            }
            if (!line.strip().startsWith("try (")) {
                continue;
            }
            for (int j = javaLine; j < javaLines.length; j++) {
                if (indentation(javaLines[j]) == own && !javaLines[j].isBlank()) {
                    Matcher typed = TYPED_CATCH.matcher(javaLines[j]);
                    return typed.find() ? typed : null;
                }
            }
            return null;
        }
        return null;
    }

    private static int indentation(String line) {
        return line.length() - line.stripLeading().length();
    }

    /**
     * The call of an `attempt` as the .axl line writes it: the Java text would show `new`. A line with several
     * takes the one that calls the same method; without the line, a placeholder stands for the call.
     */
    private static String attemptedCall(Attempt attempt, String axlText) {
        String method = attempt.value().replaceFirst("\\(.*$", "").replaceFirst("^.*\\.", "");
        String first = null;
        Matcher keyword = ATTEMPT.matcher(axlText);
        while (keyword.find()) {
            String call = callAfterAttempt(axlText, keyword.end());
            if (call != null && call.replaceFirst("\\(.*$", "").endsWith(method)) {
                return call;
            }
            first = first == null ? call : first;
        }
        return first != null ? first : "<the call>";
    }

    /** The text from the index to the `else` of the same `attempt`, outside of parentheses, or null. */
    private static String callAfterAttempt(String axlText, int start) {
        int depth = 0;
        for (int i = start; i < axlText.length(); i++) {
            char c = axlText.charAt(i);
            Matcher literal = c == '"' ? STRING_LITERAL.matcher(axlText).region(i, axlText.length()) : null;
            if (literal != null && literal.lookingAt()) {
                i = literal.end() - 1;
            } else if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                depth--;
            } else if (depth == 0 && axlText.startsWith("else", i) && i > start && Character.isWhitespace(axlText.charAt(i - 1))
                    && (i + 4 == axlText.length() || !Character.isJavaIdentifierPart(axlText.charAt(i + 4)))) {
                String call = axlText.substring(start, i).strip();
                return call.isEmpty() ? null : call;
            }
        }
        return null;
    }

    /**
     * The type of the resource `br` of a `use`, as the header `try (var br = new BufferedReader(...))` shows
     * it: the declared type, the created class, or the name itself when the value comes from a call.
     */
    /** The header of the class around a line that extends a Java class, with the class's name and the superclass; or null. */
    private static Matcher superclass(String[] javaLines, int javaLine) {
        for (int i = Math.min(javaLine, javaLines.length - 1); i >= 0; i--) {
            Matcher header = EXTENDING_CLASS.matcher(javaLines[i]);
            if (header.find()) {
                return header;
            }
            if (CLASS_DECLARATION.matcher(javaLines[i]).find()) {
                return null;
            }
        }
        return null;
    }

    private static String resourceType(String name, String text) {
        Matcher resource = Pattern.compile("[(;]\\s*(?:final )?([\\w.]+(?:<.*?>)?) " + Pattern.quote(name) + " = (new )?([\\w.]+)")
                .matcher(text);
        if (!resource.find()) {
            return name;
        }
        if (!resource.group(1).equals("var")) {
            return simpleNames(axlType(resource.group(1)));
        }
        return resource.group(2) != null ? simpleNames(resource.group(3)) : name;
    }

    /** `f` of `fn f() -> Int = { ... }`, a function whose whole body is a lambda without parameters, or null. */
    private static String returnsLambdaOnly(String text, String[] javaLines) {
        int line = Arrays.asList(javaLines).lastIndexOf(text);
        Matcher function = METHOD_DECLARATION.matcher(line > 0 ? javaLines[line - 1] : "");
        return text.strip().equals("return () -> {") && function.find() ? function.group(1) : null;
    }

    /** `Map<String>`: the first type on the line with another number of type arguments than required. */
    private static String typeArity(int required, String text) {
        Matcher generic = GENERIC_TYPE.matcher(text);
        while (generic.find()) {
            if (splitTopLevel(angleArguments(text, generic.end())).size() != required) {
                String type = simpleNames(generic.group(1));
                return "`" + type + "` takes " + required + " type argument" + (required == 1 ? "" : "s") + ", as in `"
                        + type + "<" + RawTypes.example(required) + ">`";
            }
        }
        return "this type takes " + required + " type argument" + (required == 1 ? "" : "s");
    }

    /**
     * `Sorted<Object>` for `class Sorted<T : Comparable<T>>`: the first generic type of the line with the type
     * argument, and the bound of its type parameter as the class of the file or a library declares it. For a
     * class of another file the message ends in {@link #WITHIN_BOUND}, and the build completes it.
     */
    private static String outOfBounds(String argument, String variable, String text, String[] javaLines) {
        Matcher generic = GENERIC_TYPE.matcher(text);
        while (generic.find()) {
            List<String> arguments = splitTopLevel(angleArguments(text, generic.end()));
            if (arguments.stream().noneMatch(a -> simpleNames(axlType(a)).equals(argument))) {
                continue;
            }
            String owner = simpleNames(generic.group(1));
            String parameters = typeParameters(generic.group(1), javaLines);
            String bound = parameters == null ? null : boundOf(parameters, variable);
            return bound != null ? typeArgumentBound(argument, variable, owner, bound)
                    : "`" + argument + "` does not fit the bound of `" + variable + "` of `" + owner + "`" + WITHIN_BOUND;
        }
        return "`" + argument + "` does not fit the bound of the type parameter `" + variable + "`" + WITHIN_BOUND;
    }

    /** The type parameters of a type of the file or of a library class, as Java declares them, or null. */
    private static String typeParameters(String type, String[] javaLines) {
        String simple = type.substring(type.lastIndexOf('.') + 1);
        Pattern declaration = Pattern.compile("\\b(?:class|interface|record|enum) " + Pattern.quote(simple) + "<");
        for (String line : javaLines) {
            Matcher declared = declaration.matcher(line);
            if (declared.find()) {
                return angleArguments(line, declared.end());
            }
        }
        Pattern imported = Pattern.compile("^import ([\\w.]+\\." + Pattern.quote(simple) + ");$");
        List<String> candidates = new ArrayList<>(List.of("java.lang." + simple, "java.util." + simple));
        Arrays.stream(javaLines).map(l -> imported.matcher(l.strip())).filter(Matcher::find).forEach(m -> candidates.addFirst(m.group(1)));
        if (type.contains(".")) {
            candidates.addFirst(type);
        }
        for (String name : candidates) {
            try {
                return Arrays.stream(Class.forName(name, false, Messages.class.getClassLoader()).getTypeParameters())
                        .map(p -> p.getName() + Arrays.stream(p.getBounds()).map(java.lang.reflect.Type::getTypeName)
                                .filter(b -> !b.equals("java.lang.Object")).map(b -> " extends " + b).collect(Collectors.joining(" &")))
                        .collect(Collectors.joining(", "));
            } catch (ClassNotFoundException | LinkageError e) {
                // Try the next package.
            }
        }
        return null;
    }

    /** `Comparable<T>` of `T extends Comparable<T>, U` for `T`, or null when the parameter has no bound. */
    static String boundOf(String parameters, String variable) {
        for (String parameter : splitTopLevel(parameters)) {
            if (parameter.startsWith(variable + " extends ")) {
                return parameter.substring((variable + " extends ").length());
            }
        }
        return null;
    }

    /** The message about a type argument outside the bound of a type parameter, with the bound as Axolotl writes it. */
    static String typeArgumentBound(String argument, String variable, String owner, String bound) {
        String written = simpleNames(axlType(bound));
        String erased = written.replaceFirst("<.*", "").replaceFirst(" &.*", "");
        String advice = switch (erased) {
            case "Comparable" -> "use a type that is `Comparable`, such as `String` or `Int`";
            case "Number" -> "use a type that is a `Number`, such as `Int` or `Double`";
            case "Enum" -> "use an enum";
            default -> "use a type that is `" + erased + "`";
        };
        return "`" + argument + "` does not fit `" + variable + " : " + written + "` of `" + owner + "`; " + advice;
    }

    /** The message of {@link #outOfBounds} for a type of another file, completed with the bound found there. */
    static String outOfBoundsOf(String message, Function<String, String> typeParameters) {
        Matcher unknownBound = Pattern.compile("^`(\\S+)` does not fit the bound of `(\\w+)` of `(\\w+)`" + Pattern.quote(WITHIN_BOUND) + "$")
                .matcher(message);
        String parameters = unknownBound.find() ? typeParameters.apply(unknownBound.group(3)) : null;
        String bound = parameters == null ? null : boundOf(parameters, unknownBound.group(2));
        return bound == null ? message : typeArgumentBound(unknownBound.group(1), unknownBound.group(2), unknownBound.group(3), bound);
    }

    /** `A, B<C>` of the `<A, B<C>>` that starts after the index; the rest of the text when it is not closed. */
    static String angleArguments(String text, int start) {
        int depth = 1;
        for (int i = start; i < text.length(); i++) {
            depth += text.charAt(i) == '<' ? 1 : text.charAt(i) == '>' ? -1 : 0;
            if (depth == 0) {
                return text.substring(start, i);
            }
        }
        return text.substring(start);
    }

    /** Errors about what a class, enum or function is: static members, abstract types, missing methods. */
    private static String structuralMessage(String message, String text, String[] javaLines) {
        Matcher selfReference = SELF_REFERENCE.matcher(message);
        if (selfReference.find()) {
            return selfReference(selfReference.group(1));
        }
        Matcher uninitialized = UNINITIALIZED.matcher(message);
        if (uninitialized.find()) {
            return "`" + uninitialized.group(1) + "` is used before it has a value";
        }
        if (message.equals("incompatible types: unexpected return value")) {
            String function = enclosingVoidFunction(javaLines, text);
            String outer = function == null ? functionAroundLambda(javaLines, text) : null;
            if (outer != null) {
                return LAMBDA_RETURN_VALUE + "`" + outer + "`, and this lambda gives no value; compute the result with a "
                        + "pipe, such as `|> anyMatch { ... }`, or use a `for` loop";
            }
            if (function == null) {
                return "nothing is expected here, so `return` cannot give a value";
            }
            // A `main` with a result type is not the start of the program, so the exit code is not its result.
            return "`" + function + "` has no result type, so it cannot return a value; "
                    + (function.equals("main") ? "to end the program with an exit code, call `System.exit(code)`"
                    : "add one after `->`, as in `fn " + function + "(...) -> Int`");
        }
        Matcher nonStatic = NON_STATIC.matcher(message);
        if (nonStatic.find()) {
            return nonStatic(nonStatic.group(1), nonStatic.group(2), text);
        }
        Matcher staticTypeVariable = STATIC_TYPE_VARIABLE.matcher(message);
        if (staticTypeVariable.find()) {
            String name = staticTypeVariable.group(1);
            return "`" + name + "` is a type parameter of the type of this file, which a function of the file cannot use; "
                    + "give the function its own: `fn name<" + name + ">(...)`";
        }
        Matcher forEach = FOR_EACH.matcher(message);
        if (forEach.find()) {
            String type = axlType(forEach.group(1));
            return "`for` needs a list or another collection, found `" + type + "`"
                    + (type.equals("String") ? "; for the characters of a string, use `s.toCharArray()`" : "");
        }
        Matcher unary = UNARY.matcher(message);
        if (unary.find()) {
            String operand = axlType(unary.group(1));
            // `val stopped = attempt ... else e -> false` keeps the `Result`, which `!` cannot negate.
            return "`" + unary.group(2) + "` cannot be applied to `" + operand + "`"
                    + (operand.startsWith("Result<") ? ", which holds the value or the error" + ATTEMPT_VALUE : "");
        }
        Matcher newType = NEW_TYPE.matcher(text);
        if (message.equals("enum classes may not be instantiated") && newType.find()) {
            String name = simpleNames(newType.group(1));
            return "`" + name + "` is an enum and cannot be created; use one of its constants, such as `" + name + "."
                    + firstConstant(javaLines, name) + "`";
        }
        Matcher resultClash = RESULT_CLASH.matcher(message);
        if (resultClash.find()) {
            String className = simpleNames(resultClash.group(3));
            String boxed = genericInterfaceMethod(javaLines, className, resultClash.group(1),
                    splitTopLevel(resultClash.group(2)), resultClash.group(4), true);
            if (boxed != null) {
                return boxed;
            }
            String clash = "`fn " + resultClash.group(1) + "()` of `" + className + "` returns `"
                    + axlType(resultClash.group(5)) + "`, but `" + simpleNames(axlType(resultClash.group(4))) + "` requires `";
            Matcher boxedResult = BOXED_NUMBER.matcher(resultClash.group(6));
            if (boxedResult.matches()) {
                String name = boxedResult.group(1);
                return clash + "java.lang." + name + "`, written `" + name + "?`, since `" + name + "` is Java's `"
                        + name.toLowerCase(Locale.ROOT) + "`";
            }
            return clash + simpleNames(resultClash.group(6)) + "`" + boxHint(resultClash.group(6));
        }
        Matcher missingMethod = MISSING_METHOD.matcher(message);
        if (missingMethod.find()) {
            String type = simpleNames(missingMethod.group(1));
            String method = missingMethod.group(2);
            String boxed = genericInterfaceMethod(javaLines, type, method, splitTopLevel(missingMethod.group(3)),
                    missingMethod.group(4), false);
            if (boxed != null) {
                return boxed;
            }
            // The Java parameter types name the overload: `append(char)` of `Appendable` is not `append(CharSequence)`.
            String parameters = splitTopLevel(missingMethod.group(3)).stream().map(Messages::parameterType).collect(Collectors.joining(", "));
            String required = "`" + type + "` must give `fn " + method + "(" + parameters + ")`, which `"
                    + simpleNames(axlType(missingMethod.group(4))) + "` requires" + charHint(missingMethod.group(3))
                    + boxHint(missingMethod.group(3));
            String property = parameters.isEmpty() ? propertyType(javaLines, type, method) : null;
            return property == null ? required : required + "; a property gives a value only to an interface of the same "
                    + "package, so add `fn " + method + "() -> " + property + " = " + method + "`";
        }
        Matcher abstractType = ABSTRACT.matcher(message);
        if (abstractType.find()) {
            return abstractType(abstractType.group(1), text, javaLines);
        }
        if (message.equals("interface expected here")) {
            return "this supertype is a class, not an interface; to extend a Java class, call its constructor: `: Thread()`. "
                    + "A class written in Axolotl cannot be extended: compose it, or give both an interface";
        }
        Matcher finalParent = FINAL_PARENT.matcher(message);
        if (finalParent.find()) {
            return "`" + simpleNames(axlType(finalParent.group(1))) + "` is written in Axolotl and cannot be extended; "
                    + "keep one in a property and give both an interface";
        }
        return null;
    }

    /** A parameter type as Axolotl writes it: Java's class `Float` is `Float?`, as its `float` is `Float`. */
    private static String parameterType(String javaType) {
        Matcher box = BOXED_PARAMETER.matcher(javaType);
        return box.matches() ? axlType(box.group(1)) + "?" : axlType(javaType);
    }

    /** A Java method that takes a `char`, which Axolotl writes `Character`: it has no `Char`. */
    private static String charHint(String javaTypes) {
        return splitTopLevel(javaTypes).contains("char") ? "; Java's `char` is written `Character`" : "";
    }

    /** A Java method that takes or gives `java.lang.Float`, which Axolotl writes `Float?`: a plain `Float` is Java's `float`. */
    private static String boxHint(String javaTypes) {
        Matcher boxed = BOXED_NUMBER.matcher(javaTypes);
        if (!boxed.find()) {
            return "";
        }
        String name = boxed.group(1);
        return "; Java's class `" + name + "` is written `" + name + "?`, since `" + name + "` is Java's `"
                + name.toLowerCase(Locale.ROOT) + "`";
    }

    /**
     * `fn get() -> Int` in a class that implements `Supplier<Int>`: the generated `int get()` does not
     * implement `Integer get()`, since a type argument always stands for the class. The message names
     * the method as written and as it must be written, or is null when the method is not the case.
     * resultOnly: javac reported the result type, so the parameters agree.
     */
    private static String genericInterfaceMethod(String[] javaLines, String className, String method, List<String> required,
                                                 String interfaceName, boolean resultOnly) {
        String interfaceSimple = interfaceName.substring(interfaceName.lastIndexOf('.') + 1);
        Pattern start = Pattern.compile("^(\\s*)(?:public |private |static |final |sealed |non-sealed )*class " + Pattern.quote(className) + "\\b.*$");
        String end = null;
        String implemented = null;
        Matcher declaration = null;
        for (String line : javaLines) {
            Matcher header = start.matcher(line);
            if (end == null && header.find()) {
                end = header.group(1) + "}";
                Matcher implementsClause = IMPLEMENTS.matcher(line);
                implemented = implementsClause.find() ? splitTopLevel(implementsClause.group(1)).stream()
                        .filter(i -> i.replaceAll("<.*", "").endsWith(interfaceSimple) && i.contains("<")).findFirst().orElse(null) : null;
            } else if (end != null && line.equals(end)) {
                break;
            } else if (end != null) {
                Matcher found = CLASS_METHOD.matcher(line);
                if (found.find() && found.group(2).equals(method) && splitTopLevel(found.group(3)).size() == required.size()) {
                    declaration = found;
                    break;
                }
            }
        }
        if (declaration == null || implemented == null) {
            return null;
        }
        List<String> parameters = splitTopLevel(declaration.group(3));
        List<String> written = new ArrayList<>();
        List<String> fixed = new ArrayList<>();
        boolean changed = false;
        for (int i = 0; i < parameters.size(); i++) {
            String type = parameters.get(i).substring(0, parameters.get(i).lastIndexOf(' '));
            String parameterName = parameters.get(i).substring(parameters.get(i).lastIndexOf(' ') + 1);
            boolean boxed = type.equals("int") && !resultOnly && simpleNames(required.get(i)).equals("Integer");
            changed |= boxed;
            written.add(parameterName + ": " + axlType(type));
            fixed.add(parameterName + ": " + (boxed ? "Integer" : axlType(type)));
        }
        String result = declaration.group(1);
        Boolean genericResult = returnsTypeVariable(interfaceName, method, parameters.size());
        boolean boxResult = result.equals("int") && (resultOnly || Boolean.TRUE.equals(genericResult) || genericResult == null && !changed);
        if (!changed && !boxResult) {
            return null;
        }
        String signature = "fn " + method + "(" + String.join(", ", written) + ")" + (result.equals("void") ? "" : " -> " + axlType(result));
        String fixedSignature = "fn " + method + "(" + String.join(", ", fixed) + ")"
                + (result.equals("void") ? "" : " -> " + (boxResult ? "Integer" : axlType(result)));
        return "`" + signature + "` of `" + className + "` does not implement `" + axlType(implemented) + "`: " + GENERIC_INTERFACE
                + ", so write `" + fixedSignature + "`";
    }

    /** Whether the method of a JDK interface returns one of its type variables; null when the interface is not a JDK one. */
    private static Boolean returnsTypeVariable(String interfaceName, String method, int parameterCount) {
        try {
            return Arrays.stream(Class.forName(interfaceName, false, Messages.class.getClassLoader()).getMethods())
                    .filter(m -> m.getName().equals(method) && m.getParameterCount() == parameterCount)
                    .anyMatch(m -> m.getGenericReturnType() instanceof TypeVariable);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** `List<String>()`: an interface or abstract class cannot be created, a class that implements it can. */
    private static String abstractType(String javaName, String text, String[] javaLines) {
        String name = simpleNames(axlType(javaName));
        String simple = name.substring(name.lastIndexOf('.') + 1);
        // Other types may be created on the line before this one, as in `Job("q", Callable<Int>({ -> 1 }))`.
        Matcher created = NEW_TYPE.matcher(text);
        boolean found = false;
        while (!found && created.find()) {
            found = created.group(1).substring(created.group(1).lastIndexOf('.') + 1).equals(simple);
        }
        String typeArguments = found && created.group(2) != null ? axlType(created.group(2)) : "";
        Matcher lambda = LAMBDA_ARGUMENT.matcher(found ? text.substring(created.end()) : "");
        if (lambda.find() && isInterface(javaName, simple, javaLines)) {
            // `Runnable({ -> ... })`: the lambda is the implementation, which only a value of the type takes.
            Matcher value = VALUE_NAME.matcher(text);
            boolean initializer = value.find() && value.end() == created.start() + "new ".length();
            String parameters = lambda.group(1) != null ? lambda.group(1).strip() : lambda.group(2);
            return "`" + name + "` is an interface and cannot be created; pass the lambda where a `" + name + typeArguments
                    + "` is expected" + (simple.equals("Runnable") ? ", such as `Thread({ -> ... })`" : "") + ", or keep it in a value: `val "
                    + (initializer ? value.group(1) : "v") + ": " + name + typeArguments + " = { " + (parameters.isEmpty() ? "" : parameters + " ")
                    + "-> ... }`";
        }
        String implementation = switch (simple) {
            case "List", "Collection", "Iterable" -> "ArrayList";
            case "Map" -> "HashMap";
            case "Set" -> "HashSet";
            case "Queue", "Deque" -> "ArrayDeque";
            default -> null;
        };
        String suggestion = implementation == null ? "create a class that implements it"
                : "create a class that implements it, such as `" + implementation + typeArguments + "()`";
        return isInterface(javaName, simple, javaLines) ? "`" + name + "` is an interface and cannot be created; " + suggestion
                : "`" + name + "` is abstract and cannot be created; use a class that extends it";
    }

    private static boolean isInterface(String javaName, String simple, String[] javaLines) {
        if (Arrays.stream(javaLines).anyMatch(l -> l.matches(".*\\binterface " + Pattern.quote(simple) + "\\b.*"))) {
            return true;
        }
        try {
            return Class.forName(javaName, false, Messages.class.getClassLoader()).isInterface();
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static String selfReference(String name) {
        return "`" + name + "` is used in its own value; a line that ends with an operator goes on to the next line";
    }

    /** `String.length()` and `Box.v`: a member of each object, used on the class. */
    private static String nonStatic(String kind, String name, String text) {
        if (name.equals("this")) {
            return "`this` can only be used inside a class";
        }
        String member = kind.equals("method") ? name + "()" : name;
        Matcher receiver = RECEIVER.matcher(text);
        while (receiver.find()) {
            if (receiver.group(2).equals(name)) {
                String type = receiver.group(1);
                String value = Character.toLowerCase(type.charAt(0)) + type.substring(1);
                return "`" + member + "` belongs to each `" + type + "`, not to the class; use it on a value, such as `"
                        + value + "." + member + "`";
            }
        }
        return "`" + member + "` belongs to each object of its class; use it on a value";
    }

    /** The function a `return` is in, unless a lambda is in between. */
    private static String enclosingVoidFunction(String[] javaLines, String text) {
        for (int i = javaLines.length - 1; i >= 0; i--) {
            if (!javaLines[i].equals(text)) {
                continue;
            }
            for (int j = i - 1; j >= 0; j--) {
                if (javaLines[j].contains("-> {")) {
                    return null;
                }
                Matcher method = VOID_METHOD.matcher(javaLines[j]);
                if (method.find()) {
                    return method.group(1) != null ? method.group(1) : method.group(2);
                }
            }
        }
        return null;
    }

    /**
     * `x`, `b.v` or `b.v()` when an `is` test of it comes before this line in the same function: the translator
     * narrows only a `val` local or parameter, and leaves other tests without a binding. A member missing on
     * a class or interface is looked for after a call tested with `is`; axlText names the call as written.
     */
    private static Tested testedWithoutNarrowing(String location, String text, String[] javaLines, String axlText) {
        String variable = variableName(location);
        if (variable == null && !location.startsWith("class ") && !location.startsWith("interface ")) {
            return null;
        }
        String subject = variable != null ? "(?:\\w+\\.)*" + Pattern.quote(variable) : CALL_CHAIN;
        // An `if` condition, the left side of `&&`, or the subject of a `when`.
        // `r instanceof Err<?, ?>` for a test of a generic type.
        Pattern test = Pattern.compile("(?<![\\w.$])(" + subject + ") instanceof ([\\w.]+(?:<[\\w.<>?, ]*>)?)(?:\\)| &&)"
                + "|\\bswitch \\((" + subject + ")\\) \\{");
        int line = Arrays.asList(javaLines).lastIndexOf(text);
        for (int j = line; j >= 0 && !METHOD_DECLARATION.matcher(javaLines[j]).find(); j--) {
            Matcher found = test.matcher(javaLines[j]);
            while (found.find()) {
                String tested = found.group(1) != null ? found.group(1) : found.group(3);
                if (!Pattern.compile("(?<![\\w.$])" + Pattern.quote(tested + ".")).matcher(text).find()) {
                    continue;
                }
                boolean inWhen = found.group(3) != null;
                if (GENERATED_BINDING.matcher(tested).matches()) {
                    // The binding of a record pattern holds a component, `first.value()` of `first is Some`.
                    String written = inWhen ? null : testedInLine(axlText, found.group(2));
                    return new Tested(written != null ? written : componentCall(tested, javaLines), inWhen, true);
                }
                if (variable == null) {
                    String written = inWhen ? null : testedInLine(axlText, found.group(2));
                    return new Tested(written != null ? written : hideGenerated(tested).replace("new ", ""), inWhen, true);
                }
                if (tested.equals(variable) && narrowable(variable, javaLines, line)) {
                    // The test narrowed it where it could; the member is missing on its own type, as in `problem.message`
                    // after a `when (problem)`.
                    return null;
                }
                return new Tested(tested, inWhen, false);
            }
        }
        return null;
    }

    /** A parameter of the method or a `val` local before the line, which the translator narrows with `is`. */
    private static boolean narrowable(String variable, String[] javaLines, int line) {
        Pattern local = Pattern.compile("\\bfinal [\\w.<>?, @\\[\\]]+ " + Pattern.quote(variable) + " = ");
        Pattern parameter = Pattern.compile("[\\w>\\]] " + Pattern.quote(variable) + "[,)]");
        for (int j = line; j >= 0; j--) {
            if (local.matcher(javaLines[j]).find()) {
                return true;
            }
            if (METHOD_DECLARATION.matcher(javaLines[j]).find()) {
                return parameter.matcher(javaLines[j]).find();
            }
        }
        return false;
    }

    /** A value tested with `is`: whether as the subject of a `when`, and whether it is a call, null when unknown. */
    private record Tested(String value, boolean subject, boolean call) {}

    private static String notNarrowed(Tested tested) {
        String value = tested.value();
        if (tested.call() && value == null) {
            return "the value tested with `is` here is a call, so `is` does not narrow it; copy it to a `val` first and test that";
        }
        if (tested.call()) {
            String name = calledName(value);
            String problem = "`" + value + "` is a call, so `is` does not narrow it; ";
            return tested.subject() ? problem + "name the subject: `when (val " + name + " = " + value + ")`"
                    : problem + "copy it to a `val` first: `val " + name + " = " + value + "`, and test `" + name + "`";
        }
        String name = value.substring(value.lastIndexOf('.') + 1);
        if (!value.contains(".")) {
            return "`" + value + "` is a `var`, so `is` does not narrow it; copy it to a `val` first, or declare it with "
                    + "`val` if it does not change";
        }
        String problem = "`" + value + "` is a property, so `is` does not narrow it; ";
        return tested.subject() ? problem + "name the subject: `when (val " + name + " = " + value + ")`"
                : problem + "copy it to a local `val` first: `val " + name + " = " + value + "`";
    }

    /**
     * `first.value()` of `first.value() is Punct` in the .axl line, or null: the call or chain of calls tested
     * for the type, as written.
     */
    private static String testedInLine(String axlText, String type) {
        String simple = type.replaceFirst("<.*", "").replaceFirst("^.*\\.", "");
        Matcher test = Pattern.compile("\\s+is\\s+" + Pattern.quote(simple) + "\\b").matcher(axlText);
        while (test.find()) {
            String tested = expressionBefore(axlText, test.start());
            if (tested.contains("(")) {
                return tested;
            }
        }
        return null;
    }

    /**
     * `first.value()` for the binding `first$1` of the record pattern `first instanceof Some(var first$1)`:
     * the component at the binding's position, called on what was tested. Null when the pattern is not found.
     */
    private static String componentCall(String binding, String[] javaLines) {
        Pattern pattern = Pattern.compile("([\\w$.]+) instanceof ([\\w.]+)(?:<[^()]*>)?\\(([^()]*\\bvar " + Pattern.quote(binding) + "\\b[^()]*)\\)");
        for (String line : javaLines) {
            Matcher found = pattern.matcher(line);
            if (!found.find()) {
                continue;
            }
            List<String> bindings = splitTopLevel(found.group(3));
            int index = bindings.indexOf("var " + binding);
            Matcher record = Arrays.stream(javaLines)
                    .map(l -> Pattern.compile("\\brecord " + Pattern.quote(simpleNames(found.group(2))) + "(?:<[^()]*>)?\\(([^()]*)\\)").matcher(l))
                    .filter(Matcher::find).findFirst().orElse(null);
            List<String> components = record == null ? List.of() : splitTopLevel(record.group(1));
            if (index < 0 || index >= components.size()) {
                return null;
            }
            String component = components.get(index);
            return hideGenerated(found.group(1)) + "." + component.substring(component.lastIndexOf(' ') + 1) + "()";
        }
        return null;
    }

    /** `value` for `first.value()`, the name a copy of the call's result would take; `t` for a call with arguments. */
    private static String calledName(String call) {
        String method = call.replaceFirst("\\(.*$", "");
        method = method.substring(method.lastIndexOf('.') + 1);
        return call.endsWith("()") && IDENTIFIER.matcher(method).matches() ? method : "t";
    }

    /** `r` of `variable r of type ...`, the way javac names the location of a member; null for a class or an expression. */
    private static String variableName(String location) {
        int ofType = location.indexOf(" of type ");
        return location.startsWith("variable ") && ofType > 0 ? location.substring("variable ".length(), ofType) : null;
    }

    /**
     * `r.value()` on a `Result` that no `is Ok` test has narrowed: javac sees only the sealed interface. `try` is offered
     * only in a function that returns a `Result`, which it returns the error from; elsewhere `orElseThrow()` gives the value
     * or throws the error, and in a test `assertTrue(r is Ok)` is replaced by `assertInstanceOf(Ok.class, r)`.
     */
    private static String resultSide(String location, String side, String axlText, String[] javaLines, int javaLine) {
        String returnType = enclosingReturnType(javaLines, javaLine);
        String receiver = variableName(location);
        boolean value = side.equals("value");
        boolean tries = returnType != null && returnType.startsWith("Result<");
        String problem = memberOwner(location) + " may be an `" + (value ? "Err" : "Ok") + "`, so it has no `" + side + "()` yet; ";
        String other = value ? "Err" : "Ok";
        if (receiver != null && Pattern.compile("\\b" + Pattern.quote(receiver) + " is " + other + "\\s*\\|\\|").matcher(axlText).find()) {
            // Only a negative test narrows the right of `||`, although `is Err` being false leaves only `Ok`.
            return problem + "`" + receiver + " is " + other + "` does not narrow it on the right of `||`; write `" + receiver + " !is "
                    + (value ? "Ok" : "Err") + " || ...`, which does";
        }
        if (receiver == null) {
            return problem + "test it with `is " + (value ? "Ok" : "Err") + "` first"
                    + (value ? tries ? ", or write `try` before it" : ", or call `orElseThrow()` on it" : "");
        }
        String test = "test it first: `if (" + receiver + " is " + (value ? "Ok" : "Err") + ") { ... " + receiver + "." + side + "() }`";
        if (!value) {
            return problem + test;
        }
        if (tries) {
            return problem + test + ", or write `try " + receiver + "`";
        }
        Pattern assertion = Pattern.compile("\\bassertTrue\\(\\s*" + Pattern.quote(receiver) + " instanceof (?:axl\\.lang\\.)?Ok\\b");
        // Only JUnit's `assertTrue` is known to have `assertInstanceOf` beside it.
        boolean junit = Stream.of(javaLines).anyMatch(l -> l.startsWith("import static org.junit.jupiter.api.Assertions.assert")
                || l.equals("import org.junit.jupiter.api.Assertions;"));
        boolean asserted = false;
        for (int j = Math.min(javaLine, javaLines.length) - 1; j >= 0 && !asserted && !METHOD.matcher(javaLines[j].strip()).find(); j--) {
            asserted = junit && assertion.matcher(javaLines[j]).find();
        }
        return problem + (asserted ? "`assertTrue(" + receiver + " is Ok)` does not narrow it; replace it with "
                + "`assertInstanceOf(Ok.class, " + receiver + ")` and read the value with `" + receiver + ".orElseThrow()`, or " + test
                : test + ", or read the value with `" + receiver + ".orElseThrow()`");
    }

    /**
     * `Comparator.comparing({ p -> p.city() })`: Java cannot tell the type of a lambda parameter from every
     * call, and takes `Object`. The hint names the type of the file that has the method, or null when the
     * value is not such a parameter. withoutArguments: the method is called without arguments.
     */
    private static String untypedParameterHint(String location, String text, String method, boolean withoutArguments,
                                               String[] javaLines) {
        String parameter = variableName(location);
        if (parameter == null || !location.endsWith(" of type java.lang.Object")) {
            return null;
        }
        String quoted = Pattern.quote(parameter);
        boolean untyped = Pattern.compile("(?<![\\w$])" + quoted + " ->|\\((?:\\w+, )*" + quoted + "(?:, \\w+)*\\) ->").matcher(text).find();
        if (!untyped) {
            return null;
        }
        String type = typeWithMethod(javaLines, method);
        String written = type == null ? "Type" : type;
        String name = parameter.equals("it") ? String.valueOf(Character.toLowerCase(written.charAt(0))) : parameter;
        String reference = type != null && withoutArguments ? ", or use a method reference: `" + type + "::" + method + "`" : "";
        return parameter.equals("it")
                ? "; the type of `it` is not known here, so name the parameter with its type: `{ " + name + ": " + written + " -> ... }`"
                + reference
                : "; the type of the lambda parameter `" + parameter + "` is not known here, so write it: `{ " + parameter + ": "
                + written + " -> ... }`" + reference;
    }

    /** The data class or class of the file that has a method or field of this name, or null. */
    private static String typeWithMethod(String[] javaLines, String method) {
        Pattern component = Pattern.compile("(?:^|,)[^,]* " + Pattern.quote(method) + "$");
        Pattern declared = Pattern.compile("^\\s+public [\\w.<>?, \\[\\]]+ " + Pattern.quote(method) + "\\(");
        String type = null;
        for (String line : javaLines) {
            Matcher record = RECORD.matcher(line);
            if (record.find()) {
                String components = record.group(2).substring(1, record.group(2).indexOf(')'));
                if (splitTopLevel(components).stream().anyMatch(c -> component.matcher(c).find())) {
                    return record.group(1);
                }
            }
            Matcher nested = NESTED_TYPE.matcher(line);
            if (line.startsWith("    ") && !line.startsWith("     ") && nested.find()) {
                type = line.endsWith("{}") ? null : nested.group(1);
            } else if (line.equals("    }")) {
                type = null;
            } else if (type != null && declared.matcher(line).find()) {
                return type;
            }
        }
        return null;
    }

    /**
     * `parse(s).andThen({ n -> positive(n) })`: the steps of a `Result` are chained with `flatMap`, or with `try` in a
     * function that returns one. The example takes the value and the next step from the .axl line when it has them.
     */
    private static String resultChain(String method, String axlText) {
        String hint = "; a `Result` chains the next step with `flatMap`";
        Matcher call = Pattern.compile("\\." + Pattern.quote(method) + "\\(\\{\\s*(\\w+)\\s*->\\s*(.+?)\\s*}\\)").matcher(axlText);
        String receiver = call.find() ? expressionBefore(axlText, call.start()) : "";
        return receiver.isEmpty() ? hint + ", as in `r.flatMap({ v -> next(v) })`"
                : hint + ": `" + receiver + ".flatMap({ " + call.group(1) + " -> " + call.group(2) + " })`";
    }

    /**
     * `c |> filter { it is Ok } |> map { it.value() }`: the filter narrows the elements when the type of `c` is
     * known, which a local without a written type may not tell. Null when the .axl line has no such filter.
     */
    private static String filteredSide(String location, String side, String axlText) {
        String test = side.equals("value") ? "Ok" : "Err";
        Matcher filter = Pattern.compile("\\b(\\w+)\\s*\\|>\\s*filter\\s*\\{\\s*it\\s+is\\s+" + test + "\\s*}").matcher(axlText);
        if (!"it".equals(variableName(location)) || !filter.find()) {
            return null;
        }
        String type = axlType(location.substring(location.indexOf(" of type ") + " of type ".length()));
        String local = filter.group(1);
        return memberOwner(location) + " may be an `" + (test.equals("Ok") ? "Err" : "Ok") + "`, so it has no `" + side
                + "()` yet; `filter { it is " + test + " }` narrows the elements only when the type of `" + local
                + "` is known: write it, `val " + local + ": List<" + simpleNames(type) + "> = ...`";
    }

    /** `c.by()` on `class Inc(val by: Int)`: a property of a class is read without parentheses. */
    private static String propertyHint(String location, String property, String owner) {
        String receiver = variableName(location);
        return "; `" + property + "` is a property of the class `" + owner + "`: read it without parentheses, "
                + (receiver == null ? "`" + property + "`" : "`" + receiver + "." + property + "`");
    }

    /**
     * `s.split(",").size()`: Axolotl has no arrays of its own, but Java methods return them. element is the
     * Java type of the elements; text is the Java line, where an element read with `get` is looked for.
     */
    private static String arrayMember(String element, String member, String location, String text) {
        boolean primitive = PRIMITIVE_ARRAY.matcher(element + "[]").matches();
        // `char` and `byte` keep Java's names, as in `CharArray` and `ByteArray`; `Character` would be the boxed class.
        String shown = element.equals("char") || element.equals("byte") ? element : axlType(element);
        int ofType = location.indexOf(" of type ");
        String name = location.startsWith("variable ") && ofType > 0 ? location.substring("variable ".length(), ofType) : null;
        String array = name == null ? "this is a Java array" : "`" + name + "` is a Java array";
        String found = array + " of `" + shown + "`, which has no " + member + "; ";
        String buffer = BUFFERS.get(element);
        if (buffer != null && member.startsWith("method `get(")) {
            Matcher read = Pattern.compile("\\b" + Pattern.quote(name == null ? "" : name) + "\\.get\\(([^()]*)\\)").matcher(text);
            String index = name != null && read.find() ? read.group(1).strip() : "i";
            return found + "read an element with `" + buffer + ".wrap(" + (name == null ? "..." : name) + ").get(" + index
                    + ")`, with `import java.nio." + buffer + "`, or read its `length`";
        }
        String list = "turn it into a list with `List.of(" + (name == null ? "..." : name) + ")`";
        return found + (primitive ? "read its `length`" : list + ", or read its `length`");
    }

    /** `name` of `P(null)`: the parameter that the call `null` is passed to declares. */
    private static String parameterGivenNull(String text, String[] javaLines) {
        Matcher call = CALL_WITH_NULL.matcher(text);
        if (!call.find()) {
            return null;
        }
        String callee = call.group(1).substring(call.group(1).lastIndexOf('.') + 1);
        int index = splitTopLevel(call.group(2)).indexOf("null");
        Pattern declaration = Pattern.compile("\\b(?:record )?" + Pattern.quote(callee) + "\\(([^()]*)\\)(?: implements [^{]*)? \\{");
        for (String line : javaLines) {
            Matcher declared = declaration.matcher(line);
            if (declared.find()) {
                List<String> parameters = splitTopLevel(declared.group(1));
                return index >= 0 && index < parameters.size()
                        ? parameters.get(index).substring(parameters.get(index).lastIndexOf(' ') + 1) : null;
            }
        }
        return null;
    }

    /** `val c: Comparator<String> = { a.compareTo(b) }`: the parameters the interface gives the lambda. */
    private static String lambdaArity(String text, String[] javaLines) {
        Matcher typed = TYPED_LAMBDA.matcher(text);
        int wanted = typed.find() ? abstractMethodParameters(typed.group(1), javaLines) : -1;
        if (wanted < 0) {
            return "the lambda has the wrong number of parameters; for one parameter write `{ x -> ... }` or use `it`";
        }
        String type = "`" + typed.group(1) + "`";
        if (wanted == 0) {
            return type + " takes no parameters, so " + (typed.group(2).equals("it") ? "`it` is not available here"
                    : "the lambda cannot have any") + "; write `{ -> ... }`";
        }
        if (wanted == 1) {
            return type + " takes 1 parameter; name it, as in `{ x -> ... }`, or use `it`";
        }
        String names = String.join(", ", List.of("a", "b", "c", "d", "e").subList(0, Math.min(wanted, 5)));
        return type + " takes " + wanted + LAMBDA_PARAMETERS + names + " -> ... }`";
    }

    /** The parameter count of the single abstract method of a JDK interface, or -1. */
    private static int abstractMethodParameters(String simpleName, String[] javaLines) {
        Pattern imported = Pattern.compile("^import ([\\w.]+\\." + Pattern.quote(simpleName) + ");$");
        List<String> candidates = new ArrayList<>(List.of("java.lang." + simpleName, "java.util.function." + simpleName));
        Arrays.stream(javaLines).map(l -> imported.matcher(l.strip())).filter(Matcher::find).forEach(m -> candidates.addFirst(m.group(1)));
        for (String name : candidates) {
            try {
                List<Method> methods = Arrays.stream(Class.forName(name, false, Messages.class.getClassLoader()).getMethods())
                        .filter(m -> Modifier.isAbstract(m.getModifiers()) && !isObjectMethod(m)).toList();
                return methods.size() == 1 ? methods.getFirst().getParameterCount() : -1;
            } catch (ClassNotFoundException | LinkageError e) {
                // Try the next package.
            }
        }
        return -1;
    }

    /** `Comparator` declares `equals` again, which a lambda does not implement. */
    private static boolean isObjectMethod(Method method) {
        try {
            Object.class.getMethod(method.getName(), method.getParameterTypes());
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** The function that a lambda with this `return` is in, or null when the `return` is not in a lambda. */
    private static String functionAroundLambda(String[] javaLines, String text) {
        // javac may place the error at the lambda itself.
        boolean inLambda = false;
        for (int j = Arrays.asList(javaLines).lastIndexOf(text); j >= 0; j--) {
            inLambda |= javaLines[j].contains("-> {");
            Matcher method = METHOD_DECLARATION.matcher(javaLines[j]);
            if (method.find()) {
                return inLambda ? method.group(1) : null;
            }
        }
        return null;
    }

    /**
     * `{ s -> val t = s.trim(); t.length() }`, opened at the end of the Java line javaLine (1-based): a lambda
     * of several statements gives no value without `return`. Null when the line opens no such lambda.
     */
    private static String blockLambdaValue(String text, String[] javaLines, int javaLine) {
        if (!text.stripTrailing().endsWith("-> {")) {
            return null;
        }
        // `{ i -> progress?.step(i) }` for a method `step` without a result is written as the statement it stands for.
        Matcher safeCall = javaLine + 1 < javaLines.length ? SAFE_CALL_TEMPORARY.matcher(javaLines[javaLine].strip()) : null;
        if (safeCall != null && safeCall.matches() && javaLines[javaLine + 1].strip().equals("if (" + safeCall.group(1) + " != null) {")) {
            int depth = 0;
            int i = javaLine + 1;
            do {
                for (char c : STRING_LITERAL.matcher(javaLines[i]).replaceAll("\"\"").toCharArray()) {
                    depth += c == '{' ? 1 : c == '}' ? -1 : 0;
                }
                i++;
            } while (depth > 0 && i < javaLines.length);
            if (i < javaLines.length && javaLines[i].strip().startsWith("}")) {
                return "a lambda whose body is a `?.` call of a method without a result gives no value, but a value is "
                        + "expected here; add `return` and a value after the call";
            }
        }
        // `{ n -> when (n) { 1 -> f(1) else -> f(2) } }`: a `when` whose branches are calls is the lambda's statement.
        int first = javaLine;
        while (first < javaLines.length && SUBJECT_TEMPORARY.matcher(javaLines[first].strip()).matches()) {
            first++;
        }
        if (first < javaLines.length && javaLines[first].strip().startsWith("switch (")) {
            int depth = 0;
            int i = first;
            do {
                for (char c : STRING_LITERAL.matcher(javaLines[i]).replaceAll("\"\"").toCharArray()) {
                    depth += c == '{' ? 1 : c == '}' ? -1 : 0;
                }
                i++;
            } while (depth > 0 && i < javaLines.length);
            if (i < javaLines.length && javaLines[i].strip().startsWith("}")) {
                return "a lambda whose only statement is a `when` with a call in each branch runs it as a statement, which "
                        + "gives no value; to give the value of the calls, write `return when ...`";
            }
        }
        String last = null;
        int depth = 1;
        for (int i = javaLine; i < javaLines.length && depth > 0; i++) {
            String line = javaLines[i].strip();
            int before = depth;
            for (char c : STRING_LITERAL.matcher(line).replaceAll("\"\"").toCharArray()) {
                depth += c == '{' ? 1 : c == '}' ? -1 : 0;
            }
            boolean starts = i == javaLine || javaLines[i - 1].strip().matches(".*[;{}]$");
            if (depth > 0) {
                last = before == 1 && depth == 1 && starts && line.endsWith(";") ? line.substring(0, line.length() - 1) : null;
            }
        }
        boolean shown = last != null && !last.matches("^(?:return|throw|final|var|System\\.out)\\b.*")
                && !ASSIGNMENT.matcher(last).find() && !GENERATED.matcher(last).find();
        return LAMBDA_BLOCK_VALUE + (shown ? ": write `return " + last.replaceAll("\\bnew ", "") + "`"
                : "; end it with `return` and the value");
    }

    /** The data class of the file that has a field of this name, or null. */
    private static String dataClassWith(String[] javaLines, String field) {
        Pattern component = Pattern.compile("[(,][^,()]* " + Pattern.quote(field) + "[,)]");
        for (String line : javaLines) {
            Matcher record = RECORD.matcher(line);
            if (record.find() && component.matcher(record.group(2)).find()) {
                return record.group(1);
            }
        }
        return null;
    }

    /** The Axolotl type of a property of a class of the file, or null when the class has no such property. */
    private static String propertyType(String[] javaLines, String className, String property) {
        Pattern start = Pattern.compile("^(\\s*)(?:public |private |static |final )*class " + Pattern.quote(className) + "\\b");
        Pattern field = Pattern.compile("^\\s+(?:public |private )?(?:final )?([\\w.<>?, @]+) " + Pattern.quote(property) + ";$");
        String end = null;
        for (String line : javaLines) {
            Matcher declaration = start.matcher(line);
            Matcher found = field.matcher(line);
            if (end == null && declaration.find()) {
                end = declaration.group(1) + "}";
            } else if (end != null && line.equals(end)) {
                return null;
            } else if (end != null && found.find()) {
                return simpleNames(axlType(found.group(1)));
            }
        }
        return null;
    }

    /** The constants of an enum of the file, as `RED`, `GREEN`, or null. */
    private static String enumConstants(String[] javaLines, String enumName) {
        Pattern declaration = Pattern.compile("\\benum " + Pattern.quote(enumName) + " \\{\\s*(\\w+(?:\\s*,\\s*\\w+)*)");
        return Arrays.stream(javaLines).map(declaration::matcher).filter(Matcher::find).findFirst()
                .map(m -> Arrays.stream(m.group(1).split("\\s*,\\s*")).map(c -> "`" + c + "`").collect(Collectors.joining(", ")))
                .orElse(null);
    }

    private static String firstConstant(String[] javaLines, String enumName) {
        Pattern declaration = Pattern.compile("\\benum " + Pattern.quote(enumName) + " \\{\\s*(\\w+)");
        for (String line : javaLines) {
            Matcher matcher = declaration.matcher(line);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return "NAME";
    }

    /** Java gives a mix of types, as from `if (c) 1 else "a"`, as an intersection such as `Object&Serializable&...`. */
    private static String mismatch(String expected, String found) {
        if (isIntersection(found)) {
            return "type mismatch: expected `" + axlType(expected) + "`, found values of different types; give every "
                    + "branch of the `if` or `?:`, or every element, the same type";
        }
        String object = objectArgument(expected, found);
        return "type mismatch: expected `" + axlType(expected) + "`, found `" + axlType(found) + "`"
                + (object.isEmpty() ? resultError(expected, found) : object);
    }

    /** `Result` is invariant, as Java's generic types are, so `Result<T, Overflow>` is no `Result<T, MoneyError>`. */
    private static String resultError(String expected, String found) {
        String result = "axl.lang.Result<";
        List<String> wanted = splitTopLevel(typeArgumentList(expected));
        List<String> given = splitTopLevel(typeArgumentList(found));
        if (!expected.startsWith(result) || !found.startsWith(result) || wanted.size() != 2 || given.size() != 2
                || wanted.get(1).equals(given.get(1))) {
            return "";
        }
        String error = axlType(wanted.get(1));
        return "; a `Result` takes no other error type in place of `" + error + "`, not even a subtype: declare the type where "
                + "the `Result` is made, as in `val r: Result<T, " + error + "> = attempt ...`";
    }

    /**
     * `RestResponse.ResponseBuilder.created(uri).entity(view).build()` is a `RestResponse<Object>`: Java takes `Object`
     * for the type variable of a generic method that nothing in the call gives, where Java code writes `.<View>created`.
     */
    private static String objectArgument(String expected, String found) {
        String wanted = axlType(expected);
        String given = axlType(found);
        int open = wanted.indexOf('<');
        if (open < 0 || !given.startsWith(wanted.substring(0, open + 1))) {
            return "";
        }
        List<String> wantedArguments = splitTopLevel(typeArgumentList(wanted));
        List<String> givenArguments = splitTopLevel(typeArgumentList(given));
        boolean object = wantedArguments.size() == givenArguments.size() && IntStream.range(0, givenArguments.size())
                .anyMatch(i -> givenArguments.get(i).equals("Object") && !wantedArguments.get(i).equals("Object"));
        return !object ? "" : "; Java takes `Object` for a type argument that the arguments of a generic call do not give, "
                + "and Axolotl writes no type arguments on calls: put that call in a `val` with its type written, such as "
                + "`val builder: Builder<" + String.join(", ", wantedArguments) + "> = Builder.create(...)`, and go on from it";
    }

    /** The mismatch at the place javac points at in the Java line text, with how to write an `Int` as a `Long`. */
    private static String mismatch(String expected, String found, String text, long javaColumn, String axlText) {
        if (text.contains("Attempts.attempt(") && axlType(found).contains("Result<") && !axlType(expected).contains("Result")) {
            return mismatch(expected, found) + ": `attempt` gives a `Result`" + ATTEMPT_VALUE;
        }
        String rest = javaColumn <= 0 || javaColumn > text.length() ? "" : text.substring((int) javaColumn - 1);
        Matcher name = Pattern.compile("^[a-z]\\w*(?![\\w.(])").matcher(rest);
        boolean named = name.lookingAt();
        // `List.of(Dot(1), Box(2))` is a `List<Record&Shape>` for Java, which no type of the program names.
        if (!isIntersection(found) && found.contains("&")) {
            String local = named ? name.group() : "xs";
            return "type mismatch: expected `" + axlType(expected) + "`, but the elements" + (named ? " of `" + local + "`" : "")
                    + " have no common type for Java; write it: `val " + local + ": " + simpleNames(axlType(expected)) + " = ...`";
        }
        // `o is List` binds `o$1` as a `List<?>`: Java keeps no type arguments to test.
        // A target without type arguments, such as `String`, is a plain mismatch.
        if (found.contains("capture#") && PATTERN_VARIABLE.matcher(rest).lookingAt()) {
            String star = axlType(found).replaceAll("capture#\\d+ of \\?", "*");
            return expected.contains("<")
                    ? RawTypes.uncheckedMessage(star.substring(0, star.indexOf('<')), star, axlType(expected).replaceFirst("\\?$", ""))
                    : "type mismatch: expected `" + axlType(expected) + "`, found `" + star + "`";
        }
        String message = mismatch(expected, found);
        String wanted = axlType(expected);
        String given = axlType(found);
        boolean widens = wanted.equals("Long") && given.equals("Int") || wanted.equals("Double") && (given.equals("Int") || given.equals("Long"));
        if (!widens || rest.isEmpty()) {
            return message;
        }
        Matcher number = WHOLE_NUMBER.matcher(rest);
        if (number.lookingAt()) {
            return message + (wanted.equals("Long") ? "; write `" + number.group() + "L` for a `Long`"
                    : "; write `" + number.group() + ".0` for a `Double`");
        }
        // `List.of(1, 2)` for a `List<Long>`, which javac may report at the call that takes the list.
        Matcher factory = NUMBERS_FACTORY.matcher(rest);
        if (factory.find() && wanted.equals("Long")) {
            String numbers = Arrays.stream(factory.group(2).split(",")).map(n -> n.strip() + "L").collect(Collectors.joining(", "));
            return message + "; write the numbers with `L`: `" + factory.group(1) + "(" + numbers + ")`";
        }
        // Java widens an `int` to a `long`, but not an `Integer` to a `Long`: the type argument of `Map<String, Long>.merge`.
        // javac points at the parenthesis of a call such as `s.amount()`; the value starts before it.
        String start = rest.startsWith("(") ? expressionBefore(text, (int) javaColumn - 1) + rest : rest;
        String value = named ? name.group() : writtenValue(start, axlText);
        return message + "; an `" + given + "` fits a `" + wanted + "` as it is, but not inside a generic type, where the value "
                + "is boxed and does not widen: write `" + wanted + ".valueOf(" + value + ")`";
    }

    /**
     * The value at the start of a Java text, up to the comma or parenthesis that ends it, as the .axl line writes it:
     * `s.amount` for `s.amount()` of a data class. `x` when the line has neither form.
     */
    private static String writtenValue(String rest, String axlText) {
        int depth = 0;
        int end = 0;
        for (; end < rest.length(); end++) {
            char c = rest.charAt(end);
            if (c == '(') {
                depth++;
            } else if (c == ')' && depth-- == 0 || c == ',' && depth == 0 || c == ';') {
                break;
            }
        }
        String java = rest.substring(0, end).strip();
        if (!java.isEmpty() && axlText.contains(java)) {
            return java;
        }
        String withoutCalls = java.replace("()", "");
        return !withoutCalls.isEmpty() && axlText.contains(withoutCalls) ? withoutCalls : "x";
    }

    /**
     * `EnumSet.of(RED, rest)` and `Collections.addAll(set, list)`: a list where a varargs method takes single
     * values, which the translator passes as an array only when every overload takes one there.
     */
    private static String listForValues(String expected, String found, String message) {
        boolean list = COLLECTION_TYPE.matcher(found.replaceFirst("<.*", "")).find();
        boolean values = !COLLECTION_TYPE.matcher(expected.replaceFirst("<.*", "")).find() && !expected.contains("Iterable");
        return list && values && VARARGS.matcher(message).find() ? "; a list is passed as an array only when every overload "
                + "takes one there; pass the values one by one, or use `addAll`" : "";
    }

    /** A `try` whose value is not what its place needs: an operand of `&&` or `||`, or a condition. */
    private static String tryOperand(String expected, String found, String axlText) {
        String need = axlType(expected);
        String has = axlType(found);
        Matcher after = TRY_AFTER_OPERATOR.matcher(axlText);
        if (need.equals("Boolean") && after.find()) {
            return "`" + after.group(1) + "` cannot be applied to `Boolean` and `" + has + "`";
        }
        Matcher before = TRY_BEFORE_OPERATOR.matcher(axlText);
        if (need.equals("Boolean") && before.find()) {
            return "`" + before.group(1) + "` cannot be applied to `" + has + "` and `Boolean`";
        }
        return mismatch(expected, found);
    }

    private static boolean isIntersection(String type) {
        int depth = 0;
        for (char c : type.toCharArray()) {
            depth += c == '<' ? 1 : c == '>' ? -1 : 0;
            if (c == '&' && depth == 0) {
                return true;
            }
        }
        return false;
    }

    /** `a + b` on `BigDecimal` values and `"a" < "b"`: the method Java has in place of the operator. */
    private static String operatorMethod(String operator, String left, String right, String text, long javaColumn) {
        boolean comparison = operator.matches("[<>]=?");
        boolean bigNumber = left.equals(right) && (left.equals("BigDecimal") || left.equals("BigInteger"));
        if (!bigNumber && !(comparison && left.equals("String") && right.equals("String"))) {
            return "";
        }
        // javac points at the operator; the operands are named when they are plain names.
        String a = "a";
        String b = "b";
        Matcher operands = BIG_OPERANDS.matcher(text);
        int start = (int) javaColumn - 1;
        while (start > 0 && start <= text.length() && Character.isLetterOrDigit(text.charAt(start - 1))) {
            start--;
        }
        if (javaColumn > 0 && javaColumn <= text.length() && operands.region(start, text.length()).lookingAt()
                && operands.group(2).equals(operator)) {
            a = operands.group(1);
            b = operands.group(3);
        }
        if (comparison) {
            return "; compare them with `" + a + ".compareTo(" + b + ") " + operator + " 0`";
        }
        String method = switch (operator) {
            case "+" -> "add(" + b + ")";
            case "-" -> "subtract(" + b + ")";
            case "*" -> "multiply(" + b + ")";
            case "/" -> left.equals("BigDecimal") ? "divide(" + b + ", 10, RoundingMode.HALF_UP)" : "divide(" + b + ")";
            case "%" -> "remainder(" + b + ")";
            default -> null;
        };
        return method == null ? "" : "; `" + left + "` has methods in place of operators: `" + a + "." + method + "`";
    }

    /** `r.value` of an `Ok`: a record of the runtime or the JDK, whose fields are read with `()`. */
    private static boolean isLibraryRecordField(String owner, String field) {
        try {
            Class<?> type = Class.forName(owner, false, Messages.class.getClassLoader());
            return type.isRecord() && Arrays.stream(type.getRecordComponents()).anyMatch(c -> c.getName().equals(field));
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** javac lists private overloads of JDK classes too, which nobody outside can call. */
    private static boolean isPrivate(String owner, String name, String parameters) {
        if (!owner.startsWith("java.")) {
            return false;
        }
        Class<?> type;
        try {
            type = Class.forName(owner, false, Messages.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
        List<String> wanted = splitTopLevel(parameters).stream()
                .map(p -> p.replaceAll("<.*>", "").replace("...", "[]")).toList();
        Stream<? extends Executable> candidates = name.equals(type.getSimpleName())
                ? Arrays.stream(type.getDeclaredConstructors())
                : Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().equals(name));
        return candidates
                .filter(e -> Arrays.stream(e.getParameterTypes()).map(p -> p.getTypeName().replace('$', '.')).toList().equals(wanted))
                .anyMatch(e -> Modifier.isPrivate(e.getModifiers()));
    }

    /** Axolotl has no casts, so name a method that converts. */
    private static String lossyConversion(String from, String to) {
        String conversion = switch (from + " " + to) {
            case "long int" -> ", for example with `Math.toIntExact(x)`";
            case "int char" -> " with `Character(x)`, which fails for a number that is not a character code";
            case "long char" -> " with `Character(Math.toIntExact(x))`";
            case "double long" -> ": `Double.valueOf(x).longValue()` drops the fraction, `Math.round(x)` rounds";
            case "double int" -> ": `Double.valueOf(x).intValue()` drops the fraction, `Math.toIntExact(Math.round(x))` rounds";
            case "double float" -> " with `Double.valueOf(x).floatValue()`; a number written as `1.5f` is a `Float`";
            case "float long" -> ": `Float.valueOf(x).longValue()` drops the fraction";
            case "float int" -> ": `Float.valueOf(x).intValue()` drops the fraction, `Math.round(x)` rounds";
            default -> "";
        };
        return "`" + axlType(from) + "` does not always fit in `" + axlType(to) + "`; convert it explicitly" + conversion;
    }

    /**
     * `try e` and `mapResult` on something that is not a `Result`: javac complains about the code they expand to.
     * Only errors in that code count; the rest of a line with `try` is the author's own code.
     */
    private static Translated tryProblem(String message, String text, String[] javaLines, int javaLine) {
        boolean check = TRY_CHECK.matcher(text.strip()).matches();
        String construct = check && javaLine < javaLines.length && javaLines[javaLine].contains(".add(Attempts.<")
                ? "mapResult" : "try";
        if (check) {
            Translated errorType = tryErrorType(message, construct, javaLines, javaLine);
            if (errorType != null) {
                return errorType;
            }
        }
        Matcher element = MAP_RESULT_ELEMENT.matcher(message);
        if (text.contains(".add(Attempts.<") && element.find()) {
            return new Translated(ErrorCode.JAVAC, "`mapResult` gives `" + axlType(element.group(1))
                    + "` values here, but the list holds `" + axlType(element.group(2)) + "`");
        }
        String found = check ? checkedType(message) : null;
        Matcher wrongArgument = WRONG_TRY_ARGUMENT.matcher(javacMessage(message, "", javaLines));
        if (found == null && wrongArgument.find()) {
            found = wrongArgument.group(1);
        }
        if (found == null) {
            return null;
        }
        String problem = construct.equals("try") ? "`try` needs a `Result`" : "the lambda of `mapResult` must return a `Result`";
        Matcher temporary = TEMPORARY.matcher(text);
        boolean ofPipe = temporary.find() && Arrays.stream(javaLines, Math.max(0, javaLine - 4), Math.min(javaLines.length, javaLine))
                .anyMatch(l -> l.strip().matches("final var " + Pattern.quote(temporary.group()) + " = \\(\\$p\\d+\\);"));
        String hint = construct.equals("try") && ofPipe
                ? "; `|> mapResult { }` already returns the first `Err` from the function, so write it without `try`" : "";
        return new Translated(ErrorCode.TRY_NOT_RESULT, problem + ", found `" + axlType(found) + "`" + hint);
    }

    /** The type of the value whose `isErr()` the check of `try` calls, when it is not a `Result`. */
    private static String checkedType(String message) {
        Matcher notDereferenced = NOT_DEREFERENCED.matcher(message);
        if (notDereferenced.find()) {
            return notDereferenced.group(1);
        }
        Matcher noIsErr = NO_IS_ERR.matcher(message);
        return noIsErr.find() ? noIsErr.group(1) : null;
    }

    /**
     * `Attempts.propagate` takes an error of the function's error type or a subtype of it, so another error
     * type fails inference there: as a lower bound of `E`, or as a second equality constraint.
     */
    private static Translated tryErrorType(String message, String construct, String[] javaLines, int javaLine) {
        Matcher constraints = CONSTRAINTS.matcher(message);
        Matcher bounds = BOUNDS.matcher(message);
        String returnType = enclosingReturnType(javaLines, javaLine);
        String found = constraints.find() ? constraints.group(1) : bounds.find() ? bounds.group(2) : null;
        if (found == null || returnType == null) {
            return null;
        }
        List<String> typeArgs = splitTopLevel(typeArgumentList(returnType));
        if (typeArgs.size() != 2) {
            return null;
        }
        String expected = simpleNames(axlType(typeArgs.get(1)));
        String actual = splitTopLevel(found).stream()
                .map(t -> simpleNames(axlType(t))).filter(t -> !t.equals(expected)).findFirst().orElse(null);
        if (actual == null) {
            return null;
        }
        return new Translated(ErrorCode.TRY_ERROR_TYPE, "`" + construct + "`: the error is `" + actual
                + "`, but the function returns errors of type `" + expected + "`; convert it with `mapErr`");
    }

    /**
     * The types of a message about hand-written Java as Axolotl writes them where it can without changing their
     * meaning: `String?` for `@org.jspecify.annotations.Nullable java.lang.String`, one type after another with `, `.
     */
    static String typeNames(String message) {
        String types = QUALIFIED_TYPE.matcher(NULLABLE_TYPE.matcher(message).replaceAll("$1?")).replaceAll("$1");
        return types.replaceAll(",(?=[\\w@])", ", ");
    }

    /** `java.util.Map<String, Int>` as `Map<String, Int>`, the way the function's own type is written. */
    static String simpleNames(String type) {
        return type.replaceAll("\\b[a-z]\\w*(?:\\.[a-z]\\w*)*\\.(?=[A-Z])", "");
    }

    /** Messages must not show what the translator generated; say what it stands for instead. */
    private static String hideGenerated(String message) {
        // `shape$1` holds `shape` where a type test narrowed it, and `e$e1` the subject `when (val e = ...)` binds.
        String result = message.replaceAll("\\b([A-Za-z]\\w*)\\$e?\\d+\\b", "$1")
                .replaceAll("`\\$n\\d+` of type `", "the value of type `");
        Matcher quoted = Pattern.compile("`([^`]*)`|'([^']*)'").matcher(result);
        return quoted.replaceAll(m -> {
            String inner = m.group(1) != null ? m.group(1) : m.group(2);
            return GENERATED.matcher(inner).find() ? "this value" : Matcher.quoteReplacement(m.group());
        });
    }

    /** `Integer.parse(s)` is about the class `Integer`, which Axolotl does not call `Int`. */
    private static String staticOwner(String location, String text) {
        return location.equals("class java.lang.Integer") && text.contains("Integer.") ? "`Integer`" : memberOwner(location);
    }

    /** `variable list of type java.util.List<java.lang.Integer>` or `class app.Util`. */
    private static String memberOwner(String location) {
        int ofType = location.indexOf(" of type ");
        if (location.startsWith("variable ") && ofType > 0) {
            // Where a null check narrowed the value, its declared type still has `?`; a member is looked up without it.
            return "`" + location.substring("variable ".length(), ofType) + "` of type `"
                    + axlType(location.substring(ofType + " of type ".length())).replaceFirst("\\?$", "") + "`";
        }
        return "`" + axlType(location.substring(location.indexOf(' ') + 1)) + "`";
    }

    /** javac shows a lambda argument in Java syntax: `map((s)->s.length())`. */
    private static String withoutLambdas(String symbol) {
        int open = symbol.indexOf('(');
        // javac leaves the middle out of a long lambda, `(Character[...]= 'z')`, and its arrow with it.
        if (open < 0 || !symbol.contains("->") && !symbol.contains("[...]")) {
            return symbol;
        }
        String args = symbol.substring(open + 1, symbol.length() - 1);
        List<String> shown = splitTopLevel(args).stream()
                .map(a -> a.contains("->") || a.contains("[...]") ? "{ ... }" : a.strip()).toList();
        return symbol.substring(0, open) + "(" + String.join(", ", shown) + ")";
    }

    private static String argumentList(String javac) {
        if (javac.equals("no arguments")) {
            return "";
        }
        return String.join(", ", splitTopLevel(javac).stream().map(Messages::argumentType).toList());
    }

    /** The parameters javac requires; those of a varargs method end with the values, `vararg String`, not an array. */
    private static String expectedArguments(String javac, boolean varargs) {
        if (javac.equals("no arguments")) {
            return "";
        }
        List<String> types = new ArrayList<>(splitTopLevel(javac).stream().map(Messages::argumentType).toList());
        String last = types.isEmpty() ? "" : types.getLast();
        if (varargs && last.endsWith("[]")) {
            types.set(types.size() - 1, "vararg " + last.substring(0, last.length() - 2));
        }
        return String.join(", ", types);
    }

    /** An argument of javac's list: a type, or a lambda, which javac prints with its middle left out. */
    private static String argumentType(String argument) {
        Matcher lambda = LAMBDA_ARGUMENT_TYPE.matcher(argument.strip());
        if (!lambda.matches()) {
            return axlType(argument.replaceAll("capture#\\d+ of ", ""));
        }
        String parameters = lambda.group(1) != null ? lambda.group(1) : lambda.group(2);
        List<String> names = splitTopLevel(parameters).stream().map(String::strip).filter(n -> !n.isEmpty())
                .map(n -> n.substring(n.lastIndexOf(' ') + 1)).toList();
        return "{ " + (names.isEmpty() ? "" : String.join(", ", names) + " ") + "-> ... }";
    }

    static String axlType(String javaType) {
        if (isIntersection(javaType)) {
            return "Object";
        }
        String type = NULLABLE_TYPE.matcher(ANY_TYPE.matcher(javaType.strip()).replaceAll("*")).replaceAll("$1?");
        type = simpleNames(QUALIFIED_TYPE.matcher(type).replaceAll("$1"));
        type = BUFFER.matcher(type).replaceAll(m -> m.group(1).equals("byte") ? "ByteArray" : "CharArray");
        return PRIMITIVE.matcher(type).replaceAll(m -> switch (m.group(1)) {
            case "int", "Integer" -> "Int";
            case "char" -> "Character";
            default -> Character.toUpperCase(m.group(1).charAt(0)) + m.group(1).substring(1);
        }).replace(",", ", ").replace(",  ", ", ");
    }

    /** The message for a pipe over a value that is not a collection; an array of objects can be wrapped in a list. */
    private static String pipeSubject(String javaType, String axlText) {
        String found = PIPE_SUBJECT + ", found `" + axlType(javaType) + "`";
        if (NUMBER_STREAM.matcher(javaType).matches()) {
            String source = pipeSource(axlText);
            return found + "; a stream of numbers needs `.boxed()` first" + (source == null ? "" : ": `" + source + ".boxed() |> ...`");
        }
        if (!javaType.endsWith("[]") || PRIMITIVE_ARRAY.matcher(javaType).matches()) {
            return found;
        }
        Matcher subject = PIPE.matcher(axlText);
        boolean named = subject.find() && SIMPLE_NAME.matcher(subject.group(1)).matches();
        return found + "; an array is not a collection, so wrap it in `List.of(" + (named ? subject.group(1) : "...") + ")`";
    }

    /** `IntStream.range(0, 4)` of `val xs = IntStream.range(0, 4) |> ...`, or null where the start is not clear. */
    private static String pipeSource(String axlText) {
        int pipe = axlText.indexOf("|>");
        Matcher source = PIPE_SOURCE.matcher(pipe < 0 ? "" : axlText.substring(0, pipe).strip());
        if (!source.matches()) {
            return null;
        }
        String text = source.group(1);
        return text.chars().filter(c -> c == '(').count() == text.chars().filter(c -> c == ')').count() ? text : null;
    }

    /**
     * A list is one value of `Object...`: `String.format("%s-%s", words)` has nothing for the second `%s`.
     * The hint when the only value after the format is a local or parameter declared as a list or set.
     */
    private static String listAsFormatValue(String translated, String text, String[] javaLines, int javaLine) {
        Matcher single = SINGLE_FORMAT_VALUE.matcher(text);
        if (!translated.endsWith(" in the format has no value to show") || !single.find()) {
            return "";
        }
        Pattern declaration = Pattern.compile("(?:^|[(,]\\s*)(?:final )?([\\w.]+)(?:<[^=]*>)? " + Pattern.quote(single.group(1))
                + "(?: = (?:new )?([\\w.]+))?[,;)=(< ]");
        for (int i = Math.min(javaLine, javaLines.length) - 1; i >= 0; i--) {
            Matcher declared = declaration.matcher(javaLines[i].strip());
            if (declared.find()) {
                String type = declared.group(1).equals("var") && declared.group(2) != null ? declared.group(2) : declared.group(1);
                return COLLECTION_TYPE.matcher(type).find() ? "; the list `" + single.group(1)
                        + "` is one value here: pass the values one by one" : "";
            }
        }
        return "";
    }

    /** The qualified name of the class generated for the .axl file. */
    private static String generatedClass(String[] javaLines) {
        String pkg = "";
        for (String line : javaLines) {
            String l = line.strip();
            if (l.startsWith("package ")) {
                pkg = l.substring("package ".length(), l.length() - 1) + ".";
            }
            Matcher cls = FILE_TYPE_DECLARATION.matcher(l);
            if (cls.find()) {
                return pkg + cls.group(1);
            }
        }
        return "";
    }

    /**
     * Whether the code at a place is in the body of a function or method that `@Throws` can annotate: not in a lambda, nor in
     * the value of a property, and not in a method that overrides one, which Java does not let throw more than the method it
     * overrides.
     */
    private static boolean functionCanDeclare(String[] javaLines, int javaLine, long javaColumn) {
        if (EnclosingLambda.interfaceAt(javaLines, javaLine, javaColumn) != null) {
            return false;
        }
        int header = Math.min(javaLine, javaLines.length) - 1;
        while (header >= 0 && !METHOD.matcher(javaLines[header].strip()).find()) {
            header--;
        }
        if (header < 0 || javaLines[header].strip().startsWith("@Override") || header > 0 && javaLines[header - 1].strip().startsWith("@Override")) {
            return false;
        }
        // The body of the method is still open at the place: a field or a static block after the method is not in it.
        int depth = 0;
        for (int line = header; line < Math.min(javaLine, javaLines.length); line++) {
            String text = STRING_LITERAL.matcher(javaLines[line]).replaceAll(m -> " ".repeat(m.group().length()));
            int end = line == javaLine - 1 && javaColumn > 0 ? (int) Math.min(javaColumn - 1, text.length()) : text.length();
            for (int i = 0; i < end; i++) {
                depth += text.charAt(i) == '{' ? 1 : text.charAt(i) == '}' ? -1 : 0;
            }
        }
        return depth > 0;
    }

    private static String enclosingReturnType(String[] javaLines, int javaLine) {
        for (int i = Math.min(javaLine, javaLines.length) - 1; i >= 0; i--) {
            Matcher method = METHOD.matcher(javaLines[i].strip());
            if (method.find()) {
                return method.group(1);
            }
        }
        return null;
    }

    /** `A, B<C>` of `Name<A, B<C>>`, or an empty string. */
    private static String typeArgumentList(String type) {
        int open = type.indexOf('<');
        return open < 0 || !type.endsWith(">") ? "" : type.substring(open + 1, type.length() - 1);
    }

    /** Splits at commas outside of angle brackets. */
    private static List<String> splitTopLevel(String list) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < list.length(); i++) {
            char c = list.charAt(i);
            if (c == '<') {
                depth++;
            } else if (c == '>') {
                depth--;
            } else if (c == ',' && depth == 0) {
                parts.add(list.substring(start, i).strip());
                start = i + 1;
            }
        }
        if (!list.isBlank()) {
            parts.add(list.substring(start).strip());
        }
        return parts;
    }
}

package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentFormattingParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.FormattingOptions;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TypeDefinitionParams;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Talks to the server over the protocol, as an editor does. */
class LanguageServerTest {

    private static final String PARSE = """
            package util

            fn parse(s: String) -> Result<Int, String> = attempt Integer.parseInt(s) else "bad: " + s
            """;
    private static final String MAIN = """
            package app
            import fn util.Parse.parse

            fn greet(name: String) -> String = Helper.salute(name)

            fn twice(s: String) -> Result<Int, String> {
                val n = try parse(s)
                val label: String = greet("x")
                return Ok(n * 2)
            }
            """;
    private static final String HELPER = """
            package app;

            public final class Helper {
                public static String salute(String name) {
                    return "hi " + name;
                }
            }
            """;

    private static final String SHAPES = """
            package app

            sealed interface Shape {
                val name: String
            }

            data class Circle(val name: String, val radius: Double) : Shape

            fn area(shape: Shape) -> Double = when (shape) {
                is Circle -> shape.radius()
                else -> 0.0
            }

            fn main() {
                for (x in java.util.List.of(1, 2)) {
                    println(x is Int)
                }
            }
            """;

    @TempDir
    Path project;

    private final BlockingQueue<PublishDiagnosticsParams> diagnostics = new LinkedBlockingQueue<>();
    private LanguageServer server;
    private final CompletableFuture<Integer> exitStatus = new CompletableFuture<>();
    private Path main;

    @BeforeEach
    void start() throws Exception {
        Files.createDirectories(project.resolve("src/main/axl/app"));
        Files.createDirectories(project.resolve("src/main/axl/util"));
        Files.createDirectories(project.resolve("src/main/java/app"));
        main = project.resolve("src/main/axl/app/Main.axl");
        Files.writeString(main, MAIN);
        Files.writeString(project.resolve("src/main/axl/util/Parse.axl"), PARSE);
        Files.writeString(project.resolve("src/main/java/app/Helper.java"), HELPER);

        var toServer = new PipedOutputStream();
        var serverIn = new PipedInputStream(toServer, 1 << 16);
        var toClient = new PipedOutputStream();
        var clientIn = new PipedInputStream(toClient, 1 << 16);
        AxlLanguageServer axl = new AxlLanguageServer(exitStatus::complete);
        var serverLauncher = AxlLanguageServer.launcher(axl, serverIn, toClient);
        axl.connect(serverLauncher.getRemoteProxy());
        serverLauncher.startListening();
        var clientLauncher = LSPLauncher.createClientLauncher(new Client(), clientIn, toServer);
        clientLauncher.startListening();
        server = clientLauncher.getRemoteProxy();

        InitializeParams init = new InitializeParams();
        init.setCapabilities(new ClientCapabilities());
        init.setWorkspaceFolders(List.of(new WorkspaceFolder(project.toUri().toString(), "project")));
        InitializeResult result = server.initialize(init).get(30, TimeUnit.SECONDS);
        assertEquals(List.of("."), result.getCapabilities().getCompletionProvider().getTriggerCharacters());
        assertTrue(result.getCapabilities().getHoverProvider().getLeft());
        assertTrue(result.getCapabilities().getDefinitionProvider().getLeft());
        assertTrue(result.getCapabilities().getDocumentSymbolProvider().getLeft());
        assertTrue(result.getCapabilities().getDocumentFormattingProvider().getLeft());
        assertTrue(result.getCapabilities().getReferencesProvider().getLeft());
        assertTrue(result.getCapabilities().getRenameProvider().getRight().getPrepareProvider());
        assertEquals(List.of("(", ","), result.getCapabilities().getSignatureHelpProvider().getTriggerCharacters());
        assertEquals(List.of("quickfix"), result.getCapabilities().getCodeActionProvider().getRight().getCodeActionKinds());
    }

    @AfterEach
    void stop() throws Exception {
        server.shutdown().get(10, TimeUnit.SECONDS);
        server.exit();
        assertEquals(0, exitStatus.get(10, TimeUnit.SECONDS));
    }

    private String uri() {
        return main.toUri().toString();
    }

    private void open(String text) {
        server.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri(), "axl", 1, text)));
    }

    private void change(String text) {
        server.getTextDocumentService().didChange(new DidChangeTextDocumentParams(
                new VersionedTextDocumentIdentifier(uri(), 2), List.of(new TextDocumentContentChangeEvent(text))));
    }

    /** The next diagnostics for Main.axl that satisfy a condition. */
    private List<Diagnostic> diagnosticsWhere(java.util.function.Predicate<List<Diagnostic>> condition) throws Exception {
        while (true) {
            PublishDiagnosticsParams params = diagnostics.poll(60, TimeUnit.SECONDS);
            assertNotNull(params, "no diagnostics published");
            if (params.getUri().equals(uri()) && condition.test(params.getDiagnostics())) {
                return params.getDiagnostics();
            }
        }
    }

    @Test
    void reportsRuleViolationsWhileTyping() throws Exception {
        open(MAIN.replace("return Ok(n * 2)", "return try parse(s)"));
        List<Diagnostic> found = diagnosticsWhere(d -> !d.isEmpty());
        assertEquals("AXL005", found.getFirst().getCode().getLeft());
        assertEquals(new Position(8, 11), found.getFirst().getRange().getStart());
    }

    @Test
    void acceptsStarArgumentsInATypeTest() throws Exception {
        open(MAIN.replace("fn greet(", "fn size(o: Object) -> Int = when (o) {\n    is java.util.Map<*, *> -> o.size()\n"
                + "    else -> if (o is java.util.List<*>) o.size() else 0\n}\n\nfn greet("));
        assertTrue(diagnosticsWhere(d -> true).isEmpty());
    }

    @Test
    void reportsNullAwayErrorsOfTheModule() throws Exception {
        open(MAIN.replace("val label: String = greet(\"x\")", "val label: String? = null\n    println(label.length())"));
        List<Diagnostic> found = diagnosticsWhere(d -> !d.isEmpty());
        assertEquals("AXL102", found.getFirst().getCode().getLeft());
        assertEquals(8, found.getFirst().getRange().getStart().getLine());
    }

    @Test
    void completesNamesKeywordsAndJavaMembers() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        List<String> names = complete(7, 4).stream().map(CompletionItem::getLabel).toList();
        assertTrue(names.containsAll(List.of("n", "s", "greet", "parse", "val", "println")), names.toString());

        change(MAIN.replace("    return Ok(n * 2)", "    label.\n    Integer.\n    return Ok(n * 2)"));
        List<String> instance = complete(8, 10).stream().map(CompletionItem::getInsertText).toList();
        assertTrue(instance.containsAll(List.of("length", "trim", "isEmpty")), instance.toString());
        List<String> statics = complete(9, 12).stream().map(CompletionItem::getInsertText).toList();
        assertTrue(statics.containsAll(List.of("parseInt", "valueOf", "MAX_VALUE")), statics.toString());
    }

    @Test
    void asksAgainForTheClassesOfLibrariesAndAddsTheirImports() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        change(MAIN.replace("    return Ok(n * 2)", "    val m = HashM\n    return Ok(n * 2)"));
        CompletionList list = server.getTextDocumentService().completion(new CompletionParams(new TextDocumentIdentifier(uri()),
                new Position(8, 17))).get(30, TimeUnit.SECONDS).getRight();
        assertTrue(list.isIncomplete());
        CompletionItem map = list.getItems().stream().filter(i -> i.getLabel().equals("HashMap")).findFirst().orElseThrow();
        assertEquals("java.util.HashMap", map.getDetail());
        assertEquals(1, map.getAdditionalTextEdits().size());
    }

    @Test
    void completesPipeStages() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        change(MAIN.replace("    return Ok(n * 2)", "    val xs = java.util.List.of(1) |> fi\n    return Ok(n * 2)"));
        List<String> stages = complete(8, 38).stream().map(CompletionItem::getLabel).toList();
        assertTrue(stages.containsAll(List.of("filter", "mapResult", "count")), stages.toString());
    }

    @Test
    void goesToDefinitionsInAxlAndJava() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        Location local = definition(7, 25);
        assertEquals(uri(), local.getUri());
        assertEquals(new Position(3, 3), local.getRange().getStart());

        Location imported = definition(6, 17);
        assertTrue(imported.getUri().endsWith("util/Parse.axl"), imported.getUri());
        assertEquals(new Position(2, 3), imported.getRange().getStart());

        Location java = definition(3, 45);
        assertTrue(java.getUri().endsWith("app/Helper.java"), java.getUri());
        assertEquals(new Position(3, 25), java.getRange().getStart());
        Location javaClass = definition(3, 37);
        assertTrue(javaClass.getUri().endsWith("app/Helper.java"), javaClass.getUri());
        assertEquals(new Position(2, 19), javaClass.getRange().getStart());
    }

    @Test
    void hoverAndCompletionKnowResultCasesAfterCompoundGuard() throws Exception {
        String text = """
                package app
                fn sum(a: Result<Int, String>, b: Result<Int, String>, stop: Boolean) -> Int {
                    if (a is Err || b is Err || stop) { return 0 }
                    return a.value + b.value
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        String found = hover(3, 11);
        assertTrue(found.lines().anyMatch("a: Ok<Int, String>"::equals), found);
        List<String> members = complete(3, 13).stream().map(CompletionItem::getInsertText).toList();
        assertTrue(members.contains("value"), members.toString());
        assertFalse(members.contains("error"), members.toString());
    }

    @Test
    void resultViewsKeepInferredAndNullablePayloadTypes() throws Exception {
        String text = """
                package app
                fn source() -> Result<String?, Int?> = Ok(null)
                fn sample() {
                    val r = source()
                    if (r is Err) { return }
                    println("keep the fact across statements")
                    println(r.value)
                }
                fn errors(r: Result<String?, Int?>) {
                    if (!(r is Ok)) { println(r.error) }
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value", "val r: Ok<String?, Int?>");
        assertHoverType(text, "r.error", "r: Err<String?, Int?>");
        assertMembers(text, "r.value", "value", "error");
        assertMembers(text, "r.error", "error", "value");
    }

    @Test
    void resultViewsFollowShortCircuitBranchesWithoutLeaking() throws Exception {
        String text = """
                package app
                fn sample(r: Result<Int, String>, flag: Boolean) {
                    if (r is Err || r.value < 0) { println("stop") }
                    if (r !is Err && r.value > 0) { println(r.value) }
                    println(r.toString())
                    if (r is Ok || flag) { println(r.toString()) }
                    if ((r is Err || flag) && r.toString().isEmpty()) { return }
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value", "r: Ok<Int, String>");
        assertHoverType(text, "r.value >", "r: Ok<Int, String>");
        assertHoverType(text, "r.toString", "r: Result<Int, String>");
        assertHoverType(text, "r.toString()) }", "r: Result<Int, String>");
        assertMembers(text, "r.toString", "toString", "value");
        assertHoverType(text, "r.toString().isEmpty", "r: Result<Int, String>");
    }

    @Test
    void resultComplementDoesNotInventCasesForObjectOrMutableNames() throws Exception {
        String text = """
                package app
                fn sample(x: Object, input: Result<Int, String>, nullable: Result<Int, String>?) {
                    if (x is Err) { return }
                    println(x.toString())
                    var r = input
                    if (r is Err) { return }
                    println(r.toString())
                    if (nullable is Err) { return }
                    println(nullable.toString())
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "x.toString", "x: Object");
        assertHoverType(text, "r.toString", "var r: Result<Int, String>");
        assertHoverType(text, "nullable.toString", "nullable: Ok<Int, String>?");
        assertMembers(text, "x.toString", "toString", "value");
        assertMembers(text, "r.toString", "toString", "value");
    }

    @Test
    void resultViewsCoverValuesPropertiesAndConditionalExpressions() throws Exception {
        Files.writeString(project.resolve("src/main/axl/util/Parse.axl"), """
                package util
                val shared: Result<String?, Int> = Ok(null)
                """);
        String text = """
                package app
                import val util.Parse.shared
                val top: Result<String, Int> = Ok("top")
                class Box(val result: Result<String, Int>) {
                    fn read() -> String {
                        if (result is Err) { return "error" }
                        return result.value
                    }
                }
                fn sample(flag: Boolean) {
                    if (top is Err || shared is Err) { return }
                    println(top.value)
                    println(shared.value)
                }
                fn choice(r: Result<Int, String>, flag: Boolean) -> String =
                    if (r is Ok || flag) r.toString() else r.error
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "result.value", "val result: Ok<String, Int>");
        assertHoverType(text, "top.value", "val top: Ok<String, Int>");
        assertHoverType(text, "shared.value", "import val util.Parse.shared: Ok<String?, Int>");
        assertHoverType(text, "r.toString", "r: Result<Int, String>");
        assertHoverType(text, "r.error", "r: Err<Int, String>");
        assertMembers(text, "shared.value", "value", "error");
    }

    @Test
    void resultFactsStayWithinTheirCallAndConstructorArguments() throws Exception {
        String text = """
                package app
                data class Box<T>(val flag: Boolean, val text: T)
                fn consume(flag: Boolean, text: String) { println(text) }
                fn sample(r: Result<Int, String>) {
                    consume(r is Err || r.value < 0, r.toString() + "call")
                    val box = Box<String>(r is Err || r.value < 0, r.toString() + "constructor")
                    consume(r is Err || r.value < 0, String.valueOf(r.toString() + "nested"))
                    if (r is Err) { return }
                    consume(r.value > 0, r.value.toString())
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value <", "r: Ok<Int, String>");
        for (String suffix : List.of("call", "constructor", "nested")) {
            String marker = "r.toString() + \"" + suffix + "\"";
            assertHoverType(text, marker, "r: Result<Int, String>");
            assertMembers(text, marker, "toString", "value");
        }
        assertHoverType(text, "r.value.toString", "r: Ok<Int, String>");
    }

    @Test
    void whileBodiesUseTheTrueConditionWithoutLeakingAfterTheLoop() throws Exception {
        String text = """
                package app
                fn sample(r: Result<Int, String>, flag: Boolean) {
                    while (r is Err || flag) { println(r.toString() + "or"); break }
                    while (r !is Err && flag) { println(r.value); break }
                    println(r.toString() + "after")
                    var mutable = r
                    while (mutable !is Err && flag) { println(mutable.toString()); break }
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.toString() + \"or\"", "r: Result<Int, String>");
        assertHoverType(text, "r.value", "r: Ok<Int, String>");
        assertHoverType(text, "r.toString() + \"after\"", "r: Result<Int, String>");
        assertHoverType(text, "mutable.toString", "var mutable: Result<Int, String>");
        assertMembers(text, "mutable.toString", "toString", "value");
    }

    @Test
    void forBodiesDoNotInheritFactsFromEvaluatingTheirHeaders() throws Exception {
        String text = """
                package app
                import java.util.List
                fn sample(r: Result<Int, String>) {
                    for (i in if (r is Err || r.value < 0) List.of(1) else List.of(2)) {
                        println(r.toString() + "iterable")
                    }
                    for (i in 0 until (if (r is Err || r.value < 0) 1 else 2)) {
                        println(r.toString() + "count")
                    }
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value <", "r: Ok<Int, String>");
        assertHoverType(text, "r.toString() + \"iterable\"", "r: Result<Int, String>");
        assertHoverType(text, "r.toString() + \"count\"", "r: Result<Int, String>");
    }

    @Test
    void resultFactsDoNotPassFromUseInitializerToBodyOrHandler() throws Exception {
        String text = """
                package app
                import java.io.ByteArrayInputStream
                import java.io.IOException
                fn sample(r: Result<Int, String>) {
                    use (val input = if (r is Err || r.value < 0) ByteArrayInputStream(ByteArray(0)) else ByteArrayInputStream(ByteArray(0))) {
                        println(input.available())
                        println(r.toString() + "body")
                    } else e: IOException -> println(r.toString() + "handler")
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value <", "r: Ok<Int, String>");
        assertHoverType(text, "input.available", "val input: ByteArrayInputStream");
        assertHoverType(text, "r.toString() + \"body\"", "r: Result<Int, String>");
        assertHoverType(text, "r.toString() + \"handler\"", "r: Result<Int, String>");
    }

    @Test
    void resultFactsDoNotPassFromAttemptBodyToHandlers() throws Exception {
        String text = """
                package app
                import java.io.IOException
                @Throws(IOException.class)
                fn risky(flag: Boolean) -> Int = if (flag) throw IOException("failed") else 1
                fn value(r: Result<Int, String>) {
                    val tried = attempt (r is Err || r.value < 0) else e: IOException -> r.toString() + e.toString()
                }
                fn exit(r: Result<Int, String>) -> String {
                    attempt risky(r is Err || r.value < 0) else failure: IOException -> return r.toString() + "exit"
                    return r.toString() + "after"
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value <", "r: Ok<Int, String>");
        assertHoverType(text, "r.toString() + e", "r: Result<Int, String>");
        assertHoverType(text, "e.toString", "e: IOException");
        assertHoverType(text, "r.toString() + \"exit\"", "r: Result<Int, String>");
        assertHoverType(text, "r.toString() + \"after\"", "r: Result<Int, String>");
    }

    @Test
    void resultFactsDoNotPassFromElvisLeftOrWhenSubject() throws Exception {
        String text = """
                package app
                fn sample(r: Result<Int, String>) {
                    val text = (if (r is Err || r.value < 0) null else "value") ?: r.toString() + "elvis"
                    when (r is Err || r.value < 0) {
                        true -> println(r.toString() + "when")
                        else -> println("other")
                    }
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value <", "r: Ok<Int, String>");
        assertHoverType(text, "r.toString() + \"elvis\"", "r: Result<Int, String>");
        assertHoverType(text, "r.toString() + \"when\"", "r: Result<Int, String>");
    }

    @Test
    void resultFactsDoNotPassFromPipelineSourceToLambda() throws Exception {
        String text = """
                package app
                import java.util.List
                fn sample(r: Result<Int, String>) {
                    val texts = (if (r is Err || r.value < 0) List.of(1) else List.of(2))
                        |> map { it -> String.valueOf(it) + r.toString() + "pipe" }
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertHoverType(text, "r.value <", "r: Ok<Int, String>");
        assertHoverType(text, "r.toString() + \"pipe\"", "r: Result<Int, String>");
        assertMembers(text, "r.toString() + \"pipe\"", "toString", "value");
    }

    private void assertHoverType(String text, String marker, String expected) throws Exception {
        int offset = text.indexOf(marker);
        assertTrue(offset >= 0, marker);
        int line = (int) text.substring(0, offset).chars().filter(c -> c == '\n').count();
        int column = offset - text.lastIndexOf('\n', offset) - 1;
        String found = hover(line, column);
        assertTrue(found.lines().anyMatch(expected::equals), found);
    }

    private void assertMembers(String text, String marker, String present, String absent) throws Exception {
        int offset = text.indexOf(marker) + marker.indexOf('.') + 1;
        int line = (int) text.substring(0, offset).chars().filter(c -> c == '\n').count();
        int column = offset - text.lastIndexOf('\n', offset) - 1;
        List<String> names = complete(line, column).stream().map(CompletionItem::getInsertText).toList();
        assertTrue(names.contains(present), names.toString());
        assertFalse(names.contains(absent), names.toString());
    }

    @Test
    void hoverKeepsUnicodeEscapeExamplesDistinctFromHtmlEntities() throws Exception {
        String slash = String.valueOf((char) 92);
        String text = "package app\n/** Examples {@code " + slash + "u0041}, {@code " + slash.repeat(2)
                + "u000a}, and {@code &#92;u0041}. */\nfn sample() -> Int = 1\nfn main() { println(sample()) }\n";
        open(text);
        diagnosticsWhere(d -> true);
        String found = hover(3, 22);
        assertTrue(found.contains("Examples `" + slash + "u0041`, `" + slash.repeat(2) + "u000a`, and `&#92;u0041`."), found);
    }

    @Test
    void hoverShowsDocumentationOfImportedFunction() throws Exception {
        Files.writeString(project.resolve("src/main/axl/util/Parse.axl"), PARSE.replace("fn parse", """
                /**
                 * Parses decimal text with {@code Integer.parseInt}.
                 * @param s the digits
                 * @return the parsed value
                 */
                fn parse"""));
        open(MAIN);
        diagnosticsWhere(d -> true);
        String hover = server.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri()),
                new Position(6, 18))).get(30, TimeUnit.SECONDS).getContents().getRight().getValue();
        assertTrue(hover.contains("Parses decimal text with `Integer.parseInt`."), hover);
        assertTrue(hover.contains("**Parameter** `s` — the digits"), hover);
        assertTrue(hover.contains("**Returns** — the parsed value"), hover);
    }

    @Test
    void hoverShowsDocumentationOfTypeFieldAndMethodInAnotherFile() throws Exception {
        Files.writeString(project.resolve("src/main/axl/util/Box.axl"), """
                package util
                /**
                 * Holds a display label.
                 * @param count the display count
                 */
                @Deprecated
                data class Box(
                    /** The visible text. */
                    val label: String,
                    val count: Int
                ) {
                    /** Counts characters using {@code label.length()}. */
                    fn width() -> Int = label.length()
                }
                """);
        open("""
                package app
                import util.Box
                fn main() {
                    val box = Box("ok", 1)
                    println(box.label)
                    println(box.width())
                    println(box.count)
                }
                """);
        diagnosticsWhere(d -> true);
        assertTrue(hover(3, 15).contains("Holds a display label."));
        assertTrue(hover(4, 18).contains("The visible text."));
        assertTrue(hover(5, 18).contains("Counts characters using `label.length()`."));
        assertTrue(hover(6, 18).contains("the display count"));
    }

    @Test
    void hoverShowsParamTagAtFunctionParameterUse() throws Exception {
        String text = """
                package app
                /**
                 * Adds one.
                 * @param value the input number; Java example: {@code
                 * @Deprecated int value = 1;
                 * }
                 */
                fn next(value: Int) -> Int = value + 1
                """;
        open(text);
        diagnosticsWhere(d -> true);
        int line = text.lines().toList().size() - 1;
        String found = hover(line, text.lines().toList().get(line).lastIndexOf("value") + 1);
        assertTrue(found.contains("the input number"), found);
        assertTrue(found.contains("`@Deprecated int value = 1;`"), found);
    }

    @Test
    void hoverUpdatesSourceDocsAndDoesNotAttachThemToShadowingLocal() throws Exception {
        String text = """
                package app
                /** Original description. */
                fn text() -> String = "ok"
                fn main() {
                    println(text())
                    val text = "local"
                    println(text.length())
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        assertTrue(hover(4, 13).contains("Original description."));
        change(text.replace("Original description", "Updated description"));
        String updated = hover(4, 13);
        assertTrue(updated.contains("Updated description."), updated);
        assertFalse(updated.contains("Original description."), updated);
        String local = hover(6, 13);
        assertFalse(local.contains("Updated description."), local);
    }

    @Test
    void hoverShowsInferredTypeAndGeneratedJava() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        String hover = server.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri()),
                new Position(6, 8))).get(30, TimeUnit.SECONDS).getContents().getRight().getValue();
        assertTrue(hover.contains("val n: Int"), hover);
        assertTrue(hover.contains("final var $t1 = parse(s);"), hover);
        assertTrue(hover.contains("final var n = Attempts.unwrap($t1);"), hover);
    }

    @Test
    void hoverAndCompletionUseElvisFactorySupertype() throws Exception {
        elvisCollection("String", false);
    }

    @Test
    void hoverKeepsNullableElementsOfElvisFactorySupertype() throws Exception {
        elvisCollection("String?", false);
    }

    @Test
    void hoverAndCompletionKeepClassWhenFactoryNameIsShadowed() throws Exception {
        elvisCollection("String", true);
    }

    private void elvisCollection(String element, boolean shadowed) throws Exception {
        String text = """
                package app
                import java.util.ArrayList
                import java.util.List

                class Factory { fn of<T>() -> ArrayList<T> = ArrayList<T>() }

                fn choose(values: ArrayList<%s>?) {
                    val %s = Factory()
                    val selected = values ?: List.of()
                    println(selected.size())
                }
                """.formatted(element, shadowed ? "List" : "factory");
        open(text);
        diagnosticsWhere(d -> true);
        String hover = server.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri()),
                new Position(8, 12))).get(30, TimeUnit.SECONDS).getContents().getRight().getValue();
        String expected = "val selected: " + (shadowed ? "ArrayList" : "List") + "<" + element + ">";
        assertTrue(hover.lines().anyMatch(expected::equals), hover);
        change(text.replace("println(selected.size())", "selected.\n    println(selected.size())"));
        List<String> members = complete(9, 13).stream().map(CompletionItem::getInsertText).toList();
        assertTrue(members.containsAll(List.of("getFirst", "isEmpty")), members.toString());
        assertEquals(shadowed, members.contains("ensureCapacity"), members.toString());
    }

    @Test
    void hoverAndCompletionMapInheritedElvisTypeArguments() throws Exception {
        Files.writeString(project.resolve("src/main/java/app/Flipped.java"), """
                package app;
                public final class Flipped<A, B> extends java.util.HashMap<B, A> {}
                """);
        String text = """
                package app
                fn choose(values: Flipped<Int, String>?) {
                    val selected = values ?: java.util.Map.of()
                    println(selected.size())
                }
                """;
        open(text);
        diagnosticsWhere(d -> true);
        String hover = server.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri()),
                new Position(2, 12))).get(30, TimeUnit.SECONDS).getContents().getRight().getValue();
        assertTrue(hover.lines().anyMatch("val selected: Map<String, Int>"::equals), hover);
        change(text.replace("println(selected.size())", "selected.\n    println(selected.size())"));
        List<String> members = complete(3, 13).stream().map(CompletionItem::getInsertText).toList();
        assertTrue(members.containsAll(List.of("get", "entrySet")), members.toString());
        assertFalse(members.contains("clone"), members.toString());
    }

    @Test
    void hoverInfersTypesInDeeplyNestedCode() throws Exception {
        String nested = "(".repeat(3000) + "1" + ")".repeat(3000);
        String text = "package app\n\nfn main() {\n    val x = " + nested + "\n    println(x)\n}\n";
        open(text);
        diagnosticsWhere(d -> true);
        String hover = server.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri()),
                new Position(4, 12))).get(60, TimeUnit.SECONDS).getContents().getRight().getValue();
        assertTrue(hover.contains("val x: Int"), hover);
    }

    @Test
    void outlinesDataClassesInterfacesAndFunctions() throws Exception {
        open(SHAPES);
        diagnosticsWhere(List::isEmpty);
        List<DocumentSymbol> symbols = server.getTextDocumentService().documentSymbol(new DocumentSymbolParams(
                new TextDocumentIdentifier(uri()))).get(30, TimeUnit.SECONDS).stream().map(Either::getRight).toList();
        assertEquals(List.of("Shape", "Circle", "area", "main"), symbols.stream().map(DocumentSymbol::getName).toList());
        assertEquals(List.of(SymbolKind.Interface, SymbolKind.Class, SymbolKind.Function, SymbolKind.Function),
                symbols.stream().map(DocumentSymbol::getKind).toList());
        assertEquals(List.of("name"), symbols.get(0).getChildren().stream().map(DocumentSymbol::getName).toList());
        assertEquals(List.of("name", "radius"), symbols.get(1).getChildren().stream().map(DocumentSymbol::getName).toList());
        assertEquals(new Position(6, 11), symbols.get(1).getSelectionRange().getStart());
        assertEquals(new Position(6, 40), symbols.get(1).getChildren().get(1).getSelectionRange().getStart());
    }

    @Test
    void showsGeneratedJava() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        Object java = server.getWorkspaceService().executeCommand(new ExecuteCommandParams(
                AxlLanguageServer.SHOW_GENERATED_JAVA, List.of(uri()))).get(30, TimeUnit.SECONDS);
        assertTrue(String.valueOf(java).contains("@NullMarked public final class Main {"), String.valueOf(java));
    }

    @Test
    void formatsOnlyTheLinesItChanges() throws Exception {
        String messy = MAIN.replace("fn greet(name: String)", "fn greet(name:String)").replace("n * 2", "n*2") + "\n\n";
        open(messy);
        diagnosticsWhere(List::isEmpty);
        List<? extends TextEdit> edits = format();
        assertEquals(List.of(new Range(new Position(1, 0), new Position(1, 0)), new Range(new Position(3, 0), new Position(4, 0)),
                new Range(new Position(8, 0), new Position(9, 0)), new Range(new Position(10, 0), new Position(12, 0))),
                edits.stream().map(TextEdit::getRange).toList());
        assertEquals(List.of("\n", "fn greet(name: String) -> String = Helper.salute(name)\n", "    return Ok(n * 2)\n", ""),
                edits.stream().map(TextEdit::getNewText).toList());

        change(MAIN.replace("package app\n", "package app\n\n"));
        assertEquals(List.of(), format());
        change("package app\n\nfn f( {\n");
        assertEquals(List.of(), format());
    }

    @Test
    void answersRequestsItDoesNotOfferWithMethodNotFound() throws Exception {
        var types = server.getTextDocumentService().typeDefinition(new TypeDefinitionParams(new TextDocumentIdentifier(uri()),
                new Position(0, 0)));
        ExecutionException e = assertThrows(ExecutionException.class, () -> types.get(30, TimeUnit.SECONDS));
        ResponseErrorException error = assertInstanceOf(ResponseErrorException.class, e.getCause());
        assertEquals(ResponseErrorCode.MethodNotFound.getValue(), error.getResponseError().getCode());
    }

    @Test
    void findsReferencesAndRenamesOrSaysWhyNot() throws Exception {
        open(MAIN);
        diagnosticsWhere(List::isEmpty);
        List<? extends Location> uses = server.getTextDocumentService().references(new ReferenceParams(new TextDocumentIdentifier(uri()),
                new Position(6, 8), new ReferenceContext(true))).get(30, TimeUnit.SECONDS);
        assertEquals(List.of(new Position(6, 8), new Position(8, 14)), uses.stream().map(l -> l.getRange().getStart()).toList());

        var prepared = server.getTextDocumentService().prepareRename(new PrepareRenameParams(new TextDocumentIdentifier(uri()),
                new Position(3, 5))).get(30, TimeUnit.SECONDS).getSecond();
        assertEquals("greet", prepared.getPlaceholder());
        assertEquals(new Range(new Position(3, 3), new Position(3, 8)), prepared.getRange());
        WorkspaceEdit edit = server.getTextDocumentService().rename(new RenameParams(new TextDocumentIdentifier(uri()),
                new Position(6, 8), "m")).get(30, TimeUnit.SECONDS);
        assertEquals(List.of(new Range(new Position(6, 8), new Position(6, 9)), new Range(new Position(8, 14), new Position(8, 15))),
                edit.getChanges().get(uri()).stream().map(TextEdit::getRange).toList());

        var java = server.getTextDocumentService().rename(new RenameParams(new TextDocumentIdentifier(uri()), new Position(3, 45), "hail"));
        ExecutionException e = assertThrows(ExecutionException.class, () -> java.get(30, TimeUnit.SECONDS));
        ResponseErrorException error = assertInstanceOf(ResponseErrorException.class, e.getCause());
        assertEquals(ResponseErrorCode.RequestFailed.getValue(), error.getResponseError().getCode());
        assertEquals("Cannot rename: `salute` is declared in Java code, in Helper.java; rename it there", error.getMessage());
    }

    private List<? extends TextEdit> format() throws Exception {
        return server.getTextDocumentService().formatting(new DocumentFormattingParams(new TextDocumentIdentifier(uri()),
                new FormattingOptions(4, true))).get(30, TimeUnit.SECONDS);
    }

    private List<CompletionItem> complete(int line, int character) throws Exception {
        return server.getTextDocumentService().completion(new CompletionParams(new TextDocumentIdentifier(uri()),
                new Position(line, character))).get(30, TimeUnit.SECONDS).getLeft();
    }

    private String hover(int line, int character) throws Exception {
        return server.getTextDocumentService().hover(new HoverParams(new TextDocumentIdentifier(uri()),
                new Position(line, character))).get(30, TimeUnit.SECONDS).getContents().getRight().getValue();
    }

    private Location definition(int line, int character) throws Exception {
        List<? extends Location> locations = server.getTextDocumentService().definition(new DefinitionParams(
                new TextDocumentIdentifier(uri()), new Position(line, character))).get(30, TimeUnit.SECONDS).getLeft();
        assertEquals(1, locations.size(), "definitions at " + line + ":" + character);
        return locations.getFirst();
    }

    private final class Client implements LanguageClient {
        @Override
        public void publishDiagnostics(PublishDiagnosticsParams params) {
            diagnostics.add(params);
        }

        @Override
        public void telemetryEvent(Object object) {
        }

        @Override
        public void showMessage(MessageParams params) {
        }

        @Override
        public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams params) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void logMessage(MessageParams params) {
        }
    }
}

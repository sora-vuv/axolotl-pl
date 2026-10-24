package org.axl.lsp;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.axl.compiler.format.Formatter;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DocumentFormattingParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.services.TextDocumentService;

final class AxlTextDocumentService implements TextDocumentService {

    private final Workspace workspace;
    private final Completions completions;
    private final Definitions definitions;
    private final Hovers hovers;
    private final Outline outline;
    private final References references;
    private final Renames renames;
    private final QuickFixes quickFixes;
    private final SignatureHelps signatureHelps;

    AxlTextDocumentService(Workspace workspace) {
        this.workspace = workspace;
        this.completions = new Completions(workspace);
        this.definitions = new Definitions(workspace);
        this.hovers = new Hovers(workspace);
        this.outline = new Outline(workspace);
        this.references = new References(workspace);
        this.renames = new Renames(workspace);
        this.quickFixes = new QuickFixes(workspace);
        this.signatureHelps = new SignatureHelps(workspace);
    }

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        workspace.submitLogged("Opening " + params.getTextDocument().getUri(), () -> {
            workspace.update(params.getTextDocument().getUri(), params.getTextDocument().getText());
            workspace.compileLater(params.getTextDocument().getUri(), true);
            return null;
        });
    }

    /** Full synchronization: the last change holds the whole text. */
    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        workspace.changeLater(params.getTextDocument().getUri(), params.getContentChanges().getLast().getText());
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        workspace.submitLogged("Saving " + params.getTextDocument().getUri(), () -> {
            workspace.compileLater(params.getTextDocument().getUri(), false);
            return null;
        });
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        workspace.submitLogged("Closing " + params.getTextDocument().getUri(), () -> {
            workspace.closeDocument(params.getTextDocument().getUri());
            return null;
        });
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        return workspace.submit(() -> {
            CompletionList list = completions.completion(params.getTextDocument().getUri(), params.getPosition().getLine(),
                    params.getPosition().getCharacter());
            return list.isIncomplete() ? Either.forRight(list) : Either.forLeft(list.getItems());
        });
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(DefinitionParams params) {
        return workspace.submit(() -> Either.forLeft(definitions.definition(params.getTextDocument().getUri(),
                params.getPosition().getLine(), params.getPosition().getCharacter())));
    }

    @Override
    public CompletableFuture<List<? extends Location>> references(ReferenceParams params) {
        return workspace.submit(() -> references.references(params.getTextDocument().getUri(), params.getPosition().getLine(),
                params.getPosition().getCharacter(), params.getContext() == null || params.getContext().isIncludeDeclaration()));
    }

    @Override
    public CompletableFuture<SignatureHelp> signatureHelp(SignatureHelpParams params) {
        return workspace.submit(() -> signatureHelps.help(params.getTextDocument().getUri(), params.getPosition().getLine(),
                params.getPosition().getCharacter()));
    }

    @Override
    public CompletableFuture<List<Either<Command, CodeAction>>> codeAction(CodeActionParams params) {
        return workspace.submit(() -> quickFixes.fixes(params.getTextDocument().getUri(), params.getContext().getDiagnostics()).stream()
                .map(Either::<Command, CodeAction>forRight).toList());
    }

    /** A name that cannot be renamed gets an error that says why, which the editor shows. */
    @Override
    public CompletableFuture<Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>> prepareRename(PrepareRenameParams params) {
        return workspace.submit(() -> Either3.forSecond(renames.prepare(params.getTextDocument().getUri(),
                params.getPosition().getLine(), params.getPosition().getCharacter())));
    }

    @Override
    public CompletableFuture<WorkspaceEdit> rename(RenameParams params) {
        return workspace.submit(() -> renames.rename(params.getTextDocument().getUri(), params.getPosition().getLine(),
                params.getPosition().getCharacter(), params.getNewName()));
    }

    /** Whether the client applies a renaming of a file in a workspace edit, as renaming a type named like its file needs. */
    void clientRenamesFiles(boolean renamesFiles) {
        renames.renamesFiles(renamesFiles);
    }

    @Override
    public CompletableFuture<Hover> hover(HoverParams params) {
        return workspace.submit(() -> hovers.hover(params.getTextDocument().getUri(),
                params.getPosition().getLine(), params.getPosition().getCharacter()));
    }

    @Override
    public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(DocumentSymbolParams params) {
        return workspace.submit(() -> outline.symbols(params.getTextDocument().getUri()).stream()
                .map(Either::<SymbolInformation, DocumentSymbol>forRight).toList());
    }

    @Override
    public CompletableFuture<SemanticTokens> semanticTokensFull(SemanticTokensParams params) {
        return workspace.submit(() -> {
            Document document = workspace.document(params.getTextDocument().getUri());
            return document == null ? new SemanticTokens(List.of()) : SemanticTokensProvider.tokens(document);
        });
    }

    /**
     * One edit that replaces the whole text, or none when the file is formatted already or has syntax
     * errors, which the diagnostics show. The editor's tab size is not asked: there is one style.
     */
    @Override
    public CompletableFuture<List<? extends TextEdit>> formatting(DocumentFormattingParams params) {
        return workspace.submit(() -> {
            Document document = workspace.document(params.getTextDocument().getUri());
            if (document == null) {
                return List.of();
            }
            Formatter.Result result = Formatter.format(document.sourcePath, document.text);
            if (result.internalError() != null) {
                throw new IllegalStateException("formatting would change the meaning of the file, so it was left "
                        + "unchanged: " + result.internalError());
            }
            if (result.failed() || result.text().equals(document.text)) {
                return List.of();
            }
            return List.of(new TextEdit(new Range(new Position(0, 0), end(document.text)), result.text()));
        });
    }

    /** The position after the last character: `\r\n`, `\r` and `\n` end lines, and characters count in UTF-16. */
    static Position end(String text) {
        int line = 0;
        int lineStart = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                line++;
                lineStart = i + 1;
            }
        }
        return new Position(line, text.length() - lineStart);
    }
}

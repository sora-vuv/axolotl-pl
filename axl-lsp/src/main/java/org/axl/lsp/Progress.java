package org.axl.lsp;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.WorkDoneProgressBegin;
import org.eclipse.lsp4j.WorkDoneProgressCreateParams;
import org.eclipse.lsp4j.WorkDoneProgressEnd;
import org.eclipse.lsp4j.WorkDoneProgressNotification;
import org.eclipse.lsp4j.WorkDoneProgressReport;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;

/**
 * A work done progress the client shows while a long piece of work runs, `window/workDoneProgress`. The messages are
 * sent in order once the client has created the progress, which the work does not wait for; a client that does not
 * support progress, or refuses to create it, shows nothing.
 */
final class Progress {

    private static final Progress NONE = new Progress(null, null);
    private static final AtomicInteger COUNT = new AtomicInteger();

    private final LanguageClient client;
    private final String token;
    private CompletableFuture<Void> sent;

    private Progress(LanguageClient client, String token) {
        this.client = client;
        this.token = token;
    }

    /** Starts a progress with a title and a message, or none when the client does not support progress. */
    static Progress begin(LanguageClient client, boolean supported, String title, String message) {
        if (client == null || !supported) {
            return NONE;
        }
        Progress progress = new Progress(client, "axl-" + COUNT.incrementAndGet());
        try {
            progress.sent = client.createProgress(new WorkDoneProgressCreateParams(Either.forLeft(progress.token)));
        } catch (RuntimeException e) {
            return NONE;
        }
        WorkDoneProgressBegin begin = new WorkDoneProgressBegin();
        begin.setTitle(title);
        begin.setMessage(message);
        progress.send(begin);
        return progress;
    }

    /** A new message for the progress. */
    void report(String message) {
        WorkDoneProgressReport report = new WorkDoneProgressReport();
        report.setMessage(message);
        send(report);
    }

    void end() {
        send(new WorkDoneProgressEnd());
    }

    private synchronized void send(WorkDoneProgressNotification notification) {
        if (client != null) {
            sent = sent.thenRun(() -> client.notifyProgress(new ProgressParams(Either.forLeft(token), Either.forLeft(notification))));
        }
    }
}

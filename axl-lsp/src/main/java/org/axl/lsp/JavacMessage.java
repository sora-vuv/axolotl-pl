package org.axl.lsp;

import java.net.URI;
import java.nio.file.Path;
import java.util.Locale;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;

/**
 * A message of javac without the compilation it came from, which a diagnostic of javac holds on to. Kept from one
 * save to the next for the files that were not checked again.
 *
 * @param source the URI of the file, or null for a message that is about no file
 */
record JavacMessage(Diagnostic.Kind kind, String source, long position, long line, long column, long start, long end,
                    String code, String message) implements Diagnostic<JavaFileObject> {

    static JavacMessage of(Diagnostic<? extends JavaFileObject> d) {
        String source = d.getSource() == null ? null : Path.of(d.getSource().toUri()).toAbsolutePath().normalize().toUri().toString();
        return new JavacMessage(d.getKind(), source, d.getPosition(), d.getLineNumber(), d.getColumnNumber(), d.getStartPosition(),
                d.getEndPosition(), d.getCode(), d.getMessage(Locale.ROOT));
    }

    @Override
    public JavaFileObject getSource() {
        return source == null ? null : new SimpleJavaFileObject(URI.create(source), JavaFileObject.Kind.SOURCE) {};
    }

    @Override
    public Diagnostic.Kind getKind() {
        return kind;
    }

    @Override
    public long getPosition() {
        return position;
    }

    @Override
    public long getStartPosition() {
        return start;
    }

    @Override
    public long getEndPosition() {
        return end;
    }

    @Override
    public long getLineNumber() {
        return line;
    }

    @Override
    public long getColumnNumber() {
        return column;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getMessage(Locale locale) {
        return message;
    }
}

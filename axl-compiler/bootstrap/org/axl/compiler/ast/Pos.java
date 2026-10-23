package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;

/** A 1-based line and column in an .axl file. */
@NullMarked public record Pos(int line, int column) {
    public Pos withLine(int line) {
        return new Pos(line, column);
    }
    public Pos withColumn(int column) {
        return new Pos(line, column);
    }
}

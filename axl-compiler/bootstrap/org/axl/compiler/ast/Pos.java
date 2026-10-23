package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;

/** A 1-based line and column in an .axl file. */
@NullMarked public record Pos(int line, int column) {
    /**
     * Returns a copy with {@code line} set to the given value.
     *
     * @param line the new value
     * @return the copy
     */
    public Pos withLine(int line) {
        return new Pos(line, column);
    }
    /**
     * Returns a copy with {@code column} set to the given value.
     *
     * @param column the new value
     * @return the copy
     */
    public Pos withColumn(int column) {
        return new Pos(line, column);
    }
}

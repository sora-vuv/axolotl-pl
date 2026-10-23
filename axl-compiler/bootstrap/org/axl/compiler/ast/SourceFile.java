package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;

/**
 * packageName is null when the file has no package clause.
 * @param docs The text of each doc comment by where the declaration it documents starts.
 */
@NullMarked public record SourceFile(
        String path,
        String className,
        @Nullable Pos packagePos,
        @Nullable String packageName,
        List<Import> imports,
        List<Decl> decls,
        Map<Pos, String> docs) {
    /** Creates the record, checking the values of its fields. */
    public SourceFile {
        Nulls.param(path, "path");
        Nulls.param(className, "className");
        Nulls.elements(imports, "imports");
        Nulls.elements(decls, "decls");
        Nulls.entries(docs, "docs", true, true);
    }
    /**
     * Returns a copy with {@code path} set to the given value.
     *
     * @param path the new value
     * @return the copy
     */
    public SourceFile withPath(String path) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    /**
     * Returns a copy with {@code className} set to the given value.
     *
     * @param className the new value
     * @return the copy
     */
    public SourceFile withClassName(String className) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    /**
     * Returns a copy with {@code packagePos} set to the given value.
     *
     * @param packagePos the new value
     * @return the copy
     */
    public SourceFile withPackagePos(@Nullable Pos packagePos) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    /**
     * Returns a copy with {@code packageName} set to the given value.
     *
     * @param packageName the new value
     * @return the copy
     */
    public SourceFile withPackageName(@Nullable String packageName) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    /**
     * Returns a copy with {@code imports} set to the given value.
     *
     * @param imports the new value
     * @return the copy
     */
    public SourceFile withImports(List<Import> imports) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    /**
     * Returns a copy with {@code decls} set to the given value.
     *
     * @param decls the new value
     * @return the copy
     */
    public SourceFile withDecls(List<Decl> decls) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    /**
     * Returns a copy with {@code docs} set to the given value.
     *
     * @param docs the new value
     * @return the copy
     */
    public SourceFile withDocs(Map<Pos, String> docs) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
}

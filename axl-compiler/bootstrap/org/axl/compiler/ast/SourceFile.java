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
    public SourceFile {
        Nulls.param(path, "path");
        Nulls.param(className, "className");
        Nulls.elements(imports, "imports");
        Nulls.elements(decls, "decls");
        Nulls.entries(docs, "docs", true, true);
    }
    public SourceFile withPath(String path) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public SourceFile withClassName(String className) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public SourceFile withPackagePos(@Nullable Pos packagePos) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public SourceFile withPackageName(@Nullable String packageName) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public SourceFile withImports(List<Import> imports) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public SourceFile withDecls(List<Decl> decls) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
    public SourceFile withDocs(Map<Pos, String> docs) {
        return new SourceFile(path, className, packagePos, packageName, imports, decls, docs);
    }
}

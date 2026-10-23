package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

/** `annotations` are those of a type argument, as in `List<@NotBlank String>`, which Java calls type-use annotations. */
@NullMarked public record TypeRef(Pos pos, String name, List<TypeRef> args, boolean nullable, List<Decl.Annotation> annotations) {
    public TypeRef {
        Nulls.param(pos, "pos");
        Nulls.param(name, "name");
        Nulls.elements(args, "args");
        Nulls.elements(annotations, "annotations");
    }
    public TypeRef withPos(Pos pos) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    public TypeRef withName(String name) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    public TypeRef withArgs(List<TypeRef> args) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    public TypeRef withNullable(boolean nullable) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    public TypeRef withAnnotations(List<Decl.Annotation> annotations) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    /** The name of the type argument `*`, Java's `?`. */
    public static final String ANY = "*";
}

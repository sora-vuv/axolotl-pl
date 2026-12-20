package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

/** {@code annotations} are those of a type argument, as in {@code List<@NotBlank String>}, which Java calls type-use annotations. */
@NullMarked public record TypeRef(Pos pos, String name, List<TypeRef> args, boolean nullable, List<Decl.Annotation> annotations) {
    /** Creates the record, checking the values of its fields. */
    public TypeRef {
        Nulls.param(pos, "pos");
        Nulls.param(name, "name");
        Nulls.elements(args, "args");
        Nulls.elements(annotations, "annotations");
    }
    /**
     * Returns a copy with {@code pos} set to the given value.
     *
     * @param pos the new value
     * @return the copy
     */
    public TypeRef withPos(Pos pos) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    /**
     * Returns a copy with {@code name} set to the given value.
     *
     * @param name the new value
     * @return the copy
     */
    public TypeRef withName(String name) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    /**
     * Returns a copy with {@code args} set to the given value.
     *
     * @param args the new value
     * @return the copy
     */
    public TypeRef withArgs(List<TypeRef> args) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    /**
     * Returns a copy with {@code nullable} set to the given value.
     *
     * @param nullable the new value
     * @return the copy
     */
    public TypeRef withNullable(boolean nullable) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    /**
     * Returns a copy with {@code annotations} set to the given value.
     *
     * @param annotations the new value
     * @return the copy
     */
    public TypeRef withAnnotations(List<Decl.Annotation> annotations) {
        return new TypeRef(pos, name, args, nullable, annotations);
    }
    /** The name of the type argument `*`, Java's `?`. */
    public static final String ANY = "*";
}

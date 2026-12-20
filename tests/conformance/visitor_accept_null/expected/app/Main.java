package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.PrimitiveType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.SimpleTypeVisitor8;

@NullMarked public final class Main {
    private Main() {}
    public static final class Describer extends SimpleTypeVisitor8<String, @Nullable Void> {
        @Override public String visitPrimitive(PrimitiveType t, @Nullable Void p) {
            Nulls.param(t, "t");
            return "primitive";
        }
        @Override public @Nullable String visitArray(ArrayType t, @Nullable Void p) {
            Nulls.param(t, "t");
            return "array of " + t.getComponentType().accept(this, p);
        }
    }
    public static @Nullable String describe(TypeMirror mirror) {
        Nulls.param(mirror, "mirror");
        return mirror.accept(new Describer(), null);
    }
    public static @Nullable String describeVia(TypeMirror mirror) {
        Nulls.param(mirror, "mirror");
        return new Describer().visit(mirror);
    }
}

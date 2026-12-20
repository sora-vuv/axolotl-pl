package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.function.Function;

@NullMarked public final class TypeArgumentCall {
    private TypeArgumentCall() {}
    public static void main(String[] args) {
        final var f = Function.<String>identity();
        System.out.println(f.apply("x"));
    }
}

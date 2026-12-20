package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var signer = new Signer();
        System.out.println(signer.bare("a"));
        System.out.println(signer.viaThis("b"));
        System.out.println(signer.DERToJOSE("c"));
        System.out.println(signer.inherited("d"));
        System.out.println(signer.created());
        System.out.println(signer.Widget(3));
    }
}

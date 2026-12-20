package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Signer implements Base, Jose {
    public String DERToJOSE(String s) {
        Nulls.param(s, "s");
        return s + "!";
    }
    @Override public String JOSEToDER(String s) {
        Nulls.param(s, "s");
        return "<" + s + ">";
    }
    public String Widget(int n) {
        return "method " + n;
    }
    public String bare(String s) {
        Nulls.param(s, "s");
        return DERToJOSE(s);
    }
    public String viaThis(String s) {
        Nulls.param(s, "s");
        return this.DERToJOSE(s);
    }
    public String inherited(String s) {
        Nulls.param(s, "s");
        return Wrap(s) + this.Wrap(s) + JOSEToDER(s) + this.JOSEToDER(s);
    }
    public String lambda(String s) {
        Nulls.param(s, "s");
        return Nulls.or(Nulls.first(List.of(s).stream().map(Nulls.asGiven(it -> DERToJOSE(it))).iterator()), () -> "");
    }
    public int created() {
        return new Widget(2).size();
    }
}

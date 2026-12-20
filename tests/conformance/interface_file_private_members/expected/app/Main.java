package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        System.out.println(Ruler.feet().length());
        System.out.println(Ruler.doubled(new Ruler.Metre(3)));
        System.out.println(new Ruler.Metre(2).twin(new Ruler.Metre(4)));
        System.out.println(Ruler.compare());
    }
}

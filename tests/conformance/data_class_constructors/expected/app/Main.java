package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        System.out.println(new Policy(1, "a").describe());
        System.out.println(new Policy(2).describe());
        System.out.println(new Policy("c").describe());
        System.out.println(new Policy(3, "d", 40L).describe());
        System.out.println(new Policy(4, null).describe());
        System.out.println(new Policy(5).seconds().describe());
        System.out.println(new Policy(6).withTimeoutMillis(7L).describe());
        System.out.println(new Box<String>("a").count());
        System.out.println(new Box<String>("a", 4).count());
        System.out.println(new Box<String>("a", "b", "c").count());
        System.out.println(JavaCaller.describeAll());
        System.out.println(JavaCaller.nulls());
    }
}

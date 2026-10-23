package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import marked.Names;
import support.Slugs;

@NullMarked public final class Main {
    private Main() {}
    public static final String GREETING = Slugs.slug("Hi There");
    public static void main(String[] args) {
        System.out.println(GREETING);
        final var slug = Slugs.slug(" Hello World ");
        System.out.println(slug.length());
        System.out.println(Slugs.SEPARATOR.length());
        Slugs.each("a bb", word -> System.out.println(word.length()));
        System.out.println(Names.first("Ada Lovelace").length());
        final var $t1 = Nulls.map(Names.nickname("Lovelace"), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, 0));
    }
}

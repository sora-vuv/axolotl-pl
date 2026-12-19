package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

@NullMarked public final class Main {
    private Main() {}
    public static List<String> titles(String xml) {
        Nulls.param(xml, "xml");
        final var factory = DocumentBuilderFactory.newInstance();
        final var doc = Attempts.orThrow(() -> factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml))), e -> new IllegalStateException(e));
        final var nodes = doc.getElementsByTagName("title");
        final var titles = new ArrayList<String>();
        final var $t1 = Nulls.bound(nodes.getLength());
        for (var i = Math.min(0, $t1); i < $t1; i++) {
            final var node = nodes.item(i);
            if (node instanceof Element node$1) {
                titles.add(node$1.getAttribute("lang") + ": " + Nulls.or(node$1.getTextContent(), () -> "").trim());
            }
        }
        return titles;
    }
    public static Thread runs() {
        final var thread = Thread.ofVirtual().name("worker").start(() -> System.out.println("running"));
        try {
            thread.join();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("interrupted");
        }
        return thread;
    }
    public static void main(String[] args) {
        System.out.println(titles("<books><title lang='en'>Axolotl</title><title lang='de'> Molch </title></books>"));
        System.out.println(runs().isAlive());
    }
}

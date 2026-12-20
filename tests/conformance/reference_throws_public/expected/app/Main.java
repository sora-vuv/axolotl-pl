package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.other.Calls;
import static app.Web.once;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var web = new Web();
        final var controller = new Controller(1L);
        web.get("/slow", controller::slow);
        web.get("/read", controller::read);
        web.get("/plain", controller::plain);
        System.out.println(web.call("/slow"));
        System.out.println(web.call("/read"));
        System.out.println(web.call("/plain"));
        System.out.println(once("/once", controller::slow));
        Calls.direct(controller);
    }
}

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.nio.file.Files;
import java.nio.file.Path;

@NullMarked public final class Controller {
    public final long delay;
    public Controller(long delay) {
        this.delay = delay;
    }
    public void slow(String ctx) throws java.lang.InterruptedException {
        Nulls.param(ctx, "ctx");
        Thread.sleep(delay);
        System.out.println("slept for " + ctx);
    }
    public void read(String ctx) throws java.io.IOException {
        Nulls.param(ctx, "ctx");
        System.out.println(Files.readString(Path.of("/no/such/file" + ctx)));
    }
    public void plain(String ctx) {
        Nulls.param(ctx, "ctx");
        System.out.println("plain " + ctx);
    }
}

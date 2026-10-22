package lib;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Items {
    private Items() {}
    public static Item item() {
        return new Item();
    }
}

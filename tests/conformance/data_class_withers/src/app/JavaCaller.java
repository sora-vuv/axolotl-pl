package app;

public final class JavaCaller {
    private JavaCaller() {}

    public static Main.Player hurt(Main.Player p) {
        Main.Player hurt = p.withHp(p.hp() - 1);
        try {
            hurt.withRoom(null);
        } catch (NullPointerException e) {
            return hurt.withNote(e.getMessage());
        }
        return hurt;
    }
}

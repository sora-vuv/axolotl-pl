package legacy;

public final class Legacy {
    private Legacy() {}

    public static Integer number(int n) {
        return n > 0 ? n : null;
    }
}

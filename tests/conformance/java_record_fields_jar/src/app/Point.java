package app;

public record Point(int x, String label) {
    public int twice() {
        return 2 * x;
    }
}

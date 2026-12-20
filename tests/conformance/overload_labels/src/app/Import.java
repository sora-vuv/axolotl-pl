package app;

public class Import {
    public record Row(int subtotal, int vat, String currency) {}
    public static void audit() {
        var r = new Row(100, 20, "EUR");
        var c = Main.convert(r);
        System.out.println(r);
        System.out.println(c);
        System.out.println(c.withNet(c.net() - 5));
    }
}

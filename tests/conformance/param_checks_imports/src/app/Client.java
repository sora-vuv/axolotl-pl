package app;

public final class Client {
    public static void main(String[] args) {
        System.out.println(Shipping.valid("12345") + " " + Shipping.mixed("invalid") + " "
                + new Gate("12345").valid("12345") + " " + Local.valid("12345"));
        expect(() -> Shipping.valid(null));
        expect(() -> new Shipping.Parcel(null));
        expect(() -> new Shipping.Parcel("12345").same(null));
        expect(() -> Shipping.throughField(null));
        expect(() -> Shipping.mixed(null));
        expect(() -> Shipping.hidden(null));
        expect(() -> Local.valid(null));
        expect(() -> new Gate(null));
        expect(() -> new Gate("12345").valid(null));
        expect(() -> Shipping.qualified(null));
    }

    private static void expect(Runnable action) {
        try {
            action.run();
            System.out.println("no check");
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }
}

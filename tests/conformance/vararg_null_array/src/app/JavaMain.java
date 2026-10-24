package app;

public final class JavaMain {
    public static void main(String[] args) {
        Tally tally = new Tally();
        System.out.println(tally.count((String[]) null));
        System.out.println(tally.count());
        System.out.println(tally.count("a", "b"));
        System.out.println(tally.countNullable((String[]) null));
        System.out.println(tally.countNullable("a", null));
        System.out.println(tally.sum((int[]) null));
        System.out.println(tally.sum(1, 2));
        System.out.println("[" + tally.join((String[]) null) + "]");
        System.out.println(new Tags((String[]) null).size());
        try {
            tally.count("a", null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }
}

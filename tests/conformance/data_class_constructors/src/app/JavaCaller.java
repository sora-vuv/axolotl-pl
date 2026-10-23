package app;

/** A caller compiled against version 1.0 of Policy keeps working: the record has its old constructors. */
public final class JavaCaller {
    @SuppressWarnings("deprecation")
    public static String describeAll() {
        return new Policy(2, "a").describe() + " " + new Policy(5).describe() + " " + new Policy("b").describe() + " "
                + new Policy(4, "c", 9L).describe() + " " + new Box<>("x", "y").count();
    }

    public static String nulls() {
        try {
            return new Policy(3, "d").label() + new Box<String>((String) null);
        } catch (NullPointerException e) {
            return e.getMessage();
        }
    }

    private JavaCaller() {
    }
}

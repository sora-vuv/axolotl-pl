package app;

public final class ZipCodes {
    public static final boolean accepts = true;

    public static boolean check(String zip) {
        return zip != null && zip.matches("[0-9]{5}");
    }

    public static boolean accepts(String zip) {
        return check(zip);
    }

    public static boolean requireNonNull(String zip) {
        return check(zip);
    }

    public static boolean verify(String zip) {
        return check(zip);
    }
}

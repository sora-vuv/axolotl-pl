package app;

public class Base {
    protected boolean requireNonNull(String zip) {
        return ZipCodes.check(zip);
    }
}

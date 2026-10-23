package lib;

// A library without nullness annotations, which strict mode does not trust.
public class Reader {
    public static String read(String text) throws java.io.IOException {
        return text;
    }
}

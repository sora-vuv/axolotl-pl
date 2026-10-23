package lib;

/** A library without nullness annotations whose functions may be called with null. */
public final class Convert {
    private Convert() {}

    public interface Converter<T> {
        T apply(String text);
    }

    public static <T> T convert(String text, Converter<T> converter) {
        return converter.apply(text);
    }

    public static String failure(Converter<?> converter) {
        try {
            converter.apply(null);
            return "no failure";
        } catch (NullPointerException e) {
            return e.getMessage();
        }
    }
}

package lib;

public class Rows {

    public static Rows current() {
        return new Rows();
    }

    public String getString(String column) {
        return column;
    }

    public String getString(int column) {
        return "";
    }

    public static java.util.List<String> names() {
        return java.util.List.of();
    }
}

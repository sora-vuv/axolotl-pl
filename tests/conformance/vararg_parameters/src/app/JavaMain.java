package app;

import java.util.List;

public final class JavaMain {
    public static void main(String[] args) {
        Main.main(new String[0]);
        System.out.println(Strings.join("-", "a", "b"));
        System.out.println(Strings.join("-", new String[] {"c", "d"}));
        System.out.println(Strings.sum(1, 2, 3));
        List<List<String>> nested = Strings.listOf(List.of("a"), List.of("b"));
        System.out.println(nested);
        System.out.println(new Strings.Box<List<String>>(List.of("x"), List.of("y")).plus(List.of("z")));
        System.out.println(new Strings.Tags("p", "q").names);
        System.out.println(Strings.count("a", null));
        Strings.Shout java = words -> String.join("/", words);
        System.out.println(java.twice("j", "k"));
        System.out.println(Strings.lengths("ab", "c") + " " + parameterName());
        expectNull(() -> Strings.join("-", "a", null));
        expectNull(() -> new Strings.Tags("a", null));
        // A null array is no values.
        System.out.println("[" + Strings.join("-", (String[]) null) + "] " + Strings.sum((int[]) null) + " " +
            Strings.count((String[]) null));
    }

    /** A vararg parameter keeps the name it has in Axolotl, which Javadoc and Kotlin callers see. */
    private static String parameterName() {
        try {
            return Strings.class.getMethod("lengths", String[].class).getParameters()[0].getName();
        } catch (NoSuchMethodException e) {
            return e.toString();
        }
    }

    private static void expectNull(Runnable call) {
        try {
            call.run();
            System.out.println("no exception");
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }
}

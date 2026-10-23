package picocli;

import java.io.PrintWriter;

public class CommandLine {

    public PrintWriter getOut() {
        return new PrintWriter(System.out);
    }

    public PrintWriter getErr() {
        return new PrintWriter(System.err);
    }

    public Help.ColorScheme getColorScheme() {
        return new Help.ColorScheme();
    }

    public static class Help {
        public static class ColorScheme {
            public String errorText(String text) {
                return text;
            }
        }
    }

    public static class Model {
        public static class CommandSpec {
            public CommandLine commandLine() {
                return null;
            }
        }
    }
}

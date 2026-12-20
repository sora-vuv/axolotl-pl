package app;

import java.util.List;
import java.util.stream.Stream;

public final class Client {
    static String read(String row) {
        if (row.equals("unread")) throw new IllegalStateException("unexpected read");
        return row;
    }

    private static Stream<String> lines(String... rows) {
        return Stream.of(rows).map(Client::read).onClose(() -> System.out.println("closed"));
    }

    public static void main(String[] args) {
        try (var input = lines("1", "bad", "unread")) {
            System.out.println(Rows.direct(input));
        }
        System.out.println(Rows.cleaned(lines("  ", " 2 ", " bad ", "unread")));
        System.out.println(Rows.cleaned(lines("unread", "bad")));
        System.out.println(Rows.cleaned(lines(" 4 ", "", " 2 ")));
        System.out.println(Rows.cleaned(lines()));
        System.out.println(Rows.fromList(List.of("1", "bad", "unread")));
        System.out.println(Rows.fromList(List.of("2", "3")));
    }
}

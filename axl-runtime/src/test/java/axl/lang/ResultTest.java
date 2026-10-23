package axl.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ResultTest {

    @Test
    void flatMapChainsAnOkAndKeepsAnErr() {
        Result<Integer, CharSequence> ok = new Ok<>(2);
        Result<Integer, CharSequence> err = new Err<>("first");
        assertEquals(new Ok<>("2!"), ok.flatMap(n -> new Ok<String, String>(n + "!")));
        assertEquals(new Err<>("second"), ok.flatMap(n -> new Err<String, String>("second")));
        assertEquals(new Err<>("first"), err.flatMap(n -> new Ok<String, String>(n + "!")));
    }

    @Test
    void exhaustiveSwitchNeedsNoDefault() {
        assertEquals("ok 1", describe(new Ok<>(1)));
        assertEquals("fail x", describe(new Err<>("x")));
    }

    private static String describe(Result<Integer, String> r) {
        return switch (r) {
            case Ok<Integer, String>(var v) -> "ok " + v;
            case Err<Integer, String>(var e) -> "fail " + e;
        };
    }
}

package axl.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.jspecify.annotations.Nullable;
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
    void getOrNullGivesTheValueOrNull() {
        Result<String, Integer> ok = new Ok<>("v");
        Result<String, Integer> err = new Err<>(1);
        assertEquals("v", ok.getOrNull());
        assertNull(err.getOrNull());
        Result<@Nullable String, Integer> okNull = new Ok<>(null);
        assertNull(okNull.getOrNull());
        assertTrue(okNull.isOk());
    }

    @Test
    void orElseThrowGivesTheValueOfAnOk() {
        Result<String, Exception> ok = new Ok<>("v");
        assertEquals("v", ok.orElseThrow());
    }

    @Test
    void orElseThrowThrowsAnUncheckedErrorItself() {
        IllegalStateException unchecked = new IllegalStateException("e");
        Result<String, IllegalStateException> err = new Err<>(unchecked);
        assertSame(unchecked, assertThrows(IllegalStateException.class, err::orElseThrow));
        StackOverflowError error = new StackOverflowError();
        Result<String, Error> failed = new Err<>(error);
        assertSame(error, assertThrows(StackOverflowError.class, failed::orElseThrow));
        // Typed as the supertype, the error is still thrown as what it is.
        Result<String, Exception> asException = new Err<>(unchecked);
        assertSame(unchecked, assertThrows(IllegalStateException.class, asException::orElseThrow));
    }

    @Test
    void orElseThrowWrapsACheckedExceptionWithoutAThrowsClause() {
        java.io.IOException io = new java.io.IOException("io");
        Result<String, java.io.IOException> err = new Err<>(io);
        ErrException thrown = assertThrows(ErrException.class, err::orElseThrow);
        assertSame(io, thrown.error());
        assertSame(io, thrown.getCause());
        assertEquals("Result is an Err: java.io.IOException: io", thrown.getMessage());
    }

    @Test
    void orElseThrowCarriesAnErrorThatIsNoException() {
        Result<String, String> err = new Err<>("bad input");
        ErrException thrown = assertThrows(ErrException.class, err::orElseThrow);
        assertEquals("bad input", thrown.error());
        assertNull(thrown.getCause());
        assertEquals("Result is an Err: bad input", thrown.getMessage());
        Result<String, @Nullable String> nothing = new Err<>(null);
        ErrException none = assertThrows(ErrException.class, nothing::orElseThrow);
        assertNull(none.error());
    }

    @Test
    void foldCallsOnlyTheFunctionOfTheCase() {
        Result<Integer, String> ok = new Ok<>(2);
        Result<Integer, String> err = new Err<>("e");
        assertEquals("ok 2", ok.fold(n -> "ok " + n, e -> { throw new AssertionError(); }));
        assertEquals("err e", err.fold(n -> { throw new AssertionError(); }, e -> "err " + e));
        // The functions may give a supertype of the result.
        CharSequence text = ok.<CharSequence>fold(n -> "n", e -> new StringBuilder(e));
        assertEquals("n", text.toString());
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

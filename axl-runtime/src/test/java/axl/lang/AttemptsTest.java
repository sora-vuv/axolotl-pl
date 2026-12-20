package axl.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class AttemptsTest {

    @Test
    void attemptWrapsValueInOk() {
        Result<Integer, String> r = Attempts.attempt(() -> 42, Exception::getMessage);
        assertEquals(new Ok<>(42), r);
    }

    @Test
    void attemptCatchesCheckedAndUncheckedExceptions() {
        Result<Integer, String> checked = Attempts.attempt(() -> { throw new java.io.IOException("io"); }, Exception::getMessage);
        Result<Integer, String> unchecked = Attempts.attempt(() -> Integer.parseInt("x"), e -> e.getClass().getSimpleName());
        assertEquals(new Err<>("io"), checked);
        assertEquals(new Err<>("NumberFormatException"), unchecked);
    }

    @Test
    void mayThrowOnlyLetsACatchOfTheClassCompile() throws java.io.IOException {
        String caught = "none";
        try {
            Attempts.mayThrow(java.io.IOException.class);
        } catch (java.io.IOException e) {
            caught = "io";
        }
        assertEquals("none", caught);
    }

    @Test
    void attemptDoesNotCatchErrors() {
        assertThrows(StackOverflowError.class,
                () -> Attempts.attempt(() -> { throw new StackOverflowError(); }, Exception::getMessage));
    }

    @Test
    void attemptKeepsTheInterrupt() {
        Thread.currentThread().interrupt();
        Result<Integer, String> slept = Attempts.attempt(() -> { Thread.sleep(10_000L); return 1; }, Exception::getMessage);
        assertTrue(slept.isErr());
        assertTrue(Thread.interrupted());
        Thread.currentThread().interrupt();
        assertThrows(IllegalStateException.class,
                () -> Attempts.orThrow(() -> { Thread.sleep(10_000L); return 1; }, IllegalStateException::new));
        assertTrue(Thread.interrupted());
    }

    @Test
    void attemptOfAClassCatchesOnlyThatClass() {
        Result<Integer, String> io = Attempts.attempt(() -> { throw new java.io.FileNotFoundException("f"); }, e -> "io " + e.getMessage(),
                java.io.IOException.class);
        assertEquals(new Err<>("io f"), io);
        assertThrows(NumberFormatException.class,
                () -> Attempts.attempt(() -> Integer.parseInt("x"), e -> "io", java.io.IOException.class));
        assertEquals(new Ok<>(3), Attempts.attempt(() -> 3, java.io.IOException::getMessage, java.io.IOException.class));
        assertThrows(java.io.UncheckedIOException.class, () -> Attempts.orThrow(() -> { throw new java.io.IOException("io"); },
                java.io.UncheckedIOException::new, java.io.IOException.class));
        assertThrows(IllegalArgumentException.class, () -> Attempts.orThrow(() -> { throw new IllegalArgumentException(); },
                java.io.UncheckedIOException::new, java.io.IOException.class));
        Thread.currentThread().interrupt();
        Result<Integer, String> slept = Attempts.attempt(() -> { Thread.sleep(10_000L); return 1; }, Exception::getMessage,
                InterruptedException.class);
        assertTrue(slept.isErr());
        assertTrue(Thread.interrupted());
    }

    @Test
    void mappedValueReadsSubtypesAndKeepsNulls() {
        Result<Integer, String> item = new Ok<>(42);
        assertEquals(42, Attempts.<Number>mappedValue(item));
        assertNull(Attempts.<String>mappedValue(new Ok<String, String>(null)));
        assertThrows(IllegalStateException.class, () -> Attempts.mappedValue(new Err<Integer, String>("bad")));
    }

    @Test
    void unwrapOnErrThrows() {
        assertThrows(IllegalStateException.class, () -> Attempts.unwrap(new Err<Integer, String>("e")));
    }

    @Test
    void propagateOnOkThrows() {
        assertThrows(IllegalStateException.class, () -> Attempts.propagate(new Ok<Integer, String>(1)));
    }

    @Test
    void propagateKeepsErrorWithNewValueType() {
        Result<String, String> r = Attempts.propagate(new Err<Integer, String>("e"));
        assertTrue(r.isErr());
        assertEquals(new Err<>("e"), r);
    }

    @Test
    void propagateWidensErrorType() {
        Result<String, CharSequence> r = Attempts.propagate(new Err<Integer, String>("e"));
        assertEquals(new Err<>("e"), r);
    }

    @Test
    void passOnThrowsWhatItIsGivenAlsoWhenChecked() {
        assertThrows(java.io.IOException.class, () -> Attempts.passOn(new java.io.IOException("io")));
        assertThrows(IllegalArgumentException.class, () -> Attempts.passOn(new IllegalArgumentException()));
    }

    @Test
    void unwrapReadsAnOkAndUnwrapErrorAnErr() {
        assertEquals(1, Attempts.unwrap(new Ok<Integer, String>(1)));
        assertEquals("e", Attempts.unwrapError(new Err<Integer, String>("e")));
        assertThrows(IllegalStateException.class, () -> Attempts.unwrapError(new Ok<Integer, String>(1)));
    }

    // Code compiled by 0.3.0 calls these on Result; they stay until 0.5.0 and delegate to Attempts.
    @Test
    @SuppressWarnings("removal")
    void theStaticMethodsOfResultThatEarlierVersionsCalledStillWork() {
        Set<String> signatures = new TreeSet<>();
        for (Method m : Result.class.getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers())) {
                assertTrue(m.isAnnotationPresent(Deprecated.class), m.toString());
                assertTrue(m.getAnnotation(Deprecated.class).forRemoval(), m.toString());
                signatures.add(m.getName() + Arrays.stream(m.getParameterTypes()).map(Class::getSimpleName).toList());
            }
        }
        assertEquals(new TreeSet<>(List.of("attempt[ThrowingSupplier, Function]",
                "attempt[ThrowingCall, Function, Class]", "orThrow[ThrowingSupplier, Function]",
                "orThrow[ThrowingCall, Function, Class]", "mayThrow[Class]", "passOn[Throwable]", "unwrap[Result]",
                "unwrapError[Result]", "propagate[Result]")), signatures);
        assertEquals(new Ok<>(42), Result.attempt(() -> 42, Exception::getMessage));
        assertEquals(new Err<>("io"), Result.attempt(() -> { throw new java.io.IOException("io"); }, Exception::getMessage));
        assertEquals(new Err<>("io f"), Result.attempt(() -> { throw new java.io.FileNotFoundException("f"); },
                e -> "io " + e.getMessage(), java.io.IOException.class));
        assertEquals(3, Result.orThrow(() -> 3, IllegalStateException::new));
        assertThrows(IllegalStateException.class, () -> Result.orThrow(() -> { throw new java.io.IOException(); },
                IllegalStateException::new));
        assertEquals(3, Result.orThrow(() -> 3, IllegalStateException::new, java.io.IOException.class));
        assertThrows(java.io.IOException.class, () -> Result.passOn(new java.io.IOException()));
        assertEquals(1, Result.unwrap(new Ok<Integer, String>(1)));
        assertEquals("e", Result.unwrapError(new Err<Integer, String>("e")));
        assertEquals(new Err<>("e"), Result.<Integer, String, String>propagate(new Err<Integer, String>("e")));
        assertThrows(IllegalStateException.class, () -> Result.propagate(new Ok<Integer, String>(1)));
    }
}

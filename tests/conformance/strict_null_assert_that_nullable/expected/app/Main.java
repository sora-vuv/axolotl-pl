package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

@NullMarked public final class Main {
    private Main() {}
    public static @Nullable String subject(String token) {
        Nulls.param(token, "token");
        return (token.isEmpty() ? null : token);
    }
    public static void main(String[] args) {
        assertThat(subject(""), is(nullValue()));
        assertThat("subject is empty", subject(""), is(nullValue()));
        org.junit.Assert.assertThat(subject(""), is(nullValue()));
        System.out.println("matched");
    }
}

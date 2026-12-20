package com.auth0.jwt;

import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.*;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.Verification;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.ExpectedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Date;
import java.util.function.BiPredicate;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;

/**
 * The tests of JWTVerifierTest that pass null where Axolotl writes no null: a null array to a method with varargs,
 * {@code (String[]) null}, and a null name to a method whose parameter is not nullable. They stay in Java.
 */
public class JWTVerifierNullArraysTest {

    private final Clock mockNow = Clock.fixed(Instant.ofEpochSecond(1477592), ZoneId.of("UTC"));
    private final Clock mockOneSecondEarlier = Clock.offset(mockNow, Duration.ofSeconds(-1));
    private final Clock mockOneSecondLater = Clock.offset(mockNow, Duration.ofSeconds(1));

    @Rule
    public ExpectedException exception = ExpectedException.none();

    @Test
    public void shouldValidateIssuer() {
        String token = "eyJhbGciOiJIUzI1NiIsImN0eSI6IkpXVCJ9.eyJpc3MiOiJhdXRoMCJ9.mZ0m_N1J4PgeqWmi903JuUoDRZDBPB7HwkS4nVyWH1M";
        DecodedJWT jwt = JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withIssuer("auth0")
                .build()
                .verify(token);
        assertThat(jwt, is(notNullValue()));

        //  "iss": ["auth0", "okta"]
        IncorrectClaimException e = assertThrows(null, IncorrectClaimException.class, ()-> {
            String token1 = "eyJhbGciOiJIUzI1NiIsImN0eSI6IkpXVCJ9.eyJpc3MiOiJhdXRoMCJ9.mZ0m_N1J4PgeqWmi903JuUoDRZDBPB7HwkS4nVyWH1M";
            JWTVerifier.init(Algorithm.HMAC256("secret"))
                    .withIssuer((String[]) null)
                    .build()
                    .verify(token1);
        });

        assertThat(e.getClaimName(), is("iss"));
    }

    @Test
    public void shouldNotReplaceWhenMultipleChecksAreAdded() {
        JWTVerifier verifier = JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withAudience((String[]) null)
                .withAudience()
                .withAnyOfAudience((String[]) null)
                .withAnyOfAudience()
                .build();

        assertThat(verifier.expectedChecks.size(), is(7)); //3 extra mandatory checks exp, nbf, iat
    }

    @Test
    public void shouldNotRemoveClaimWhenPassingNull() {
        Algorithm algorithm = mock(Algorithm.class);
        JWTVerifier verifier = JWTVerifier.init(algorithm)
                .withIssuer("iss")
                .withIssuer((String) null)
                .build();

        assertThat(verifier.expectedChecks, is(notNullValue()));
        assertThat(verifier.expectedChecks.size(), is(5));

        verifier = JWTVerifier.init(algorithm)
                .withIssuer("iss")
                .withIssuer((String[]) null)
                .build();

        assertThat(verifier.expectedChecks, is(notNullValue()));
        assertThat(verifier.expectedChecks.size(), is(5));
    }

    @Test
    public void shouldNotRemoveIssuerWhenPassingNullReference() {
        Algorithm algorithm = mock(Algorithm.class);
        JWTVerifier verifier = JWTVerifier.init(algorithm)
                .withIssuer((String) null)
                .build();

        assertThat(verifier.expectedChecks, is(notNullValue()));
        assertThat(verifier.expectedChecks.size(), is(4));

        verifier = JWTVerifier.init(algorithm)
                .withIssuer((String[]) null)
                .build();

        assertThat(verifier.expectedChecks, is(notNullValue()));
        assertThat(verifier.expectedChecks.size(), is(4));

        verifier = JWTVerifier.init(algorithm)
                .withIssuer()
                .build();

        assertThat(verifier.expectedChecks, is(notNullValue()));
        assertThat(verifier.expectedChecks.size(), is(4));

        String emptyIss = "  ";
        verifier = JWTVerifier.init(algorithm)
                .withIssuer(emptyIss)
                .build();

        assertThat(verifier.expectedChecks, is(notNullValue()));
    }

    @Test
    public void shouldCheckForNullValuesInIssuer() {
        // iss = null
        String token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOm51bGx9.OoiCLipSfflWxkFX2rytvtwEiJ8eAL0opkdXY_ap0qA";
        DecodedJWT jwt = JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withIssuer((String) null)
                .withIssuer((String[]) null)
                .withIssuer()
                .build()
                .verify(token);
        assertThat(jwt, is(notNullValue()));
    }

    @Test
    public void shouldCheckForNullValuesInCustomClaims() {
        // jti = null
        String token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJjdXN0b20iOm51bGx9.inAuN3Q9UZ6WgbB63O43B1ero2MTqnfzzumr_5qYIls";
        DecodedJWT jwt = JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withClaim("custom", (Boolean) null)
                .withClaim("custom", (Integer) null)
                .withClaim("custom", (Long) null)
                .withClaim("custom", (Double) null)
                .withClaim("custom", (String) null)
                .withClaim("custom", (Date) null)
                .withClaim("custom", (Instant) null)
                .withClaim("custom", (BiPredicate<Claim, DecodedJWT>) null)
                .withArrayClaim("custom", (String[]) null)
                .withArrayClaim("custom", (Integer[]) null)
                .withArrayClaim("custom", (Long[]) null)
                .build()
                .verify(token);
        assertThat(jwt, is(notNullValue()));
    }

    @Test
    public void shouldCheckForNullValuesForAudience() {
        // aud = null
        String token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwiYXVkIjpudWxsfQ.bpPyquk3b8KepErKgTidjJ1ZwiOGuoTxam2_x7cElKI";
        DecodedJWT jwt = JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withAudience((String[]) null)
                .withAudience((String) null)
                .withAudience()
                .withAnyOfAudience((String[]) null)
                .withAnyOfAudience((String) null)
                .withAnyOfAudience()
                .build()
                .verify(token);
        assertThat(jwt, is(notNullValue()));
    }

    @Test
    public void shouldThrowOnNullCustomClaimName() {
        exception.expect(IllegalArgumentException.class);
        exception.expectMessage("The Custom Claim's name can't be null.");
        JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withClaim(null, "value");
    }

    @Test
    public void shouldThrowWhenVerifyingClaimPresenceWhenClaimNameIsNull() {
        exception.expect(IllegalArgumentException.class);
        exception.expectMessage("The Custom Claim's name can't be null.");

        JWTCreator.init()
                .withClaim("custom", "value")
                .sign(Algorithm.HMAC256("secret"));

        JWTVerifier.init(Algorithm.HMAC256("secret"))
                .withClaimPresence(null);
    }
}

package com.auth0.jwt;

import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.AlgorithmMismatchException;
import com.auth0.jwt.exceptions.IncorrectClaimException;
import com.auth0.jwt.exceptions.InvalidClaimException;
import com.auth0.jwt.exceptions.JWTCreationException;
import com.auth0.jwt.exceptions.JWTDecodeException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.exceptions.MissingClaimException;
import com.auth0.jwt.exceptions.SignatureVerificationException;
import com.auth0.jwt.exceptions.TokenExpiredException;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.RSAKeyProvider;
import com.auth0.jwt.interfaces.Verification;
import org.junit.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * What a Java user writes against the library: the examples of the upstream README and EXAMPLES.md, with the
 * checked results they print, and the exceptions a caller catches. This class is plain Java and does not change.
 */
public class JavaUserTest {

    @Test
    public void createsAndVerifiesATokenWithTheFluentBuilder() throws Exception {
        Algorithm algorithm = Algorithm.HMAC256("secret");
        Map<String, Object> headerMap = new HashMap<>();
        headerMap.put("kid", "k1");
        String token = JWT.create()
                .withHeader(headerMap)
                .withIssuer("auth0")
                .withSubject("user")
                .withAudience("a", "b")
                .withJWTId("id-1")
                .withClaim("string-claim", "string-value")
                .withClaim("number-claim", 42)
                .withClaim("long-claim", 42L)
                .withClaim("double-claim", 1.5)
                .withClaim("bool-claim", true)
                .withClaim("datetime-claim", Instant.ofEpochSecond(1700000000L))
                .withArrayClaim("array-claim", new String[]{"x", "y"})
                .withArrayClaim("int-array-claim", new Integer[]{1, 2})
                .withClaim("list-claim", Arrays.asList("p", "q"))
                .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(algorithm);

        JWTVerifier verifier = JWT.require(algorithm)
                .withIssuer("auth0")
                .acceptLeeway(1)
                .withClaim("number-claim", 42)
                .withClaimPresence("some-claim-that-just-needs-to-be-present-not")
                .build();
        try {
            verifier.verify(token);
            fail("the claim presence check should have failed");
        } catch (MissingClaimException e) {
            assertEquals("some-claim-that-just-needs-to-be-present-not", e.getClaimName());
        }

        DecodedJWT jwt = JWT.require(algorithm)
                .withIssuer("auth0", "other")
                .withAudience("a", "b")
                .withAnyOfAudience("b", "z")
                .withClaim("number-claim", 42)
                .withClaim("long-claim", 42L)
                .withClaim("bool-claim", true)
                .withClaim("string-claim", "string-value")
                .withClaim("datetime-claim", Instant.ofEpochSecond(1700000000L))
                .withClaim("string-claim", (claim, decodedJWT) -> "string-value".equals(claim.asString()) && decodedJWT.getIssuer() != null)
                .withArrayClaim("array-claim", "x")
                .withArrayClaim("int-array-claim", 1, 2)
                .build()
                .verify(token);
        assertEquals("auth0", jwt.getIssuer());
        assertEquals("user", jwt.getSubject());
        assertEquals(Arrays.asList("a", "b"), jwt.getAudience());
        assertEquals("id-1", jwt.getId());
        assertEquals("k1", jwt.getKeyId());
        assertEquals("JWT", jwt.getType());
        assertEquals("HS256", jwt.getAlgorithm());
        assertEquals("string-value", jwt.getClaim("string-claim").asString());
        assertEquals(Integer.valueOf(42), jwt.getClaim("number-claim").asInt());
        assertEquals(Double.valueOf(1.5), jwt.getClaim("double-claim").asDouble());
        assertEquals(Boolean.TRUE, jwt.getClaim("bool-claim").asBoolean());
        assertEquals(Instant.ofEpochSecond(1700000000L), jwt.getClaim("datetime-claim").asInstant());
        assertArrayEquals(new String[]{"x", "y"}, jwt.getClaim("array-claim").asArray(String.class));
        assertEquals(Arrays.asList("p", "q"), jwt.getClaim("list-claim").asList(String.class));
        assertTrue(jwt.getClaim("missing").isMissing());
        assertNull(jwt.getClaim("missing").asString());
        assertTrue(jwt.getClaims().containsKey("iss"));
        assertTrue(jwt.getExpiresAt().after(new Date()));
        assertTrue(jwt.getExpiresAtAsInstant().isAfter(Instant.now()));
        assertEquals(token, jwt.getToken());
        assertEquals(3, token.split("\\.").length);
    }

    @Test
    public void decodesWithoutVerifying() {
        String token = JWT.create().withIssuer("auth0").sign(Algorithm.none());
        DecodedJWT jwt = JWT.decode(token);
        assertEquals("auth0", jwt.getIssuer());
        assertEquals("", jwt.getSignature());
        DecodedJWT again = new JWT().decodeJwt(token);
        assertEquals(jwt.getPayload(), again.getPayload());
        try {
            JWT.decode("not.a.token.at.all");
            fail();
        } catch (JWTDecodeException e) {
            assertTrue(e.getMessage().contains("3 parts"));
        }
    }

    @Test
    public void theExceptionsHaveTheirHierarchyAndDetails() {
        Algorithm algorithm = Algorithm.HMAC256("secret");
        Clock clock = Clock.fixed(Instant.ofEpochSecond(2000), ZoneId.of("UTC"));
        String expired = JWT.create().withExpiresAt(Instant.ofEpochSecond(1000)).sign(algorithm);
        Verification verification = JWT.require(algorithm);
        try {
            ((JWTVerifier.BaseVerification) verification).build(clock).verify(expired);
            fail();
        } catch (TokenExpiredException e) {
            assertEquals(Instant.ofEpochSecond(1000), e.getExpiredOn());
            assertTrue(e instanceof JWTVerificationException);
        }

        String token = JWT.create().withIssuer("auth0").sign(algorithm);
        try {
            JWT.require(algorithm).withIssuer("someone else").build().verify(token);
            fail();
        } catch (IncorrectClaimException e) {
            InvalidClaimException asParent = e;
            assertEquals("iss", e.getClaimName());
            assertEquals("auth0", e.getClaimValue().asString());
            assertTrue(asParent instanceof JWTVerificationException);
        }
        try {
            JWT.require(Algorithm.HMAC256("another secret")).build().verify(token);
            fail();
        } catch (SignatureVerificationException e) {
            assertTrue(e.getMessage().endsWith("HmacSHA256"));
        }
        try {
            JWT.require(Algorithm.HMAC512("secret")).build().verify(token);
            fail();
        } catch (AlgorithmMismatchException e) {
            JWTVerificationException parent = e;
            assertTrue(parent.getMessage().contains("doesn't match"));
        }
        try {
            JWT.create().sign((Algorithm) null);
            fail();
        } catch (IllegalArgumentException e) {
            assertEquals("The Algorithm cannot be null.", e.getMessage());
        }
        try {
            JWT.create().withClaim("x", new HashMap<String, Object>() {{ put("k", new Object()); }}).sign(algorithm);
            fail();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().startsWith("Expected map"));
        }
        // JWTCreationException is the parent of SignatureGenerationException
        try {
            JWT.create().sign(Algorithm.RSA256(new RSAKeyProvider() {
                @Override
                public RSAPublicKey getPublicKeyById(String keyId) {
                    return null;
                }

                @Override
                public RSAPrivateKey getPrivateKey() {
                    return null;
                }

                @Override
                public String getPrivateKeyId() {
                    return null;
                }
            }));
            fail();
        } catch (JWTCreationException e) {
            assertEquals(com.auth0.jwt.exceptions.SignatureGenerationException.class, e.getClass());
        }
    }

    @Test
    public void aKeyProviderAndACustomAlgorithmAreImplementedInJava() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        RSAKeyProvider provider = new RSAKeyProvider() {
            @Override
            public RSAPublicKey getPublicKeyById(String keyId) {
                return "kid-1".equals(keyId) ? (RSAPublicKey) pair.getPublic() : null;
            }

            @Override
            public RSAPrivateKey getPrivateKey() {
                return (RSAPrivateKey) pair.getPrivate();
            }

            @Override
            public String getPrivateKeyId() {
                return "kid-1";
            }
        };
        Algorithm rsa = Algorithm.RSA256(provider);
        String token = JWT.create().withIssuer("auth0").sign(rsa);
        assertEquals("kid-1", JWT.decode(token).getKeyId());
        assertEquals("auth0", JWT.require(rsa).build().verify(token).getIssuer());

        Algorithm custom = new Algorithm("CUSTOM", "custom-description") {
            @Override
            public void verify(DecodedJWT jwt) {
                if (!"c2ln".equals(jwt.getSignature())) {
                    throw new com.auth0.jwt.exceptions.SignatureVerificationException(this);
                }
            }

            @Override
            public byte[] sign(byte[] contentBytes) {
                return "sig".getBytes();
            }
        };
        String customToken = JWT.create().withSubject("s").sign(custom);
        assertEquals("c2ln", JWT.decode(customToken).getSignature());
        assertEquals("s", JWT.require(custom).build().verify(customToken).getSubject());
    }
}

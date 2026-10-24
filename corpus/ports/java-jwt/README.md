# java-jwt, ported to Axolotl

A port of [java-jwt](https://github.com/auth0/java-jwt) (`lib`), the library of Auth0 that creates, signs, verifies and
decodes JSON Web Tokens, made from commit `1d589a4c1c3ca3ed56dd453be7a8a55b6f41dde0` (master, version 4.6.2, 2026-10-13).
MIT License: see `LICENSE`, copied from that commit. Every file here is a modified version of the upstream file of the same
name or new, as listed below.

The public API is the one of the original, so that a Java user can switch: of the 205 public members of its 35 public
classes, as `javap -public` lists them, 199 are the same and the other 6 have the same erased signature (the three
`withArrayClaim` overloads of the builder are varargs, `withClaim(String, List)`, `withClaim(String, Map)` and
`withPayload(Map)` are generic methods). The port adds 14 public classes (the algorithm classes, `CryptoHelper`,
`JWTDecoder` and others, which are package-private upstream, since Axolotl has no package-private) and 13 classes are
`final`.
`src/test/java/com/auth0/jwt/JavaUserTest.java` is a Java client written from the README and EXAMPLES.md of the original
(creating, verifying, the exceptions, a key provider and an `Algorithm` implemented in Java); compiled against the jar of
the original it also runs against the classes of the port.

## Sources

`src/main/axl` (38 files, 1838 lines of code):

- the entry points and the creator and verifier: `JWT`, `JWTCreator` (with `Builder`), `JWTVerifier` (with
  `BaseVerification`), `JWTDecoder`, `HeaderParams`, `RegisteredClaims`;
- `algorithms`: `HMACAlgorithm`, `RSAAlgorithm`, `ECDSAAlgorithm` (with the DER and JOSE conversions, written with
  `ByteBuffer`), `NoneAlgorithm` and `CryptoHelper` (`Mac`, `Signature`, `MessageDigest`);
- `exceptions`: the seven leaves of the exception hierarchy;
- `interfaces`: `Header`, `Payload`, `DecodedJWT`, `Verification`, `JWTVerifier`, `JWTPartsParser`, `KeyProvider`,
  `RSAKeyProvider`, `ECDSAKeyProvider`;
- `impl`: `JWTParser`, `JsonNodeClaim`, `BasicHeader`, `PayloadImpl`, the two deserializers and serializers, the
  two claims holders and `ExpectedCheckHolder`.

The original has 4657 lines (2484 of code) in 48 files; the port has 3920 lines (2190 of code) in 52 files, 38 Axolotl
and 14 Java.

### The exceptions

Axolotl classes cannot extend each other, but can extend a Java class. The three exceptions that other exceptions
extend stay Java, unchanged but for `@Nullable`: `JWTVerificationException`, `InvalidClaimException` and
`JWTCreationException`. The seven classes below them are Axolotl classes that extend them
(`class MissingClaimException(...) : InvalidClaimException(...)`), so `catch (InvalidClaimException e)` and
`catch (JWTVerificationException e)` work as before. The leaves are `final`; upstream they can be extended.

### What stays in Java

`src/main/java` (14 files, 352 lines of code):

- `JWTVerificationException`, `InvalidClaimException`, `JWTCreationException`: extended by other exceptions;
- `Algorithm`, with its 34 static factories (`Algorithm.HMAC256(...)`): an abstract class that the algorithm classes
  and the users extend, so it cannot be Axolotl, and the factories cannot be in an Axolotl file of the same name;
- `Claim`: `asArray` returns `T[]`; `ClaimArrays` is a Java interface that implements it for `JsonNodeClaim` with
  `asList`;
- `ClaimsHolder` and `ClaimsSerializer`: extended by two Axolotl classes each;
- `TokenUtils`: `splitToken` returns a `String[]`, which its Java test (`TokenUtilsTest`) reads;
- `package-info.java` of the five packages, with `@NullMarked`.

The varargs of the original (`withIssuer`, `withAudience`, `withAnyOfAudience`, `withArrayClaim` for `String...`,
`Integer...` and `Long...` of `Verification` and the builder) are `vararg` parameters of the Axolotl types, which Java
sees as the same overloads.

Nullness is written in the Java too (`@Nullable` on `Claim`, `Algorithm` and the exceptions), since strict null mode
trusts the Java of the build and `checkJava` is off.

## Tests

`src/test/java` and `src/test/resources` hold the upstream tests, and `src/test/axl` the ones ported to Axolotl, with
helpers; 706 of the 707 tests of the original run and pass, and 4 are new. The tests are written as the original and
checked by the same rules (strict null mode is on for them too):

- Ported to Axolotl (484 tests in 10 classes): all of `algorithms` (`AlgorithmTest`, `HMACAlgorithmTest`,
  `RSAAlgorithmTest`, `RSAPSSAlgorithmTest`, `ECDSAAlgorithmTest`, `ECDSABouncyCastleProviderTests`,
  `NoneAlgorithmTest`, `CryptoTestHelper`), `JWTVerifierTest`, `JWTTest` and `JWTCreatorTest`. The helper `TestSupport`
  (the casts of the original as `is` and a thrown `AssertionError`, typed nulls, `bytes(...)`, `setByte`, `byteAt`) is
  new.
- Kept in Java (222 tests): `JWTDecoderTest`, `ConcurrentVerifyTest`, `TokenUtilsTest`, the tests of `impl` and
  `interfaces`, and tests that Axolotl cannot write, split from the files above by `upstream-tests.diff`:
  `JWTVerifierNullArraysTest` (9 tests that pass `(String[]) null` or a null claim name; they pass, since a null array is
  no values) and `JWTCreatorJavaOnlyTest` (9:
  arrays as the values of a map or a list, a map with a null key or a key that is not a string, a null claim name).
- New: `JavaUserTest` (4 tests).

`upstream-tests.diff` holds the changes to the Java tests, to apply with `patch -p1` to the upstream tests of the commit
after deleting the 11 files that are Axolotl tests now (`JWTTest`, `JWTCreatorTest`, `JWTVerifierTest` and the eight of
`algorithms`; the tests of the first three that stay Java are in the two new Java files of the diff). `JsonMatcher` gets `@Nullable`.

Excluded in `build.gradle.kts`: `JsonNodeClaimTest.shouldThrowIfAnExtraordinaryExceptionHappensWhenParsingAsGenericMap`.
It fails on the upstream Java code too when built as here: Mockito 5 (needed, because the classes of an Axolotl library
are final and `CryptoHelper` is mocked) mocks the final `JsonNode.isObject()` as well, where the Mockito 4.11 of the
upstream build runs the real method.

Strict null mode stays on, and neither the main sources nor the tests need `trustedPackages`.

Result: 710 tests, all pass.

## Differences in behavior

A Java caller that passes a null array to a `vararg`, `withIssuer((String[]) null)`, passes no values, where the
original keeps the null. The verifier treats a null claim as matching no values, as the original does for the null
array, and `withAudience((String[]) null)` of the builder writes no audience, as before. A null item,
`withAudience("a", null)`, is dropped by the serializer now (the audience is `"a"`), where the original wrote
`["a", null]`: the values arrive as a list.

Strict null mode asked for a decision at the places where the original would fail with a `NullPointerException`; the
port decides:

- `JWT.decode` of a token whose header or payload is the JSON `null` throws a `JWTDecodeException` ("The string 'null'
  doesn't have a valid JSON format."); the original returns a decoder that fails with a `NullPointerException` when the
  header or payload is read. `JWTParser.parseHeader` and `parsePayload` return `null` for it, as Jackson does, and are
  declared `Header?` and `Payload?`.
- `withSubject(null)`, `withJWTId(null)`, `withClaim(name, (Integer) null)` (and the other types, `Instant` included)
  against a token that has a value for the claim throw an `IncorrectClaimException`; the original throws a
  `NullPointerException` from `value.equals(...)`. The `Double` comparison keeps `Double.equals` (`==` of Axolotl is
  numeric).
- `JWTDecoder` decodes the header and parses it before it decodes the payload; the original decodes both first. The
  `NullPointerException` catch for the missing UTF-8 charset is gone.
- Java serialization of a `DecodedJWT` is not compatible with the original: `parts` is a `List<String>` and the Jackson
  codec inside brings deserializer classes whose default `serialVersionUID` differs.

package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.nio.ByteBuffer;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Date;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import org.junit.Rule;
import org.junit.rules.ExpectedException;
import org.mockito.ArgumentCaptor;

@NullMarked public final class Main {
    private Main() {}
    @Throws(Exception.class) public static byte[] sign(
            byte[] data) throws Exception {
        Nulls.param(data, "data");
        final var pair = KeyPairGenerator.getInstance("EC").generateKeyPair();
        final var signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(pair.getPrivate());
        signature.update(data);
        return signature.sign();
    }
    @Throws(Exception.class) public static byte[] mac(
            byte[] data) throws Exception {
        Nulls.param(data, "data");
        final var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(data, "HmacSHA256"));
        return mac.doFinal(data);
    }
    @Throws(Exception.class) public static PublicKey publicKey(
            byte[] encoded) throws Exception {
        Nulls.param(encoded, "encoded");
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(encoded));
    }
    public static ECParameterSpec curve(ECKey key) {
        Nulls.param(key, "key");
        return key.getParams();
    }
    public static byte[] buffer() {
        return ByteBuffer.allocate(4).array();
    }
    public static Instant instant(Date date) {
        Nulls.param(date, "date");
        return date.toInstant();
    }
    public static final class ErrorsTest {
        @Rule public final ExpectedException exception = ExpectedException.none();
        public void expectsAnException() {
            exception.expect(IllegalArgumentException.class);
        }
        public String assertsTheException() {
            final var failure = assertThrows(IllegalArgumentException.class, () -> {
                throw new IllegalArgumentException("negative");
            });
            return Nulls.or(failure.getMessage(), () -> "none");
        }
    }
    public interface Sink {
        int accept(byte[] data);
    }
    public static void capturesAnArgument() {
        final var sink = mock(Sink.class);
        final var captor = ArgumentCaptor.forClass(byte[].class);
        verify(sink).accept(captor.capture());
    }
    public static void main(String[] args) {
        final var data = "payload".getBytes();
        final var signature = Attempts.orThrow(() -> sign(data), e -> new IllegalStateException(e));
        System.out.println(signature.length > 0);
        final var digest = Attempts.orThrow(() -> mac(data), e -> new IllegalStateException(e));
        System.out.println(digest.length);
        final var pair = Attempts.orThrow(() -> KeyPairGenerator.getInstance("EC"), e -> new IllegalStateException(e));
        final var generated = pair.generateKeyPair();
        final PublicKey key;
        try {
            key = publicKey(Nulls.sure(java.util.Objects.requireNonNull(generated.getPublic()).getEncoded()));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        if (key instanceof ECPublicKey key$1) {
            System.out.println(curve(key$1).getCofactor());
        }
        System.out.println(buffer().length);
        System.out.println(instant(new Date(0L)));
        final var test = new ErrorsTest();
        test.expectsAnException();
        System.out.println(test.assertsTheException());
    }
}

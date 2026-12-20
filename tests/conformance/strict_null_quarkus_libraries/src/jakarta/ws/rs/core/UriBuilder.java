package jakarta.ws.rs.core;

import java.net.URI;

// Stands in for JAX-RS's class of the same name.
public abstract class UriBuilder {
    public static UriBuilder fromPath(String path) {
        throw new UnsupportedOperationException();
    }

    public abstract UriBuilder path(String path);

    public abstract URI build(Object... values);
}

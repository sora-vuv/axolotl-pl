package jakarta.ws.rs.core;

import java.net.URI;

// Stands in for JAX-RS's interface of the same name.
public interface UriInfo {
    String getPath();

    URI getRequestUri();
}

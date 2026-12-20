package lib;

import java.io.IOException;

/** Stands in for a servlet filter base class, such as Spring's OncePerRequestFilter. */
public abstract class Filter {
    protected abstract void doFilterInternal(String request, Chain chain) throws ServletException, IOException;

    public final String run(String request, Chain chain) {
        try {
            doFilterInternal(request, chain);
            return "ok";
        } catch (ServletException | IOException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}

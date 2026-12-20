package lib;

import java.io.IOException;

public interface Chain {
    void doFilter(String request) throws ServletException, IOException;

    static Chain printing() {
        return request -> System.out.println("chain " + request);
    }

    static Chain failing() {
        return request -> {
            throw new IOException("broken " + request);
        };
    }
}

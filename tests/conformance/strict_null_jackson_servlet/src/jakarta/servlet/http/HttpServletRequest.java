package jakarta.servlet.http;

import jakarta.servlet.ServletRequest;

public interface HttpServletRequest extends ServletRequest {

    String getRequestURI();

    String getHeader(String name);

    String getQueryString();

    HttpSession getSession();

    HttpSession getSession(boolean create);
}

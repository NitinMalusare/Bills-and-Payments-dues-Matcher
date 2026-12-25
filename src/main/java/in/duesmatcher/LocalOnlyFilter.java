package in.duesmatcher;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * There is no login, so stop other websites open in the same browser from changing data:
 * every change needs a custom header, which a cross-site form cannot send.
 */
@Component
public class LocalOnlyFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getMethod().equals("POST") && request.getHeader("X-Dues-App") == null) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Missing X-Dues-App header");
            return;
        }
        chain.doFilter(request, response);
    }
}

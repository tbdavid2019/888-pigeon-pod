package top.asimov.pigeon.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class StaticCacheControlFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {
    String path = request.getRequestURI();
    if (path != null && path.startsWith("/assets/")) {
      response.setHeader(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable");
    } else if (path != null && !path.startsWith("/api/") && !path.startsWith("/media/")
        && !path.contains(".")) {
      response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate");
      response.setHeader(HttpHeaders.PRAGMA, "no-cache");
      response.setDateHeader(HttpHeaders.EXPIRES, 0);
    } else if ("/index.html".equals(path)) {
      response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate");
      response.setHeader(HttpHeaders.PRAGMA, "no-cache");
      response.setDateHeader(HttpHeaders.EXPIRES, 0);
    }
    filterChain.doFilter(request, response);
  }
}

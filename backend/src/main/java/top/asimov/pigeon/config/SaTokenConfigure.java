package top.asimov.pigeon.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SaTokenConfigure implements WebMvcConfigurer {

  private final AuthProperties authProperties;
  private final AutoLoginInterceptor autoLoginInterceptor;
  private final ApiKeyAuthInterceptor apiKeyAuthInterceptor;

  public SaTokenConfigure(AuthProperties authProperties,
      AutoLoginInterceptor autoLoginInterceptor,
      ApiKeyAuthInterceptor apiKeyAuthInterceptor) {
    this.authProperties = authProperties;
    this.autoLoginInterceptor = autoLoginInterceptor;
    this.apiKeyAuthInterceptor = apiKeyAuthInterceptor;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(apiKeyAuthInterceptor)
        .addPathPatterns("/api/**", "/mcp", "/mcp/**")
        .excludePathPatterns("/api/auth/**", "/api/rss/**", "/api/public/**", "/api/skill.md");
    if (!authProperties.isEnabled()) {
      registry.addInterceptor(autoLoginInterceptor)
          .addPathPatterns("/api/**", "/mcp", "/mcp/**")
          .excludePathPatterns("/api/auth/**", "/api/rss/**", "/api/public/**", "/api/skill.md");
    }
    registry.addInterceptor(new SaInterceptor()).addPathPatterns("/**");
  }
}

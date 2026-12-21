package com.vcp.localauth.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Global CORS configuration.
 *
 * <p>Reads allowed origins from {@code vcp.cors.allowed-origins} (a
 * comma-separated string defined in {@link VcpProperties.Cors}) and
 * applies them to every endpoint.  All standard HTTP methods and common
 * request headers are permitted so the Vue.js frontend can interact
 * with the API without CORS errors.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final VcpProperties vcpProperties;

    public CorsConfig(VcpProperties vcpProperties) {
        this.vcpProperties = vcpProperties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = vcpProperties.getCors().getAllowedOrigins()
                .split(",");

        // Trim whitespace from each origin
        for (int i = 0; i < origins.length; i++) {
            origins[i] = origins[i].trim();
        }

        // If any origin is "*", allow all origins (dev mode)
        boolean allowAll = false;
        for (String o : origins) {
            if ("*".equals(o)) { allowAll = true; break; }
        }

        var mapping = registry.addMapping("/**")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "Accept", "Origin",
                        "X-Requested-With", "Cache-Control");

        if (allowAll) {
            mapping.allowedOriginPatterns("*").allowCredentials(true).maxAge(3600);
        } else {
            // Patterns accept both exact origins (https://10.37.27.88:5173) and wildcards
            // (https://*.boeing.com). allowedOrigins() matched exact strings only.
            mapping.allowedOriginPatterns(origins).allowCredentials(true).maxAge(3600);
        }
    }
}

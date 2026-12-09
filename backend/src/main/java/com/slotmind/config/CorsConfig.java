package com.slotmind.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * AC-FND-05 — the front end runs on its own dev server, so CORS is wired on day one rather than
 * discovered at minute 250. Vite proxies the brief's paths to :8080, but a direct origin call
 * (and the preflight for {@code PATCH}) must work too.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private static final String VITE_DEV_SERVER = "http://localhost:5173";
    private static final String ANGULAR_DEV_SERVER = "http://localhost:4200";

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(VITE_DEV_SERVER, ANGULAR_DEV_SERVER)
                .allowedMethods("GET", "POST", "PATCH", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}

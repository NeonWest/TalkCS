package com.talkcs.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * Serves the compiled frontend that the executable JAR contains under
 * {@code static/}. Existing files (JavaScript bundles, images, ...) are returned
 * as they are; every other path outside {@code /api} and {@code /ws} is answered
 * with {@code index.html}, so that client-side routes such as {@code /post/5}
 * also work when a page is reloaded or opened from a link.
 */
@Configuration
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SpaConfig implements WebMvcConfigurer {

    static final String INDEX = "index.html";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new SpaFallbackResolver());
    }

    /** Resolves a frontend file, falling back to index.html for client-side routes. */
    static class SpaFallbackResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            if (!resourcePath.isEmpty()) {
                Resource file = super.getResource(resourcePath, location);
                if (file != null) {
                    return file;
                }
            }
            if (isBackendPath(resourcePath)) {
                return null; // unknown API or WebSocket path: 404, never the frontend
            }
            return super.getResource(INDEX, location);
        }

        static boolean isBackendPath(String resourcePath) {
            return resourcePath.equals("api") || resourcePath.startsWith("api/")
                    || resourcePath.equals("ws") || resourcePath.startsWith("ws/");
        }
    }
}

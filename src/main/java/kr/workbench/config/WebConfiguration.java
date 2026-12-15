package kr.workbench.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class WebConfiguration implements WebMvcConfigurer {
    private final String origin;

    WebConfiguration(Environment env) {
        origin = env.getProperty("WEB_ORIGIN", "");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (origin.startsWith("https://") && !origin.contains("*"))
            registry.addMapping("/api/**").allowedOrigins(origin).allowedMethods("POST", "GET");
    }
}

package kr.workbench;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.web.servlet.config.annotation.*;

@SpringBootApplication
public class Application implements WebMvcConfigurer {
    public static void main(String[] args) throws Exception {
        var app=(ServletWebServerApplicationContext)SpringApplication.run(Application.class,args);
        var env=app.getEnvironment();
        if (env.matchesProfiles("local") && Boolean.parseBoolean(env.getProperty("BROWSER","true"))
            && System.getProperty("os.name").startsWith("Windows"))
            new ProcessBuilder("rundll32","url.dll,FileProtocolHandler","http://127.0.0.1:"+app.getWebServer().getPort()).start();
    }
    public void addCorsMappings(CorsRegistry registry) {
        String origin=System.getenv("WEB_ORIGIN");
        if (origin!=null && origin.startsWith("https://"))
            registry.addMapping("/api/**").allowedOrigins(origin).allowedMethods("POST","GET");
    }
}

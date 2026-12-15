package kr.workbench;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;

@SpringBootApplication
public class Application {
    public static void main(String[] args) throws Exception {
        var app=(ServletWebServerApplicationContext)SpringApplication.run(Application.class,args);
        var env=app.getEnvironment();
        if (env.matchesProfiles("local") && Boolean.parseBoolean(env.getProperty("BROWSER","true"))
            && System.getProperty("os.name").startsWith("Windows"))
            new ProcessBuilder("rundll32","url.dll,FileProtocolHandler","http://127.0.0.1:"+app.getWebServer().getPort()).start();
    }
}

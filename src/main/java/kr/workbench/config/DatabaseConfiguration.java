package kr.workbench.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

@Configuration(proxyBeanMethods = false)
public class DatabaseConfiguration {
    @Bean
    public DriverManagerDataSource dataSource(Environment env) throws IOException, SQLException {
        String url = env.getProperty("DB_URL", "");
        if (url.isBlank() && env.matchesProfiles("local")) {
            var home = Files.createDirectories(Path.of(System.getProperty("user.home"), ".geo-workbench"));
            url = "jdbc:sqlite:" + home.resolve("app.db");
        }

        var credentials = new Properties();
        if (url.startsWith("jdbc:postgresql:")) {
            credentials.setProperty("user", env.getRequiredProperty("DB_USER"));
            credentials.setProperty("currentSchema", "public,extensions");
            credentials.setProperty("password", env.getProperty("DB_PASSWORD", ""));
            credentials.setProperty("connectTimeout", "5");
            credentials.setProperty("socketTimeout", "15");
        }

        var source = new DriverManagerDataSource(url, credentials);
        // 운영 DB의 스키마와 행 보안 정책은 서버 시작 시 수정하지 않는다.
        if (url.startsWith("jdbc:sqlite:")) {
            try (var connection = source.getConnection()) {
                ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/sqlite.sql"));
            }
        }
        return source;
    }
}

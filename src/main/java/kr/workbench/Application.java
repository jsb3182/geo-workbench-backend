package kr.workbench;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.core.env.*;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.config.annotation.*;
import io.sentry.Sentry;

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

class Quota {
    private final Map<String,Integer> counts=new HashMap<>();
    private LocalDate date;
    synchronized boolean allow(String address) {
        var today=LocalDate.now(ZoneId.of("Asia/Seoul"));
        if (!today.equals(date)) { counts.clear(); date=today; }
        if (!counts.containsKey(address) && counts.size()>=100000) return false;
        return counts.merge(address,1,Integer::sum)<=20;
    }
}

@Component
class Storage {
    final boolean local;
    final String url;
    private final Properties credentials=new Properties();
    Storage(Environment env) throws Exception {
        local=env.matchesProfiles("local");
        String configured=env.getProperty("DB_URL","");
        if (configured.isBlank() && local) {
            var home=Files.createDirectories(Path.of(System.getProperty("user.home"),".geo-workbench"));
            configured="jdbc:sqlite:"+home.resolve("app.db");
        }
        url=configured;
        if (url.startsWith("jdbc:postgresql:")) {
            credentials.setProperty("user",env.getRequiredProperty("DB_USER"));
            credentials.setProperty("currentSchema","public,extensions");
            credentials.setProperty("password",env.getProperty("DB_PASSWORD",""));
            credentials.setProperty("connectTimeout","5");
            credentials.setProperty("socketTimeout","15");
        }
        if (url.startsWith("jdbc:sqlite:")) try(var c=open();var stmt=c.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS geo_events(id text PRIMARY KEY, kind text NOT NULL, body text NOT NULL, created_at timestamp DEFAULT CURRENT_TIMESTAMP)");
        }
        String dsn=env.getProperty("SENTRY_DSN","");
        if (!dsn.isBlank()) Sentry.init(o -> {
            o.setDsn(dsn); o.setSendDefaultPii(false);
            o.setBeforeSend((event,hint)->{
                var clean=new io.sentry.SentryEvent();
                clean.setLevel(event.getLevel());
                clean.setTransaction("공간정보 API 장애");
                return clean;
            });
        });
    }
    Connection open() throws SQLException {
        if (url.isBlank()) throw new SQLException("DB 연결 설정이 필요합니다.");
        return DriverManager.getConnection(url,credentials);
    }
    boolean health() throws SQLException {
        try(var c=open();var s=c.createStatement();var r=s.executeQuery("SELECT 1")) { return r.next() && r.getInt(1)==1; }
    }
    String save(String kind,String body) throws SQLException {
        String id=UUID.randomUUID().toString();
        try(var c=open();var s=c.prepareStatement("INSERT INTO geo_events(id,kind,body) VALUES(?,?,?)")) {
            s.setString(1,id);s.setString(2,kind);s.setString(3,body);s.executeUpdate();
        }
        return id;
    }
    List<org.locationtech.jts.geom.Geometry> nearby(org.locationtech.jts.geom.Geometry target) throws Exception {
        if (!url.startsWith("jdbc:postgresql:")) throw new SQLException("PostGIS가 필요합니다.");
        var refs=new ArrayList<org.locationtech.jts.geom.Geometry>();
        String sql="SELECT ST_AsBinary(geom) FROM geo_features WHERE ST_DWithin(geom,ST_GeomFromWKB(?,5186),0.5)";
        try(var c=open();var s=c.prepareStatement(sql)) {
            s.setBytes(1,new org.locationtech.jts.io.WKBWriter().write(target));
            var reader=new org.locationtech.jts.io.WKBReader();
            try(var rows=s.executeQuery()) { while (rows.next()) refs.add(reader.read(rows.getBytes(1))); }
        }
        return refs;
    }
    byte[] tile(int z,int x,int y) throws SQLException {
        Spatial.check(z>=0 && z<=22 && x>=0 && y>=0 && x<(1<<z) && y<(1<<z),"타일 범위 오류");
        if (!url.startsWith("jdbc:postgresql:")) throw new SQLException("PostGIS가 필요합니다.");
        String sql="""
            WITH bounds AS (SELECT ST_TileEnvelope(?,?,?) AS box),
            tile AS (SELECT id, ST_AsMVTGeom(ST_Transform(geom,3857),box,4096,64,true) AS geom
                     FROM geo_features,bounds WHERE geom && ST_Transform(box,5186))
            SELECT ST_AsMVT(tile,'parcels',4096,'geom') FROM tile
            """;
        try(var c=open();var s=c.prepareStatement(sql)) {
            s.setInt(1,z);s.setInt(2,x);s.setInt(3,y);
            try(var rows=s.executeQuery()) { rows.next(); return rows.getBytes(1); }
        }
    }
}

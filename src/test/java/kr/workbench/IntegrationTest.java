package kr.workbench;

import static org.junit.jupiter.api.Assertions.*;
import static kr.workbench.Spatial.JSON;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;
import java.io.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class IntegrationTest {
    @TempDir Path temp;
    private HttpServer server;
    private Sources sources;
    private int requests;
    @BeforeEach void 준비() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var url = "http://127.0.0.1:"+server.getAddress().getPort();
        sources = new Sources(url,url);
        server.createContext("/", e -> {
            String path = e.getRequestURI().getPath();
            String query = URLDecoder.decode(e.getRequestURI().getQuery(),StandardCharsets.UTF_8);
            String body = switch(path) {
                case "/geocode" -> query.contains("실패") ? "{}" :
                    """
                    {"results":[{"success":true,"x_axis":127,"y_axis":38,"hc":"0000000001","lc":"0000000002","address":"가상동"}]}
                    """;
                case "/reverse_geocode" -> """
                    {"success":true,"PNU":"1234567890100010000","address":"가상동 1"}
                    """;
                case "/req/address" -> """
                    {"response":{"status":"OK","refined":{"text":"새주소","structure":{"level4LC":"%s"}},"result":{"point":{"x":"127","y":"38"}}}}
                    """.formatted(query.contains("type=PARCEL")?"1234567890100010000":"1234567890");
                default -> """
                    {"response":{"status":"OK","record":{"total":"2"},"result":{"featureCollection":{"features":[{"type":"Feature","properties":{"pnu":"%s"},"geometry":{"type":"Point","coordinates":[127,38]}}]}}}}
                    """.formatted(query.contains("page=2")?"2":"1");
            };
            requests++;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200,bytes.length);
            e.getResponseBody().write(bytes);
            e.close();
        });
        server.start();
    }
    @AfterEach void 정리() { server.stop(0); }

    @Test void 로컬우선과대체조회() throws Exception {
        var address = sources.forward("가상동","ROAD","");
        assertEquals("0000000002",address.path("legalCode").asText());
        assertEquals(1,requests);
        assertEquals("새주소",sources.forward("실패","ROAD","test").path("address").asText());
        assertEquals("가상동 1",sources.reverse(127,38,"").path("address").asText());
        assertEquals(4,requests);
    }

    @Test void 브이월드법정동코드와필지식별자분리() throws Exception {
        var parcel = sources.forward("실패 가상동 1","PARCEL","test");
        assertEquals("1234567890",parcel.path("legalCode").asText());
        assertEquals("1234567890100010000",parcel.path("pnu").asText());
        var road = sources.forward("실패 가상로 1","ROAD","test");
        assertEquals("1234567890",road.path("legalCode").asText());
        assertFalse(road.has("pnu"));
    }

    @Test void 페이징과파일출력() throws Exception {
        var features = sources.layer("LT_C_SPBD","BOX(126 37,128 39)","","test",1000);
        assertEquals(2,features.size());
        var csv = Fileset.export(features,"csv",5186);
        assertTrue(new String(csv,StandardCharsets.UTF_8).startsWith("\ufeff"));
        assertTrue(new String(csv,StandardCharsets.UTF_8).contains("POINT ("));
        var zip = new ZipInputStream(new ByteArrayInputStream(Fileset.export(features,"shp",4326)));
        Set<String> entries = new HashSet<>();
        for (ZipEntry z; (z=zip.getNextEntry())!=null;) entries.add(z.getName());
        assertTrue(entries.containsAll(List.of("result.shp","result.shx","result.dbf","result.cpg","result.prj")));
        var gpkg = Files.write(temp.resolve("test.gpkg"), Fileset.export(features,"gpkg",5186));
        assertEquals(2,Fileset.load(gpkg).size());
        assertEquals(1,sources.layer("LT_C_SPBD","BOX(126 37,128 39)","","test",1).size());
    }
}

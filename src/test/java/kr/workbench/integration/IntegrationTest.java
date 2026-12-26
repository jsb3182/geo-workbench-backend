package kr.workbench.integration;

import static org.junit.jupiter.api.Assertions.*;
import static kr.workbench.domain.Spatial.JSON;
import java.net.*;
import kr.workbench.config.WorkbenchSettings;
import kr.workbench.service.AddressService;
import kr.workbench.service.FileService;
import org.springframework.mock.env.MockEnvironment;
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
    private volatile String layerQuery;
    @BeforeEach void 준비() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var url = "http://127.0.0.1:"+server.getAddress().getPort();
        sources = new Sources(url,url);
        server.createContext("/", e -> {
            String path = e.getRequestURI().getPath();
            String query = URLDecoder.decode(e.getRequestURI().getQuery(),StandardCharsets.UTF_8);
            if (path.equals("/req/data")) layerQuery = query;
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

    @Test void 같은배치의성공한주소만재사용하고행과원본을보존한다() throws Exception {
        var service = new AddressService(sources, sources, new WorkbenchSettings(new MockEnvironment()));
        var body = JSON.createObjectNode().put("column","위치");
        var rows = body.putArray("rows");
        for (int i=0;i<1000;i++) rows.addObject().put("행",i).put("위치",i%2==0?"가상로 1":"  가상로   1 ");
        var saved = body.deepCopy();
        var result = service.batch(body,"");
        assertEquals(1,requests);
        assertEquals(1000,result.size());
        for (int i=0;i<result.size();i++) {
            assertEquals(i,result.get(i).path("properties").path("행").asInt());
            assertEquals(127,result.get(i).at("/geometry/coordinates/0").asInt());
        }
        assertEquals(saved,body);
        service.batch(body.put("type","PARCEL"),"");
        assertEquals(2,requests);
    }

    @Test void 잘못된배치구조는주소조회전에거절한다() throws Exception {
        var service = new AddressService(sources, sources, new WorkbenchSettings(new MockEnvironment()));
        var body = JSON.readTree("""
            {"column":"위치","rows":[{"위치":"가상동"},null]}
            """);
        assertThrows(IllegalArgumentException.class,()->service.batch(body,""));
        assertEquals(0,requests);
    }

    @Test void 배치의통신오류는저장하지않고다음행에서재시도한다() throws Exception {
        var client = new GeocoderPort() {
            int count;
            public com.fasterxml.jackson.databind.node.ObjectNode forward(String q,String type,String key) throws IOException {
                if (++count==1) throw new IOException("외부 예외 원문");
                return JSON.createObjectNode().put("lon",127).put("lat",38);
            }
            public com.fasterxml.jackson.databind.node.ObjectNode reverse(double x,double y,String key) {
                throw new AssertionError();
            }
        };
        var service = new AddressService(client, sources, new WorkbenchSettings(new MockEnvironment()));
        var rows = JSON.readTree("""
            {"column":"위치","rows":[{"위치":"가상동"},{"위치":"가상동"},{"위치":"가상동"},{"위치":"가상리"}]}
            """);
        var result = service.batch(rows,"");
        assertEquals(3,client.count);
        assertEquals("조회 실패",result.get(0).at("/properties/error").asText());
        assertEquals(127,result.get(1).at("/geometry/coordinates/0").asInt());
        assertFalse(result.get(2).path("properties").has("error"));
    }

    @Test void 배치조회는성공과실패를행마다표시한다() throws Exception {
        var service = new AddressService(sources, sources, new WorkbenchSettings(new MockEnvironment()));
        var result = service.batch(JSON.readTree("""
            {"column":"위치","rows":[{"위치":"가상동","분류":"예시"},{"위치":""}]}
            """), "");
        assertEquals(2, result.size());
        assertEquals("예시", result.at("/0/properties/분류").asText());
        assertEquals(127, result.at("/0/geometry/coordinates/0").asDouble());
        assertTrue(result.at("/1/properties/error").isTextual());
        assertEquals(1, requests);
    }

    @Test void 로컬폴더바깥과다른확장자를거부한다() throws Exception {
        var env = new MockEnvironment().withProperty("GIS_FOLDER", temp.toString());
        env.setActiveProfiles("local");
        var files = new FileService(new WorkbenchSettings(env));
        Files.createFile(temp.resolve("visible.shp"));
        Files.createFile(temp.resolve("other.txt"));
        Files.createDirectory(temp.resolve("nested.gpkg"));
        assertEquals(List.of("visible.shp"), files.files());
        assertThrows(IllegalArgumentException.class, () -> files.load("../visible.shp"));
        assertThrows(IllegalArgumentException.class, () -> files.load("other.txt"));
    }

    @Test void 지구단위계획과개발제한구역은서로다른레이어로조회한다() throws Exception {
        String box = "BOX(126,37,128,39)";
        for (String layer : List.of("LT_C_UPISUQ161", "LT_C_UD801")) {
            assertEquals(1, sources.layer(layer, box, "", "test", 1).size());
            var params = Arrays.asList(layerQuery.split("&"));
            assertTrue(params.contains("data=" + layer));
            assertTrue(params.contains("geomFilter=" + box));
        }
        assertThrows(IllegalArgumentException.class, () -> sources.layer("LT_C_UNKNOWN", box, "", "test", 1));
        assertEquals(2, requests);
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

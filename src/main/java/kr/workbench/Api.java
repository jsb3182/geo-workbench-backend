package kr.workbench;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import java.sql.SQLException;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.union.UnaryUnionOp;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import static kr.workbench.Spatial.*;

@RestController
@RequestMapping("/api")
class Api {
    final Storage db;
    final Environment env;
    final Sources sources;
    final GeocoderPort geocoder;
    final int max;
    Api(Storage db,Environment env) {
        this.db=db;this.env=env;
        max=db.local?Integer.MAX_VALUE:1000;
        sources=new Sources(env.getProperty("GEOCODER_KR_URL",db.local?"http://127.0.0.1:4002":""),"https://api.vworld.kr");
        geocoder=sources;
    }
    String key(HttpServletRequest req) {
        var supplied=req.getHeader("X-VWorld-Key");
        return supplied==null || supplied.isBlank()?env.getProperty("VWORLD_KEY",""):supplied.trim();
    }
    @GetMapping("/health") Map<String,Object> health() throws Exception {
        boolean sidecar=false;
        if (db.local) {
            try {
                var url=java.net.URI.create(env.getProperty("GEOCODER_KR_URL","http://127.0.0.1:4002")+"/").toURL();
                var probe=(java.net.HttpURLConnection)url.openConnection();
                probe.setConnectTimeout(500); probe.setReadTimeout(800);
                probe.setInstanceFollowRedirects(false);
                try { sidecar=probe.getResponseCode()==200; } finally { probe.disconnect(); }
            } catch (IOException | IllegalArgumentException ignored) { /* 브이월드 대체 경로를 사용한다. */ }
        }
        return Map.of("database",db.health(),"profile",db.local?"local":"web","sidecar",sidecar);
    }
    @GetMapping("/tiles/{z}/{x}/{y}.pbf")
    ResponseEntity<byte[]> tile(@PathVariable int z,@PathVariable int x,@PathVariable int y) throws Exception {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.mapbox-vector-tile")).body(db.tile(z,x,y));
    }
    @PostMapping({"/reviews","/feedback"})
    Map<String,String> save(@RequestBody JsonNode body,HttpServletRequest req) throws Exception {
        check(body.isObject() && !body.isEmpty() && body.toString().length()<16000,"검수 내용을 확인하세요.");
        return Map.of("id",db.save(req.getRequestURI(),body.toString()));
    }
    @PostMapping("/convert")
    List<double[]> convert(@RequestBody JsonNode body) throws Exception {
        var points=body.path("points");
        check(points.isArray() && !points.isEmpty() && points.size()<=max,"좌표 목록을 확인하세요.");
        List<double[]> result=new ArrayList<>();
        for(var p:points) result.add(xy(body.path("from").asInt(),body.path("to").asInt(),
            p.path(0).asDouble(Double.NaN),p.path(1).asDouble(Double.NaN)));
        return result;
    }
    @PostMapping("/geocode")
    JsonNode geocode(@RequestBody JsonNode body,HttpServletRequest req) throws Exception {
        return geocoder.forward(body.path("address").asText(),body.path("type").asText("ROAD"),key(req));
    }
    @PostMapping("/reverse")
    JsonNode reverse(@RequestBody JsonNode body,HttpServletRequest req) throws Exception {
        return geocoder.reverse(body.path("lon").asDouble(Double.NaN),body.path("lat").asDouble(Double.NaN),key(req));
    }
    @PostMapping("/batch/read")
    Object readFile(@RequestParam("file") MultipartFile file) throws Exception {
        var name=Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        check(name.endsWith(".xlsx") || name.endsWith(".csv"),"CSV 또는 XLSX만 지원합니다.");
        try (var stream=file.getInputStream()) { return Fileset.rows(stream,name.endsWith(".xlsx"),max); }
    }
    @PostMapping("/batch")
    ArrayNode batch(@RequestBody JsonNode body,HttpServletRequest req) throws Exception {
        var rows=body.path("rows");
        var result=JSON.createArrayNode();
        check(rows.isArray() && rows.size()<=max,"배치 행 수를 확인하세요.");
        for (var row:rows) {
            var point=result.addObject().put("type","Feature");
            check(row instanceof ObjectNode,"주소 행 형식을 확인하세요.");
            var tags=(ObjectNode)row;
            point.set("properties",tags);
            try {
                var location=geocoder.forward(row.path(body.path("column").asText()).asText(),body.path("type").asText("ROAD"),key(req));
                tags.setAll(location);
                point.putObject("geometry").put("type","Point").putArray("coordinates")
                    .add(location.get("lon")).add(location.get("lat"));
            } catch (IllegalArgumentException e) { tags.put("error",e.getMessage()); }
              catch (IOException e) { tags.put("error","조회 실패"); }
        }
        return result;
    }
    @PostMapping("/parcels")
    Object parcels(@RequestBody JsonNode body,HttpServletRequest req) throws Exception {
        var ids=Parcels.parse(body.path("district").asText(),body.path("lots").asText(),max);
        var features=JSON.createArrayNode();
        if (body.path("search").asBoolean())
            for (var id:ids) {
                if (features.size()>=max) break;
                features.addAll(sources.layer("LP_PA_CBND_BUBUN","","pnu:=:"+id,key(req),max-features.size()));
            }
        return Map.of("ids",ids,"features",features);
    }
    @PostMapping("/layer")
    ArrayNode layer(@RequestBody JsonNode body,HttpServletRequest req) throws Exception {
        var box=body.path("bbox");
        String filter;
        if (body.has("geometry")) {
            var poly=read(body.get("geometry"));
            check(poly instanceof Polygonal && poly.getNumPoints()<=500,"검색 경계를 확인하세요.");
            filter=project(poly,4326,4326).toText();
        } else if (body.has("district")) {
            String district=body.get("district").asText();
            check(district.matches("\\d{8,10}"),"행정구역 코드를 확인하세요.");
            var area=sources.layer("LT_C_ADEMD_INFO","","emd_cd:=:"+district.substring(0,8),key(req),1);
            check(!area.isEmpty(),"해당 읍면동이 없습니다.");
            filter=read(area.get(0).path("geometry")).toText();
        } else {
            check(box.isArray() && box.size()==4,"검색 범위를 선택하세요.");
            double[] a=xy(4326,4326,box.get(0).asDouble(Double.NaN),box.get(1).asDouble(Double.NaN));
            double[] b=xy(4326,4326,box.get(2).asDouble(Double.NaN),box.get(3).asDouble(Double.NaN));
            check(a[0]<b[0] && a[1]<b[1],"검색 범위 오류");
            filter="BOX("+a[0]+","+a[1]+","+b[0]+","+b[1]+")";
        }
        return sources.layer(body.path("layer").asText(),filter,"",key(req),max);
    }
    @PostMapping("/dissolve")
    JsonNode dissolve(@RequestBody JsonNode body) {
        var geometries=new ArrayList<Geometry>();
        for(var f:features(body)) geometries.add(read(f.path("geometry")));
        return json(UnaryUnionOp.union(geometries));
    }
    ArrayNode features(JsonNode body) {
        var rows=body.path("features");
        check(rows.isArray() && !rows.isEmpty() && rows.size()<=max,"피처 수를 확인하세요.");
        return (ArrayNode)rows;
    }
    @PostMapping("/export")
    ResponseEntity<byte[]> export(@RequestBody JsonNode body) throws Exception {
        var fmt=body.path("format").asText();
        byte[] data=Fileset.export(features(body),fmt,body.path("epsg").asInt(4326));
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename=result."+(fmt.equals("shp")?"zip":fmt))
            .contentType(MediaType.APPLICATION_OCTET_STREAM).body(data);
    }
    @PostMapping("/snap")
    Spatial.Result snap(@RequestBody JsonNode body) throws Exception {
        int code=body.path("epsg").asInt(5186);
        var target=project(read(body.path("target")),code,5186);
        var refs=new ArrayList<Geometry>();
        for (var ref:body.path("references")) refs.add(project(read(ref),code,5186));
        if (body.path("postgis").asBoolean()) refs.addAll(db.nearby(target));
        check(!refs.isEmpty(),"기준 도형을 입력하세요.");
        return Spatial.snap(target,refs,body.path("sync").asBoolean());
    }
    Path folder() throws IOException {
        var path=env.getProperty("GIS_FOLDER","");
        check(db.local && !path.isBlank(),"로컬 GIS_FOLDER를 설정하세요.");
        return Path.of(path).toRealPath();
    }
    @GetMapping("/files")
    List<String> files() throws Exception {
        try (var paths=Files.list(folder())) {
            return paths.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
                .map(p->p.getFileName().toString()).filter(f->f.matches("(?i).+\\.(gpkg|shp)")).toList();
        }
    }
    @PostMapping("/files")
    ArrayNode load(@RequestBody JsonNode body) throws Exception {
        String name=body.path("file").asText();
        check(files().contains(name),"허용되지 않은 파일입니다.");
        var path=folder().resolve(name).toRealPath();
        check(path.getParent().equals(folder()),"허용되지 않은 경로입니다.");
        return Fileset.load(path);
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException e) {
        String msg=e.getMessage();
        return ResponseEntity.badRequest().body(Map.of("message",msg!=null && msg.matches("(?s)^[가-힣A-Z][가-힣A-Za-z0-9 .,·]+$")?msg:"입력값을 확인하세요."));
    }
    @ExceptionHandler({IOException.class,SQLException.class})
    ResponseEntity<?> unavailable(Exception e) {
        io.sentry.Sentry.captureMessage("공간정보 서비스 또는 데이터베이스 연결 오류");
        return ResponseEntity.status(503).body(Map.of("message","데이터 형식과 외부 서비스 연결을 확인하세요."));
    }
}

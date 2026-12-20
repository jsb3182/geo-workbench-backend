package kr.workbench.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@Profile("local")
class SeoulController {
    static final String SHA="be86e255505eccb5599eac82eb92adb21751a5b6491e1e2ebebf0c1b90c94f35";
    private final Path folder;
    private final ObjectMapper mapper;

    SeoulController(ObjectMapper mapper,
            @Value("${geo.seoul:E:/geo_ai_data/datasets/vworld/18-seoul-20261209/grid-v1}") String folder) {
        this.mapper=mapper;
        this.folder=Path.of(folder);
    }

    record Center(double east, double north) {}

    // 기존 로컬 프로필의 루프백·동일 출처 제한을 따른다. 질의 위치를 URL에 남기지 않는다.
    @PostMapping("/api/site/seoul")
    ResponseEntity<List<JsonNode>> buildings(@RequestBody Center center) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(read(center.east(),center.north()));
        } catch (IOException e) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        }
    }

    List<JsonNode> read(double east,double north) throws IOException {
        if (!(east>=170000 && east<=230000 && north>=530000 && north<=585000))
            throw new ResponseStatusException(BAD_REQUEST);
        JsonNode meta=mapper.readTree(folder.resolve("index.jsonl").toFile());
        if (meta==null || !SHA.equals(meta.path("sha256").asText()) || meta.path("records").asInt()!=695789)
            throw new IOException();
        Map<Integer, JsonNode> result=new LinkedHashMap<>();
        int bytes=0;
        for (int x=(int)(east-160)/2000; x<=(int)(east+160)/2000; x++) {
            for (int y=(int)(north-160)/2000; y<=(int)(north+160)/2000; y++) {
                Path file=folder.resolve(x+"-"+y+".jsonl");
                if (Files.notExists(file)) continue;
                if (!Files.isRegularFile(file) || Files.isSymbolicLink(file) || Files.size(file)>32000000) throw new IOException();
                try (var source=Files.newBufferedReader(file)) {
                    for(String line; (line=source.readLine())!=null; ) {
                        if(line.length()>160000) throw new IOException();
                        JsonNode row=mapper.readTree(line);
                        if(row==null || !row.isArray() || row.size()!=5 || !row.get(0).isInt() ||
                           row.get(1).size()!=4 || !row.get(4).isArray()) throw new IOException();
                        JsonNode box=row.get(1);
                        if (box.get(0).asDouble()>east+160 || box.get(2).asDouble()<east-160 ||
                            box.get(1).asDouble()>north+160 || box.get(3).asDouble()<north-160) continue;
                        if(result.putIfAbsent(row.get(0).intValue(),row)==null) bytes+=line.length();
                        if(result.size()>1500 || bytes>3000000) throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
                    }
                }
            }
        }
        return List.copyOf(result.values());
    }
}

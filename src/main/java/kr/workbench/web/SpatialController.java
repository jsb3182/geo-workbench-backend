package kr.workbench.web;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import kr.workbench.domain.Spatial;
import kr.workbench.service.SpatialService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class SpatialController {
    private final SpatialService spatial;

    SpatialController(SpatialService spatial) {
        this.spatial = spatial;
    }

    @GetMapping("/health")
    Map<String, Object> health() throws SQLException {
        return spatial.health();
    }

    @GetMapping("/tiles/{z}/{x}/{y}.pbf")
    ResponseEntity<byte[]> tile(@PathVariable int z, @PathVariable int x, @PathVariable int y) throws SQLException {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.mapbox-vector-tile"))
            .body(spatial.tile(z, x, y));
    }

    @PostMapping("/convert")
    List<double[]> convert(@RequestBody JsonNode body) throws Exception {
        return spatial.convert(body);
    }

    @PostMapping("/dissolve")
    JsonNode dissolve(@RequestBody JsonNode body) {
        return spatial.dissolve(body);
    }

    @PostMapping("/export")
    ResponseEntity<byte[]> export(@RequestBody JsonNode body) throws Exception {
        String format = body.path("format").asText();
        byte[] data = spatial.export(body, format);
        String extension = format.equals("shp") ? "zip" : format;
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=result." + extension)
            .contentType(MediaType.APPLICATION_OCTET_STREAM).body(data);
    }

    @PostMapping("/snap")
    Spatial.Result snap(@RequestBody JsonNode body) throws Exception {
        return spatial.snap(body);
    }
}

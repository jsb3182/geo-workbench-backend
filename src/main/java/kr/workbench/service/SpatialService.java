package kr.workbench.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import kr.workbench.config.WorkbenchSettings;
import kr.workbench.domain.Spatial;
import kr.workbench.integration.Fileset;
import kr.workbench.integration.Sources;
import kr.workbench.repository.SpatialRepository;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.operation.union.UnaryUnionOp;
import org.springframework.stereotype.Service;
import static kr.workbench.domain.Spatial.*;

@Service
public class SpatialService {
    private final WorkbenchSettings settings;
    private final SpatialRepository repository;
    private final Sources sources;

    public SpatialService(WorkbenchSettings settings, SpatialRepository repository, Sources sources) {
        this.settings = settings;
        this.repository = repository;
        this.sources = sources;
    }

    public Map<String, Object> health() throws SQLException {
        if (!settings.revision().isEmpty()) {
            return Map.of("database", repository.health(), "profile", "web", "sidecar", false,
                "revision", settings.revision());
        }
        boolean sidecar = settings.local() && sources.sidecarAvailable();
        return Map.of("database", repository.health(), "profile", settings.local() ? "local" : "web", "sidecar", sidecar);
    }

    public byte[] tile(int z, int x, int y) throws SQLException {
        return repository.tile(z, x, y);
    }

    public List<double[]> convert(JsonNode body) throws Exception {
        var points = body.path("points");
        check(points.isArray() && !points.isEmpty() && points.size() <= settings.rowLimit(), "좌표 목록을 확인하세요.");
        List<double[]> result = new ArrayList<>();
        for (var p : points) result.add(xy(body.path("from").asInt(), body.path("to").asInt(),
            p.path(0).asDouble(Double.NaN), p.path(1).asDouble(Double.NaN)));
        return result;
    }

    private ArrayNode features(JsonNode body) {
        var rows = body.path("features");
        check(rows.isArray() && !rows.isEmpty() && rows.size() <= settings.rowLimit(), "피처 수를 확인하세요.");
        return (ArrayNode) rows;
    }

    public JsonNode dissolve(JsonNode body) {
        var geometries = new ArrayList<Geometry>();
        for (var feature : features(body)) geometries.add(read(feature.path("geometry")));
        return json(UnaryUnionOp.union(geometries));
    }

    public byte[] export(JsonNode body, String format) throws Exception {
        return Fileset.export(features(body), format, body.path("epsg").asInt(4326));
    }

    public Spatial.Result snap(JsonNode body) throws Exception {
        int code = body.path("epsg").asInt(5186);
        var target = project(read(body.path("target")), code, 5186);
        var refs = new ArrayList<Geometry>();
        for (var ref : body.path("references")) refs.add(project(read(ref), code, 5186));
        if (body.path("postgis").asBoolean()) refs.addAll(repository.nearby(target));
        check(!refs.isEmpty(), "기준 도형을 입력하세요.");
        return Spatial.snap(target, refs, body.path("sync").asBoolean());
    }
}

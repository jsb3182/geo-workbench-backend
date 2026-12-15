package kr.workbench.domain;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.geotools.geometry.jts.JTS;
import org.geotools.referencing.CRS;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.index.strtree.STRtree;
import org.locationtech.jts.operation.overlay.snap.GeometrySnapper;
import org.locationtech.jts.io.geojson.*;

public final class Spatial {
    public static final ObjectMapper JSON = new ObjectMapper();
    public static void check(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }
    public static Geometry read(JsonNode node) {
        try {
            Geometry g = new GeoJsonReader().read(node.toString());
            check(g != null && !g.isEmpty() && g.isValid(),"도형 오류");
            for (Coordinate p : g.getCoordinates()) check(Double.isFinite(p.x) && Double.isFinite(p.y),"좌표 오류");
            return g;
        } catch (Exception e) { throw new IllegalArgumentException("유효한 GeoJSON 도형이 필요합니다."); }
    }

    public static JsonNode json(Geometry g) {
        var writer = new GeoJsonWriter(10);
        writer.setEncodeCRS(false);
        try { return JSON.readTree(writer.write(g)); }
        catch (Exception e) { throw new IllegalArgumentException("도형 변환 실패"); }
    }

    public static Geometry project(Geometry g, int from, int to) throws Exception {
        check(Set.of(4326,5186,3857).containsAll(List.of(from,to)),"지원하지 않는 좌표계입니다.");
        if (from == 4326) check(new Envelope(-180,180,-90,90).contains(g.getEnvelopeInternal()),"경위도 범위 오류");
        var out = from == to ? g.copy() : JTS.transform(g, CRS.findMathTransform(
            CRS.decode("EPSG:"+from,true), CRS.decode("EPSG:"+to,true),true));
        out.setSRID(to);
        return out;
    }
    public static double[] xy(int from, int to, double x, double y) throws Exception {
        check(Double.isFinite(x) && Double.isFinite(y),"좌표를 확인하세요.");
        var p = project(new GeometryFactory().createPoint(new Coordinate(x,y)),from,to).getCoordinate();
        check(Double.isFinite(p.x) && Double.isFinite(p.y),"좌표 범위를 확인하세요.");
        return new double[]{p.x,p.y};
    }

    public record Issue(String type, double distance, double area, JsonNode geometry) {}
    public record Result(double beforeArea, double afterArea, int vertexDiff, double matchPercent,
                  JsonNode before, JsonNode after, List<Issue> issues, List<JsonNode> references) {}

    // 입력은 미터 단위 EPSG:5186이다. 기준선과 선택 도형 모두 복사본에서만 편집한다.
    public static Result snap(Geometry target, List<Geometry> refs, boolean sync) {
        var index = new STRtree();
        for (var ref : refs) index.insert(ref.getEnvelopeInternal(),ref);
        return inspect(target,index,sync);
    }
    static Result inspect(Geometry target, STRtree index, boolean sync) {
        check(target instanceof Polygonal,"검수 대상은 면이어야 합니다.");
        var window = new Envelope(target.getEnvelopeInternal());
        window.expandBy(0.5);
        var errors = new ArrayList<Issue>();
        var revisions = new ArrayList<JsonNode>();
        var changed = target.copy();
        var edge = target.getBoundary();
        Geometry matched = edge.getFactory().createLineString();
        for (Object item : index.query(window)) {
            Geometry ref = (Geometry)item;
            check(ref instanceof Polygonal,"기준은 면이어야 합니다.");
            if (!ref.isWithinDistance(target,0.5)) continue;
            var boundary = ref.getBoundary();
            var overlap = target.intersection(ref);
            double gap = target.distance(ref);
            matched = matched.union(edge.intersection(boundary.buffer(0.05)));
            if (overlap.getArea()>0) errors.add(new Issue("중첩",0,overlap.getArea(),json(overlap)));
            if (gap>0) {
                var points = org.locationtech.jts.operation.distance.DistanceOp.nearestPoints(target,ref);
                errors.add(new Issue("틈새",gap,0,json(edge.getFactory().createLineString(points))));
            }
            var pair = sync ? GeometrySnapper.snap(changed,ref,0.05)
                            : new Geometry[]{new GeometrySnapper(changed).snapTo(ref,0.05),ref};
            check(pair[0].isValid() && pair[1].isValid(),"스냅 결과가 유효하지 않습니다.");
            if (!pair[0].equalsExact(changed) || !pair[1].equalsExact(ref))
                errors.add(new Issue("정점 불일치",gap,0,json(boundary.intersection(edge.buffer(0.05)))));
            changed = pair[0];
            revisions.add(json(pair[1]));
        }
        return new Result(target.getArea(),changed.getArea(),changed.getNumPoints()-target.getNumPoints(),
            100*matched.getLength()/edge.getLength(),json(target),json(changed),errors,revisions);
    }
}

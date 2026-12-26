package kr.workbench.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import kr.workbench.config.WorkbenchSettings;
import kr.workbench.domain.LayerQuery;
import kr.workbench.domain.Parcels;
import kr.workbench.integration.GeocoderPort;
import kr.workbench.integration.Sources;
import org.locationtech.jts.geom.Polygonal;
import org.springframework.stereotype.Service;
import static kr.workbench.domain.Spatial.*;

@Service
public class AddressService {
    private final GeocoderPort geocoder;
    private final Sources sources;
    private final int max;

    public AddressService(GeocoderPort geocoder, Sources sources, WorkbenchSettings settings) {
        this.geocoder = geocoder;
        this.sources = sources;
        this.max = settings.rowLimit();
    }

    public JsonNode geocode(JsonNode body, String key) throws Exception {
        return geocoder.forward(body.path("address").asText(),body.path("type").asText("ROAD"),key);
    }

    public JsonNode reverse(JsonNode body, String key) throws Exception {
        return geocoder.reverse(body.path("lon").asDouble(Double.NaN),body.path("lat").asDouble(Double.NaN),key);
    }

    public ArrayNode batch(JsonNode body, String key) throws Exception {
        var rows=body.path("rows");
        var result=JSON.createArrayNode();
        check(rows.isArray() && rows.size()<=max,"배치 행 수를 확인하세요.");
        for (var row:rows) check(row.isObject(),"주소 행 형식을 확인하세요.");
        String column=body.path("column").asText();
        String type=body.path("type").asText("ROAD");
        // 한 요청 안에서 성공한 결과만 재사용한다. 다음 행에서 일시적인 통신 실패는 다시 조회한다.
        var resolved=new HashMap<String,ObjectNode>();
        for (var row:rows) {
            var point=result.addObject().put("type","Feature");
            var tags=point.putObject("properties");
            tags.setAll((ObjectNode)row);
            String address=GeocoderPort.normalizeAddress(row.path(column).asText());
            try {
                var location=resolved.get(address);
                if (location==null) {
                    location=geocoder.forward(address,type,key);
                    if (resolved.size()<1000) resolved.put(address,location);
                }
                tags.setAll(location);
                point.putObject("geometry").put("type","Point").putArray("coordinates")
                    .add(location.get("lon")).add(location.get("lat"));
            } catch (IllegalArgumentException e) { tags.put("error",e.getMessage()); }
              catch (IOException e) { tags.put("error","조회 실패"); }
        }
        return result;
    }

    public Map<String, Object> parcels(JsonNode body, String key) throws Exception {
        var ids=Parcels.parse(body.path("district").asText(),body.path("lots").asText(),max);
        var features=JSON.createArrayNode();
        if (body.path("search").asBoolean())
            for (var id:ids) {
                if (features.size()>=max) break;
                features.addAll(sources.layer("LP_PA_CBND_BUBUN","","pnu:=:"+id,key,max-features.size()));
            }
        return Map.of("ids",ids,"features",features);
    }

    public ArrayNode layer(JsonNode body, String key) throws Exception {
        var box=body.path("bbox");
        String filter;
        if (body.has("geometry")) {
            var poly=read(body.get("geometry"));
            check(poly instanceof Polygonal && poly.getNumPoints()<=500,"검색 경계를 확인하세요.");
            filter=project(poly,4326,4326).toText();
        } else if (body.has("district")) {
            String district=body.get("district").asText();
            check(district.matches("\\d{8,10}"),"행정구역 코드를 확인하세요.");
            var area=sources.layer("LT_C_ADEMD_INFO","","emd_cd:=:"+district.substring(0,8),key,1);
            check(!area.isEmpty(),"해당 읍면동이 없습니다.");
            filter=read(area.get(0).path("geometry")).toText();
        } else {
            filter=LayerQuery.box(box);
        }
        return sources.layer(body.path("layer").asText(),filter,"",key,max);
    }
}

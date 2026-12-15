package kr.workbench.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.Map;
import kr.workbench.integration.ModelClient;
import org.springframework.stereotype.Service;
import static kr.workbench.domain.Spatial.*;

@Service
public class BriefingService {
    private final ModelClient client;

    public BriefingService(ModelClient client) {
        this.client = client;
    }

    public Map<String,Object> brief(JsonNode body) throws Exception {
        long start=System.nanoTime();
        double lon=body.path("lon").asDouble(Double.NaN),lat=body.path("lat").asDouble(Double.NaN);
        double[] projected=xy(4326,5186,lon,lat);
        double zoom=body.path("zoom").asDouble();
        String id=body.path("selected_pnu").asText("");
        check(id.isBlank() || id.matches("[0-9]{19}"),"필지 식별자 형식을 확인하세요.");
        var evidence=JSON.createObjectNode().put("lon",lon).put("lat",lat).put("zoom",zoom)
            .put("selected_pnu",id).put("demo",body.path("demo").asBoolean())
            .put("x5186",Math.round(projected[0]*100)/100.0).put("y5186",Math.round(projected[1]*100)/100.0);
        var bbox=body.path("bbox");
        if (bbox.isArray() && bbox.size()==4) {
            for (var n:bbox) check(n.isNumber() && Double.isFinite(n.asDouble()),"범위 좌표 오류");
            evidence.set("bbox",bbox);
        }
        String tool="좌표 변환 (AI 미연결)";
        String text="중부원점 좌표는 "+evidence.get("x5186")+", "+evidence.get("y5186")+" m입니다. 소유권과 이용 규제는 판단할 수 없습니다.";
        try {
            var reply = client.summarize(evidence);
            if (reply.isPresent()) {
                tool = reply.get().model();
                text = reply.get().text();
            }
        } catch (IOException ignored) { /* 모델 미연결 시 계산된 근거만 표시한다. */ }
        return Map.of("text",text,"tool",tool,"evidence",evidence,"ms",(System.nanoTime()-start)/1000000);
    }
}

package kr.workbench;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;
import static kr.workbench.Spatial.*;

@RestController
class Briefing {
    final String base,model,token;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    Briefing(Environment env) {
        base=env.getProperty("LLM_URL","http://127.0.0.1:11434/v1");
        model=env.getProperty("LLM_MODEL","qwen3:8b");
        token=env.getProperty("LLM_API_KEY","");
        URI url=URI.create(base);
        String host=Objects.toString(url.getHost(),"");
        boolean allowed;
        if ("host.docker.internal".equalsIgnoreCase(host)) {
            // Compose의 host-gateway에 연결된 로컬 Ollama만 허용한다.
            allowed="true".equals(env.getProperty("LLM_ALLOW_DOCKER_HOST"))
                && "http://host.docker.internal:11434/v1".equals(base);
        } else {
            allowed=Set.of("127.0.0.1","localhost","[::1]").contains(host)
                || ("https".equals(url.getScheme()) && "KR".equals(env.getProperty("LLM_REGION")));
        }
        check(allowed,"국내 추론 서버만 허용합니다.");
    }

    @PostMapping("/api/brief")
    Map<String,Object> brief(@RequestBody JsonNode body) throws Exception {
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
            var payload=JSON.createObjectNode().put("model",model).put("stream",false).put("max_tokens",240).put("temperature",0);
            if (URI.create(base).getPort()==11434) payload.put("reasoning_effort","none");
            var messages=payload.putArray("messages");
            messages.addObject().put("role","system").put("content",
                "JSON에 있는 값만 근거로 한국어 두 문장으로 위치를 요약한다. demo=true면 가상 예제임을 밝힌다. 첫 문장은 가상 여부와 경도, 위도만 쓴다. 둘째 문장은 중부원점 X, Y 값만 쓴다. 어떠한 지명이나 추가 설명도 쓰지 않는다.");
            messages.addObject().put("role","user").put("content",evidence.toString()+" /no_think");
            var builder=HttpRequest.newBuilder(URI.create(base+"/chat/completions"))
                .timeout(Duration.ofSeconds(150)).header("Content-Type","application/json");
            if (!token.isBlank()) builder.header("Authorization","Bearer "+token);
            var response=http.send(builder.POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build(),
                HttpResponse.BodyHandlers.ofString());
            if (response.statusCode()==200) {
                var answer=JSON.readTree(response.body()).at("/choices/0/message/content").asText("")
                    .replaceAll("(?s)<think>.*?</think>","").trim();
                if (!answer.isBlank() && !answer.contains("<think>")) { tool=model; text=answer; }
            }
        } catch (java.io.IOException ignored) { /* 모델 미연결 시 계산된 근거만 표시한다. */ }
        return Map.of("text",text,"tool",tool,"evidence",evidence,"ms",(System.nanoTime()-start)/1000000);
    }
}

package kr.workbench.integration;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import static kr.workbench.domain.Spatial.*;

@Component
public final class ModelClient {
    private final String base,model,token;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public ModelClient(Environment env) {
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

    public record Reply(String model, String text) {}

    public Optional<Reply> summarize(JsonNode evidence) throws java.io.IOException, InterruptedException {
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
            info -> new LimitedBody(LimitedBody.SMALL_JSON));
        if (response.statusCode()==200) {
            var answer=JSON.readTree(response.body()).at("/choices/0/message/content").asText("")
                .replaceAll("(?s)<think>.*?</think>","").trim();
            if (!answer.isBlank() && !answer.contains("<think>")) return Optional.of(new Reply(model, answer));
        }
        return Optional.empty();
    }
}

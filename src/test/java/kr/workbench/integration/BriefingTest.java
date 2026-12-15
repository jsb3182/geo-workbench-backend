package kr.workbench.integration;

import org.junit.jupiter.api.Test;
import kr.workbench.service.BriefingService;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static kr.workbench.domain.Spatial.JSON;

class BriefingTest {
    @Test void 외부전송과입력차단() {
        assertThrows(IllegalArgumentException.class,()->new ModelClient(new MockEnvironment().withProperty("LLM_URL","https://example.org")));
        var ai=new BriefingService(new ModelClient(new MockEnvironment()));
        assertThrows(IllegalArgumentException.class,()->ai.brief(JSON.createObjectNode().put("lon",200).put("lat",38)));
    }
    @Test void 도커호스트는명시적으로허용한로컬주소만사용() {
        String base="http://host.docker.internal:11434/v1";
        var env=new MockEnvironment().withProperty("LLM_URL",base).withProperty("LLM_REGION","KR");
        assertThrows(IllegalArgumentException.class,()->new ModelClient(env));
        env.setProperty("LLM_ALLOW_DOCKER_HOST","true");
        assertDoesNotThrow(()->new ModelClient(env));
        for (var other:new String[]{base+"/other",base+"?extra=1",base.replace("11434","8080"),
                base.replace("http:","https:"),"http://example.org:11434/v1"}) {
            env.setProperty("LLM_URL",other);
            assertThrows(IllegalArgumentException.class,()->new ModelClient(env));
        }
        env.setProperty("LLM_URL","https://example.org/v1");
        assertDoesNotThrow(()->new ModelClient(env));
        env.setProperty("LLM_REGION","US");
        assertThrows(IllegalArgumentException.class,()->new ModelClient(env));
    }
    @Test void 연결실패시근거표시() throws Exception {
        var ai=new BriefingService(new ModelClient(new MockEnvironment().withProperty("LLM_URL","http://127.0.0.1:1/v1")));
        var r=ai.brief(JSON.createObjectNode().put("lon",127).put("lat",38).put("secret","제외"));
        assertFalse(r.get("evidence").toString().contains("secret"));
        assertTrue(r.get("text").toString().contains("200000"));
    }
}

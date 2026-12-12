package kr.workbench;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static kr.workbench.Spatial.JSON;

class BriefingTest {
    @Test void 외부전송과입력차단() {
        assertThrows(IllegalArgumentException.class,()->new Briefing(new MockEnvironment().withProperty("LLM_URL","https://example.org")));
        var ai=new Briefing(new MockEnvironment());
        assertThrows(IllegalArgumentException.class,()->ai.brief(JSON.createObjectNode().put("lon",200).put("lat",38)));
    }
    @Test void 연결실패시근거표시() throws Exception {
        var ai=new Briefing(new MockEnvironment().withProperty("LLM_URL","http://127.0.0.1:1/v1"));
        var r=ai.brief(JSON.createObjectNode().put("lon",127).put("lat",38).put("secret","제외"));
        assertFalse(r.get("evidence").toString().contains("secret"));
        assertTrue(r.get("text").toString().contains("200000"));
    }
}

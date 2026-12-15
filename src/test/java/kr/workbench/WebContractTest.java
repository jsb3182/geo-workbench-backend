package kr.workbench;

import kr.workbench.domain.Spatial;
import kr.workbench.service.ReviewService;
import org.egovframe.rte.fdl.cmmn.exception.EgovBizException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.profiles.active=web","DB_URL=","SENTRY_DSN=",
    "GEOCODER_KR_URL=","VWORLD_KEY=","LLM_URL=http://127.0.0.1:1/v1","WEB_ORIGIN=https://example.org"})
@AutoConfigureMockMvc
class WebContractTest {
    @Autowired MockMvc mvc;
    @Autowired ReviewService reviews;
    @Autowired RequestMappingHandlerMapping routes;

    @Test void 웹과데스크톱이공유하는API() {
        var actual=routes.getHandlerMethods().keySet().stream()
            .flatMap(mapping->mapping.getPatternValues().stream()
                .filter(path->path.startsWith("/api/"))
                .map(path->mapping.getMethodsCondition().getMethods()+" "+path))
            .collect(Collectors.toSet());
        assertEquals(Set.of("[GET] /api/health","[GET] /api/tiles/{z}/{x}/{y}.pbf","[GET] /api/files",
            "[POST] /api/files","[POST] /api/reviews","[POST] /api/feedback","[POST] /api/batch/read",
            "[POST] /api/batch","[POST] /api/geocode","[POST] /api/reverse","[POST] /api/convert",
            "[POST] /api/parcels","[POST] /api/layer","[POST] /api/snap","[POST] /api/dissolve",
            "[POST] /api/export","[POST] /api/brief"),actual);
    }

    @Test void 검수입력오류와DB연결오류를구분한다() throws Exception {
        for (var url:new String[]{"/api/reviews","/api/feedback"}) {
            mvc.perform(post(url).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("검수 내용을 확인하세요."));
            mvc.perform(post(url).contentType("application/json").content("{\"note\":\"테스트\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("데이터 형식과 외부 서비스 연결을 확인하세요."));
        }
    }

    @Test void 표준서비스가검수종류와길이를제한한다() {
        var record = Spatial.JSON.createObjectNode().put("value", "예시");
        assertThrows(EgovBizException.class, () -> reviews.save("/api/other", record));
        record.put("value", "예".repeat(16000));
        assertThrows(EgovBizException.class, () -> reviews.save("/api/reviews", record));
    }

    @Test void 웹프로필은폴더와과도한요청을거부한다() throws Exception {
        mvc.perform(get("/api/files")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/files").contentType("application/json").content("{\"file\":\"../sample.shp\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/batch").contentType("application/json").content("{\"rows\":["+"{},".repeat(1000)+"{}]}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("배치 행 수를 확인하세요."));
        mvc.perform(post("/api/convert")).andExpect(status().isPayloadTooLarge());
    }

    @Test void 하위경로에서도요청크기를검사한다() throws Exception {
        mvc.perform(post("/gis/api/convert").contextPath("/gis"))
            .andExpect(status().isPayloadTooLarge());
    }

    @Test void 허용한웹출처에만교차요청을허용한다() throws Exception {
        mvc.perform(options("/api/convert").header("Origin","https://example.org")
            .header("Access-Control-Request-Method","POST"))
            .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","https://example.org"));
        mvc.perform(options("/api/convert").header("Origin","https://untrusted.invalid")
            .header("Access-Control-Request-Method","POST")).andExpect(status().isForbidden());
    }

    @Test void 데이터베이스초기화와질의파일을함께패키징한다() {
        for(var sql:new String[]{"postgis","sqlite","health","insert-event","nearby","tile"})
            assertTrue(new ClassPathResource("db/"+sql+".sql").isReadable(),sql);
    }
}

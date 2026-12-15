package kr.workbench;

import org.junit.jupiter.api.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import java.io.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

@SpringBootTest(properties={"spring.profiles.active=local","DB_URL=jdbc:sqlite:target/test.db","BROWSER=false",
    "SENTRY_DSN=","GEOCODER_KR_URL=http://127.0.0.1:1","LLM_URL=http://127.0.0.1:1/v1"})
@AutoConfigureMockMvc
class ApiTest {
    @Autowired MockMvc mvc;
    @Test void 상태와저장() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.database").value(true));
        for (String url:new String[]{"/api/feedback","/api/reviews"})
            mvc.perform(post(url).contentType("application/json").content("{\"message\":\"검수\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/convert").contentType("application/json")
            .content("{\"from\":4326,\"to\":5186,\"points\":[[127,38]]}")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0][0]").value(org.hamcrest.Matchers.closeTo(200000,0.01)));
        mvc.perform(post("/api/convert").contentType("application/json").content("{}")).andExpect(status().isBadRequest());
    }
    @Test void 엑셀과CSV() throws Exception {
        var bytes=new ByteArrayOutputStream();
        try (var book=new XSSFWorkbook()) {
            var sheet=book.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("주소");
            sheet.createRow(1).createCell(0).setCellValue("가상동 1");
            book.write(bytes);
        }
        for (String ext:new String[]{"xlsx","csv"}) {
            var data=ext.equals("xlsx")?bytes.toByteArray():"\ufeff주소\n가상동 1".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            var file=new MockMultipartFile("file","input."+ext,"application/octet-stream",data);
            mvc.perform(multipart("/api/batch/read").file(file)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].주소").value("가상동 1"));
        }
    }

    @Test void 로컬호스트와동일출처만허용한다() throws Exception {
        mvc.perform(get("/api/health").with(request->{request.setServerName("foreign.invalid");return request;}))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/health").header("Origin","https://external.invalid"))
            .andExpect(status().isForbidden());
    }
}

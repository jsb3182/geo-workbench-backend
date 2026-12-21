package kr.workbench.security;

import java.util.UUID;
import kr.workbench.config.WorkbenchSettings;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientRequestTest {
    private final RequestGuard guard = new RequestGuard(new WorkbenchSettings(new MockEnvironment()));

    private int post(String path, String... headers) throws Exception {
        var req = new MockHttpServletRequest("POST", "/work/api/"+path);
        req.setContextPath("/work");
        req.setContent(new byte[]{123,125});
        for (var value : headers) req.addHeader("X-VWorld-Key",value);
        var res = new MockHttpServletResponse();
        guard.doFilter(req,res,(request,response)->res.setStatus(204));
        return res.getStatus();
    }

    @Test void 형식이잘못됐거나중복된키를전달하지않음() throws Exception {
        String sample = UUID.randomUUID().toString();
        assertEquals(400,post("geocode","invalid"));
        assertEquals(400,post("geocode",sample,sample));
        assertEquals(204,post("geocode",sample));
        assertEquals(204,post("geocode"));
    }

    @Test void 키를사용하지않는기능의체험한도유지() throws Exception {
        String sample = UUID.randomUUID().toString();
        for(int i=0;i<20;i++) assertEquals(204,post("convert",sample));
        assertEquals(429,post("convert",sample));
        assertEquals(429,post("geocode"," "));
        for(var path:new String[]{"geocode","reverse","batch","parcels","layer"})
            assertEquals(204,post(path,sample));
    }
}

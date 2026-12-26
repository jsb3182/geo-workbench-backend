package kr.workbench.integration;

import static kr.workbench.domain.Spatial.JSON;
import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RemoteResponseTest {
    private HttpServer server;
    private String base;
    private volatile byte[] body;

    @BeforeEach void 시작() throws IOException {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        base="http://127.0.0.1:"+server.getAddress().getPort();
        server.createContext("/",exchange->{
            var bytes=body;
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                // 길이 정보 없이 분할 전송해도 바이트 수를 제한한다.
                exchange.sendResponseHeaders(200,0);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
    }
    @AfterEach void 종료() { server.stop(0); }

    @Test void 모델응답의바이트경계와초과직후정상요청() throws Exception {
        var client=new ModelClient(new MockEnvironment().withProperty("LLM_URL",base));
        var evidence=JSON.createObjectNode();
        var message=JSON.createObjectNode();
        message.putArray("choices").addObject().putObject("message").put("content","가상 결과");
        var small=JSON.writeValueAsBytes(message);
        for (int size:new int[]{1048575,1048576,1048577,small.length}) {
            body=(message+" ".repeat(size-small.length)).getBytes(StandardCharsets.UTF_8);
            if (size>1048576) assertThrows(IOException.class,()->client.summarize(evidence));
            else assertEquals("가상 결과",client.summarize(evidence).orElseThrow().text());
        }
    }

    @Test void 주소조회응답은용량과잘못된좌표를검증한다() throws Exception {
        var remote=new Sources("",base);
        body=("{\"response\":{\"status\":\"OK\",\"result\":{\"point\":{\"x\":127,\"y\":38}}}}"+" ".repeat(1048576))
            .getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class,()->remote.forward("가상로","ROAD","test"));
        var local=new Sources(base,base);
        body="""
            {"results":[{"success":true,"x_axis":"오류","y_axis":38}]}
            """.getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class,()->local.forward("가상로","ROAD",""));
        body="""
            {"results":[{"success":true,"x_axis":"127","y_axis":"38"}]}
            """.getBytes(StandardCharsets.UTF_8);
        assertEquals(127,local.forward("가상로","ROAD","").path("lon").asInt());
    }
}

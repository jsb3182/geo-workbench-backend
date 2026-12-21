package kr.workbench.web;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SeoulResponseTest {
    @TempDir Path dir;

    @Test void 손상된원본과충돌하는행은최소응답에서도차단() throws Exception {
        var c = new SeoulController(new ObjectMapper(),dir.toString());
        var at = new SeoulController.Center(200000,550000);
        String index = "{\"records\":695789,\"sha256\":\"" + SeoulController.SHA + "\"}";
        Path meta = dir.resolve("index.jsonl"), tile = dir.resolve("100-275.jsonl");
        Files.writeString(meta, index);
        String ok = "[1,[199990,549990,200010,550010],12,4,[[[199990,549990],[200010,549990],[200010,550010]]]]";
        Files.writeString(tile, ok);
        assertEquals("no-store",c.buildings(at).getHeaders().getCacheControl());
        for (String bad : new String[]{
            ok.replace(",12,",",\"note\","), ok.replace(",4,",",4.5,"),
            ok.replace("[199990,549990]","[199990,549990,\"note\"]"),
            ok.replace(",12,",",1001,"), ok.replace("199990","210000"),
            ok+"\n"+ok.replace(",12,",",15,"), ok+" []"
        }) {
            Files.writeString(tile, bad);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE,assertThrows(ResponseStatusException.class,
                () -> c.buildings(at)).getStatusCode());
        }
        Files.writeString(tile,ok);
        Files.writeString(meta,index.replace("{","{\"records\":0,"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,assertThrows(ResponseStatusException.class,
            () -> c.buildings(at)).getStatusCode());
        Files.writeString(meta,index+" ".repeat(8192));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,assertThrows(ResponseStatusException.class,
            () -> c.buildings(at)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,assertThrows(ResponseStatusException.class,
            () -> c.buildings(new SeoulController.Center(999999,550000))).getStatusCode());
    }
}

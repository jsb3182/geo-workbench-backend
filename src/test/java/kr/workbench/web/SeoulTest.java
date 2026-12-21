package kr.workbench.web;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeoulTest {
    @TempDir Path dir;
    @Test void 격자검사와중복배제() throws Exception {
        var c = new SeoulController(new ObjectMapper(), dir.toString());
        assertThrows(Exception.class, () -> c.read(Double.NaN, 550000));
        assertThrows(Exception.class, () -> c.read(200000, 550000));
        Files.writeString(dir.resolve("index.jsonl"), "{\"records\":695789,\"sha256\":\"" + SeoulController.SHA + "\"}");
        for(String key : new String[]{"99-274","100-275"})
            Files.writeString(dir.resolve(key+".jsonl"),"[1,[199990,549990,200010,550010],null,null,[[[199990,549990],[200010,549990],[200010,550010]]]]");
        var rows = c.read(200000,550000);
        assertEquals(1, rows.size());
        assertTrue(rows.get(0).get(2).isNull());
        assertEquals(0,c.read(201000,551000).size());
        assertThrows(Exception.class, () -> c.read(10,30));
    }
}

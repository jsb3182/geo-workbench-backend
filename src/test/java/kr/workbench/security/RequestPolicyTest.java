package kr.workbench.security;

import java.time.*;
import kr.workbench.domain.LayerQuery;
import kr.workbench.domain.Spatial;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestPolicyTest {
    @Test void 서울자정전후로쿼터가초기화된다() {
        var quota=new Quota();
        var last=Instant.parse("2026-12-13T14:59:59Z");
        for(int i=0;i<20;i++) assertTrue(quota.allow("A",last));
        assertFalse(quota.allow("A",last));
        assertTrue(quota.allow("B",last));
        assertTrue(quota.allow("A",last.plusSeconds(1)));
        assertFalse(quota.allow("A",last));
    }
    @Test void 동시요청도한도내에서만허용한다() throws Exception {
        var quota=new Quota();
        var now=Instant.parse("2026-12-13T12:00:00Z");
        var pool=Executors.newFixedThreadPool(8);
        try {
            var tasks=IntStream.range(0,200).<Callable<Boolean>>mapToObj(i->()->quota.allow("동일",now)).toList();
            int accepted=0;
            for(var result:pool.invokeAll(tasks)) if(result.get()) accepted++;
            assertEquals(20,accepted);
        } finally {pool.shutdownNow();}
    }
    @Test void 좌표범위는숫자와순서를검사한다() throws Exception {
        assertEquals("BOX(126.0,37.0,127.0,38.0)",LayerQuery.box(Spatial.JSON.readTree("[126,37,127,38]")));
        for(var raw:new String[]{"[127,38,126,37]","[126,37,126,38]","[126,37,127]","[null,37,127,38]","[true,37,127,38]","[126,37,127,91]","[126,37,127,38,0]"})
            assertThrows(IllegalArgumentException.class,()->LayerQuery.box(Spatial.JSON.readTree(raw)));
    }

    @Test void 제한() {
        var quota=new Quota();
        for (int i=0;i<20;i++) assertTrue(quota.allow("127.0.0.1"));
        assertFalse(quota.allow("127.0.0.1"));
        assertTrue(quota.allow("127.0.0.2"));
    }
}

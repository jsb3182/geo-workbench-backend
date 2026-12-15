package kr.workbench.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.locationtech.jts.io.WKTReader;

class SpatialTest {
    @Test void 부번생략과산지번() {
        var ids = Parcels.parse("1234567890", "4-1~~30, -35～76, 산1-6 가상빌딩 3층", 1000);
        assertEquals(73, ids.size());
        assertEquals("1234567890100040035", ids.get(30));
        assertEquals("1234567890200010006", ids.get(72));
        for (var s : List.of("-35", "0-1", "4-3~2", "4-1~1001", "10000-1", "1-10000"))
            assertThrows(IllegalArgumentException.class, () -> Parcels.parse("1234567890",s,1000), s);
    }

    @Test void 산표기와줄바꿈부번() {
        var ids = Parcels.parse("1234567890", "가상동 산 1 - 6번지 가상빌딩 3층\r\n-7\n4-1\n-3", 1000);
        assertEquals(List.of("1234567890200010006", "1234567890200010007",
            "1234567890100040001", "1234567890100040003"), ids);
    }

    @Test void 잘못된끝입력과건수한도() {
        for (var s : List.of("4-1 산", "4-1  5-3", "4-1 ?", "4-1 ~", "4-1 가상빌딩 -", "1~1000,1"))
            assertThrows(IllegalArgumentException.class, () -> Parcels.parse("1234567890", s, 1000), s);
        assertEquals(999, Parcels.parse("1234567890", "4-1~999, -999", 1000).size());
    }

    @Test void 좌표원점과왕복() throws Exception {
        double[] p = Spatial.xy(4326,5186,127,38);
        assertArrayEquals(new double[]{200000,600000},p,0.01);
        var m = Spatial.xy(5186,3857,p[0],p[1]);
        assertArrayEquals(new double[]{127,38},Spatial.xy(3857,4326,m[0],m[1]),0.000001);
        assertThrows(IllegalArgumentException.class, () -> Spatial.xy(4326,3857,200,35));
        assertThrows(IllegalArgumentException.class, () -> Spatial.xy(1234,4326,1,2));
    }

    @Test void 국소스냅() throws Exception {
        var reader = new WKTReader();
        var a = reader.read("POLYGON ((0 0,10 0,10 10,0 10,0 0))");
        var b = reader.read("POLYGON ((10.03 0,20 0,20 10,10.03 10,10.03 0))");
        var far = reader.read("POLYGON ((50 0,60 0,60 10,50 10,50 0))");
        var r = Spatial.snap(a,List.of(b,far),false);
        assertEquals(List.of("틈새","정점 불일치"),r.issues().stream().map(Spatial.Issue::type).toList());
        assertEquals(100.3,r.afterArea(),0.00001);
        assertEquals(100,a.getArea());
        assertEquals(1,Spatial.snap(a,List.of(b),true).references().size());
    }
}

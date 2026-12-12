package kr.workbench;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class PostgisTest {
    @Test @EnabledIfEnvironmentVariable(named="PG_TEST_URL",matches="jdbc:postgresql://127[.]0[.]0[.]1:.*")
    void 공간조회와타일() throws Exception {
        var db=new Storage(new MockEnvironment().withProperty("DB_URL",System.getenv("PG_TEST_URL"))
            .withProperty("DB_PASSWORD",System.getenv("PGPASSWORD")));
        assertTrue(db.health());
        try(var c=db.open();var s=c.createStatement()) {
            s.execute("INSERT INTO geo_features(geom) VALUES(ST_MakeEnvelope(200010.03,600000,200020,600010,5186)),(ST_MakeEnvelope(201000,600000,201020,600020,5186))");
        }
        var target=new org.locationtech.jts.io.WKTReader().read("POLYGON((200000 600000,200010 600000,200010 600010,200000 600010,200000 600000))");
        assertEquals(1,db.nearby(target).size());
        var p=Spatial.xy(5186,3857,200010,600010);
        double half=20037508.342789244;
        int x=(int)((p[0]+half)/half*32768),y=(int)((half-p[1])/half*32768);
        assertTrue(db.tile(16,x,y).length>0);
        assertThrows(IllegalArgumentException.class,()->db.tile(1,2,1));
    }
}

package kr.workbench.repository;

import org.junit.jupiter.api.Test;
import kr.workbench.domain.Spatial;
import kr.workbench.config.DatabaseConfiguration;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="PG_TEST_URL",matches="jdbc:postgresql://127[.]0[.]0[.]1:.*")
class PostgisTest {
    @Test
    void 공간조회와타일() throws Exception {
        var source=new DatabaseConfiguration().dataSource(new MockEnvironment().withProperty("DB_URL",System.getenv("PG_TEST_URL"))
            .withProperty("DB_USER","postgres").withProperty("DB_PASSWORD",System.getenv("PGPASSWORD")));
        var db=new SpatialRepository(source);
        assertTrue(db.health());
        try(var c=source.getConnection();var s=c.createStatement()) {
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
    @Test void 앱권한과행보안() throws Exception {
        var admin=new MockEnvironment().withProperty("DB_URL",System.getenv("PG_TEST_URL"))
            .withProperty("DB_USER","postgres").withProperty("DB_PASSWORD",System.getenv("PGPASSWORD"));
        try (var c=new DatabaseConfiguration().dataSource(admin).getConnection();var s=c.createStatement()) {
            for (String table: new String[]{"geo_features","geo_events"}) {
                try (var rs=s.executeQuery("SELECT relrowsecurity FROM pg_class WHERE oid='public."+table+"'::regclass")) {
                    assertTrue(rs.next() && rs.getBoolean(1),table+" 행 보안 필요");
                }
                try (var rs=s.executeQuery("SELECT rolname FROM pg_roles WHERE rolname IN ('anon','authenticated') "
                        +"AND has_table_privilege(rolname, 'public."+table+"','SELECT,INSERT,UPDATE,DELETE')")) {
                    assertFalse(rs.next(),table+"에 대한 브라우저 접근이 허용되었습니다.");
                }
            }
            s.execute("SET ROLE geo_workbench_api");
            s.executeQuery("SELECT id,geom FROM public.geo_features LIMIT 1").close();
            assertEquals(1,s.executeUpdate("INSERT INTO public.geo_events(id,kind,body) VALUES('"
                +java.util.UUID.randomUUID()+"','/api/feedback','{}')"));
            for (String sql: new String[]{"SELECT body FROM public.geo_events",
                    "INSERT INTO public.geo_events(id,kind,body) VALUES('blocked','other','{}')",
                    "DELETE FROM public.geo_features WHERE false","DELETE FROM public.geo_events WHERE false"}) {
                var denied=assertThrows(java.sql.SQLException.class,()->s.execute(sql));
                assertEquals("42501",denied.getSQLState());
            }
        }
    }
}

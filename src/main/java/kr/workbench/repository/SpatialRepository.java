package kr.workbench.repository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import kr.workbench.domain.Spatial;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;
import org.locationtech.jts.io.WKBWriter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Repository;

@Repository
public class SpatialRepository {
    private final DriverManagerDataSource source;
    private final String healthSql = sql("health");
    private final String insertSql = sql("insert-event");
    private final String nearbySql = sql("nearby");
    private final String tileSql = sql("tile");

    public SpatialRepository(DriverManagerDataSource source) throws IOException {
        this.source = source;
    }

    private static String sql(String name) throws IOException {
        return new ClassPathResource("db/" + name + ".sql").getContentAsString(StandardCharsets.UTF_8);
    }

    private void requirePostgis() throws SQLException {
        if (!source.getUrl().startsWith("jdbc:postgresql:")) throw new SQLException("PostGIS가 필요합니다.");
    }

    public boolean health() throws SQLException {
        try (var connection = source.getConnection();
             var query = connection.prepareStatement(healthSql);
             var rows = query.executeQuery()) {
            return rows.next() && rows.getInt(1) == 1;
        }
    }

    public String save(String kind, String body) throws SQLException {
        String id = UUID.randomUUID().toString();
        try (var connection = source.getConnection();
             var query = connection.prepareStatement(insertSql)) {
            query.setString(1, id);
            query.setString(2, kind);
            query.setString(3, body);
            query.executeUpdate();
        }
        return id;
    }

    public List<Geometry> nearby(Geometry target) throws SQLException, ParseException {
        requirePostgis();
        var refs = new ArrayList<Geometry>();
        try (var connection = source.getConnection();
             var query = connection.prepareStatement(nearbySql)) {
            query.setBytes(1, new WKBWriter().write(target));
            var reader = new WKBReader();
            try (var rows = query.executeQuery()) {
                while (rows.next()) refs.add(reader.read(rows.getBytes(1)));
            }
        }
        return refs;
    }

    public byte[] tile(int z, int x, int y) throws SQLException {
        Spatial.check(z >= 0 && z <= 22 && x >= 0 && y >= 0 && x < (1 << z) && y < (1 << z), "타일 범위 오류");
        requirePostgis();
        try (var connection = source.getConnection();
             var query = connection.prepareStatement(tileSql)) {
            query.setInt(1, z);
            query.setInt(2, x);
            query.setInt(3, y);
            try (var rows = query.executeQuery()) {
                rows.next();
                return rows.getBytes(1);
            }
        }
    }
}

package kr.workbench.integration;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.csv.*;
import org.apache.poi.ss.usermodel.*;
import org.geotools.api.data.*;
import org.geotools.api.feature.simple.*;
import org.geotools.data.collection.ListFeatureCollection;
import org.geotools.data.shapefile.ShapefileDataStore;
import org.geotools.feature.simple.*;
import org.geotools.geopkg.*;
import org.geotools.referencing.CRS;
import org.locationtech.jts.geom.*;
import static kr.workbench.domain.Spatial.*;

public final class Fileset {
    private static final Charset KOREAN = Charset.forName("MS949");

    public static List<Map<String,String>> rows(InputStream stream,boolean excel,int max) throws Exception {
        var result=new ArrayList<Map<String,String>>();
        if (excel) {
            try (var book=WorkbookFactory.create(stream)) {
                var sheet=book.getSheetAt(0);
                var header=sheet.getRow(0);
                var fmt=new DataFormatter();
                check(header!=null && header.getLastCellNum()<=256,"첫 행에 열 이름이 필요합니다.");
                for (var row:sheet) {
                    if (row.getRowNum()==0) continue;
                    check(result.size()<max,"처리 건수 초과");
                    var item=new LinkedHashMap<String,String>();
                    for (int c=0;c<header.getLastCellNum();c++)
                        item.put(fmt.formatCellValue(header.getCell(c)).trim(),fmt.formatCellValue(row.getCell(c)));
                    result.add(item);
                }
            }
        } else {
            var reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8));
            reader.mark(1);
            if (reader.read()!=0xfeff) reader.reset();
            try (var csv=CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get().parse(reader)) {
                for (var r:csv) {
                    check(result.size()<max && r.size()<=256,"행 또는 열 수 초과");
                    result.add(r.toMap());
                }
            }
        }
        return result;
    }

    public static byte[] export(ArrayNode features,String format,int epsg) throws Exception {
        check(!features.isEmpty() && Set.of("csv","gpkg","shp").contains(format),"데이터와 출력 형식을 확인하세요.");
        var columns=new LinkedHashSet<String>();
        var shapes=new ArrayList<Geometry>();
        for (var feature:features) {
            feature.path("properties").fieldNames().forEachRemaining(columns::add);
            check(columns.size()<=250,"속성 열이 너무 많습니다.");
            shapes.add(project(read(feature.path("geometry")),4326,epsg));
        }
        if (format.equals("csv")) {
            var bytes=new ByteArrayOutputStream();
            try (var out=new OutputStreamWriter(bytes,StandardCharsets.UTF_8);
                 var csv=new CSVPrinter(out,CSVFormat.DEFAULT)) {
                out.write('\ufeff');
                for (var key:columns) csv.print(safe(key));
                csv.printRecord("center_x","center_y","WKT");
                for (int i=0;i<features.size();i++) {
                    for (var key:columns) csv.print(safe(features.get(i).path("properties").path(key).asText("")));
                    var shape=shapes.get(i);
                    csv.printRecord(shape.getCentroid().getX(),shape.getCentroid().getY(),shape.toText());
                }
            }
            return bytes.toByteArray();
        }
        boolean shp=format.equals("shp");
        var builder=new SimpleFeatureTypeBuilder();
        builder.setName("result");
        builder.setCRS(CRS.decode("EPSG:"+epsg,true));
        Class<?> binding=shapes.get(0).getClass();
        check(shapes.stream().allMatch(binding::isInstance),"같은 도형 유형끼리 내보내세요.");
        builder.add("geom",binding);
        var used=new HashSet<>(List.of("fid","geom"));
        int n=0;
        for (var key:columns) {
            String field=key;
            if (!key.matches("[a-zA-Z_][a-zA-Z_0-9]{0,"+(shp?9:62)+"}") || used.contains(key.toLowerCase(Locale.ROOT))) {
                do { field="field"+(++n); } while(used.contains(field));
            }
            used.add(field.toLowerCase(Locale.ROOT));
            builder.length(shp?254:4096).add(field,String.class);
        }
        var schema=builder.buildFeatureType();
        var collection=new ListFeatureCollection(schema);
        for (int i=0;i<features.size();i++) {
            var row=new SimpleFeatureBuilder(schema);
            row.add(shapes.get(i));
            for(var key:columns) row.add(features.get(i).path("properties").path(key).asText(""));
            collection.add(row.buildFeature(null));
        }
        var dir=Files.createTempDirectory("geo-workbench-");
        try {
            if (!shp) {
                Path path=dir.resolve("result.gpkg");
                try (var db=new GeoPackage(path.toFile())) {
                    db.init();
                    var entry=new FeatureEntry();
                    entry.setTableName("result");
                    entry.setSrid(epsg);
                    db.add(entry,collection);
                }
                return Files.readAllBytes(path);
            }
            var store=new ShapefileDataStore(dir.resolve("result.shp").toUri().toURL());
            try {
                store.setCharset(KOREAN);
                store.createSchema(schema);
                ((SimpleFeatureStore)store.getFeatureSource()).addFeatures(collection);
            } finally { store.dispose(); }
            Files.writeString(dir.resolve("result.cpg"),"CP949");
            var bytes=new ByteArrayOutputStream();
            try (var zip=new ZipOutputStream(bytes); var paths=Files.list(dir)) {
                for (var path:paths.toList()) {
                    zip.putNextEntry(new ZipEntry(path.getFileName().toString()));
                    Files.copy(path,zip);
                    zip.closeEntry();
                }
            }
            return bytes.toByteArray();
        } finally {
            try (var paths=Files.list(dir)) { for (var path:paths.toList()) Files.deleteIfExists(path); }
            Files.deleteIfExists(dir);
        }
    }
    private static String safe(String s) {
        return s.stripLeading().matches("(?s)^[=+@-].*") && !s.matches("-?[0-9.]+") ? "'"+s:s;
    }

    public static ArrayNode load(Path file) throws Exception {
        var output=JSON.createArrayNode();
        if (file.toString().toLowerCase(Locale.ROOT).endsWith(".gpkg")) {
            try (var db=new GeoPackage(file.toFile())) {
                for (var entry:db.features()) try (var reader=db.reader(entry,null,Transaction.AUTO_COMMIT)) {
                    while (reader.hasNext()) append(output,reader.next(),entry.getSrid());
                }
            }
        } else {
            var store=new ShapefileDataStore(file.toUri().toURL());
            try {
                store.setCharset(KOREAN);
                var crs=store.getSchema().getCoordinateReferenceSystem();
                Integer code=crs==null?null:CRS.lookupEpsgCode(crs,true);
                check(code!=null,"SHP 좌표계가 필요합니다.");
                try (var reader=store.getFeatureReader()) {
                    while (reader.hasNext()) append(output,reader.next(),code);
                }
            } finally { store.dispose(); }
        }
        return output;
    }
    private static void append(ArrayNode output,SimpleFeature f,int code) throws Exception {
        if (!(f.getDefaultGeometry() instanceof Geometry g)) return;
        var node=output.addObject().put("type","Feature");
        node.set("geometry",json(project(g,code,4326)));
        var tags=node.putObject("properties");
        for (var p:f.getProperties()) if (!(p.getValue() instanceof Geometry))
            tags.put(p.getName().getLocalPart(),Objects.toString(p.getValue(),""));
    }
}

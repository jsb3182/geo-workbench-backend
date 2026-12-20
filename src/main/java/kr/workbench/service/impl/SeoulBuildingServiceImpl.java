package kr.workbench.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import kr.workbench.repository.SeoulBuildingRepository;
import kr.workbench.service.SeoulBuildingService;
import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("local")
public class SeoulBuildingServiceImpl extends EgovAbstractServiceImpl implements SeoulBuildingService {
    private final SeoulBuildingRepository repository;

    public SeoulBuildingServiceImpl(SeoulBuildingRepository repository) {
        this.repository = repository;
    }

    private static void check(boolean valid) throws IOException {
        if (!valid) throw new IOException("서울 건물 자료 형식 확인 필요");
    }

    private static double number(JsonNode value) throws IOException {
        check(value.isNumber() && Double.isFinite(value.doubleValue()));
        return value.doubleValue();
    }

    private static void validate(JsonNode row) throws IOException {
        check(row != null && row.isArray() && row.size()==5 && row.get(0).isInt()
                && row.get(0).intValue()>0 && row.get(0).intValue()<=695789);
        JsonNode box=row.get(1), height=row.get(2), floors=row.get(3), shape=row.get(4);
        check(box.isArray() && box.size()==4 && shape.isArray() && !shape.isEmpty() && shape.size()<=1000);
        if (!height.isNull()) check(number(height)>0 && height.doubleValue()<=1000);
        if (!floors.isNull()) check(number(floors)>0 && floors.doubleValue()<=200
                && floors.doubleValue()==Math.rint(floors.doubleValue()));
        double w=number(box.get(0)), s=number(box.get(1)), e=number(box.get(2)), n=number(box.get(3));
        check(w<e && s<n && e-w<=5000 && n-s<=5000);
        int points=0;
        for (JsonNode ring:shape) {
            check(ring.isArray() && ring.size()>=3 && (points+=ring.size())<=4000);
            for (JsonNode point:ring) {
                check(point.isArray() && point.size()==2);
                double x=number(point.get(0)), y=number(point.get(1));
                // SHP 원형 확인 허용차와 mm 단위 반올림 오차만 허용한다.
                check(w-.0015<=x && x<=e+.0015 && s-.0015<=y && y<=n+.0015);
            }
        }
    }

    @Override
    public List<JsonNode> read(double east, double north) throws IOException {
        if (!(east>=170000 && east<=230000 && north>=530000 && north<=585000))
            throw new IllegalArgumentException("서울 범위 확인 필요");
        repository.verify();
        Map<Integer,JsonNode> result = new LinkedHashMap<>();
        int[] bytes={0};
        SeoulBuildingRepository.RowHandler select = (row,length)->{
            validate(row);
            JsonNode box=row.get(1);
            if (box.get(0).asDouble()>east+160 || box.get(2).asDouble()<east-160 ||
                box.get(1).asDouble()>north+160 || box.get(3).asDouble()<north-160) return;
            JsonNode previous=result.putIfAbsent(row.get(0).intValue(),row);
            if (previous==null) bytes[0]+=length;
            else check(previous.equals(row));
            if (result.size()>1500 || bytes[0]>3000000) throw new TooManyBuildings();
        };
        for (int x=(int)(east-160)/2000; x<=(int)(east+160)/2000; x++)
            for (int y=(int)(north-160)/2000; y<=(int)(north+160)/2000; y++)
                repository.scan(x,y,select);
        return List.copyOf(result.values());
    }
}

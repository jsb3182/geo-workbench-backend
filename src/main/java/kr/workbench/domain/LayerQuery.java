package kr.workbench.domain;

import com.fasterxml.jackson.databind.JsonNode;
import static kr.workbench.domain.Spatial.check;

public final class LayerQuery {
    private LayerQuery() {}

    public static String box(JsonNode bounds) {
        check(bounds.isArray() && bounds.size()==4,"검색 범위를 선택하세요.");
        for(var value:bounds)check(value.isNumber() && Double.isFinite(value.doubleValue()),"좌표를 확인하세요.");
        double west=bounds.get(0).doubleValue(), south=bounds.get(1).doubleValue();
        double east=bounds.get(2).doubleValue(), north=bounds.get(3).doubleValue();
        check(west>=-180 && west<east && east<=180 && south>=-90 && south<north && north<=90,"검색 범위 오류");
        return "BOX("+west+","+south+","+east+","+north+")";
    }
}

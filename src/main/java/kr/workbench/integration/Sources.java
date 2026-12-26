package kr.workbench.integration;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.io.IOException;
import static java.nio.charset.StandardCharsets.UTF_8;
import static kr.workbench.domain.Spatial.*;

public final class Sources implements GeocoderPort {
    private final String sidecar, vworld;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    static final Set<String> LAYERS = Set.of("LP_PA_CBND_BUBUN","LT_C_UQ111","LT_C_UQ112","LT_C_UQ113",
        "LT_C_UQ114","LT_C_UPISUQ161","LT_C_UD801","LT_C_SPBD",
        "LT_C_ADSIDO_INFO","LT_C_ADSIGG_INFO","LT_C_ADEMD_INFO","LT_C_ADRI_INFO");
    public Sources(String sidecar, String vworld) { this.sidecar=sidecar; this.vworld=vworld; }

    public boolean sidecarAvailable() {
        if (sidecar.isBlank()) return false;
        try {
            var url = URI.create(sidecar + "/").toURL();
            if (!(url.openConnection() instanceof HttpURLConnection probe)) return false;
            probe.setConnectTimeout(500);
            probe.setReadTimeout(800);
            probe.setInstanceFollowRedirects(false);
            try { return probe.getResponseCode() == 200; }
            finally { probe.disconnect(); }
        } catch (IOException | IllegalArgumentException ignored) {
            return false;
        }
    }

    private JsonNode get(String base,String endpoint,String... args) throws Exception {
        StringJoiner params=new StringJoiner("&");
        for (int i=0;i<args.length;i+=2) params.add(args[i]+"="+URLEncoder.encode(args[i+1],UTF_8));
        var request=HttpRequest.newBuilder(URI.create(base+endpoint+"?"+params)).timeout(Duration.ofSeconds(12)).build();
        int limit="/req/data".equals(endpoint) ? LimitedBody.LAYER_JSON : LimitedBody.SMALL_JSON;
        var reply=http.send(request,info -> new LimitedBody(limit));
        if (reply.statusCode()!=200) throw new IOException("공간정보 서비스 통신 실패");
        return JSON.readTree(reply.body());
    }
    private JsonNode local(String endpoint, String... args) throws InterruptedException {
        if (!sidecar.isBlank()) try { return get(sidecar,endpoint,args); }
        catch (InterruptedException e) { throw e; }
        catch (Exception ignored) { /* 사이드카 중단 시 브이월드로 전환한다. */ }
        return JSON.nullNode();
    }
    private JsonNode remote(String key,String endpoint,String... args) throws Exception {
        check(!key.isBlank(),"브이월드 키가 필요합니다.");
        String[] all=Arrays.copyOf(args,args.length+4);
        all[args.length]="key"; all[args.length+1]=key;
        all[args.length+2]="format"; all[args.length+3]="json";
        var rsp=get(vworld,endpoint,all).path("response");
        if (rsp.path("status").asText().equals("NOT_FOUND")) return JSON.nullNode();
        if (!rsp.path("status").asText().equals("OK")) throw new IOException("브이월드 요청 실패");
        return rsp;
    }
    private ObjectNode point(String source,String name,String legal,String admin,double x,double y) throws Exception {
        var xy=xy(4326,5186,x,y);
        return JSON.createObjectNode().put("source",source).put("address",name).put("legalCode",legal)
            .put("adminCode",admin).put("lon",x).put("lat",y).put("x",xy[0]).put("y",xy[1]);
    }
    public ObjectNode forward(String q,String type,String key) throws Exception {
        q=GeocoderPort.normalizeAddress(q);
        check(!q.isEmpty() && q.length()<=300 && Set.of("ROAD","PARCEL").contains(type),"주소와 유형을 확인하세요.");
        var hit=local("/geocode","q",q).path("results").path(0);
        if (hit.path("success").asBoolean() && hit.hasNonNull("x_axis") && hit.hasNonNull("y_axis"))
            return point("geocoder-kr",hit.path("address").asText(q),hit.path("lc").asText(),hit.path("hc").asText(),
                hit.path("x_axis").asDouble(Double.NaN),hit.path("y_axis").asDouble(Double.NaN));
        var rsp=remote(key,"/req/address","service","address","request","getcoord","version","2.0",
            "address",q,"type",type,"refine","true","crs","EPSG:4326");
        var p=rsp.path("result").path("point");
        var refined=rsp.path("refined");
        var s=refined.path("structure");
        check(p.hasNonNull("x") && p.hasNonNull("y"),"일치하는 주소가 없습니다.");
        String code=s.path("level4LC").asText();
        boolean hasPnu=code.matches("[0-9]{19}");
        var result=point("브이월드",refined.path("text").asText(q),hasPnu?code.substring(0,10):code,
            s.path("level4AC").asText(),p.path("x").asDouble(Double.NaN),p.path("y").asDouble(Double.NaN));
        if (hasPnu) result.put("pnu",code);
        return result;
    }
    public ObjectNode reverse(double lon,double lat,String key) throws Exception {
        xy(4326,4326,lon,lat);
        var hit=local("/reverse_geocode","x",String.valueOf(lon),"y",String.valueOf(lat));
        if (hit.path("success").asBoolean()) {
            String pnu=hit.path("PNU").asText("");
            return point("geocoder-kr",hit.path("address").asText(),pnu.length()==19?pnu.substring(0,10):"",
                hit.path("hc").asText(),lon,lat).put("pnu",pnu);
        }
        var rows=remote(key,"/req/address","service","address","request","getAddress","version","2.0",
            "point",lon+","+lat,"type","BOTH","zipcode","true","crs","EPSG:4326").path("result");
        check(!rows.isEmpty(),"해당 위치의 주소가 없습니다.");
        var s=rows.path(0).path("structure");
        var out=point("브이월드",rows.path(0).path("text").asText(),s.path("level4LC").asText(),s.path("level4AC").asText(),lon,lat);
        for(var r:rows) out.put(r.path("type").asText().toLowerCase(Locale.ROOT),r.path("text").asText());
        return out;
    }
    public ArrayNode layer(String layer,String geom,String attr,String key,int limit) throws Exception {
        check(LAYERS.contains(layer) && (!geom.isBlank() || !attr.isBlank()),"레이어와 검색 범위를 지정하세요.");
        var all=JSON.createArrayNode();
        for (int page=1;all.size()<limit;page++) {
            var params=new ArrayList<>(List.of("service","data","request","GetFeature","version","2.0",
                "data",layer,"crs","EPSG:4326","size",String.valueOf(Math.min(1000,limit)),
                "page",String.valueOf(page),"geometry","true","attribute","true"));
            if (!geom.isBlank()) { params.add("geomFilter");params.add(geom); }
            if (!attr.isBlank()) { params.add("attrFilter");params.add(attr); }
            var rsp=remote(key,"/req/data",params.toArray(String[]::new));
            var rows=rsp.path("result").path("featureCollection").path("features");
            if (rows.isEmpty()) break;
            for (var f:rows) if (all.size()<limit) all.add(f);
            if (all.size()>=rsp.path("record").path("total").asInt(all.size())) break;
        }
        return all;
    }
}

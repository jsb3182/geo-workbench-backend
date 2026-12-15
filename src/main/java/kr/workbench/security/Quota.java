package kr.workbench.security;

import java.time.*;
import java.util.*;

final class Quota {
    private static final ZoneId SEOUL=ZoneId.of("Asia/Seoul");
    private static final int DAILY_LIMIT=20, ADDRESS_LIMIT=100000;
    private final Map<String,Integer> counts=new HashMap<>();
    private LocalDate date;

    boolean allow(String address) {return allow(address,Instant.now());}

    synchronized boolean allow(String address, Instant time) {
        LocalDate day=time.atZone(SEOUL).toLocalDate();
        // 자정을 지나 뒤늦게 처리되는 요청으로 새 날짜의 카운터를 지우지 않는다.
        if(date!=null && day.isBefore(date))return false;
        if(!day.equals(date)){counts.clear();date=day;}
        int used=counts.getOrDefault(address,0);
        if(used>=DAILY_LIMIT || used==0 && counts.size()>=ADDRESS_LIMIT)return false;
        counts.put(address,used+1);
        return true;
    }
}

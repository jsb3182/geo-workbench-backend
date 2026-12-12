package kr.workbench;

import java.util.*;
import java.util.regex.Pattern;

final class Parcels {
    private static final Pattern LOT = Pattern.compile(
        "^(?:[가-힣]+\\s+)*(?:(산)?\\s*(\\d{1,4})(?:-(\\d{1,4}))?|-(\\d{1,4}))(?:~+(\\d{1,4}))?(?:번지)?(?:\\s+[^0-9~\\-].*)?$");

    static List<String> parse(String district, String text, int limit) {
        if (!district.matches("[0-9]{10}")) throw new IllegalArgumentException("법정동 코드 10자리가 필요합니다.");
        var ids = new LinkedHashSet<String>();
        int main = 0, kind = 1, count = 0;
        for (String part : text.replace('～','~').replaceAll("\\s*([-~])\\s*", "$1").split("[,;\\r\\n]+")) {
            if (part.isBlank()) continue;
            var m = LOT.matcher(part.trim());
            if (!m.matches()) throw new IllegalArgumentException("지번 형식을 확인하세요.");
            boolean omitted = m.group(4) != null;
            if (!omitted) {
                kind = m.group(1) == null ? 1 : 2;
                main = Integer.parseInt(m.group(2));
            }
            boolean sub = omitted || m.group(3) != null;
            int from = sub ? Integer.parseInt(m.group(omitted?4:3)) : main;
            int to = m.group(5) == null ? from : Integer.parseInt(m.group(5));
            if (main == 0 || from == 0 || to < from || to-from+1 > limit-count)
                throw new IllegalArgumentException("본번, 부번 범위 또는 최대 건수를 확인하세요.");
            for (int i=from; i<=to; i++) {
                ids.add(district + kind + String.format(Locale.ROOT,"%04d%04d",sub?main:i,sub?i:0));
                count++;
            }
        }
        if (ids.isEmpty()) throw new IllegalArgumentException("지번을 입력하세요.");
        return List.copyOf(ids);
    }
}

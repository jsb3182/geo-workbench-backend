package kr.workbench.integration;

import com.fasterxml.jackson.databind.node.ObjectNode;

public interface GeocoderPort {
    static String normalizeAddress(String query) {
        return query.trim().replaceAll("\\s+"," ");
    }

    ObjectNode forward(String query, String type, String key) throws Exception;
    ObjectNode reverse(double lon, double lat, String key) throws Exception;
}

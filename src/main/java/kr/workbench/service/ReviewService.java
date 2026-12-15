package kr.workbench.service;

import com.fasterxml.jackson.databind.JsonNode;

public interface ReviewService {
    String save(String kind, JsonNode body) throws Exception;
}

package kr.workbench.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.List;

public interface SeoulBuildingService {
    class TooManyBuildings extends IOException {}
    List<JsonNode> read(double east, double north) throws IOException;
}

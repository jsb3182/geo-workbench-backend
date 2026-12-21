package kr.workbench.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import kr.workbench.repository.SeoulBuildingRepository;
import kr.workbench.service.SeoulBuildingService;
import kr.workbench.service.impl.SeoulBuildingServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@Profile("local")
class SeoulController {
    static final String SHA=SeoulBuildingRepository.SHA;
    private final SeoulBuildingService service;

    @Autowired
    SeoulController(SeoulBuildingService service) {
        this.service=service;
    }

    // 기존 독립 시험에서도 동일한 서비스와 색인 검사를 거친다.
    SeoulController(ObjectMapper mapper,String folder) {
        this(new SeoulBuildingServiceImpl(new SeoulBuildingRepository(mapper,folder)));
    }

    record Center(double east, double north) {}

    // 기존 로컬 프로필의 루프백·동일 출처 제한을 따른다. 질의 위치를 URL에 남기지 않는다.
    @PostMapping("/api/site/seoul")
    ResponseEntity<List<JsonNode>> buildings(@RequestBody Center center) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(read(center.east(),center.north()));
        } catch (SeoulBuildingService.TooManyBuildings e) {
            throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(BAD_REQUEST);
        } catch (IOException e) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        }
    }

    List<JsonNode> read(double east,double north) throws IOException {
        return service.read(east,north);
    }
}

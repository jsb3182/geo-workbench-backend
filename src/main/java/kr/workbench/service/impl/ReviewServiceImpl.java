package kr.workbench.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import kr.workbench.repository.SpatialRepository;
import kr.workbench.service.ReviewService;
import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class ReviewServiceImpl extends EgovAbstractServiceImpl implements ReviewService {
    private static final Set<String> KINDS = Set.of("/api/reviews", "/api/feedback");
    private final SpatialRepository repository;

    public ReviewServiceImpl(SpatialRepository repository) {
        this.repository = repository;
    }

    @Override
    public String save(String kind, JsonNode body) throws Exception {
        if (!KINDS.contains(kind) || !body.isObject() || body.isEmpty())
            throw processException("review.invalid");

        String json = body.toString();
        if (json.length() >= 16000) throw processException("review.invalid");
        return repository.save(kind, json);
    }
}

package kr.workbench.web;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import kr.workbench.service.BriefingService;
import kr.workbench.service.ReviewService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.HandlerMapping;

@RestController
@RequestMapping("/api")
class ReviewController {
    private final BriefingService briefings;
    private final ReviewService reviews;

    ReviewController(BriefingService briefings, ReviewService reviews) {
        this.briefings = briefings;
        this.reviews = reviews;
    }

    @PostMapping("/brief")
    Map<String, Object> brief(@RequestBody JsonNode body) throws Exception {
        return briefings.brief(body);
    }

    @PostMapping({"/reviews", "/feedback"})
    Map<String, String> save(@RequestBody JsonNode body, HttpServletRequest request) throws Exception {
        String path = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return Map.of("id", reviews.save(path, body));
    }
}

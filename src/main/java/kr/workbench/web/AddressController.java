package kr.workbench.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import kr.workbench.service.AddressService;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class AddressController {
    private final AddressService addresses;
    private final Environment env;

    AddressController(AddressService addresses, Environment env) {
        this.addresses = addresses;
        this.env = env;
    }

    private String key(HttpServletRequest request) {
        String header = request.getHeader("X-VWorld-Key");
        return header == null || header.isBlank() ? env.getProperty("VWORLD_KEY", "") : header.trim();
    }

    @PostMapping("/geocode")
    JsonNode geocode(@RequestBody JsonNode body, HttpServletRequest request) throws Exception {
        return addresses.geocode(body, key(request));
    }

    @PostMapping("/reverse")
    JsonNode reverse(@RequestBody JsonNode body, HttpServletRequest request) throws Exception {
        return addresses.reverse(body, key(request));
    }

    @PostMapping("/batch")
    ArrayNode batch(@RequestBody JsonNode body, HttpServletRequest request) throws Exception {
        return addresses.batch(body, key(request));
    }

    @PostMapping("/parcels")
    Map<String, Object> parcels(@RequestBody JsonNode body, HttpServletRequest request) throws Exception {
        return addresses.parcels(body, key(request));
    }

    @PostMapping("/layer")
    ArrayNode layer(@RequestBody JsonNode body, HttpServletRequest request) throws Exception {
        return addresses.layer(body, key(request));
    }
}

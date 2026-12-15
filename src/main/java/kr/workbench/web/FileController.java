package kr.workbench.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import kr.workbench.service.FileService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
class FileController {
    private final FileService files;

    FileController(FileService files) {
        this.files = files;
    }

    @PostMapping("/batch/read")
    List<Map<String, String>> readFile(@RequestParam("file") MultipartFile file) throws Exception {
        try (var stream = file.getInputStream()) {
            return files.rows(stream, file.getOriginalFilename());
        }
    }

    @GetMapping("/files")
    List<String> files() throws IOException {
        return files.files();
    }

    @PostMapping("/files")
    ArrayNode load(@RequestBody JsonNode body) throws Exception {
        return files.load(body.path("file").asText());
    }
}

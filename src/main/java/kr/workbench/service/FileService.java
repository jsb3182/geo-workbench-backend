package kr.workbench.service;

import com.fasterxml.jackson.databind.node.ArrayNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import kr.workbench.config.WorkbenchSettings;
import kr.workbench.integration.Fileset;
import org.springframework.stereotype.Service;
import static kr.workbench.domain.Spatial.check;

@Service
public class FileService {
    private final WorkbenchSettings settings;

    public FileService(WorkbenchSettings settings) {
        this.settings = settings;
    }

    public List<Map<String, String>> rows(InputStream stream, String filename) throws Exception {
        String name = Objects.toString(filename, "").toLowerCase(Locale.ROOT);
        check(name.endsWith(".xlsx") || name.endsWith(".csv"), "CSV 또는 XLSX만 지원합니다.");
        return Fileset.rows(stream, name.endsWith(".xlsx"), settings.rowLimit());
    }

    private Path folder() throws IOException {
        check(settings.local() && !settings.folder().isBlank(), "로컬 GIS_FOLDER를 설정하세요.");
        return Path.of(settings.folder()).toRealPath();
    }

    private List<String> files(Path folder) throws IOException {
        try (var paths = Files.list(folder)) {
            return paths.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                .map(p -> p.getFileName().toString())
                .filter(f -> f.matches("(?i).+\\.(gpkg|shp)")).toList();
        }
    }

    public List<String> files() throws IOException {
        return files(folder());
    }

    public ArrayNode load(String name) throws Exception {
        Path root = folder();
        check(files(root).contains(name), "허용되지 않은 파일입니다.");
        Path file = root.resolve(name).toRealPath();
        check(file.getParent().equals(root), "허용되지 않은 경로입니다.");
        return Fileset.load(file);
    }
}

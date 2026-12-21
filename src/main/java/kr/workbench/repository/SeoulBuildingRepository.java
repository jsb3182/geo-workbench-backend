package kr.workbench.repository;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class SeoulBuildingRepository {
    public static final String SHA="be86e255505eccb5599eac82eb92adb21751a5b6491e1e2ebebf0c1b90c94f35";
    private final Path folder;
    private final ObjectReader reader;

    public SeoulBuildingRepository(ObjectMapper mapper,
            @Value("${geo.seoul:E:/geo_ai_data/datasets/vworld/18-seoul-20261209/grid-v1}") String folder) {
        this.reader = mapper.readerFor(JsonNode.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
        this.folder = Path.of(folder);
    }

    private static void check(Path file, int limit) throws IOException {
        if (Files.isSymbolicLink(file) || !Files.isRegularFile(file) || Files.size(file) > limit)
            throw new IOException("서울 색인 파일 확인 필요");
    }

    public void verify() throws IOException {
        Path index = folder.resolve("index.jsonl");
        check(index,4096);
        JsonNode meta = reader.readTree(Files.readString(index));
        if (meta == null || !SHA.equals(meta.path("sha256").asText()) || !meta.path("records").isInt()
                || meta.path("records").asInt() != 695789) throw new IOException("서울 색인 판본 불일치");
    }

    @FunctionalInterface
    public interface RowHandler {
        void accept(JsonNode row, int length) throws IOException;
    }

    public void scan(int x, int y, RowHandler handler) throws IOException {
        Path file = folder.resolve(x+"-"+y+".jsonl");
        if (Files.notExists(file) && !Files.isSymbolicLink(file)) return;
        check(file,32000000);
        try (var source=Files.newBufferedReader(file)) {
            for (String line; (line=source.readLine())!=null;) {
                if (line.length()>160000) throw new IOException("한 행 크기 초과");
                handler.accept(reader.readTree(line),line.length());
            }
        }
    }
}

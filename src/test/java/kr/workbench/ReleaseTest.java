package kr.workbench;

import kr.workbench.config.WorkbenchSettings;
import kr.workbench.repository.SpatialRepository;
import kr.workbench.service.SpatialService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReleaseTest {
    private static final String SHA = "ab19".repeat(10);

    @Test void 웹운영이미지에서만커밋표시() throws Exception {
        var stored = mock(SpatialRepository.class);
        when(stored.health()).thenReturn(true);
        for (var profile : new String[]{"web","local","test"}) {
            for (var value : new String[]{"", SHA, SHA.toUpperCase(), SHA+"x", "private", SHA+"\n"}) {
                var env = new MockEnvironment().withProperty("workbench.revision",value);
                env.setActiveProfiles(profile);
                var api = new SpatialService(new WorkbenchSettings(env), stored, mock(kr.workbench.integration.Sources.class));
                var fields = api.health();
                assertEquals(true, fields.get("database"));
                assertEquals("local".equals(profile) ? "local" : "web", fields.get("profile"));
                if ("web".equals(profile) && SHA.equals(value)) assertEquals(SHA, fields.get("revision"));
                else assertFalse(fields.containsKey("revision"));
            }
        }
    }
}

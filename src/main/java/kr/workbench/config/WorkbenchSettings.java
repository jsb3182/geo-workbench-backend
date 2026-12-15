package kr.workbench.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public final class WorkbenchSettings {
    private final boolean local;
    private final String folder;
    private final String sidecar;

    public WorkbenchSettings(Environment env) {
        local = env.matchesProfiles("local");
        folder = env.getProperty("GIS_FOLDER", "");
        sidecar = env.getProperty("GEOCODER_KR_URL", local ? "http://127.0.0.1:4002" : "");
    }

    public boolean local() { return local; }
    public int rowLimit() { return local ? Integer.MAX_VALUE : 1000; }
    public String folder() { return folder; }
    public String sidecar() { return sidecar; }
}

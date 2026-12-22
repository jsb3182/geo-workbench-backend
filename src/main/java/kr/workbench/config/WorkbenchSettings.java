package kr.workbench.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public final class WorkbenchSettings {
    private final boolean local;
    private final String folder;
    private final String sidecar;
    private final String revision;

    public WorkbenchSettings(Environment env) {
        local = env.matchesProfiles("local");
        String sha = env.getProperty("workbench.revision", "");
        revision = !local && env.matchesProfiles("web") && sha.matches("[0-9a-f]{40}") ? sha : "";
        folder = env.getProperty("GIS_FOLDER", "");
        sidecar = env.getProperty("GEOCODER_KR_URL", local ? "http://127.0.0.1:4002" : "");
    }

    public boolean local() { return local; }
    public int rowLimit() { return local ? Integer.MAX_VALUE : 1000; }
    public String revision() { return revision; }
    public String folder() { return folder; }
    public String sidecar() { return sidecar; }
}

package kr.workbench.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import kr.workbench.config.WorkbenchSettings;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

@Component
class RequestGuard extends OncePerRequestFilter {
    private final WorkbenchSettings settings;
    private final Quota quota = new Quota();

    RequestGuard(WorkbenchSettings settings) {
        this.settings = settings;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (settings.local()) {
            String host = req.getServerName();
            String origin = req.getHeader("Origin");
            boolean loopback = host.equals("127.0.0.1") || host.equals("localhost");
            boolean sameOrigin = origin == null || origin.equals("http://" + host + ":" + req.getServerPort());
            if (!loopback || !sameOrigin) {
                res.sendError(403);
                return;
            }
        } else if (req.getMethod().equals("POST")) {
            // 하위 경로에 배포해도 API 제한을 동일하게 적용한다.
            String path = UrlPathHelper.defaultInstance.getPathWithinApplication(req);
            if (path.startsWith("/api/") && !allowed(req, res, path)) return;
        }
        chain.doFilter(req, res);
    }

    private boolean allowed(HttpServletRequest req, HttpServletResponse res, String path) throws IOException {
        long limit = path.equals("/api/batch/read") ? 21L << 20 : 20L << 20;
        long size = req.getContentLengthLong();
        if (size < 0 || size > limit) {
            res.sendError(413);
            return false;
        }
        String key = req.getHeader("X-VWorld-Key");
        if ((key == null || key.isBlank()) && !quota.allow(req.getRemoteAddr())) {
            res.sendError(429, "오늘 체험 한도에 도달했습니다. 본인 키를 입력하세요.");
            return false;
        }
        return true;
    }
}

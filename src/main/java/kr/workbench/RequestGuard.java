package kr.workbench;

import java.io.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class RequestGuard extends OncePerRequestFilter {
    private final Storage db;
    private final Quota quota=new Quota();
    RequestGuard(Storage db) { this.db=db; }
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException, IOException {
        String path=req.getRequestURI();
        if (db.local) {
            String host=req.getServerName();
            String origin=req.getHeader("Origin");
            if (!(host.equals("127.0.0.1") || host.equals("localhost")) ||
                origin!=null && !origin.equals("http://"+host+":"+req.getServerPort())) {
                res.sendError(403); return;
            }
        } else if (path.startsWith("/api/") && req.getMethod().equals("POST")) {
            long limit=path.equals("/api/batch/read") ? 21L<<20 : 20L<<20;
            if (req.getContentLengthLong()<0 || req.getContentLengthLong()>limit) { res.sendError(413);return; }
            String key=req.getHeader("X-VWorld-Key");
            if ((key==null || key.isBlank()) && !quota.allow(req.getRemoteAddr())) {
                res.sendError(429,"오늘 체험 한도에 도달했습니다. 본인 키를 입력하세요.");return;
            }
        }
        chain.doFilter(req,res);
    }
}

package kr.workbench.web;

import io.sentry.Sentry;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;
import org.egovframe.rte.fdl.cmmn.exception.EgovBizException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = ReviewController.class)
class ApiErrors {
    @ExceptionHandler({IllegalArgumentException.class, EgovBizException.class})
    ResponseEntity<?> invalid(Exception e) {
        String msg = e.getMessage();
        boolean safe = msg != null && msg.matches("(?s)^[가-힣A-Z][가-힣A-Za-z0-9 .,·]+$");
        return ResponseEntity.badRequest().body(Map.of("message", safe ? msg : "입력값을 확인하세요."));
    }

    @ExceptionHandler({IOException.class, SQLException.class})
    ResponseEntity<?> unavailable() {
        Sentry.captureMessage("공간정보 서비스 또는 데이터베이스 연결 오류");
        return ResponseEntity.status(503).body(Map.of("message", "데이터 형식과 외부 서비스 연결을 확인하세요."));
    }
}

package kr.workbench;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.SpringVersion;
import org.springframework.web.servlet.DispatcherServlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuntimeVersionTest {
    // 부모 POM의 직접 지정이 BOM을 덮어써도 실제로 로드한 모듈로 감지한다.
    @Test
    void runtimeAndTestsUseTheSamePatchedLine() {
        String boot = SpringBootVersion.getVersion();
        String framework = SpringVersion.getVersion();
        assertTrue(Runtime.Version.parse(boot).compareTo(Runtime.Version.parse("3.5.16")) >= 0, boot);
        assertTrue(Runtime.Version.parse(framework).compareTo(Runtime.Version.parse("6.2.19")) >= 0, framework);
        String tomcat = org.apache.catalina.util.ServerInfo.getServerNumber();
        assertTrue(Runtime.Version.parse(tomcat.replaceFirst("\\.0$", "")).compareTo(Runtime.Version.parse("10.1.63")) >= 0, tomcat);
        assertEquals(boot, SpringBootApplication.class.getPackage().getImplementationVersion());
        assertEquals(boot, SpringBootTest.class.getPackage().getImplementationVersion());
        assertEquals(framework, DispatcherServlet.class.getPackage().getImplementationVersion());
    }
}

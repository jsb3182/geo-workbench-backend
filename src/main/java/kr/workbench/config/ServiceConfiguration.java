package kr.workbench.config;

import kr.workbench.integration.Sources;
import org.egovframe.rte.fdl.cmmn.trace.LeaveaTrace;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ServiceConfiguration {
    @Bean
    LeaveaTrace leaveaTrace() {
        return new LeaveaTrace();
    }

    @Bean
    Sources sources(WorkbenchSettings settings) {
        return new Sources(settings.sidecar(), "https://api.vworld.kr");
    }
}

package kr.workbench.config;

import io.sentry.Sentry;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
class MonitoringConfiguration {
    MonitoringConfiguration(Environment env) {
        String dsn=env.getProperty("SENTRY_DSN","");
        if (!dsn.isBlank()) Sentry.init(o -> {
            o.setDsn(dsn); o.setSendDefaultPii(false);
            o.setBeforeSend((event,hint)->{
                var clean=new io.sentry.SentryEvent();
                clean.setLevel(event.getLevel());
                clean.setTransaction("공간정보 API 장애");
                return clean;
            });
        });
    }
}

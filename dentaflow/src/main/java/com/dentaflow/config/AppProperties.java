package com.dentaflow.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Custom application properties under the "dentaflow" namespace.
 */
@Component
@ConfigurationProperties(prefix = "dentaflow")
@Getter
@Setter
public class AppProperties {

    private Session session = new Session();
    private Login login = new Login();
    private Files files = new Files();
    private RateLimit rateLimit = new RateLimit();

    @Getter
    @Setter
    public static class Session {
        private int timeoutMinutes = 30;
    }

    @Getter
    @Setter
    public static class Login {
        private int maxAttempts = 5;
    }

    @Getter
    @Setter
    public static class Files {
        private String uploadDir = "./uploads";
        private long maxSizeBytes = 10_485_760; // 10MB
        private String[] allowedExtensions = {"jpg", "jpeg", "png", "gif", "pdf", "doc", "docx", "csv", "xls", "xlsx"};
    }

    @Getter
    @Setter
    public static class RateLimit {
        private int maxRequests = 100;
        private int windowSeconds = 60;
    }
}

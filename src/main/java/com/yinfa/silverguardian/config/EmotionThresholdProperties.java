package com.yinfa.silverguardian.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "emotion")
public class EmotionThresholdProperties {

    private Threshold threshold = new Threshold();
    private AlertLevel alertLevel = new AlertLevel();
    private Keywords keywords = new Keywords();
    private Cache cache = new Cache();
    private NlpService nlpService = new NlpService();

    @Data
    public static class Threshold {
        private double depression = 0.7;
        private double anxiety = 0.6;
        private double loneliness = 0.5;
        private double happiness = 0.5;
    }

    @Data
    public static class AlertLevel {
        private Severe severe = new Severe();
        private Moderate moderate = new Moderate();
        private int duplicateCheckHours = 1;

        @Data
        public static class Severe {
            private double singleThreshold = 0.9;
            private double combinedThreshold = 1.5;
            private boolean autoNotifyGuardian = true;
        }

        @Data
        public static class Moderate {
            private double singleThreshold = 0.8;
            private boolean requireTwoThresholds = true;
        }
    }

    @Data
    public static class Keywords {
        private List<String> depression;
        private List<String> anxiety;
        private List<String> loneliness;
        private List<String> happiness;
        private List<String> negation;
    }

    @Data
    public static class Cache {
        private boolean enabled = true;
        private int ttlSeconds = 86400;
        private int maxSize = 10000;
        private String keyPrefix = "emotion:analysis:";
    }

    @Data
    public static class NlpService {
        private String mode = "hybrid";
        private String pythonServiceUrl = "http://localhost:8001";
        private int timeout = 30000;
        private boolean fallbackToKeyword = true;
        private double confidenceThreshold = 0.7;
    }
}

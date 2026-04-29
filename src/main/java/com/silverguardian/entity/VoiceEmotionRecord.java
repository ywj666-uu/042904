package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("voice_emotion_record")
public class VoiceEmotionRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String sourceType;

    private String sourceId;

    private String recordingId;

    private BigDecimal durationSeconds;

    private String primaryEmotion;

    private BigDecimal depressionScore;

    private BigDecimal anxietyScore;

    private BigDecimal sadnessScore;

    private BigDecimal angerScore;

    private BigDecimal happinessScore;

    private BigDecimal neutralScore;

    private BigDecimal confidence;

    private String indicators;

    private BigDecimal avgPitchHz;

    private BigDecimal pitchVariation;

    private BigDecimal pitchRange;

    private BigDecimal volumeDb;

    private BigDecimal speechRate;

    private BigDecimal jitter;

    private BigDecimal shimmer;

    private BigDecimal pauseRatio;

    private BigDecimal energyVariation;

    private Integer silentSegments;

    private Integer speechSegments;

    private String transcription;

    private String detectedDialect;

    private Boolean needAlert;

    private String alertLevel;

    private String alertMessage;

    private Boolean alertSent;

    private LocalDateTime alertSentAt;

    private String extraData;

    private Boolean isProcessed;

    private LocalDateTime processedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum SourceType {
        CALL("call", "通话记录"),
        DIARY("diary", "语音日记"),
        AUTOMONITOR("auto_monitor", "自动监测"),
        ACTIVITY("activity", "社区活动"),
        CONSULTATION("consultation", "心理咨询"),
        MANUAL("manual", "手动上传");

        private final String code;
        private final String name;

        SourceType(String code, String name) {
            this.code = code;
            this.name = name;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }

    public enum AlertLevel {
        NORMAL("normal", "正常"),
        MILD("mild", "轻度异常"),
        MODERATE("moderate", "中度异常"),
        SEVERE("severe", "重度异常"),
        CRITICAL("critical", "危急");

        private final String code;
        private final String name;

        AlertLevel(String code, String name) {
            this.code = code;
            this.name = name;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }
}

package com.yinfa.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class EmotionAnalysisResultDTO {

    private String emotionType;

    private BigDecimal depressionScore;

    private BigDecimal anxietyScore;

    private BigDecimal lonelinessScore;

    private BigDecimal happinessScore;

    private Boolean needAlert;

    private String alertMessage;
}

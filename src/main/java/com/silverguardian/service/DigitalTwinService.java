package com.silverguardian.service;

import com.silverguardian.dto.DigitalTwinDTO;
import com.silverguardian.entity.FamilyConnection;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface DigitalTwinService {

    String generateConnectionCode(Long elderUserId);

    FamilyConnection createConnectionRequest(DigitalTwinDTO.ConnectionRequestDTO request);

    FamilyConnection confirmConnection(DigitalTwinDTO.ConnectionConfirmDTO confirmDTO, Long elderUserId);

    void suspendConnection(Long connectionId, Long guardianUserId);

    void removeConnection(Long connectionId, Long userId);

    List<DigitalTwinDTO.FamilyConnectionDTO> getGuardianConnections(Long guardianUserId);

    List<DigitalTwinDTO.FamilyConnectionDTO> getElderConnections(Long elderUserId);

    DigitalTwinDTO.GuardianDashboardDTO getGuardianDashboard(Long guardianUserId);

    DigitalTwinDTO.ElderSummaryDTO getElderSummary(Long elderUserId);

    DigitalTwinDTO.EmotionalSnapshotDTO getEmotionalSnapshot(Long elderUserId, LocalDate date);

    DigitalTwinDTO.EmotionTrendViewDTO getEmotionTrend(Long elderUserId, LocalDate startDate, LocalDate endDate);

    DigitalTwinDTO.EmotionTrendViewDTO getEmotionTrendLastNDays(Long elderUserId, Integer days);

    DigitalTwinDTO.RiskProfileForGuardianDTO getRiskProfileForGuardian(Long elderUserId);

    DigitalTwinDTO.EmotionSimulationResult simulateEmotion(DigitalTwinDTO.EmotionSimulationRequest request);

    List<DigitalTwinDTO.EmotionSimulationResult> getSimulationsForElder(Long elderUserId, Integer limit);

    void toggleSimulationFavorite(Long simulationId, Long guardianUserId);

    List<DigitalTwinDTO.InsightDTO> getInsightsForElder(Long elderUserId, String type, String urgency, Integer limit);

    List<DigitalTwinDTO.InsightDTO> getUnreadInsightsForGuardian(Long guardianUserId);

    Integer countUnreadInsights(Long guardianUserId);

    void markInsightAsRead(Long insightId, Long guardianUserId);

    void markAllInsightsAsRead(Long guardianUserId);

    void dismissInsight(Long insightId, Long guardianUserId);

    void generatePeriodicInsights(LocalDate date);

    void generateDailyInsights(Long elderUserId, LocalDate date);

    void generateWeeklyInsights(Long elderUserId, LocalDate weekEndDate);

    Map<String, Object> compareToPreviousPeriod(Long elderUserId, LocalDate endDate, Integer days);

    String generateCommunicationAdvice(Long elderUserId, String situation);

    List<String> getRecommendedTopics(Long elderUserId);

    List<String> getAvoidedTopics(Long elderUserId);

    DigitalTwinDTO.EmotionalSnapshotDTO buildEmotionalProfileFromHistory(Long elderUserId, Integer days);
}

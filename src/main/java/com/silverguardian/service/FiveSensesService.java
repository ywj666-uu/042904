package com.silverguardian.service;

import com.silverguardian.dto.FiveSensesDTO.*;

import java.util.List;

public interface FiveSensesService {

    PhotoAnalysisResponse analyzePhoto(Long userId, String imageUrl, byte[] imageBytes, String region);

    FiveSensesResponse getFiveSensesByContext(Long userId, String era, String region, String season, 
                                                 String landmark, Boolean includeKnowledge);

    List<LandmarkInfoDTO> getLandmarks(String region);

    ScentKnowledgeResponse getScentKnowledge(String era, String season);

    MusicKnowledgeResponse getMusicKnowledge(String era);

    NostalgicPromptResponse generateNostalgicPrompt(NostalgicPromptRequest request);

    ScentActivationResponse activateScent(ScentActivationRequest request);

    MusicPlayResponse playMusic(MusicPlayRequest request);

    Long startFiveSensesSession(FiveSensesSessionStartDTO request);

    void endFiveSensesSession(FiveSensesSessionEndDTO request);
}

package com.silverguardian.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yinfa.silverguardian.config.EmotionThresholdProperties;
import com.silverguardian.dto.FiveSensesDTO.*;
import com.silverguardian.entity.FiveSensesSession;
import com.silverguardian.entity.MusicSuggestion;
import com.silverguardian.entity.ScentSuggestion;
import com.silverguardian.mapper.FiveSensesSessionMapper;
import com.silverguardian.mapper.MusicSuggestionMapper;
import com.silverguardian.mapper.ScentSuggestionMapper;
import com.silverguardian.service.FiveSensesService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FiveSensesServiceImpl implements FiveSensesService {

    @Resource
    private EmotionThresholdProperties properties;

    private final ScentSuggestionMapper scentSuggestionMapper;
    private final MusicSuggestionMapper musicSuggestionMapper;
    private final FiveSensesSessionMapper fiveSensesSessionMapper;

    private String getPythonServiceUrl() {
        String url = properties.getNlpService().getPythonServiceUrl();
        if (url == null || url.isEmpty()) {
            return "http://localhost:8001";
        }
        return url;
    }

    @Override
    public PhotoAnalysisResponse analyzePhoto(Long userId, String imageUrl, byte[] imageBytes, String region) {
        String baseUrl = getPythonServiceUrl();
        String endpoint = baseUrl + "/photo/analyze";

        try {
            log.info("调用Python照片分析服务: {}", endpoint);

            int timeout = properties.getNlpService().getTimeout();
            String actualRegion = region != null ? region : "长春";

            Map<String, Object> formParams = new HashMap<>();
            formParams.put("region", actualRegion);
            if (userId != null) {
                formParams.put("user_id", userId);
            }
            if (imageUrl != null) {
                formParams.put("image_url", imageUrl);
            }

            HttpResponse response;
            if (imageBytes != null) {
                response = HttpRequest.post(endpoint)
                        .header("Content-Type", "multipart/form-data")
                        .form(formParams)
                        .form("file", imageBytes, "photo.jpg", "image/jpeg")
                        .timeout(timeout)
                        .execute();
            } else {
                response = HttpRequest.post(endpoint)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .form(formParams)
                        .timeout(timeout)
                        .execute();
            }

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                return parsePhotoAnalysisResponse(json);
            } else {
                log.error("Python照片分析服务返回错误: status={}, body={}", response.getStatus(), response.body());
                return createDefaultPhotoAnalysisResponse();
            }

        } catch (Exception e) {
            log.error("调用Python照片分析服务失败: {}", e.getMessage());
            return createDefaultPhotoAnalysisResponse();
        }
    }

    private PhotoAnalysisResponse parsePhotoAnalysisResponse(JSONObject json) {
        PhotoAnalysisResponse response = new PhotoAnalysisResponse();
        response.setSuccess(json.getBool("success", false));
        response.setLandmark(json.getJSONObject("landmark"));
        response.setScene(json.getStr("scene"));
        response.setSeason(json.getStr("season"));
        response.setClothingEra(json.getStr("clothing_era"));
        response.setDetectedKeywords(json.getJSONArray("detected_keywords") != null 
                ? json.getJSONArray("detected_keywords").toList(String.class) : null);
        response.setConfidence(json.getBigDecimal("confidence"));
        response.setErrorMessage(json.getStr("error_message"));
        response.setProcessingTimeMs(json.getBigDecimal("processing_time_ms"));
        response.setTraceId(json.getStr("trace_id"));

        JSONArray scentArray = json.getJSONArray("scent_suggestions");
        if (scentArray != null) {
            List<ScentSuggestionDTO> scentSuggestions = new ArrayList<>();
            for (Object obj : scentArray) {
                if (obj instanceof JSONObject) {
                    JSONObject scentObj = (JSONObject) obj;
                    ScentSuggestionDTO dto = new ScentSuggestionDTO();
                    dto.setName(scentObj.getStr("name"));
                    dto.setDescription(scentObj.getStr("description"));
                    dto.setIntensity(scentObj.getFloat("intensity"));
                    dto.setSource(scentObj.getStr("source"));
                    dto.setRegion(scentObj.getStr("region"));
                    scentSuggestions.add(dto);
                }
            }
            response.setScentSuggestions(scentSuggestions);
        }

        JSONArray musicArray = json.getJSONArray("music_suggestions");
        if (musicArray != null) {
            List<MusicSuggestionDTO> musicSuggestions = new ArrayList<>();
            for (Object obj : musicArray) {
                if (obj instanceof JSONObject) {
                    JSONObject musicObj = (JSONObject) obj;
                    MusicSuggestionDTO dto = new MusicSuggestionDTO();
                    dto.setName(musicObj.getStr("name"));
                    dto.setArtist(musicObj.getStr("artist"));
                    dto.setYear(musicObj.getInt("year"));
                    dto.setMood(musicObj.getStr("mood"));
                    dto.setDescription(musicObj.getStr("description"));
                    dto.setStyle(musicObj.getJSONArray("style") != null 
                            ? musicObj.getJSONArray("style").toList(String.class) : null);
                    musicSuggestions.add(dto);
                }
            }
            response.setMusicSuggestions(musicSuggestions);
        }

        response.setEraContext(json.getJSONObject("era_context"));

        return response;
    }

    private PhotoAnalysisResponse createDefaultPhotoAnalysisResponse() {
        PhotoAnalysisResponse response = new PhotoAnalysisResponse();
        response.setSuccess(false);
        response.setErrorMessage("照片分析服务暂时不可用，请稍后再试");
        return response;
    }

    @Override
    public FiveSensesResponse getFiveSensesByContext(Long userId, String era, String region, 
                                                       String season, String landmark, Boolean includeKnowledge) {
        String baseUrl = getPythonServiceUrl();
        StringBuilder endpointBuilder = new StringBuilder(baseUrl + "/five-senses/by-context?");
        
        if (era != null) {
            endpointBuilder.append("era=").append(era).append("&");
        }
        if (region != null) {
            endpointBuilder.append("region=").append(region).append("&");
        }
        if (season != null) {
            endpointBuilder.append("season=").append(season).append("&");
        }
        if (landmark != null) {
            endpointBuilder.append("landmark=").append(landmark).append("&");
        }
        if (includeKnowledge != null) {
            endpointBuilder.append("include_knowledge=").append(includeKnowledge);
        }

        String endpoint = endpointBuilder.toString();
        if (endpoint.endsWith("&")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }

        try {
            log.info("调用Python五感体验服务: {}", endpoint);

            int timeout = properties.getNlpService().getTimeout();

            HttpResponse response = HttpRequest.get(endpoint)
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                return parseFiveSensesResponse(json);
            } else {
                log.error("Python五感体验服务返回错误: status={}, body={}", response.getStatus(), response.body());
                return createDefaultFiveSensesResponse(era, region, season);
            }

        } catch (Exception e) {
            log.error("调用Python五感体验服务失败: {}", e.getMessage());
            return createDefaultFiveSensesResponse(era, region, season);
        }
    }

    private FiveSensesResponse parseFiveSensesResponse(JSONObject json) {
        FiveSensesResponse response = new FiveSensesResponse();
        response.setSuccess(json.getBool("success", false));
        response.setEra(json.getStr("era"));
        response.setRegion(json.getStr("region"));
        response.setSeason(json.getStr("season"));
        response.setLandmark(json.getJSONObject("landmark"));
        response.setScentKnowledge(json.getJSONObject("scent_knowledge"));
        response.setMusicKnowledge(json.getJSONObject("music_knowledge"));
        response.setNostalgicPrompt(json.getStr("nostalgic_prompt"));
        response.setProcessingTimeMs(json.getBigDecimal("processing_time_ms"));
        response.setTraceId(json.getStr("trace_id"));

        JSONArray scentArray = json.getJSONArray("scent_suggestions");
        if (scentArray != null) {
            List<ScentSuggestionDTO> scentSuggestions = new ArrayList<>();
            for (Object obj : scentArray) {
                if (obj instanceof JSONObject) {
                    JSONObject scentObj = (JSONObject) obj;
                    ScentSuggestionDTO dto = new ScentSuggestionDTO();
                    dto.setName(scentObj.getStr("name"));
                    dto.setDescription(scentObj.getStr("description"));
                    dto.setIntensity(scentObj.getFloat("intensity"));
                    dto.setSource(scentObj.getStr("source"));
                    dto.setRegion(scentObj.getStr("region"));
                    scentSuggestions.add(dto);
                }
            }
            response.setScentSuggestions(scentSuggestions);
        }

        JSONArray musicArray = json.getJSONArray("music_suggestions");
        if (musicArray != null) {
            List<MusicSuggestionDTO> musicSuggestions = new ArrayList<>();
            for (Object obj : musicArray) {
                if (obj instanceof JSONObject) {
                    JSONObject musicObj = (JSONObject) obj;
                    MusicSuggestionDTO dto = new MusicSuggestionDTO();
                    dto.setName(musicObj.getStr("name"));
                    dto.setArtist(musicObj.getStr("artist"));
                    dto.setYear(musicObj.getInt("year"));
                    dto.setMood(musicObj.getStr("mood"));
                    dto.setDescription(musicObj.getStr("description"));
                    dto.setStyle(musicObj.getJSONArray("style") != null 
                            ? musicObj.getJSONArray("style").toList(String.class) : null);
                    musicSuggestions.add(dto);
                }
            }
            response.setMusicSuggestions(musicSuggestions);
        }

        return response;
    }

    private FiveSensesResponse createDefaultFiveSensesResponse(String era, String region, String season) {
        FiveSensesResponse response = new FiveSensesResponse();
        response.setSuccess(false);
        response.setEra(era != null ? era : "1980s");
        response.setRegion(region != null ? region : "长春");
        response.setSeason(season != null ? season : "spring");
        response.setScentSuggestions(new ArrayList<>());
        response.setMusicSuggestions(new ArrayList<>());
        return response;
    }

    @Override
    public List<LandmarkInfoDTO> getLandmarks(String region) {
        String baseUrl = getPythonServiceUrl();
        String endpoint = baseUrl + "/five-senses/landmarks";
        if (region != null) {
            endpoint += "?region=" + region;
        }

        try {
            log.info("调用Python地标服务: {}", endpoint);

            int timeout = properties.getNlpService().getTimeout();

            HttpResponse response = HttpRequest.get(endpoint)
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                JSONArray landmarksArray = json.getJSONArray("landmarks");
                if (landmarksArray != null) {
                    List<LandmarkInfoDTO> landmarks = new ArrayList<>();
                    for (Object obj : landmarksArray) {
                        if (obj instanceof JSONObject) {
                            JSONObject lmObj = (JSONObject) obj;
                            LandmarkInfoDTO dto = new LandmarkInfoDTO();
                            dto.setName(lmObj.getStr("name"));
                            dto.setNameEn(lmObj.getStr("name_en"));
                            dto.setCategory(lmObj.getStr("category"));
                            dto.setEraStart(lmObj.getInt("era_start"));
                            dto.setEraEnd(lmObj.getInt("era_end"));
                            dto.setKeywords(lmObj.getJSONArray("keywords") != null 
                                    ? lmObj.getJSONArray("keywords").toList(String.class) : null);
                            dto.setRegion(lmObj.getStr("region"));
                            dto.setDescription(lmObj.getStr("description"));
                            dto.setScents(lmObj.getJSONArray("scents") != null 
                                    ? lmObj.getJSONArray("scents").toList(String.class) : null);
                            dto.setAssociatedSounds(lmObj.getJSONArray("associated_sounds") != null 
                                    ? lmObj.getJSONArray("associated_sounds").toList(String.class) : null);
                            landmarks.add(dto);
                        }
                    }
                    return landmarks;
                }
            }
        } catch (Exception e) {
            log.error("调用Python地标服务失败: {}", e.getMessage());
        }

        return new ArrayList<>();
    }

    @Override
    public ScentKnowledgeResponse getScentKnowledge(String era, String season) {
        String baseUrl = getPythonServiceUrl();
        StringBuilder endpointBuilder = new StringBuilder(baseUrl + "/five-senses/scent-knowledge?");
        
        if (era != null) {
            endpointBuilder.append("era=").append(era).append("&");
        }
        if (season != null) {
            endpointBuilder.append("season=").append(season);
        }

        String endpoint = endpointBuilder.toString();
        if (endpoint.endsWith("&")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }

        try {
            log.info("调用Python气味知识库服务: {}", endpoint);

            int timeout = properties.getNlpService().getTimeout();

            HttpResponse response = HttpRequest.get(endpoint)
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                ScentKnowledgeResponse result = new ScentKnowledgeResponse();
                result.setSuccess(json.getBool("success", false));
                result.setEra(json.getStr("era"));
                result.setSeason(json.getStr("season"));
                result.setKnowledge(json.getJSONObject("knowledge"));
                result.setTraceId(json.getStr("trace_id"));
                return result;
            }
        } catch (Exception e) {
            log.error("调用Python气味知识库服务失败: {}", e.getMessage());
        }

        ScentKnowledgeResponse result = new ScentKnowledgeResponse();
        result.setSuccess(false);
        return result;
    }

    @Override
    public MusicKnowledgeResponse getMusicKnowledge(String era) {
        String baseUrl = getPythonServiceUrl();
        String endpoint = baseUrl + "/five-senses/music-knowledge";
        if (era != null) {
            endpoint += "?era=" + era;
        }

        try {
            log.info("调用Python音乐知识库服务: {}", endpoint);

            int timeout = properties.getNlpService().getTimeout();

            HttpResponse response = HttpRequest.get(endpoint)
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                MusicKnowledgeResponse result = new MusicKnowledgeResponse();
                result.setSuccess(json.getBool("success", false));
                result.setEra(json.getStr("era"));
                result.setKnowledge(json.getJSONObject("knowledge"));
                result.setTraceId(json.getStr("trace_id"));
                return result;
            }
        } catch (Exception e) {
            log.error("调用Python音乐知识库服务失败: {}", e.getMessage());
        }

        MusicKnowledgeResponse result = new MusicKnowledgeResponse();
        result.setSuccess(false);
        return result;
    }

    @Override
    public NostalgicPromptResponse generateNostalgicPrompt(NostalgicPromptRequest request) {
        String baseUrl = getPythonServiceUrl();
        String endpoint = baseUrl + "/five-senses/generate-prompt";

        try {
            log.info("调用Python怀旧引导语服务: {}", endpoint);

            int timeout = properties.getNlpService().getTimeout();

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("era", request.getEra());
            requestBody.put("region", request.getRegion() != null ? request.getRegion() : "长春");
            if (request.getSeason() != null) {
                requestBody.put("season", request.getSeason());
            }
            if (request.getScent() != null) {
                requestBody.put("scent", request.getScent());
            }
            if (request.getMusic() != null) {
                requestBody.put("music", request.getMusic());
            }
            if (request.getUserEmotion() != null) {
                requestBody.put("user_emotion", request.getUserEmotion());
            }

            HttpResponse response = HttpRequest.post(endpoint)
                    .header("Content-Type", "application/json")
                    .body(JSONUtil.toJsonStr(requestBody))
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                NostalgicPromptResponse result = new NostalgicPromptResponse();
                result.setSuccess(json.getBool("success", false));
                result.setPrompt(json.getStr("prompt"));
                result.setTraceId(json.getStr("trace_id"));

                JSONObject contextObj = json.getJSONObject("context");
                if (contextObj != null) {
                    ContextInfo context = new ContextInfo();
                    context.setEra(contextObj.getStr("era"));
                    context.setRegion(contextObj.getStr("region"));
                    context.setSeason(contextObj.getStr("season"));
                    context.setScent(contextObj.getStr("scent"));
                    context.setMusic(contextObj.getStr("music"));
                    context.setUserEmotion(contextObj.getStr("user_emotion"));
                    result.setContext(context);
                }

                return result;
            }
        } catch (Exception e) {
            log.error("调用Python怀旧引导语服务失败: {}", e.getMessage());
        }

        NostalgicPromptResponse result = new NostalgicPromptResponse();
        result.setSuccess(false);
        result.setPrompt("您还记得那个年代的故事吗？");
        return result;
    }

    @Override
    public ScentActivationResponse activateScent(ScentActivationRequest request) {
        ScentActivationResponse response = new ScentActivationResponse();

        try {
            ScentSuggestion scent = new ScentSuggestion();
            scent.setUserId(request.getUserId());
            scent.setSessionId(request.getSessionId());
            scent.setScentName(request.getScentName());
            scent.setIntensity(request.getIntensity());
            scent.setDeviceId(request.getDeviceId());
            scent.setIsActivated(true);
            scent.setActivatedAt(LocalDateTime.now());

            scentSuggestionMapper.insert(scent);

            log.info("气味激活成功: scentName={}, userId={}", request.getScentName(), request.getUserId());

            response.setSuccess(true);
            response.setMessage("气味激活成功");
            response.setScentSuggestionId(scent.getId());

        } catch (Exception e) {
            log.error("气味激活失败: {}", e.getMessage());
            response.setSuccess(false);
            response.setMessage("气味激活失败: " + e.getMessage());
        }

        return response;
    }

    @Override
    public MusicPlayResponse playMusic(MusicPlayRequest request) {
        MusicPlayResponse response = new MusicPlayResponse();

        try {
            MusicSuggestion music = new MusicSuggestion();
            music.setUserId(request.getUserId());
            music.setSessionId(request.getSessionId());
            music.setMusicName(request.getMusicName());
            music.setArtist(request.getArtist());
            music.setPlayUrl(request.getPlayUrl());
            music.setIsPlayed(true);
            music.setPlayedAt(LocalDateTime.now());

            musicSuggestionMapper.insert(music);

            log.info("音乐播放成功: musicName={}, userId={}", request.getMusicName(), request.getUserId());

            response.setSuccess(true);
            response.setMessage("音乐播放成功");
            response.setMusicSuggestionId(music.getId());

        } catch (Exception e) {
            log.error("音乐播放失败: {}", e.getMessage());
            response.setSuccess(false);
            response.setMessage("音乐播放失败: " + e.getMessage());
        }

        return response;
    }

    @Override
    public Long startFiveSensesSession(FiveSensesSessionStartDTO request) {
        FiveSensesSession session = new FiveSensesSession();
        session.setUserId(request.getUserId());
        session.setNostalgiaSessionId(request.getNostalgiaSessionId());
        session.setEra(request.getEra());
        session.setRegion(request.getRegion());
        session.setSeason(request.getSeason());
        session.setLandmark(request.getLandmark());
        session.setStatus("active");
        session.setStartedAt(LocalDateTime.now());

        fiveSensesSessionMapper.insert(session);

        log.info("五感会话已启动: sessionId={}, userId={}", session.getId(), request.getUserId());

        return session.getId();
    }

    @Override
    public void endFiveSensesSession(FiveSensesSessionEndDTO request) {
        FiveSensesSession session = fiveSensesSessionMapper.selectById(request.getSessionId());
        if (session == null) {
            log.warn("会话不存在: sessionId={}", request.getSessionId());
            return;
        }

        session.setStatus("completed");
        session.setEndedAt(LocalDateTime.now());
        
        if (session.getStartedAt() != null) {
            session.setDurationSeconds((int) java.time.Duration.between(
                session.getStartedAt(), 
                LocalDateTime.now()
            ).getSeconds());
        }
        
        session.setEngagementScore(request.getEngagementScore());
        session.setEmotionalDepth(request.getEmotionalDepth());
        session.setDominantEmotion(request.getDominantEmotion());
        session.setNotes(request.getNotes());

        fiveSensesSessionMapper.updateById(session);

        log.info("五感会话已结束: sessionId={}", session.getId());
    }
}

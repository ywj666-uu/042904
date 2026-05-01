package com.silverguardian.controller;

import com.silverguardian.common.Result;
import com.silverguardian.common.UserContext;
import com.silverguardian.dto.FiveSensesDTO.*;
import com.silverguardian.service.FiveSensesService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Slf4j
@Api(tags = "五感沉浸式体验API")
@RestController
@RequestMapping("/api/five-senses")
@RequiredArgsConstructor
public class FiveSensesController {

    private final FiveSensesService fiveSensesService;

    @ApiOperation("分析老照片（识别地标、季节、年代）")
    @PostMapping("/photo/analyze")
    public Result<PhotoAnalysisResponse> analyzePhoto(
            @ApiParam("照片文件") @RequestParam(required = false) MultipartFile file,
            @ApiParam("照片URL") @RequestParam(required = false) String imageUrl,
            @ApiParam("地域，如长春") @RequestParam(required = false) String region) {
        Long userId = UserContext.getCurrentUserId();

        byte[] imageBytes = null;
        if (file != null && !file.isEmpty()) {
            try {
                imageBytes = file.getBytes();
            } catch (IOException e) {
                log.error("读取照片文件失败: {}", e.getMessage());
                return Result.error("读取照片文件失败");
            }
        }

        if (imageBytes == null && (imageUrl == null || imageUrl.isEmpty())) {
            return Result.error("请提供照片文件或照片URL");
        }

        PhotoAnalysisResponse response = fiveSensesService.analyzePhoto(userId, imageUrl, imageBytes, region);

        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error(response.getErrorMessage() != null 
                    ? response.getErrorMessage() : "照片分析失败");
        }
    }

    @ApiOperation("按上下文获取五感体验（气味推荐、音乐推荐、怀旧引导语）")
    @GetMapping("/by-context")
    public Result<FiveSensesResponse> getFiveSensesByContext(
            @ApiParam("年代：1950s, 1960s, 1970s, 1980s, 1990s, 2000s") @RequestParam(defaultValue = "1980s") String era,
            @ApiParam("地域：长春, 东北, 全国") @RequestParam(defaultValue = "长春") String region,
            @ApiParam("季节：spring, summer, autumn, winter（不传则自动识别当前季节）") @RequestParam(required = false) String season,
            @ApiParam("地标名称或关键词（如'一汽'、'红旗街'）") @RequestParam(required = false) String landmark,
            @ApiParam("是否包含知识库详情") @RequestParam(defaultValue = "false") Boolean includeKnowledge) {
        Long userId = UserContext.getCurrentUserId();

        FiveSensesResponse response = fiveSensesService.getFiveSensesByContext(
                userId, era, region, season, landmark, includeKnowledge);

        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error("获取五感体验失败");
        }
    }

    @ApiOperation("获取地标列表（长春及东北标志性地标）")
    @GetMapping("/landmarks")
    public Result<List<LandmarkInfoDTO>> getLandmarks(
            @ApiParam("地域筛选：长春, 东北") @RequestParam(required = false) String region) {
        List<LandmarkInfoDTO> landmarks = fiveSensesService.getLandmarks(region);
        return Result.success(landmarks);
    }

    @ApiOperation("获取气味知识库")
    @GetMapping("/scent-knowledge")
    public Result<ScentKnowledgeResponse> getScentKnowledge(
            @ApiParam("年代：1950s, 1960s, 1970s, 1980s, 1990s, 2000s") @RequestParam(required = false) String era,
            @ApiParam("季节：spring, summer, autumn, winter") @RequestParam(required = false) String season) {
        ScentKnowledgeResponse response = fiveSensesService.getScentKnowledge(era, season);
        
        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error("获取气味知识库失败");
        }
    }

    @ApiOperation("获取音乐知识库")
    @GetMapping("/music-knowledge")
    public Result<MusicKnowledgeResponse> getMusicKnowledge(
            @ApiParam("年代：1950s, 1960s, 1970s, 1980s, 1990s, 2000s") @RequestParam(required = false) String era) {
        MusicKnowledgeResponse response = fiveSensesService.getMusicKnowledge(era);
        
        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error("获取音乐知识库失败");
        }
    }

    @ApiOperation("生成怀旧引导语（基于气味、音乐、情感）")
    @PostMapping("/generate-prompt")
    public Result<NostalgicPromptResponse> generateNostalgicPrompt(
            @RequestBody NostalgicPromptRequest request) {
        if (request.getEra() == null) {
            request.setEra("1980s");
        }
        if (request.getRegion() == null) {
            request.setRegion("长春");
        }

        NostalgicPromptResponse response = fiveSensesService.generateNostalgicPrompt(request);
        
        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.success(response);
        }
    }

    @ApiOperation("激活气味（调用气味模拟API或物联网香氛设备）")
    @PostMapping("/scent/activate")
    public Result<ScentActivationResponse> activateScent(
            @RequestBody ScentActivationRequest request) {
        if (request.getScentName() == null || request.getScentName().isEmpty()) {
            return Result.error("请提供气味名称");
        }

        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }
        request.setUserId(userId);

        ScentActivationResponse response = fiveSensesService.activateScent(request);
        
        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error(response.getMessage());
        }
    }

    @ApiOperation("播放音乐（推荐怀旧音乐歌单）")
    @PostMapping("/music/play")
    public Result<MusicPlayResponse> playMusic(
            @RequestBody MusicPlayRequest request) {
        if (request.getMusicName() == null || request.getMusicName().isEmpty()) {
            return Result.error("请提供音乐名称");
        }

        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }
        request.setUserId(userId);

        MusicPlayResponse response = fiveSensesService.playMusic(request);
        
        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error(response.getMessage());
        }
    }

    @ApiOperation("开始五感体验会话")
    @PostMapping("/session/start")
    public Result<Long> startSession(
            @RequestBody FiveSensesSessionStartDTO request) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }
        request.setUserId(userId);

        Long sessionId = fiveSensesService.startFiveSensesSession(request);
        return Result.success(sessionId);
    }

    @ApiOperation("结束五感体验会话")
    @PostMapping("/session/end")
    public Result<Void> endSession(
            @RequestBody FiveSensesSessionEndDTO request) {
        if (request.getSessionId() == null) {
            return Result.error("请提供会话ID");
        }

        fiveSensesService.endFiveSensesSession(request);
        return Result.success();
    }

    @ApiOperation("五感体验快速入口（结合怀旧疗法）")
    @GetMapping("/quick-start")
    public Result<FiveSensesResponse> quickStart(
            @ApiParam("目标年代") @RequestParam(required = false) Integer decade,
            @ApiParam("主题") @RequestParam(required = false) String topic) {
        Long userId = UserContext.getCurrentUserId();

        String era = "1980s";
        if (decade != null) {
            era = decade + "s";
        }

        FiveSensesResponse response = fiveSensesService.getFiveSensesByContext(
                userId, era, "长春", null, topic, false);

        if (response.getSuccess()) {
            return Result.success(response);
        } else {
            return Result.error("获取五感体验失败");
        }
    }
}

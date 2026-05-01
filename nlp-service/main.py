"""
银发守护NLP情感分析微服务 - 深度重构版本（五感沉浸式体验）
功能：
- 文本情感分析（BERT/RoBERTa + 否定词识别）
- 独立ASR语音识别服务（Whisper）
- 多模态融合引擎（文本+语音特征）
- 老照片视觉分析（地标识别、季节识别、年代识别）
- 五感沉浸式体验（气味模拟、音乐推荐）
- 长春地域气味知识库
- 怀旧音乐推荐引擎
- 配置中心管理
- 增强日志与异常处理
"""
import time
import uuid
import io
import os
from typing import Optional, Dict, Any, List
from pathlib import Path
from datetime import datetime

from fastapi import FastAPI, HTTPException, UploadFile, File, Form, Query, BackgroundTasks
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel

from core.config import config_manager
from core.model_manager import model_manager, ModelNotAvailableError
from core.asr_service import asr_service, ASRResult, ASRError
from core.fusion_engine import (
    fusion_engine, 
    FusionResult, 
    TextEmotionResult, 
    VoiceEmotionIndicators
)
from core.logging_config import (
    logger, 
    error_handler, 
    log_step, 
    handle_error,
    FallbackStrategy
)
from services import sentiment_service

try:
    from services.photo_analysis_service import (
        photo_analysis_service, 
        PhotoAnalysisResult,
        CHANGCHUN_LANDMARKS,
    )
    HAS_PHOTO_ANALYSIS = True
except ImportError as e:
    HAS_PHOTO_ANALYSIS = False
    logger.warning(f"照片分析服务不可用: {e}")


class SentimentRequest(BaseModel):
    text: str
    user_id: Optional[int] = None
    source_type: Optional[str] = None
    use_cache: bool = True
    enable_negation: bool = True


class SentimentResponse(BaseModel):
    emotion_type: str
    depression_score: float
    anxiety_score: float
    loneliness_score: float
    happiness_score: float
    confidence: float
    need_alert: bool
    alert_message: Optional[str] = None
    processing_time_ms: float
    model_used: str = "hybrid"
    cache_hit: bool = False
    trace_id: Optional[str] = None
    fusion_info: Optional[Dict[str, Any]] = None


class BatchSentimentRequest(BaseModel):
    texts: List[str]
    user_id: Optional[int] = None
    use_cache: bool = True


class BatchSentimentResponse(BaseModel):
    results: List[SentimentResponse]
    total_processing_time_ms: float
    trace_id: Optional[str] = None


class VoiceAnalysisResponse(BaseModel):
    transcription: str
    confidence: float
    duration_seconds: float
    processing_time_ms: float
    text_sentiment: Optional[SentimentResponse] = None
    voice_features: Optional[Dict[str, Any]] = None
    fusion_result: Optional[Dict[str, Any]] = None
    trace_id: Optional[str] = None
    errors: Optional[List[str]] = None


class HealthResponse(BaseModel):
    status: str
    model_status: Dict[str, Any]
    asr_status: Dict[str, Any]
    config_status: Dict[str, Any]
    version: str
    trace_id: Optional[str] = None


class ConfigUpdateRequest(BaseModel):
    key: str
    value: Any


class ConfigResponse(BaseModel):
    success: bool
    key: str
    message: str
    trace_id: Optional[str] = None



class FiveSensesRequest(BaseModel):
    era: Optional[str] = None
    region: Optional[str] = "长春"
    season: Optional[str] = None
    landmark: Optional[str] = None
    user_id: Optional[int] = None


class ScentSuggestion(BaseModel):
    name: str
    description: str
    intensity: float
    source: str
    region: Optional[str] = None


class MusicSuggestion(BaseModel):
    name: str
    artist: str
    year: int
    mood: str
    description: str
    style: List[str] = []


class PhotoAnalysisResponse(BaseModel):
    success: bool
    visual_features: Optional[Dict[str, Any]] = None
    landmark: Optional[Dict[str, Any]] = None
    scene: Optional[str] = None
    season: Optional[str] = None
    clothing_era: Optional[str] = None
    detected_keywords: Optional[List[str]] = None
    confidence: Optional[float] = None
    match_reasons: Optional[List[str]] = None
    scent_suggestions: Optional[List[ScentSuggestion]] = None
    music_suggestions: Optional[List[MusicSuggestion]] = None
    era_context: Optional[Dict[str, Any]] = None
    error_message: Optional[str] = None
    processing_time_ms: Optional[float] = None
    trace_id: Optional[str] = None


class FiveSensesResponse(BaseModel):
    success: bool
    era: str
    region: str
    season: str
    landmark: Optional[Dict[str, Any]] = None
    scent_suggestions: List[ScentSuggestion] = []
    music_suggestions: List[MusicSuggestion] = []
    scent_knowledge: Optional[Dict[str, Any]] = None
    music_knowledge: Optional[Dict[str, Any]] = None
    nostalgic_prompt: Optional[str] = None
    processing_time_ms: Optional[float] = None
    trace_id: Optional[str] = None


class LandmarkInfo(BaseModel):
    name: str
    name_en: str
    category: str
    era_start: int
    era_end: int
    keywords: List[str]
    region: str
    description: str
    scents: List[str]
    associated_sounds: List[str]


class NostalgicPromptRequest(BaseModel):
    era: str
    region: str = "长春"
    season: Optional[str] = None
    scent: Optional[str] = None
    music: Optional[str] = None
    user_emotion: Optional[str] = None


class ErrorStatsResponse(BaseModel):
    window_hours: int
    total_errors: int
    by_category: Dict[str, int]
    by_severity: Dict[str, int]
    critical_errors_count: int
    trace_id: Optional[str] = None


app = FastAPI(
    title="银发守护NLP情感分析微服务",
    version="2.0.0",
    description="老年人心理健康陪伴系统 - NLP情感分析服务（深度重构版）"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


def get_trace_id(request_id: Optional[str] = None) -> str:
    if request_id:
        return request_id
    return str(uuid.uuid4())[:12]


@app.on_event("startup")
async def startup_event():
    logger.info("正在启动NLP服务...")
    
    logger.start_trace(trace_id="startup", source="system")
    
    with logger.trace_step("init_config", "初始化配置中心"):
        logger.info(f"配置中心已就绪: config_file={config_manager.config_file}")
    
    model_config = config_manager.model_config
    asr_config = config_manager.asr_config
    
    if model_config.auto_load:
        with logger.trace_step("load_model", "加载情感分析模型"):
            success, message = model_manager.load_model()
            if success:
                logger.info(message)
            else:
                logger.warning(f"模型加载失败，将使用备用方案: {message}")
    
    if asr_config.auto_load:
        with logger.trace_step("load_asr", "加载ASR语音识别模型"):
            success, message = asr_service.load_model()
            if success:
                logger.info(message)
            else:
                logger.warning(f"ASR模型加载失败: {message}")
    
    logger.info("正在注册备用处理器...")
    
    def keyword_fallback_handler(text: str) -> Dict[str, Any]:
        logger.warning(f"使用关键词匹配作为备用方案: text_length={len(text)}")
        result = sentiment_service.analyze_with_keywords(text)
        return {
            "scores": {
                "depression": result.depression_score,
                "anxiety": result.anxiety_score,
                "loneliness": result.loneliness_score,
                "happiness": result.happiness_score,
            },
            "confidence": result.confidence,
            "model_info": {"name": "keyword_fallback", "is_finetuned": False}
        }
    
    model_manager.register_fallback_handler(keyword_fallback_handler)
    asr_service.set_fallback_handler(lambda x: None)
    
    trace = logger.end_trace(status="completed")
    logger.info(f"NLP服务启动完成，总耗时: {trace.total_duration_ms:.2f}ms")


@app.on_event("shutdown")
async def shutdown_event():
    logger.info("正在关闭NLP服务...")
    
    model_manager.unload_model()
    asr_service.unload_model()
    
    logger.info("NLP服务已安全关闭")


@app.get("/health", response_model=HealthResponse)
@handle_error(fallback_strategy=FallbackStrategy.RETURN_DEFAULT, default_result={
    "status": "degraded",
    "model_status": {"error": "Service unavailable"},
    "asr_status": {"error": "Service unavailable"},
    "config_status": {"error": "Service unavailable"},
    "version": "2.0.0"
})
async def health_check(trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(trace_id=trace_id, source="health_check")
    
    with logger.trace_step("get_model_status", "获取模型状态"):
        model_status = model_manager.get_model_status()
    
    with logger.trace_step("get_asr_status", "获取ASR状态"):
        asr_status = asr_service.get_status()
    
    with logger.trace_step("get_config_status", "获取配置状态"):
        config_status = {
            "config_loaded": config_manager._config_loaded,
            "last_reload": config_manager._last_reload_time.isoformat() if config_manager._last_reload_time else None
        }
    
    if model_status.get("is_loaded") and asr_status.get("is_loaded"):
        overall_status = "healthy"
    elif model_status.get("is_loaded"):
        overall_status = "degraded"
    else:
        overall_status = "unhealthy"
    
    response = HealthResponse(
        status=overall_status,
        model_status=model_status,
        asr_status=asr_status,
        config_status=config_status,
        version="2.0.0",
        trace_id=trace_id
    )
    
    logger.end_trace(status="completed", final_result={"status": overall_status})
    return response


@app.post("/sentiment/analyze", response_model=SentimentResponse)
@handle_error(fallback_strategy=FallbackStrategy.USE_KEYWORD_BASED, default_result={
    "emotion_type": "neutral",
    "depression_score": 0.0,
    "anxiety_score": 0.0,
    "loneliness_score": 0.0,
    "happiness_score": 0.0,
    "confidence": 0.0,
    "need_alert": False,
    "processing_time_ms": 0
})
async def analyze_sentiment(request: SentimentRequest, trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(
        trace_id=trace_id,
        user_id=str(request.user_id) if request.user_id else None,
        source=request.source_type or "api"
    )
    
    overall_start = time.time()
    
    with logger.trace_step("preprocess", "文本预处理", context={"text_length": len(request.text)}):
        clean_text = request.text.strip()
        if not clean_text:
            raise HTTPException(status_code=400, detail="文本内容不能为空")
    
    model_used = "keyword"
    text_result = None
    cache_hit = False
    
    if config_manager.model_config.auto_load and model_manager.is_loaded:
        with logger.trace_step("model_predict", "深度学习模型推理"):
            try:
                model_prediction = model_manager.predict(clean_text)
                scores = model_prediction.get("scores", {})
                model_info = model_prediction.get("model_info", {})
                model_used = model_info.get("name", "deep_learning")
                
                text_result = TextEmotionResult(
                    depression_score=scores.get("depression", 0.0),
                    anxiety_score=scores.get("anxiety", 0.0),
                    loneliness_score=scores.get("loneliness", 0.0),
                    happiness_score=scores.get("happiness", 0.0),
                    confidence=model_prediction.get("confidence", 0.5),
                    emotion_type="neutral"
                )
                
            except ModelNotAvailableError:
                logger.warning("模型不可用，使用关键词匹配")
    
    if text_result is None:
        with logger.trace_step("keyword_analyze", "关键词匹配分析"):
            kw_result = sentiment_service.analyze_with_keywords(clean_text)
            text_result = TextEmotionResult(
                depression_score=kw_result.depression_score,
                anxiety_score=kw_result.anxiety_score,
                loneliness_score=kw_result.loneliness_score,
                happiness_score=kw_result.happiness_score,
                confidence=kw_result.confidence,
                emotion_type=kw_result.emotion_type
            )
    
    with logger.trace_step("negation_handling", "否定词处理"):
        if request.enable_negation:
            from core.dataset import SAMPLE_DATA_TEMPLATE
            negation_keywords = config_manager.threshold_config.negation_keywords
            
            for negation in negation_keywords:
                if negation in clean_text and "不" in negation:
                    original_depression = text_result.depression_score
                    original_anxiety = text_result.anxiety_score
                    original_loneliness = text_result.loneliness_score
                    
                    if negation == "不" and clean_text[clean_text.index(negation) + 1:clean_text.index(negation) + 5] in ["开心", "高兴", "幸福"]:
                        pass
                    else:
                        text_result.depression_score *= 0.3
                        text_result.anxiety_score *= 0.3
                        text_result.loneliness_score *= 0.3
                        text_result.happiness_score *= 1.2
                        text_result.happiness_score = min(text_result.happiness_score, 1.0)
                        
                        logger.info(f"应用否定词修正: negation={negation}, "
                                   f"depression={original_depression:.2f}→{text_result.depression_score:.2f}")
    
    with logger.trace_step("determine_result", "确定最终结果"):
        threshold = config_manager.threshold_config
        need_alert = (
            text_result.depression_score > threshold.alert_depression or
            text_result.anxiety_score > threshold.alert_anxiety or
            text_result.loneliness_score > threshold.alert_loneliness
        )
        
        alert_message = None
        if need_alert:
            parts = []
            if text_result.depression_score > threshold.alert_depression:
                parts.append(f"抑郁倾向(得分{text_result.depression_score:.2f})")
            if text_result.anxiety_score > threshold.alert_anxiety:
                parts.append(f"焦虑倾向(得分{text_result.anxiety_score:.2f})")
            if text_result.loneliness_score > threshold.alert_loneliness:
                parts.append(f"孤独倾向(得分{text_result.loneliness_score:.2f})")
            if parts:
                alert_message = "检测到潜在心理问题风险：" + "、".join(parts)
        
        if text_result.happiness_score > 0.5:
            emotion_type = "positive"
        elif need_alert:
            emotion_type = "negative"
        else:
            emotion_type = "neutral"
    
    total_time = (time.time() - overall_start) * 1000
    
    response = SentimentResponse(
        emotion_type=emotion_type,
        depression_score=round(text_result.depression_score, 4),
        anxiety_score=round(text_result.anxiety_score, 4),
        loneliness_score=round(text_result.loneliness_score, 4),
        happiness_score=round(text_result.happiness_score, 4),
        confidence=round(text_result.confidence, 4),
        need_alert=need_alert,
        alert_message=alert_message,
        processing_time_ms=round(total_time, 2),
        model_used=model_used,
        cache_hit=cache_hit,
        trace_id=trace_id
    )
    
    logger.end_trace(
        status="completed",
        final_result={
            "emotion_type": emotion_type,
            "need_alert": need_alert,
            "scores": {
                "depression": text_result.depression_score,
                "anxiety": text_result.anxiety_score,
                "loneliness": text_result.loneliness_score
            }
        }
    )
    
    return response


@app.post("/sentiment/batch", response_model=BatchSentimentResponse)
async def batch_analyze(request: BatchSentimentRequest, trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(trace_id=trace_id, source="batch_analysis")
    
    overall_start = time.time()
    
    results = []
    for i, text in enumerate(request.texts):
        sub_trace_id = f"{trace_id}_{i}"
        single_request = SentimentRequest(
            text=text,
            user_id=request.user_id,
            use_cache=request.use_cache
        )
        
        try:
            result = await analyze_sentiment(single_request, trace_id=sub_trace_id)
            results.append(result)
        except Exception as e:
            logger.error(f"批量分析第{i}个文本失败: {e}")
            results.append(SentimentResponse(
                emotion_type="neutral",
                depression_score=0.0,
                anxiety_score=0.0,
                loneliness_score=0.0,
                happiness_score=0.0,
                confidence=0.0,
                need_alert=False,
                processing_time_ms=0,
                model_used="error",
                trace_id=sub_trace_id
            ))
    
    total_time = (time.time() - overall_start) * 1000
    
    response = BatchSentimentResponse(
        results=results,
        total_processing_time_ms=round(total_time, 2),
        trace_id=trace_id
    )
    
    logger.end_trace(status="completed", final_result={"batch_size": len(results)})
    return response


@app.post("/voice/analyze", response_model=VoiceAnalysisResponse)
@handle_error(fallback_strategy=FallbackStrategy.RETURN_DEFAULT, default_result={
    "transcription": "",
    "confidence": 0.0,
    "duration_seconds": 0.0,
    "processing_time_ms": 0,
    "errors": ["语音分析服务不可用"]
})
async def analyze_voice(
    file: Optional[UploadFile] = File(None),
    voice_url: Optional[str] = Form(None),
    language: str = Form(default="zh"),
    user_id: Optional[int] = Form(default=None),
    enable_fusion: bool = Form(default=True),
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(
        trace_id=trace_id,
        user_id=str(user_id) if user_id else None,
        source="voice_analysis"
    )
    
    overall_start = time.time()
    
    with logger.trace_step("validate_input", "验证语音输入"):
        if file is None and voice_url is None:
            raise HTTPException(status_code=400, detail="必须提供音频文件或音频URL")
    
    asr_result: Optional[ASRResult] = None
    
    with logger.trace_step("asr_transcribe", "语音识别转文字"):
        try:
            if file:
                audio_data = await file.read()
                asr_result = asr_service.transcribe(
                    audio_data,
                    language=language,
                    extract_features=True
                )
            elif voice_url:
                asr_result = asr_service.transcribe(
                    voice_url,
                    language=language,
                    extract_features=True
                )
            
            if asr_result is None:
                raise HTTPException(status_code=500, detail="语音识别失败")
            
            logger.info(f"语音识别完成: transcription_length={len(asr_result.transcription)}")
            
        except ASRError as e:
            logger.error(f"ASR服务错误: {e}")
            raise HTTPException(status_code=500, detail=str(e))
    
    text_sentiment: Optional[SentimentResponse] = None
    fusion_result: Optional[Dict[str, Any]] = None
    
    if asr_result.transcription:
        with logger.trace_step("text_sentiment", "文本情感分析"):
            sentiment_req = SentimentRequest(
                text=asr_result.transcription,
                user_id=user_id,
                use_cache=True
            )
            sub_trace = f"{trace_id}_text"
            text_sentiment = await analyze_sentiment(sentiment_req, trace_id=sub_trace)
    
    if enable_fusion and text_sentiment and asr_result.features:
        with logger.trace_step("multimodal_fusion", "多模态融合"):
            text_emotion = TextEmotionResult(
                depression_score=text_sentiment.depression_score,
                anxiety_score=text_sentiment.anxiety_score,
                loneliness_score=text_sentiment.loneliness_score,
                happiness_score=text_sentiment.happiness_score,
                confidence=text_sentiment.confidence
            )
            
            voice_indicators = VoiceEmotionIndicators(
                high_pitch_variation=asr_result.features.emotion_hints.get("high_pitch_variation", 0.0),
                low_pitch_variation=asr_result.features.emotion_hints.get("low_pitch_variation", 0.0),
                low_volume=asr_result.features.emotion_hints.get("low_volume", 0.0),
                high_volume=asr_result.features.emotion_hints.get("high_volume", 0.0),
                slow_speech=asr_result.features.emotion_hints.get("slow_speech", 0.0),
                fast_speech=asr_result.features.emotion_hints.get("fast_speech", 0.0),
                high_silence_ratio=asr_result.features.emotion_hints.get("high_silence_ratio", 0.0),
                confidence=0.6
            )
            
            fusion_output = fusion_engine.fuse(text_emotion, voice_indicators)
            fusion_result = fusion_output.to_dict()
            
            logger.info(f"多模态融合完成: emotion_type={fusion_output.emotion_type}, need_alert={fusion_output.need_alert}")
    
    total_time = (time.time() - overall_start) * 1000
    
    response = VoiceAnalysisResponse(
        transcription=asr_result.transcription,
        confidence=asr_result.confidence,
        duration_seconds=asr_result.duration_seconds,
        processing_time_ms=round(total_time, 2),
        text_sentiment=text_sentiment,
        voice_features=asr_result.features.to_dict() if asr_result.features else None,
        fusion_result=fusion_result,
        trace_id=trace_id,
        errors=asr_result.errors if asr_result.errors else None
    )
    
    logger.end_trace(
        status="completed",
        final_result={
            "transcription_length": len(asr_result.transcription),
            "has_fusion": fusion_result is not None,
            "emotion_type": text_sentiment.emotion_type if text_sentiment else "unknown"
        }
    )
    
    return response


@app.get("/config")
async def get_config(trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(trace_id=trace_id, source="config_read")
    
    with logger.trace_step("read_config", "读取配置"):
        config_data = {
            "model": config_manager.model_config.__dict__,
            "asr": {
                "model_name": config_manager.asr_config.model_name,
                "language": config_manager.asr_config.language,
                "auto_load": config_manager.asr_config.auto_load
            },
            "threshold": config_manager.threshold_config.__dict__,
            "cache": {
                "backend": config_manager.cache_config.backend,
                "default_ttl": config_manager.cache_config.default_ttl
            },
            "fusion": {
                "enabled": config_manager.fusion_config.enabled,
                "text_weight": config_manager.fusion_config.text_weight,
                "voice_weight": config_manager.fusion_config.voice_weight
            }
        }
    
    logger.end_trace(status="completed")
    return {"config": config_data, "trace_id": trace_id}


@app.post("/config/reload")
async def reload_config(trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(trace_id=trace_id, source="config_reload")
    
    with logger.trace_step("reload_config", "热更新配置"):
        changed = config_manager.reload_if_changed()
        message = "配置已更新" if changed else "配置未变化"
    
    logger.end_trace(status="completed", final_result={"changed": changed})
    return {"success": True, "message": message, "changed": changed, "trace_id": trace_id}


@app.get("/errors/stats", response_model=ErrorStatsResponse)
async def get_error_stats(window_hours: int = Query(24, ge=1, le=168),
                           trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    
    stats = error_handler.get_error_stats(window_hours=window_hours)
    
    return ErrorStatsResponse(
        **stats,
        trace_id=trace_id
    )


@app.get("/status/full")
async def get_full_status(trace_id: Optional[str] = Query(None)):
    trace_id = get_trace_id(trace_id)
    
    photo_analysis_status = {
        "available": HAS_PHOTO_ANALYSIS,
        "landmarks_count": len(CHANGCHUN_LANDMARKS) if HAS_PHOTO_ANALYSIS else 0,
    }
    
    return {
        "trace_id": trace_id,
        "timestamp": time.time(),
        "services": {
            "sentiment_model": model_manager.get_model_status(),
            "asr_service": asr_service.get_status(),
            "fusion_engine": fusion_engine.get_status(),
            "photo_analysis": photo_analysis_status,
        },
        "config": {
            "loaded": config_manager._config_loaded,
            "last_reload": config_manager._last_reload_time.isoformat() if config_manager._last_reload_time else None
        },
        "error_stats": error_handler.get_error_stats(window_hours=24),
        "version": "2.0.0"
    }


def get_current_season() -> str:
    month = datetime.now().month
    if 3 <= month <= 5:
        return "spring"
    elif 6 <= month <= 8:
        return "summer"
    elif 9 <= month <= 11:
        return "autumn"
    else:
        return "winter"


def generate_nostalgic_prompt(era: str, region: str, season: str, 
                               landmark: Optional[Dict[str, Any]] = None,
                               scent: Optional[str] = None,
                               music: Optional[str] = None) -> str:
    import random
    
    era_name_map = {
        "1950s": "五十年代", "1960s": "六十年代", 
        "1970s": "七十年代", "1980s": "八十年代", 
        "1990s": "九十年代", "2000s": "两千年后"
    }
    
    season_name_map = {
        "spring": "春天", "summer": "夏天",
        "autumn": "秋天", "winter": "冬天"
    }
    
    era_name = era_name_map.get(era, era)
    season_name = season_name_map.get(season, "")
    
    prompts = []
    
    if landmark:
        landmark_name = landmark.get("name", "")
        prompts.append(f"您还记得{era_name}在{region}的{landmark_name}吗？")
        prompts.append(f"说起{landmark_name}，您最先想到的是什么？")
        prompts.append(f"在{landmark_name}发生过什么让您难忘的事？")
    
    if scent:
        prompts.append(f"想起{scent}的味道，嘴里是什么感觉？")
        prompts.append(f"您还记得{scent}的味道吗？")
        prompts.append(f"那种{scent}的香气现在还能回想起来吗？")
    
    if music:
        prompts.append(f"您还记得{music}这首歌吗？")
        prompts.append(f"听到{music}，您最先想到的是什么？")
    
    if season:
        prompts.append(f"在{region}的{season_name}，您最常做什么？")
        prompts.append(f"想起{era_name}{region}的{season_name}，心里是什么感觉？")
    
    if not prompts:
        prompts = [
            f"您还记得{era_name}的{region}吗？",
            f"说起{era_name}，您印象最深的是什么？",
            f"在{era_name}的{region}，发生过什么让您难忘的事？"
        ]
    
    return random.choice(prompts)


@app.post("/photo/analyze", response_model=PhotoAnalysisResponse)
@handle_error(fallback_strategy=FallbackStrategy.RETURN_DEFAULT, default_result={
    "success": False,
    "error_message": "照片分析服务不可用"
})
async def analyze_photo(
    file: Optional[UploadFile] = File(None),
    image_url: Optional[str] = Form(default=None),
    region: str = Form(default="长春"),
    user_id: Optional[int] = Form(default=None),
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(trace_id=trace_id, source="photo_analysis")
    
    overall_start = time.time()
    
    if not HAS_PHOTO_ANALYSIS:
        logger.warning("照片分析服务不可用")
        raise HTTPException(status_code=503, detail="照片分析服务不可用")
    
    with logger.trace_step("analyze_photo", "分析照片"):
        if file:
            image_bytes = await file.read()
            result = photo_analysis_service.analyze_photo(image_bytes, user_region=region)
        elif image_url:
            result = photo_analysis_service.analyze_by_context(
                era="1980s", 
                region=region,
                landmark_name=image_url if len(image_url) < 50 else None
            )
        else:
            result = photo_analysis_service.analyze_by_context(
                era="1980s",
                region=region,
                season=get_current_season()
            )
    
    total_time = (time.time() - overall_start) * 1000
    
    scent_suggestions = []
    for s in result.scent_suggestions or []:
        scent_suggestions.append(ScentSuggestion(
            name=s.get("name", ""),
            description=s.get("description", ""),
            intensity=s.get("intensity", 0.5),
            source=s.get("source", "unknown"),
            region=s.get("region")
        ))
    
    music_suggestions = []
    for m in result.music_suggestions or []:
        music_suggestions.append(MusicSuggestion(
            name=m.get("name", ""),
            artist=m.get("artist", ""),
            year=m.get("year", 1980),
            mood=m.get("mood", ""),
            description=m.get("description", ""),
            style=m.get("style", [])
        ))
    
    visual_features_dict = None
    if hasattr(result, 'visual_features') and result.visual_features:
        vf = result.visual_features
        visual_features_dict = {
            "has_exif": vf.has_exif,
            "exif_year": vf.exif_year,
            "exif_date": vf.exif_date,
            "avg_r": round(vf.avg_r, 2),
            "avg_g": round(vf.avg_g, 2),
            "avg_b": round(vf.avg_b, 2),
            "brightness": round(vf.brightness, 4),
            "color_temperature": round(vf.color_temperature, 0) if vf.color_temperature else None,
            "saturation": round(vf.saturation, 4) if vf.saturation else None,
            "contrast": round(vf.contrast, 4) if vf.contrast else None,
            "is_monochrome": vf.is_monochrome,
            "is_sepia": vf.is_sepia,
            "inferred_season": vf.inferred_season,
            "inferred_era": vf.inferred_era,
        }
        
        if hasattr(vf, 'era_texture') and vf.era_texture:
            et = vf.era_texture
            visual_features_dict["era_texture"] = {
                "contrast": round(et.contrast, 4),
                "color_variance": round(et.color_variance, 4),
                "brightness_std": round(et.brightness_std, 4),
                "texture_label": et.texture_label,
            }
        
        if hasattr(vf, 'emotion_mapping') and vf.emotion_mapping:
            em = vf.emotion_mapping
            visual_features_dict["emotion_mapping"] = {
                "emotion_tags": em.emotion_tags,
                "era_bias": em.era_bias,
                "landmark_category_bias": em.landmark_category_bias,
                "scent_bias": em.scent_bias,
                "mapping_reason": em.mapping_reason,
                "confidence": round(em.confidence, 4) if em.confidence else None,
            }
        
        if hasattr(vf, 'synesthesia') and vf.synesthesia:
            sy = vf.synesthesia
            visual_features_dict["synesthesia"] = {
                "cold_strength": round(sy.cold_strength, 4),
                "warm_strength": round(sy.warm_strength, 4),
                "green_strength": round(sy.green_strength, 4),
                "cold_scent_boost": sy.cold_scent_boost,
                "warm_scent_boost": sy.warm_scent_boost,
                "natural_scent_boost": sy.natural_scent_boost,
                "reasoning": sy.reasoning,
            }
    
    response = PhotoAnalysisResponse(
        success=result.success,
        visual_features=visual_features_dict,
        landmark=result.landmark,
        scene=result.scene,
        season=result.season,
        clothing_era=result.clothing_era,
        detected_keywords=result.detected_keywords,
        confidence=result.confidence,
        match_reasons=result.match_reasons if hasattr(result, 'match_reasons') else None,
        scent_suggestions=scent_suggestions,
        music_suggestions=music_suggestions,
        era_context=result.era_context,
        error_message=result.error_message,
        processing_time_ms=round(total_time, 2),
        trace_id=trace_id
    )
    
    logger.end_trace(status="completed", final_result={
        "success": result.success,
        "landmark": result.landmark.get("name") if result.landmark else None,
        "scent_count": len(scent_suggestions),
        "music_count": len(music_suggestions)
    })
    
    return response


@app.get("/five-senses/by-context", response_model=FiveSensesResponse)
@handle_error(fallback_strategy=FallbackStrategy.RETURN_DEFAULT, default_result={
    "success": False,
    "era": "1980s",
    "region": "长春",
    "season": "spring",
    "scent_suggestions": [],
    "music_suggestions": []
})
async def get_five_senses_by_context(
    era: str = Query(default="1980s", description="年代: 1950s, 1960s, 1970s, 1980s, 1990s, 2000s"),
    region: str = Query(default="长春", description="地域: 长春, 东北, 全国"),
    season: Optional[str] = Query(default=None, description="季节: spring, summer, autumn, winter"),
    landmark: Optional[str] = Query(default=None, description="地标名称或关键词"),
    include_knowledge: bool = Query(default=False, description="是否包含知识库"),
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    logger.start_trace(trace_id=trace_id, source="five_senses_context")
    
    overall_start = time.time()
    
    if season is None:
        season = get_current_season()
    
    if not HAS_PHOTO_ANALYSIS:
        logger.warning("照片分析服务不可用")
        raise HTTPException(status_code=503, detail="五感体验服务不可用")
    
    with logger.trace_step("generate_five_senses", "生成五感体验"):
        result = photo_analysis_service.analyze_by_context(
            era=era,
            region=region,
            season=season,
            landmark_name=landmark
        )
    
    scent_suggestions = []
    for s in result.scent_suggestions or []:
        scent_suggestions.append(ScentSuggestion(
            name=s.get("name", ""),
            description=s.get("description", ""),
            intensity=s.get("intensity", 0.5),
            source=s.get("source", "unknown"),
            region=s.get("region")
        ))
    
    music_suggestions = []
    for m in result.music_suggestions or []:
        music_suggestions.append(MusicSuggestion(
            name=m.get("name", ""),
            artist=m.get("artist", ""),
            year=m.get("year", 1980),
            mood=m.get("mood", ""),
            description=m.get("description", ""),
            style=m.get("style", [])
        ))
    
    nostalgic_prompt = generate_nostalgic_prompt(
        era=era,
        region=region,
        season=season,
        landmark=result.landmark
    )
    
    scent_knowledge = None
    music_knowledge = None
    
    if include_knowledge:
        scent_knowledge = photo_analysis_service.get_scent_knowledge(era=era, season=season)
        music_knowledge = photo_analysis_service.get_music_knowledge(era=era)
    
    total_time = (time.time() - overall_start) * 1000
    
    response = FiveSensesResponse(
        success=result.success,
        era=era,
        region=region,
        season=season,
        landmark=result.landmark,
        scent_suggestions=scent_suggestions,
        music_suggestions=music_suggestions,
        scent_knowledge=scent_knowledge,
        music_knowledge=music_knowledge,
        nostalgic_prompt=nostalgic_prompt,
        processing_time_ms=round(total_time, 2),
        trace_id=trace_id
    )
    
    logger.end_trace(status="completed", final_result={
        "era": era,
        "region": region,
        "season": season,
        "scent_count": len(scent_suggestions),
        "music_count": len(music_suggestions)
    })
    
    return response


@app.get("/five-senses/landmarks")
async def get_landmarks(
    region: Optional[str] = Query(default=None),
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    
    if not HAS_PHOTO_ANALYSIS:
        return {"success": False, "message": "服务不可用", "trace_id": trace_id}
    
    landmarks = photo_analysis_service.get_all_landmarks(region=region)
    
    return {
        "success": True,
        "region": region or "全部",
        "landmarks": landmarks,
        "total_count": len(landmarks),
        "trace_id": trace_id
    }


@app.get("/five-senses/scent-knowledge")
async def get_scent_knowledge(
    era: Optional[str] = Query(default=None),
    season: Optional[str] = Query(default=None),
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    
    if not HAS_PHOTO_ANALYSIS:
        return {"success": False, "message": "服务不可用", "trace_id": trace_id}
    
    knowledge = photo_analysis_service.get_scent_knowledge(era=era, season=season)
    
    return {
        "success": True,
        "era": era,
        "season": season,
        "knowledge": knowledge,
        "trace_id": trace_id
    }


@app.get("/five-senses/music-knowledge")
async def get_music_knowledge(
    era: Optional[str] = Query(default=None),
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    
    if not HAS_PHOTO_ANALYSIS:
        return {"success": False, "message": "服务不可用", "trace_id": trace_id}
    
    knowledge = photo_analysis_service.get_music_knowledge(era=era)
    
    return {
        "success": True,
        "era": era,
        "knowledge": knowledge,
        "trace_id": trace_id
    }


@app.post("/five-senses/generate-prompt")
async def generate_prompt(
    request: NostalgicPromptRequest,
    trace_id: Optional[str] = Query(None)
):
    trace_id = get_trace_id(trace_id)
    
    if request.season is None:
        request.season = get_current_season()
    
    prompt = generate_nostalgic_prompt(
        era=request.era,
        region=request.region,
        season=request.season,
        scent=request.scent,
        music=request.music
    )
    
    return {
        "success": True,
        "prompt": prompt,
        "context": {
            "era": request.era,
            "region": request.region,
            "season": request.season,
            "scent": request.scent,
            "music": request.music,
            "user_emotion": request.user_emotion
        },
        "trace_id": trace_id
    }


@app.get("/")
async def root():
    return {
        "name": "银发守护NLP情感分析微服务",
        "version": "2.0.0",
        "description": "老年人心理健康陪伴系统 - 五感沉浸式体验版",
        "endpoints": {
            "health": {
                "check": "GET /health",
                "full": "GET /status/full"
            },
            "sentiment": {
                "analyze": "POST /sentiment/analyze",
                "batch": "POST /sentiment/batch"
            },
            "voice": {
                "analyze": "POST /voice/analyze"
            },
            "photo": {
                "analyze": "POST /photo/analyze",
                "description": "老照片视觉分析 - 识别地标、季节、年代"
            },
            "five_senses": {
                "by_context": "GET /five-senses/by-context",
                "landmarks": "GET /five-senses/landmarks",
                "scent_knowledge": "GET /five-senses/scent-knowledge",
                "music_knowledge": "GET /five-senses/music-knowledge",
                "generate_prompt": "POST /five-senses/generate-prompt",
                "description": "五感沉浸式体验 - 气味模拟、音乐推荐、怀旧引导"
            },
            "config": {
                "read": "GET /config",
                "reload": "POST /config/reload"
            },
            "monitoring": {
                "error_stats": "GET /errors/stats"
            }
        },
        "features": [
            "深度学习模型（BERT/RoBERTa）",
            "独立ASR语音识别服务",
            "多模态融合引擎",
            "老照片视觉分析（地标识别、季节识别、年代识别）",
            "五感沉浸式体验（气味模拟、音乐推荐）",
            "长春地域气味知识库",
            "怀旧音乐推荐引擎",
            "配置中心与热更新",
            "增强日志与优雅降级"
        ]
    }


if __name__ == "__main__":
    import uvicorn
    
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "8001"))
    debug = os.getenv("DEBUG", "false").lower() == "true"
    
    logger.info(f"启动服务: host={host}, port={port}, debug={debug}")
    
    uvicorn.run(
        "main:app",
        host=host,
        port=port,
        reload=debug
    )

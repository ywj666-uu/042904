import time
import logging
from typing import Optional

from fastapi import FastAPI, HTTPException, UploadFile, File, Form, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

from config import settings
from models import (
    SentimentRequest,
    SentimentResponse,
    VoiceAnalysisRequest,
    VoiceAnalysisResponse,
    HealthResponse,
    BatchSentimentRequest,
    BatchSentimentResponse
)
from services import sentiment_service, voice_service

logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(name)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)

app = FastAPI(
    title=settings.app_name,
    version=settings.version,
    description="银发守护NLP情感分析微服务 - 支持中文文本情感分析、语音识别与情感分析"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health", response_model=HealthResponse)
async def health_check():
    return HealthResponse(
        status="healthy",
        model_loaded=sentiment_service.model_loaded,
        model_name=settings.sentiment_model_name,
        version=settings.version
    )


@app.post("/sentiment/analyze", response_model=SentimentResponse)
async def analyze_sentiment(request: SentimentRequest):
    try:
        start_time = time.time()
        
        result = sentiment_service.analyze(request.text)
        
        return SentimentResponse(
            emotion_type=result.emotion_type,
            depression_score=result.depression_score,
            anxiety_score=result.anxiety_score,
            loneliness_score=result.loneliness_score,
            happiness_score=result.happiness_score,
            confidence=result.confidence,
            need_alert=result.need_alert,
            alert_message=result.alert_message,
            processing_time_ms=result.processing_time_ms,
            model_used=result.model_used,
            cache_hit=result.cache_hit if hasattr(result, 'cache_hit') else False
        )
        
    except Exception as e:
        logger.error(f"情感分析失败: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@app.post("/sentiment/batch", response_model=BatchSentimentResponse)
async def batch_analyze(request: BatchSentimentRequest):
    try:
        start_time = time.time()
        
        results = sentiment_service.batch_analyze(request.texts)
        
        response_results = []
        for result in results:
            response_results.append(SentimentResponse(
                emotion_type=result.emotion_type,
                depression_score=result.depression_score,
                anxiety_score=result.anxiety_score,
                loneliness_score=result.loneliness_score,
                happiness_score=result.happiness_score,
                confidence=result.confidence,
                need_alert=result.need_alert,
                alert_message=result.alert_message,
                processing_time_ms=result.processing_time_ms,
                model_used=result.model_used,
                cache_hit=result.cache_hit if hasattr(result, 'cache_hit') else False
            ))
        
        total_time = (time.time() - start_time) * 1000
        
        return BatchSentimentResponse(
            results=response_results,
            total_processing_time_ms=total_time
        )
        
    except Exception as e:
        logger.error(f"批量情感分析失败: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@app.post("/voice/analyze", response_model=VoiceAnalysisResponse)
async def analyze_voice(
    file: Optional[UploadFile] = File(None),
    voice_url: Optional[str] = Form(None),
    language: str = Form(default="zh"),
    user_id: Optional[int] = Form(default=None),
    source_type: Optional[int] = Form(default=None),
    source_id: Optional[int] = Form(default=None)
):
    try:
        voice_data = None
        if file:
            voice_data = await file.read()
        
        result = voice_service.analyze_voice(
            voice_url=voice_url,
            voice_data=voice_data,
            language=language
        )
        
        text_sentiment = None
        if result.get("text_sentiment"):
            ts = result["text_sentiment"]
            text_sentiment = SentimentResponse(
                emotion_type=ts["emotion_type"],
                depression_score=ts["depression_score"],
                anxiety_score=ts["anxiety_score"],
                loneliness_score=ts["loneliness_score"],
                happiness_score=ts["happiness_score"],
                confidence=ts["confidence"],
                need_alert=ts["need_alert"],
                alert_message=ts["alert_message"],
                processing_time_ms=0,
                model_used=settings.sentiment_model_name
            )
        
        return VoiceAnalysisResponse(
            transcription=result.get("transcription"),
            text_sentiment=text_sentiment,
            voice_features=result.get("voice_features"),
            processing_time_ms=result["processing_time_ms"]
        )
        
    except Exception as e:
        logger.error(f"语音分析失败: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@app.get("/")
async def root():
    return {
        "name": settings.app_name,
        "version": settings.version,
        "endpoints": {
            "health": "/health",
            "sentiment_analyze": "/sentiment/analyze",
            "sentiment_batch": "/sentiment/batch",
            "voice_analyze": "/voice/analyze"
        },
        "model": {
            "loaded": sentiment_service.model_loaded,
            "name": settings.sentiment_model_name
        }
    }


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(
        "main:app",
        host="0.0.0.0",
        port=8001,
        reload=settings.debug
    )

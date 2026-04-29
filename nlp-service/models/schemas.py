from typing import Optional, List
from pydantic import BaseModel, Field
from enum import Enum


class EmotionType(str, Enum):
    POSITIVE = "positive"
    NEGATIVE = "negative"
    NEUTRAL = "neutral"


class SentimentRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=10000, description="待分析的文本内容")
    user_id: Optional[int] = Field(None, description="用户ID（可选）")
    source_type: Optional[int] = Field(None, description="来源类型：1-日记，2-论坛帖子，3-论坛评论，4-语音")
    source_id: Optional[int] = Field(None, description="来源数据ID")


class SentimentResponse(BaseModel):
    emotion_type: str = Field(..., description="情感类型：positive, negative, neutral")
    depression_score: float = Field(..., ge=0.0, le=1.0, description="抑郁倾向得分（0-1）")
    anxiety_score: float = Field(..., ge=0.0, le=1.0, description="焦虑倾向得分（0-1）")
    loneliness_score: float = Field(..., ge=0.0, le=1.0, description="孤独倾向得分（0-1）")
    happiness_score: float = Field(..., ge=0.0, le=1.0, description="幸福得分（0-1）")
    confidence: float = Field(..., ge=0.0, le=1.0, description="模型置信度")
    need_alert: bool = Field(..., description="是否需要触发预警")
    alert_message: Optional[str] = Field(None, description="预警消息")
    processing_time_ms: float = Field(..., description="处理耗时（毫秒）")
    model_used: str = Field(..., description="使用的模型名称")
    cache_hit: bool = Field(default=False, description="是否命中缓存")


class VoiceAnalysisRequest(BaseModel):
    voice_url: Optional[str] = Field(None, description="语音文件URL")
    language: str = Field(default="zh", description="语言代码")
    user_id: Optional[int] = Field(None, description="用户ID")
    source_type: Optional[int] = Field(None, description="来源类型")
    source_id: Optional[int] = Field(None, description="来源数据ID")


class VoiceAnalysisResponse(BaseModel):
    transcription: Optional[str] = Field(None, description="语音转文字结果")
    text_sentiment: Optional[SentimentResponse] = Field(None, description="文本情感分析结果")
    voice_features: Optional[dict] = Field(None, description="语音特征（语速、音量、语调等）")
    processing_time_ms: float = Field(..., description="处理耗时（毫秒）")


class HealthResponse(BaseModel):
    status: str = Field(..., description="服务状态")
    model_loaded: bool = Field(..., description="模型是否已加载")
    model_name: str = Field(..., description="模型名称")
    version: str = Field(..., description="服务版本")


class BatchSentimentRequest(BaseModel):
    texts: List[str] = Field(..., min_items=1, max_items=100, description="待分析的文本列表")


class BatchSentimentResponse(BaseModel):
    results: List[SentimentResponse] = Field(..., description="结果列表")
    total_processing_time_ms: float = Field(..., description="总处理耗时（毫秒）")

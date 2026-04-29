"""
多模态融合引擎 - 融合文本情感分析与语音声学特征，输出最终情感判定
"""
import json
import math
from typing import Dict, Any, Optional, Tuple, List
from dataclasses import dataclass, asdict
from enum import Enum
from datetime import datetime
import logging

logger = logging.getLogger(__name__)

try:
    import numpy as np
    HAS_NUMPY = True
except ImportError:
    HAS_NUMPY = False
    logger.warning("NumPy未安装，高级融合功能不可用")


class FusionMethod(Enum):
    WEIGHTED_SUM = "weighted_sum"
    ATTENTION = "attention"
    BAYESIAN = "bayesian"
    RULE_BASED = "rule_based"


class EmotionType(Enum):
    POSITIVE = "positive"
    NEGATIVE = "negative"
    NEUTRAL = "neutral"


@dataclass
class TextEmotionResult:
    depression_score: float = 0.0
    anxiety_score: float = 0.0
    loneliness_score: float = 0.0
    happiness_score: float = 0.0
    confidence: float = 0.5
    emotion_type: str = "neutral"
    raw_scores: Dict[str, float] = None

    def __post_init__(self):
        if self.raw_scores is None:
            self.raw_scores = {}

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)


@dataclass
class VoiceEmotionIndicators:
    high_pitch_variation: float = 0.0
    low_pitch_variation: float = 0.0
    low_volume: float = 0.0
    high_volume: float = 0.0
    slow_speech: float = 0.0
    fast_speech: float = 0.0
    high_silence_ratio: float = 0.0
    confidence: float = 0.5

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)

    def get_voice_emotion_estimate(self) -> Dict[str, float]:
        depression_estimate = 0.0
        anxiety_estimate = 0.0
        loneliness_estimate = 0.0
        happiness_estimate = 0.0

        depression_estimate += self.low_pitch_variation * 0.6
        depression_estimate += self.low_volume * 0.5
        depression_estimate += self.slow_speech * 0.4
        depression_estimate += self.high_silence_ratio * 0.5

        anxiety_estimate += self.high_pitch_variation * 0.5
        anxiety_estimate += self.fast_speech * 0.6
        anxiety_estimate += self.high_volume * 0.3

        loneliness_estimate += self.high_silence_ratio * 0.6
        loneliness_estimate += self.slow_speech * 0.3
        loneliness_estimate += self.low_volume * 0.4

        happiness_estimate += self.high_pitch_variation * 0.2
        happiness_estimate += (1 - self.high_silence_ratio) * 0.3

        total = depression_estimate + anxiety_estimate + loneliness_estimate + happiness_estimate
        if total > 0:
            depression_estimate = min(depression_estimate, 1.0)
            anxiety_estimate = min(anxiety_estimate, 1.0)
            loneliness_estimate = min(loneliness_estimate, 1.0)
            happiness_estimate = min(happiness_estimate, 1.0)

        return {
            "depression": depression_estimate,
            "anxiety": anxiety_estimate,
            "loneliness": loneliness_estimate,
            "happiness": happiness_estimate,
        }


@dataclass
class FusionResult:
    depression_score: float = 0.0
    anxiety_score: float = 0.0
    loneliness_score: float = 0.0
    happiness_score: float = 0.0
    emotion_type: str = "neutral"
    need_alert: bool = False
    alert_message: Optional[str] = None
    confidence: float = 0.5
    fusion_method: str = "weighted_sum"
    text_contribution: Dict[str, float] = None
    voice_contribution: Dict[str, float] = None
    weights: Dict[str, float] = None
    metadata: Dict[str, Any] = None

    def __post_init__(self):
        if self.text_contribution is None:
            self.text_contribution = {}
        if self.voice_contribution is None:
            self.voice_contribution = {}
        if self.weights is None:
            self.weights = {}
        if self.metadata is None:
            self.metadata = {}

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)


@dataclass
class FusionConfig:
    method: FusionMethod = FusionMethod.WEIGHTED_SUM
    text_weight: float = 0.6
    voice_weight: float = 0.4
    use_dynamic_weight: bool = True
    confidence_based_weight: bool = True
    alert_threshold_depression: float = 0.7
    alert_threshold_anxiety: float = 0.65
    alert_threshold_loneliness: float = 0.6
    attention_temperature: float = 1.0


class MultimodalFusionEngine:
    _instance: Optional['MultimodalFusionEngine'] = None

    def __new__(cls):
        if cls._instance is None:
            cls._instance = super().__new__(cls)
            cls._instance._initialized = False
        return cls._instance

    def __init__(self):
        if self._initialized:
            return
        self._initialized = True

        from core.config import config_manager
        self.config = FusionConfig()
        
        fusion_cfg = config_manager.fusion_config
        threshold_cfg = config_manager.threshold_config

        if fusion_cfg.enabled:
            self.config.text_weight = fusion_cfg.text_weight
            self.config.voice_weight = fusion_cfg.voice_weight
            self.config.use_dynamic_weight = fusion_cfg.use_attention
        
        self.config.alert_threshold_depression = threshold_cfg.alert_depression
        self.config.alert_threshold_anxiety = threshold_cfg.alert_anxiety
        self.config.alert_threshold_loneliness = threshold_cfg.alert_loneliness

    def set_config(self, config: FusionConfig):
        self.config = config
        logger.info(f"融合引擎配置已更新: method={config.method.value}")

    def fuse(self,
              text_result: Optional[TextEmotionResult],
              voice_indicators: Optional[VoiceEmotionIndicators] = None,
              custom_weights: Optional[Dict[str, float]] = None) -> FusionResult:
        if text_result is None and voice_indicators is None:
            logger.warning("没有提供任何模态数据，返回中性结果")
            return FusionResult(emotion_type="neutral", confidence=0.0)

        if voice_indicators is None or not self._has_valid_voice_features(voice_indicators):
            logger.info("仅使用文本数据进行情感分析")
            return self._fuse_text_only(text_result)

        if text_result is None:
            logger.info("仅使用语音声学特征进行情感分析")
            return self._fuse_voice_only(voice_indicators)

        if self.config.method == FusionMethod.ATTENTION and HAS_NUMPY:
            return self._fuse_with_attention(text_result, voice_indicators, custom_weights)
        elif self.config.method == FusionMethod.BAYESIAN:
            return self._fuse_with_bayesian(text_result, voice_indicators)
        elif self.config.method == FusionMethod.RULE_BASED:
            return self._fuse_rule_based(text_result, voice_indicators)
        else:
            return self._fuse_weighted_sum(text_result, voice_indicators, custom_weights)

    def _has_valid_voice_features(self, indicators: VoiceEmotionIndicators) -> bool:
        total = (indicators.high_pitch_variation + indicators.low_pitch_variation +
                 indicators.low_volume + indicators.high_volume +
                 indicators.slow_speech + indicators.fast_speech +
                 indicators.high_silence_ratio)
        return total > 0.01

    def _fuse_text_only(self, text_result: TextEmotionResult) -> FusionResult:
        need_alert = (text_result.depression_score > self.config.alert_threshold_depression or
                      text_result.anxiety_score > self.config.alert_threshold_anxiety or
                      text_result.loneliness_score > self.config.alert_threshold_loneliness)

        alert_message = None
        if need_alert:
            alert_message = self._build_alert_message(
                text_result.depression_score,
                text_result.anxiety_score,
                text_result.loneliness_score
            )

        emotion_type = self._determine_emotion_type(
            text_result.depression_score,
            text_result.anxiety_score,
            text_result.loneliness_score,
            text_result.happiness_score
        )

        return FusionResult(
            depression_score=text_result.depression_score,
            anxiety_score=text_result.anxiety_score,
            loneliness_score=text_result.loneliness_score,
            happiness_score=text_result.happiness_score,
            emotion_type=emotion_type,
            need_alert=need_alert,
            alert_message=alert_message,
            confidence=text_result.confidence,
            fusion_method="text_only",
            text_contribution={
                "depression": text_result.depression_score,
                "anxiety": text_result.anxiety_score,
                "loneliness": text_result.loneliness_score,
                "happiness": text_result.happiness_score,
            },
            weights={"text": 1.0, "voice": 0.0}
        )

    def _fuse_voice_only(self, voice_indicators: VoiceEmotionIndicators) -> FusionResult:
        voice_estimate = voice_indicators.get_voice_emotion_estimate()

        depression = voice_estimate["depression"]
        anxiety = voice_estimate["anxiety"]
        loneliness = voice_estimate["loneliness"]
        happiness = voice_estimate["happiness"]

        need_alert = (depression > self.config.alert_threshold_depression or
                      anxiety > self.config.alert_threshold_anxiety or
                      loneliness > self.config.alert_threshold_loneliness)

        alert_message = None
        if need_alert:
            alert_message = self._build_alert_message(depression, anxiety, loneliness)

        emotion_type = self._determine_emotion_type(depression, anxiety, loneliness, happiness)

        return FusionResult(
            depression_score=depression,
            anxiety_score=anxiety,
            loneliness_score=loneliness,
            happiness_score=happiness,
            emotion_type=emotion_type,
            need_alert=need_alert,
            alert_message=alert_message,
            confidence=voice_indicators.confidence,
            fusion_method="voice_only",
            voice_contribution={
                "depression": depression,
                "anxiety": anxiety,
                "loneliness": loneliness,
                "happiness": happiness,
            },
            weights={"text": 0.0, "voice": 1.0}
        )

    def _fuse_weighted_sum(self,
                           text_result: TextEmotionResult,
                           voice_indicators: VoiceEmotionIndicators,
                           custom_weights: Optional[Dict[str, float]]) -> FusionResult:
        text_weight = self.config.text_weight
        voice_weight = self.config.voice_weight

        if custom_weights:
            if "text" in custom_weights:
                text_weight = custom_weights["text"]
            if "voice" in custom_weights:
                voice_weight = custom_weights["voice"]

        if self.config.confidence_based_weight:
            text_conf = text_result.confidence
            voice_conf = voice_indicators.confidence
            total_conf = text_conf + voice_conf
            
            if total_conf > 0:
                text_weight = text_conf / total_conf
                voice_weight = voice_conf / total_conf
                logger.debug(f"基于置信度调整权重: text={text_weight:.2f}, voice={voice_weight:.2f}")

        voice_estimate = voice_indicators.get_voice_emotion_estimate()

        depression = (text_result.depression_score * text_weight + 
                      voice_estimate["depression"] * voice_weight)
        anxiety = (text_result.anxiety_score * text_weight + 
                   voice_estimate["anxiety"] * voice_weight)
        loneliness = (text_result.loneliness_score * text_weight + 
                      voice_estimate["loneliness"] * voice_weight)
        happiness = (text_result.happiness_score * text_weight + 
                     voice_estimate["happiness"] * voice_weight)

        depression = min(depression, 1.0)
        anxiety = min(anxiety, 1.0)
        loneliness = min(loneliness, 1.0)
        happiness = min(happiness, 1.0)

        need_alert = (depression > self.config.alert_threshold_depression or
                      anxiety > self.config.alert_threshold_anxiety or
                      loneliness > self.config.alert_threshold_loneliness)

        alert_message = None
        if need_alert:
            alert_message = self._build_alert_message(depression, anxiety, loneliness)

        emotion_type = self._determine_emotion_type(depression, anxiety, loneliness, happiness)

        combined_confidence = (text_result.confidence * text_weight + 
                                voice_indicators.confidence * voice_weight)

        return FusionResult(
            depression_score=round(depression, 4),
            anxiety_score=round(anxiety, 4),
            loneliness_score=round(loneliness, 4),
            happiness_score=round(happiness, 4),
            emotion_type=emotion_type,
            need_alert=need_alert,
            alert_message=alert_message,
            confidence=round(combined_confidence, 4),
            fusion_method="weighted_sum",
            text_contribution={
                "depression": text_result.depression_score,
                "anxiety": text_result.anxiety_score,
                "loneliness": text_result.loneliness_score,
                "happiness": text_result.happiness_score,
            },
            voice_contribution={
                "depression": voice_estimate["depression"],
                "anxiety": voice_estimate["anxiety"],
                "loneliness": voice_estimate["loneliness"],
                "happiness": voice_estimate["happiness"],
            },
            weights={"text": text_weight, "voice": voice_weight}
        )

    def _fuse_with_attention(self,
                             text_result: TextEmotionResult,
                             voice_indicators: VoiceEmotionIndicators,
                             custom_weights: Optional[Dict[str, float]]) -> FusionResult:
        if not HAS_NUMPY:
            logger.warning("NumPy未安装，回退到加权求和")
            return self._fuse_weighted_sum(text_result, voice_indicators, custom_weights)

        voice_estimate = voice_indicators.get_voice_emotion_estimate()

        text_scores = np.array([
            text_result.depression_score,
            text_result.anxiety_score,
            text_result.loneliness_score,
            text_result.happiness_score
        ])

        voice_scores = np.array([
            voice_estimate["depression"],
            voice_estimate["anxiety"],
            voice_estimate["loneliness"],
            voice_estimate["happiness"]
        ])

        text_conf = text_result.confidence
        voice_conf = voice_indicators.confidence

        temperature = self.config.attention_temperature
        combined_scores = np.stack([text_scores, voice_scores], axis=0)
        confidences = np.array([text_conf, voice_conf]).reshape(-1, 1)

        attention_weights = np.exp(confidences / temperature) / np.sum(np.exp(confidences / temperature))

        fused_scores = np.sum(combined_scores * attention_weights, axis=0)

        depression, anxiety, loneliness, happiness = fused_scores
        depression = min(depression, 1.0)
        anxiety = min(anxiety, 1.0)
        loneliness = min(loneliness, 1.0)
        happiness = min(happiness, 1.0)

        need_alert = (depression > self.config.alert_threshold_depression or
                      anxiety > self.config.alert_threshold_anxiety or
                      loneliness > self.config.alert_threshold_loneliness)

        alert_message = None
        if need_alert:
            alert_message = self._build_alert_message(depression, anxiety, loneliness)

        emotion_type = self._determine_emotion_type(depression, anxiety, loneliness, happiness)

        return FusionResult(
            depression_score=round(float(depression), 4),
            anxiety_score=round(float(anxiety), 4),
            loneliness_score=round(float(loneliness), 4),
            happiness_score=round(float(happiness), 4),
            emotion_type=emotion_type,
            need_alert=need_alert,
            alert_message=alert_message,
            confidence=round(float(text_conf * attention_weights[0] + voice_conf * attention_weights[1]), 4),
            fusion_method="attention",
            text_contribution={
                "depression": text_result.depression_score,
                "anxiety": text_result.anxiety_score,
                "loneliness": text_result.loneliness_score,
                "happiness": text_result.happiness_score,
            },
            voice_contribution={
                "depression": voice_estimate["depression"],
                "anxiety": voice_estimate["anxiety"],
                "loneliness": voice_estimate["loneliness"],
                "happiness": voice_estimate["happiness"],
            },
            weights={
                "text": float(attention_weights[0]),
                "voice": float(attention_weights[1])
            }
        )

    def _fuse_with_bayesian(self,
                            text_result: TextEmotionResult,
                            voice_indicators: VoiceEmotionIndicators) -> FusionResult:
        voice_estimate = voice_indicators.get_voice_emotion_estimate()

        prior = 0.5
        text_likelihood = text_result.confidence
        voice_likelihood = voice_indicators.confidence

        total_likelihood = text_likelihood + voice_likelihood
        
        if total_likelihood > 0:
            text_weight = text_likelihood / total_likelihood
            voice_weight = voice_likelihood / total_likelihood
        else:
            text_weight = 0.5
            voice_weight = 0.5

        depression = (text_result.depression_score * text_weight + 
                      voice_estimate["depression"] * voice_weight)
        anxiety = (text_result.anxiety_score * text_weight + 
                   voice_estimate["anxiety"] * voice_weight)
        loneliness = (text_result.loneliness_score * text_weight + 
                      voice_estimate["loneliness"] * voice_weight)
        happiness = (text_result.happiness_score * text_weight + 
                     voice_estimate["happiness"] * voice_weight)

        depression = min(depression, 1.0)
        anxiety = min(anxiety, 1.0)
        loneliness = min(loneliness, 1.0)
        happiness = min(happiness, 1.0)

        need_alert = (depression > self.config.alert_threshold_depression or
                      anxiety > self.config.alert_threshold_anxiety or
                      loneliness > self.config.alert_threshold_loneliness)

        alert_message = None
        if need_alert:
            alert_message = self._build_alert_message(depression, anxiety, loneliness)

        emotion_type = self._determine_emotion_type(depression, anxiety, loneliness, happiness)

        return FusionResult(
            depression_score=round(depression, 4),
            anxiety_score=round(anxiety, 4),
            loneliness_score=round(loneliness, 4),
            happiness_score=round(happiness, 4),
            emotion_type=emotion_type,
            need_alert=need_alert,
            alert_message=alert_message,
            confidence=round((text_result.confidence + voice_indicators.confidence) / 2, 4),
            fusion_method="bayesian",
            text_contribution={
                "depression": text_result.depression_score,
                "anxiety": text_result.anxiety_score,
                "loneliness": text_result.loneliness_score,
                "happiness": text_result.happiness_score,
            },
            voice_contribution={
                "depression": voice_estimate["depression"],
                "anxiety": voice_estimate["anxiety"],
                "loneliness": voice_estimate["loneliness"],
                "happiness": voice_estimate["happiness"],
            },
            weights={"text": text_weight, "voice": voice_weight}
        )

    def _fuse_rule_based(self,
                         text_result: TextEmotionResult,
                         voice_indicators: VoiceEmotionIndicators) -> FusionResult:
        voice_estimate = voice_indicators.get_voice_emotion_estimate()

        depression = text_result.depression_score
        anxiety = text_result.anxiety_score
        loneliness = text_result.loneliness_score
        happiness = text_result.happiness_score

        if voice_indicators.low_pitch_variation > 0.5:
            depression = min(depression + 0.15, 1.0)
        if voice_indicators.high_pitch_variation > 0.5:
            anxiety = min(anxiety + 0.15, 1.0)
        if voice_indicators.high_silence_ratio > 0.5:
            loneliness = min(loneliness + 0.2, 1.0)
        if voice_indicators.slow_speech > 0.5:
            depression = min(depression + 0.1, 1.0)
        if voice_indicators.fast_speech > 0.5:
            anxiety = min(anxiety + 0.1, 1.0)

        if text_result.depression_score > 0.3 and voice_estimate["depression"] > 0.3:
            depression = min(depression * 1.3, 1.0)
        if text_result.anxiety_score > 0.3 and voice_estimate["anxiety"] > 0.3:
            anxiety = min(anxiety * 1.3, 1.0)
        if text_result.loneliness_score > 0.3 and voice_estimate["loneliness"] > 0.3:
            loneliness = min(loneliness * 1.3, 1.0)

        need_alert = (depression > self.config.alert_threshold_depression or
                      anxiety > self.config.alert_threshold_anxiety or
                      loneliness > self.config.alert_threshold_loneliness)

        alert_message = None
        if need_alert:
            alert_message = self._build_alert_message(depression, anxiety, loneliness)

        emotion_type = self._determine_emotion_type(depression, anxiety, loneliness, happiness)

        return FusionResult(
            depression_score=round(depression, 4),
            anxiety_score=round(anxiety, 4),
            loneliness_score=round(loneliness, 4),
            happiness_score=round(happiness, 4),
            emotion_type=emotion_type,
            need_alert=need_alert,
            alert_message=alert_message,
            confidence=round((text_result.confidence + voice_indicators.confidence) / 2, 4),
            fusion_method="rule_based",
            text_contribution={
                "depression": text_result.depression_score,
                "anxiety": text_result.anxiety_score,
                "loneliness": text_result.loneliness_score,
                "happiness": text_result.happiness_score,
            },
            voice_contribution={
                "depression": voice_estimate["depression"],
                "anxiety": voice_estimate["anxiety"],
                "loneliness": voice_estimate["loneliness"],
                "happiness": voice_estimate["happiness"],
            }
        )

    def _determine_emotion_type(self,
                                depression: float,
                                anxiety: float,
                                loneliness: float,
                                happiness: float) -> str:
        neg_scores = depression + anxiety + loneliness

        if happiness > neg_scores and happiness > 0.3:
            return "positive"
        elif (depression > self.config.alert_threshold_depression or
              anxiety > self.config.alert_threshold_anxiety or
              loneliness > self.config.alert_threshold_loneliness):
            return "negative"
        else:
            return "neutral"

    def _build_alert_message(self,
                           depression: float,
                           anxiety: float,
                           loneliness: float) -> str:
        parts = []
        if depression > self.config.alert_threshold_depression:
            parts.append(f"抑郁倾向(得分{depression:.2f})")
        if anxiety > self.config.alert_threshold_anxiety:
            parts.append(f"焦虑倾向(得分{anxiety:.2f})")
        if loneliness > self.config.alert_threshold_loneliness:
            parts.append(f"孤独倾向(得分{loneliness:.2f})")

        if parts:
            return "检测到潜在心理问题风险：" + "、".join(parts)
        return None

    def get_status(self) -> Dict[str, Any]:
        return {
            "fusion_method": self.config.method.value,
            "text_weight": self.config.text_weight,
            "voice_weight": self.config.voice_weight,
            "use_dynamic_weight": self.config.use_dynamic_weight,
            "confidence_based_weight": self.config.confidence_based_weight,
            "alert_thresholds": {
                "depression": self.config.alert_threshold_depression,
                "anxiety": self.config.alert_threshold_anxiety,
                "loneliness": self.config.alert_threshold_loneliness,
            }
        }


fusion_engine = MultimodalFusionEngine()

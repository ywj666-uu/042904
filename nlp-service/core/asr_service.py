"""
ASR自动语音识别服务 - 独立模块，支持语音转文字和声纹特征提取
"""
import os
import io
import tempfile
import uuid
import re
from pathlib import Path
from typing import Optional, Dict, Any, Tuple, List
from dataclasses import dataclass, asdict
from datetime import datetime
from enum import Enum
import logging
import threading

logger = logging.getLogger(__name__)

try:
    import numpy as np
    HAS_NUMPY = True
except ImportError:
    HAS_NUMPY = False
    logger.warning("NumPy未安装，部分功能不可用")

try:
    import torch
    from transformers import WhisperProcessor, WhisperForConditionalGeneration
    HAS_WHISPER = True
except ImportError:
    HAS_WHISPER = False
    logger.warning("Transformers/Whisper未安装，ASR功能不可用")

try:
    import librosa
    HAS_LIBROSA = True
except ImportError:
    HAS_LIBROSA = False
    logger.warning("Librosa未安装，语音特征提取不可用")


class AudioFormat(Enum):
    WAV = "wav"
    MP3 = "mp3"
    FLAC = "flac"
    OGG = "ogg"
    M4A = "m4a"
    WEBM = "webm"
    UNKNOWN = "unknown"


@dataclass
class VoiceFeatures:
    pitch_mean: float = 0.0
    pitch_std: float = 0.0
    pitch_min: float = 0.0
    pitch_max: float = 0.0
    intensity_mean: float = 0.0
    intensity_std: float = 0.0
    speech_rate: float = 0.0
    duration_seconds: float = 0.0
    silence_ratio: float = 0.0
    jitter: float = 0.0
    shimmer: float = 0.0
    hnr: float = 0.0
    emotion_hints: Dict[str, float] = None

    def __post_init__(self):
        if self.emotion_hints is None:
            self.emotion_hints = {}

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)

    def get_emotion_indicators(self) -> Dict[str, float]:
        indicators = {}
        
        if self.pitch_std > 50:
            indicators["high_pitch_variation"] = min(self.pitch_std / 100, 1.0)
        elif self.pitch_std < 10:
            indicators["low_pitch_variation"] = min(1.0 - self.pitch_std / 10, 1.0)
        
        if self.intensity_mean < 0.1:
            indicators["low_volume"] = min(1.0 - self.intensity_mean / 0.1, 1.0)
        elif self.intensity_mean > 0.5:
            indicators["high_volume"] = min(self.intensity_mean, 1.0)
        
        if self.speech_rate < 2.0:
            indicators["slow_speech"] = min(1.0 - self.speech_rate / 2.0, 1.0)
        elif self.speech_rate > 5.0:
            indicators["fast_speech"] = min(self.speech_rate / 10.0, 1.0)
        
        if self.silence_ratio > 0.5:
            indicators["high_silence_ratio"] = min(self.silence_ratio, 1.0)
        
        return indicators


@dataclass
class ASRResult:
    transcription: str
    language: str
    confidence: float
    duration_seconds: float
    features: Optional[VoiceFeatures] = None
    segments: List[Dict[str, Any]] = None
    raw_response: Optional[Dict[str, Any]] = None
    processing_time_ms: float = 0.0
    errors: List[str] = None

    def __post_init__(self):
        if self.segments is None:
            self.segments = []
        if self.errors is None:
            self.errors = []

    def to_dict(self) -> Dict[str, Any]:
        result = {
            "transcription": self.transcription,
            "language": self.language,
            "confidence": self.confidence,
            "duration_seconds": self.duration_seconds,
            "processing_time_ms": self.processing_time_ms,
            "has_features": self.features is not None,
        }
        
        if self.features:
            result["voice_features"] = self.features.to_dict()
        
        if self.segments:
            result["segments"] = self.segments
        
        if self.errors:
            result["errors"] = self.errors
        
        return result


class ASRError(Exception):
    """ASR服务异常"""
    pass


class ASRNotAvailableError(ASRError):
    """ASR服务不可用"""
    pass


class ASRService:
    _instance: Optional['ASRService'] = None
    _lock = threading.Lock()

    def __new__(cls):
        if cls._instance is None:
            with cls._lock:
                if cls._instance is None:
                    cls._instance = super().__new__(cls)
                    cls._instance._initialized = False
        return cls._instance

    def __init__(self):
        if self._initialized:
            return
        self._initialized = True

        from core.config import config_manager
        self.config = config_manager.asr_config
        
        self.processor: Optional[Any] = None
        self.model: Optional[Any] = None
        self.is_loaded: bool = False
        self.sample_rate: int = 16000
        
        self._fallback_enabled: bool = True
        self._fallback_handler: Optional[Any] = None

    def enable_fallback(self, enabled: bool = True):
        self._fallback_enabled = enabled

    def set_fallback_handler(self, handler: Any):
        self._fallback_handler = handler

    def load_model(self, force_reload: bool = False) -> Tuple[bool, str]:
        if self.is_loaded and not force_reload:
            return True, "ASR模型已加载"

        if not HAS_WHISPER:
            msg = "Whisper模型不可用，ASR功能受限"
            logger.warning(msg)
            return False, msg

        try:
            model_name = self.config.model_name
            device = self.config.model_config.device if hasattr(self.config, 'model_config') else "cpu"

            logger.info(f"正在加载Whisper模型: {model_name}")

            self.processor = WhisperProcessor.from_pretrained(model_name)
            self.model = WhisperForConditionalGeneration.from_pretrained(model_name)
            
            if device == "cuda" and torch.cuda.is_available():
                self.model.to("cuda")
            
            self.model.eval()
            self.is_loaded = True

            msg = f"Whisper模型加载成功: {model_name}"
            logger.info(msg)
            return True, msg

        except Exception as e:
            msg = f"加载Whisper模型失败: {e}"
            logger.error(msg)
            self.is_loaded = False
            return False, msg

    def unload_model(self):
        if not self.is_loaded:
            return

        try:
            if self.model is not None:
                if hasattr(self.model, 'cpu'):
                    self.model.cpu()
                del self.model
                self.model = None

            if self.processor is not None:
                del self.processor
                self.processor = None

            if HAS_WHISPER and torch.cuda.is_available():
                torch.cuda.empty_cache()

            self.is_loaded = False
            logger.info("ASR模型已卸载")

        except Exception as e:
            logger.error(f"卸载ASR模型失败: {e}")

    def transcribe(self, 
                    audio_source: Any,
                    language: Optional[str] = None,
                    extract_features: bool = True,
                    return_segments: bool = False) -> ASRResult:
        import time
        start_time = time.time()

        if not self.is_loaded:
            if self._fallback_enabled and self._fallback_handler:
                logger.warning("ASR模型未加载，使用备用方案")
                return self._fallback_transcribe(audio_source, language, extract_features)
            raise ASRNotAvailableError("ASR模型未加载")

        try:
            audio_data, sample_rate, duration = self._load_audio(audio_source)
            
            if audio_data is None:
                raise ASRError("无法加载音频数据")

            transcription, confidence = self._run_whisper(audio_data, sample_rate, language)
            transcription = self._clean_transcription(transcription)

            features = None
            if extract_features and HAS_LIBROSA:
                try:
                    features = self._extract_voice_features(audio_data, sample_rate)
                except Exception as e:
                    logger.warning(f"语音特征提取失败: {e}")

            processing_time = (time.time() - start_time) * 1000

            result = ASRResult(
                transcription=transcription,
                language=language or "zh",
                confidence=confidence,
                duration_seconds=duration,
                features=features,
                processing_time_ms=processing_time
            )

            logger.info(f"语音识别完成: duration={duration:.2f}s, "
                       f"confidence={confidence:.2f}, "
                       f"text_length={len(transcription)}")

            return result

        except Exception as e:
            logger.error(f"语音识别失败: {e}")
            if self._fallback_enabled and self._fallback_handler:
                return self._fallback_transcribe(audio_source, language, extract_features)
            raise ASRError(f"语音识别失败: {e}")

    def _load_audio(self, audio_source: Any) -> Tuple[Optional[np.ndarray], int, float]:
        if not HAS_LIBROSA:
            return None, 16000, 0.0

        audio_data = None
        sample_rate = self.sample_rate
        duration = 0.0

        if isinstance(audio_source, str):
            if audio_source.startswith(("http://", "https://")):
                audio_data, sample_rate = self._download_audio(audio_source)
            else:
                path = Path(audio_source)
                if path.exists():
                    audio_data, sample_rate = librosa.load(str(path), sr=self.sample_rate)
                    duration = librosa.get_duration(y=audio_data, sr=sample_rate)
                else:
                    raise ASRError(f"音频文件不存在: {audio_source}")

        elif isinstance(audio_source, bytes):
            with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
                f.write(audio_source)
                temp_path = f.name
            
            try:
                audio_data, sample_rate = librosa.load(temp_path, sr=self.sample_rate)
                duration = librosa.get_duration(y=audio_data, sr=sample_rate)
            finally:
                os.unlink(temp_path)

        elif isinstance(audio_source, np.ndarray):
            audio_data = audio_source
            duration = len(audio_data) / sample_rate

        elif hasattr(audio_source, 'read'):
            content = audio_source.read()
            return self._load_audio(content)

        return audio_data, sample_rate, duration

    def _download_audio(self, url: str) -> Tuple[Optional[np.ndarray], int]:
        import urllib.request
        import ssl

        try:
            ssl_context = ssl.create_default_context()
            ssl_context.check_hostname = False
            ssl_context.verify_mode = ssl.CERT_NONE

            with urllib.request.urlopen(url, context=ssl_context, timeout=30) as response:
                audio_bytes = response.read()
            
            return self._load_audio(audio_bytes)[:2]

        except Exception as e:
            logger.error(f"下载音频失败: {e}")
            raise ASRError(f"无法下载音频: {e}")

    def _run_whisper(self, audio_data: np.ndarray, sample_rate: int, 
                      language: Optional[str]) -> Tuple[str, float]:
        if not HAS_WHISPER:
            return "", 0.0

        try:
            if sample_rate != 16000:
                audio_data = librosa.resample(audio_data, orig_sr=sample_rate, target_sr=16000)

            input_features = self.processor(
                audio_data,
                sampling_rate=16000,
                return_tensors="pt"
            ).input_features

            if hasattr(self.model, 'device'):
                input_features = input_features.to(self.model.device)

            with torch.no_grad():
                forced_decoder_ids = None
                if language:
                    lang_code = self._get_language_code(language)
                    if lang_code:
                        forced_decoder_ids = self.processor.get_decoder_prompt_ids(
                            language=lang_code, task="transcribe"
                        )

                predicted_ids = self.model.generate(
                    input_features,
                    forced_decoder_ids=forced_decoder_ids,
                    max_new_tokens=256
                )

            transcription = self.processor.batch_decode(
                predicted_ids,
                skip_special_tokens=True
            )[0]

            confidence = 0.7
            if hasattr(self.model, 'generate') and 'scores' in dir(predicted_ids):
                pass

            return transcription, confidence

        except Exception as e:
            logger.error(f"Whisper推理失败: {e}")
            return "", 0.0

    def _extract_voice_features(self, audio_data: np.ndarray, sample_rate: int) -> VoiceFeatures:
        if not HAS_LIBROSA:
            return VoiceFeatures()

        try:
            duration = len(audio_data) / sample_rate

            pitches, magnitudes = librosa.piptrack(y=audio_data, sr=sample_rate)
            pitches = pitches[magnitudes > np.median(magnitudes)]
            
            if len(pitches) == 0:
                pitches = np.array([0])

            pitch_mean = float(np.mean(pitches))
            pitch_std = float(np.std(pitches))
            pitch_min = float(np.min(pitches)) if len(pitches) > 0 else 0
            pitch_max = float(np.max(pitches)) if len(pitches) > 0 else 0

            rms = librosa.feature.rms(y=audio_data)[0]
            intensity_mean = float(np.mean(rms))
            intensity_std = float(np.std(rms))

            zero_crossings = librosa.zero_crossings(audio_data, pad=False)
            speech_rate = float(np.sum(zero_crossings) / duration) if duration > 0 else 0

            silence_frames = rms < 0.01
            silence_ratio = float(np.sum(silence_frames) / len(rms)) if len(rms) > 0 else 0

            features = VoiceFeatures(
                pitch_mean=pitch_mean,
                pitch_std=pitch_std,
                pitch_min=pitch_min,
                pitch_max=pitch_max,
                intensity_mean=intensity_mean,
                intensity_std=intensity_std,
                speech_rate=speech_rate,
                duration_seconds=duration,
                silence_ratio=silence_ratio
            )

            return features

        except Exception as e:
            logger.error(f"特征提取失败: {e}")
            return VoiceFeatures()

    def _clean_transcription(self, text: str) -> str:
        if not text:
            return ""

        text = re.sub(r'\s+', ' ', text)
        text = re.sub(r'[，。]{2,}', '，', text)
        text = text.strip()
        
        return text

    def _get_language_code(self, language: str) -> Optional[str]:
        lang_map = {
            "zh": "chinese",
            "zh-cn": "chinese",
            "cn": "chinese",
            "en": "english",
            "en-us": "english",
            "jp": "japanese",
            "ja": "japanese",
            "ko": "korean",
        }
        return lang_map.get(language.lower())

    def _fallback_transcribe(self, audio_source: Any, 
                              language: Optional[str],
                              extract_features: bool) -> ASRResult:
        if self._fallback_handler:
            return self._fallback_handler(audio_source)
        
        return ASRResult(
            transcription="",
            language=language or "zh",
            confidence=0.0,
            duration_seconds=0.0,
            processing_time_ms=0.0,
            errors=["ASR服务不可用且无备用方案"]
        )

    def get_status(self) -> Dict[str, Any]:
        return {
            "is_loaded": self.is_loaded,
            "model_name": self.config.model_name,
            "has_whisper": HAS_WHISPER,
            "has_librosa": HAS_LIBROSA,
            "has_numpy": HAS_NUMPY,
            "sample_rate": self.sample_rate,
            "fallback_enabled": self._fallback_enabled,
        }


asr_service = ASRService()

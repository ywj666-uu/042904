import time
import logging
import os
import tempfile
from typing import Optional, Dict, Any, List, Tuple

from config import settings
from services.sentiment_service import sentiment_service
from services.dialect_service import (
    dialect_detector,
    multi_dialect_asr,
    get_dialect_info,
    DIALECT_CONFIGS
)

logger = logging.getLogger(__name__)


class AdvancedVoiceService:
    def __init__(self):
        self.asr_available = False
        self.features_available = False
    
    def _check_dependencies(self):
        try:
            import librosa
            import numpy as np
            self.features_available = True
        except ImportError:
            logger.warning("librosa未安装，无法提取完整语音特征")
            self.features_available = False
        
        try:
            from transformers import pipeline
            self.asr_available = settings.enable_asr
        except ImportError:
            logger.warning("Transformers库未安装，无法使用ASR")
            self.asr_available = False
    
    def extract_acoustic_features(self, audio_path: str) -> Dict[str, Any]:
        """提取声学特征（用于声纹情绪监测）"""
        features = {
            "duration_seconds": 0.0,
            "volume_db": 0.0,
            "avg_pitch_hz": 0.0,
            "pitch_variation": 0.0,
            "speech_rate_zcr": 0.0,
            "jitter": 0.0,
            "shimmer": 0.0,
            "silent_segments": 0,
            "speech_segments": 1,
            "energy_variation": 0.0,
            "pause_ratio": 0.0,
            "pitch_range": 0.0,
        }
        
        if not self.features_available:
            try:
                import librosa
                import numpy as np
                self.features_available = True
            except ImportError:
                logger.warning("librosa未安装，使用简化特征提取")
                return features
        
        try:
            import librosa
            import numpy as np
            
            y, sr = librosa.load(audio_path, sr=None)
            
            if len(y) == 0:
                return features
            
            duration = librosa.get_duration(y=y, sr=sr)
            features["duration_seconds"] = round(duration, 2)
            
            rms = np.sqrt(np.mean(y ** 2))
            db = 20 * np.log10(max(rms, 1e-10))
            features["volume_db"] = round(db, 2)
            
            pitches, magnitudes = librosa.piptrack(y=y, sr=sr)
            pitches = pitches[magnitudes > np.median(magnitudes)]
            if len(pitches) > 0:
                avg_pitch = np.mean(pitches)
                pitch_std = np.std(pitches)
                pitch_min = np.min(pitches)
                pitch_max = np.max(pitches)
                
                features["avg_pitch_hz"] = round(float(avg_pitch), 2)
                features["pitch_variation"] = round(float(pitch_std), 2)
                features["pitch_range"] = round(float(pitch_max - pitch_min), 2)
            
            zero_crossings = librosa.zero_crossings(y, pad=False)
            zcr = np.sum(zero_crossings) / len(y)
            features["speech_rate_zcr"] = round(float(zcr), 4)
            
            energy = np.array([sum(abs(y[i:i+256])) for i in range(0, len(y), 256)])
            if len(energy) > 1:
                features["energy_variation"] = round(float(np.std(energy)), 4)
            
            silence_threshold = 0.01
            is_silence = np.abs(y) < silence_threshold
            changes = np.diff(is_silence.astype(int))
            
            silent_segments = np.sum(changes == 1)
            speech_segments = np.sum(changes == -1)
            
            features["silent_segments"] = int(silent_segments)
            features["speech_segments"] = int(max(speech_segments, 1))
            
            silence_duration = np.sum(is_silence) / sr
            features["pause_ratio"] = round(silence_duration / duration if duration > 0 else 0, 4)
            
            try:
                f0, voiced_flag, voiced_probs = librosa.pyin(
                    y,
                    fmin=librosa.note_to_hz('C2'),
                    fmax=librosa.note_to_hz('C7')
                )
                
                voiced_f0 = f0[voiced_flag]
                if len(voiced_f0) > 1:
                    jitter = np.mean(np.abs(np.diff(voiced_f0))) / np.mean(voiced_f0)
                    features["jitter"] = round(float(jitter), 6)
            except Exception as e:
                logger.debug(f"Jitter计算失败: {e}")
            
        except Exception as e:
            logger.error(f"提取声学特征失败: {e}")
        
        return features
    
    def analyze_acoustic_emotion(self, features: Dict[str, Any]) -> Dict[str, Any]:
        """基于声学特征分析情绪（声纹情绪监测）"""
        result = {
            "primary_emotion": "neutral",
            "depression_score": 0.0,
            "anxiety_score": 0.0,
            "sadness_score": 0.0,
            "anger_score": 0.0,
            "happiness_score": 0.0,
            "neutral_score": 0.5,
            "confidence": 0.5,
            "indicators": []
        }
        
        indicators = []
        
        pitch = features.get("avg_pitch_hz", 0)
        pitch_variation = features.get("pitch_variation", 0)
        volume = features.get("volume_db", 0)
        pause_ratio = features.get("pause_ratio", 0)
        jitter = features.get("jitter", 0)
        energy_variation = features.get("energy_variation", 0)
        
        depression_score = 0.0
        anxiety_score = 0.0
        sadness_score = 0.0
        anger_score = 0.0
        happiness_score = 0.0
        
        if pitch_variation < 20 and pitch_variation > 0:
            depression_score += 0.3
            indicators.append("语调单调，缺乏情感波动")
        
        if pause_ratio > 0.3:
            depression_score += 0.25
            indicators.append("停顿较多，语速缓慢")
        
        if pitch < 120 and pitch > 0:
            depression_score += 0.15
            indicators.append("音调偏低")
        
        if jitter > 0.02:
            anxiety_score += 0.3
            indicators.append("语音颤抖，可能紧张")
        
        if pitch_variation > 60:
            anxiety_score += 0.25
            indicators.append("语调变化剧烈")
        
        if volume > -10:
            anger_score += 0.2
            indicators.append("音量较高")
        
        if energy_variation > 0.5:
            anger_score += 0.15
            indicators.append("能量变化大")
        
        if pitch > 200:
            anxiety_score += 0.2
            indicators.append("音调偏高")
        
        if volume < -40 and volume != 0:
            sadness_score += 0.2
            indicators.append("音量偏低")
        
        if 100 < pitch < 180 and 20 < pitch_variation < 50:
            happiness_score += 0.3
        
        if pause_ratio < 0.15:
            happiness_score += 0.15
        
        total = depression_score + anxiety_score + sadness_score + anger_score + happiness_score
        neutral_score = max(0.5 - total, 0)
        
        max_score = max(depression_score, anxiety_score, sadness_score, anger_score, happiness_score, neutral_score)
        
        if max_score == depression_score and max_score > 0.1:
            primary = "depression"
        elif max_score == anxiety_score and max_score > 0.1:
            primary = "anxiety"
        elif max_score == sadness_score and max_score > 0.1:
            primary = "sadness"
        elif max_score == anger_score and max_score > 0.1:
            primary = "anger"
        elif max_score == happiness_score and max_score > 0.1:
            primary = "happiness"
        else:
            primary = "neutral"
        
        confidence = min(0.5 + total * 0.3, 0.9)
        
        result = {
            "primary_emotion": primary,
            "depression_score": round(depression_score, 4),
            "anxiety_score": round(anxiety_score, 4),
            "sadness_score": round(sadness_score, 4),
            "anger_score": round(anger_score, 4),
            "happiness_score": round(happiness_score, 4),
            "neutral_score": round(neutral_score, 4),
            "confidence": round(confidence, 4),
            "indicators": indicators
        }
        
        return result
    
    def analyze_voice_full(
        self,
        voice_url: Optional[str] = None,
        voice_data: Optional[bytes] = None,
        language: str = "zh",
        user_dialect: Optional[str] = None
    ) -> Dict[str, Any]:
        """完整的语音分析流程（ASR + 方言检测 + 文本情感 + 声学情绪）"""
        start_time = time.time()
        
        result = {
            "transcription": None,
            "detected_dialect": "cmn",
            "detected_dialect_name": "普通话",
            "dialect_confidence": 0.5,
            "dialect_candidates": [],
            "text_sentiment": None,
            "voice_features": None,
            "acoustic_emotion": None,
            "processing_time_ms": 0.0,
            "asr_model_used": None,
            "warning": None
        }
        
        temp_path = None
        
        try:
            if voice_data:
                with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
                    f.write(voice_data)
                    temp_path = f.name
                audio_path = temp_path
            elif voice_url:
                if os.path.exists(voice_url):
                    audio_path = voice_url
                else:
                    import urllib.request
                    import uuid
                    
                    temp_path = os.path.join(tempfile.gettempdir(), f"voice_{uuid.uuid4()}.wav")
                    urllib.request.urlretrieve(voice_url, temp_path)
                    audio_path = temp_path
            else:
                result["warning"] = "无语音数据"
                result["processing_time_ms"] = (time.time() - start_time) * 1000
                return result
            
            self._check_dependencies()
            
            features = self.extract_acoustic_features(audio_path)
            result["voice_features"] = features
            
            acoustic_emotion = self.analyze_acoustic_emotion(features)
            result["acoustic_emotion"] = acoustic_emotion
            
            if self.asr_available or multi_dialect_asr.model_loaded:
                target_dialect = user_dialect or "cmn"
                
                transcription, detected_code, confidence, candidates = multi_dialect_asr.transcribe_with_dialect_detection(
                    audio_path, features
                )
                
                result["transcription"] = transcription
                result["detected_dialect"] = detected_code
                result["dialect_confidence"] = round(confidence, 4)
                result["dialect_candidates"] = candidates
                result["asr_model_used"] = multi_dialect_asr.current_model or settings.asr_model
                
                dialect_info = get_dialect_info(detected_code)
                if dialect_info:
                    result["detected_dialect_name"] = dialect_info["dialect_name"]
                
                if transcription and len(transcription.strip()) > 0:
                    sentiment_result = sentiment_service.analyze(transcription)
                    result["text_sentiment"] = {
                        "emotion_type": sentiment_result.emotion_type,
                        "depression_score": sentiment_result.depression_score,
                        "anxiety_score": sentiment_result.anxiety_score,
                        "loneliness_score": sentiment_result.loneliness_score,
                        "happiness_score": sentiment_result.happiness_score,
                        "confidence": sentiment_result.confidence,
                        "need_alert": sentiment_result.need_alert,
                        "alert_message": sentiment_result.alert_message
                    }
            else:
                result["warning"] = "ASR模型未加载，仅提取声学特征"
            
        except Exception as e:
            logger.error(f"语音分析失败: {e}")
            result["error"] = str(e)
        
        finally:
            if temp_path and os.path.exists(temp_path):
                try:
                    os.unlink(temp_path)
                except:
                    pass
        
        result["processing_time_ms"] = round((time.time() - start_time) * 1000, 2)
        return result


voice_service = AdvancedVoiceService()

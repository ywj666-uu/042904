import time
import logging
from typing import Optional, Dict, Any

from config import settings
from services.sentiment_service import sentiment_service

logger = logging.getLogger(__name__)


class VoiceService:
    def __init__(self):
        self.asr_model_loaded = False
        self.asr_model = None
    
    def _init_asr(self):
        if self.asr_model_loaded:
            return True
        
        if not settings.enable_asr:
            logger.info("ASR功能已禁用")
            return False
        
        try:
            from transformers import pipeline
            logger.info(f"正在加载ASR模型: {settings.asr_model}")
            
            self.asr_model = pipeline(
                "automatic-speech-recognition",
                model=settings.asr_model,
                device=settings.device
            )
            
            self.asr_model_loaded = True
            logger.info("ASR模型加载成功")
            return True
            
        except ImportError as e:
            logger.warning(f"Transformers库未安装，无法使用ASR: {e}")
            return False
        except Exception as e:
            logger.warning(f"无法加载ASR模型: {e}")
            return False
    
    def analyze_voice(self, voice_url: Optional[str] = None, 
                       voice_data: Optional[bytes] = None,
                       language: str = "zh") -> Dict[str, Any]:
        start_time = time.time()
        
        result = {
            "transcription": None,
            "text_sentiment": None,
            "voice_features": None,
            "processing_time_ms": 0
        }
        
        asr_available = self._init_asr()
        
        if asr_available and (voice_url or voice_data):
            try:
                transcription = self._run_asr(voice_url, voice_data, language)
                result["transcription"] = transcription
                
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
                
                result["voice_features"] = self._extract_voice_features(voice_url, voice_data)
                
            except Exception as e:
                logger.error(f"语音分析失败: {e}")
                result["error"] = str(e)
        else:
            logger.info("ASR不可用或无语音数据，返回默认结果")
            result["warning"] = "ASR模型未加载或无语音数据"
        
        result["processing_time_ms"] = (time.time() - start_time) * 1000
        return result
    
    def _run_asr(self, voice_url: Optional[str], 
                  voice_data: Optional[bytes],
                  language: str) -> Optional[str]:
        if self.asr_model is None:
            return None
        
        try:
            if voice_url:
                logger.info(f"从URL进行语音识别: {voice_url}")
                result = self.asr_model(voice_url)
            elif voice_data:
                import tempfile
                import os
                
                with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
                    f.write(voice_data)
                    temp_path = f.name
                
                try:
                    result = self.asr_model(temp_path)
                finally:
                    os.unlink(temp_path)
            else:
                return None
            
            transcription = result.get("text", "")
            logger.info(f"语音识别结果: {transcription[:100]}...")
            return transcription
            
        except Exception as e:
            logger.error(f"ASR处理失败: {e}")
            return None
    
    def _extract_voice_features(self, voice_url: Optional[str], 
                                 voice_data: Optional[bytes]) -> Optional[Dict[str, float]]:
        try:
            import librosa
            import numpy as np
            
            if voice_url:
                y, sr = librosa.load(voice_url, sr=None)
            else:
                return None
            
            duration = librosa.get_duration(y=y, sr=sr)
            
            rms = np.sqrt(np.mean(y ** 2))
            db = 20 * np.log10(max(rms, 1e-10))
            
            pitches, magnitudes = librosa.piptrack(y=y, sr=sr)
            pitches = pitches[magnitudes > np.median(magnitudes)]
            if len(pitches) > 0:
                avg_pitch = np.mean(pitches)
                pitch_std = np.std(pitches)
            else:
                avg_pitch = 0
                pitch_std = 0
            
            zero_crossings = librosa.zero_crossings(y, pad=False)
            zcr = np.sum(zero_crossings) / len(y)
            
            features = {
                "duration_seconds": round(duration, 2),
                "volume_db": round(db, 2),
                "avg_pitch_hz": round(float(avg_pitch), 2),
                "pitch_variation": round(float(pitch_std), 2),
                "speech_rate_zcr": round(float(zcr), 4)
            }
            
            return features
            
        except ImportError:
            logger.warning("librosa未安装，无法提取语音特征")
            return None
        except Exception as e:
            logger.error(f"提取语音特征失败: {e}")
            return None


voice_service = VoiceService()

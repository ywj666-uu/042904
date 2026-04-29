import os
import logging
import time
from typing import Optional, List, Dict, Any, Tuple
from dataclasses import dataclass
from collections import OrderedDict

from config import settings

logger = logging.getLogger(__name__)


@dataclass
class DialectInfo:
    code: str
    name: str
    region: str
    language_code: str
    asr_model: str
    description: str
    sort_order: int


DIALECT_CONFIGS = OrderedDict({
    "cmn": DialectInfo(
        code="cmn",
        name="普通话",
        region="全国",
        language_code="zh",
        asr_model="openai/whisper-small",
        description="标准普通话",
        sort_order=1
    ),
    "yue": DialectInfo(
        code="yue",
        name="粤语",
        region="广东、广西、香港、澳门",
        language_code="zh-yue",
        asr_model="openai/whisper-small",
        description="广东话、广府话",
        sort_order=2
    ),
    "yue-sz": DialectInfo(
        code="yue-sz",
        name="四川话",
        region="四川、重庆、贵州、云南",
        language_code="zh-sz",
        asr_model="openai/whisper-small",
        description="川语、巴蜀方言",
        sort_order=3
    ),
    "hsn": DialectInfo(
        code="hsn",
        name="湘语",
        region="湖南",
        language_code="zh-hsn",
        asr_model="openai/whisper-small",
        description="湖南话",
        sort_order=4
    ),
    "gan": DialectInfo(
        code="gan",
        name="赣语",
        region="江西",
        language_code="zh-gan",
        asr_model="openai/whisper-small",
        description="江西话",
        sort_order=5
    ),
    "hak": DialectInfo(
        code="hak",
        name="客家话",
        region="广东、福建、江西、广西",
        language_code="zh-hak",
        asr_model="openai/whisper-small",
        description="客家方言",
        sort_order=6
    ),
    "nan": DialectInfo(
        code="nan",
        name="闽南语",
        region="福建、台湾、广东潮州",
        language_code="zh-nan",
        asr_model="openai/whisper-small",
        description="福建话、台语、潮汕话",
        sort_order=7
    ),
    "wuu": DialectInfo(
        code="wuu",
        name="吴语",
        region="上海、江苏南部、浙江",
        language_code="zh-wuu",
        asr_model="openai/whisper-small",
        description="上海话、江浙话、江南话",
        sort_order=8
    ),
    "jin": DialectInfo(
        code="jin",
        name="晋语",
        region="山西、内蒙古中西部、陕西北部",
        language_code="zh-jin",
        asr_model="openai/whisper-small",
        description="山西话",
        sort_order=9
    ),
    "cdo": DialectInfo(
        code="cdo",
        name="闽东语",
        region="福建福州、宁德",
        language_code="zh-cdo",
        asr_model="openai/whisper-small",
        description="福州话",
        sort_order=10
    ),
    "mnp": DialectInfo(
        code="mnp",
        name="闽北语",
        region="福建南平、建瓯",
        language_code="zh-mnp",
        asr_model="openai/whisper-small",
        description="建瓯话",
        sort_order=11
    ),
    "cpx": DialectInfo(
        code="cpx",
        name="莆仙语",
        region="福建莆田、仙游",
        language_code="zh-cpx",
        asr_model="openai/whisper-small",
        description="莆田话、兴化话",
        sort_order=12
    ),
    "czh": DialectInfo(
        code="czh",
        name="徽语",
        region="安徽黄山、江西婺源",
        language_code="zh-czh",
        asr_model="openai/whisper-small",
        description="徽州话",
        sort_order=13
    ),
})


DIALECT_PHONETIC_FEATURES = {
    "cmn": {
        "tones": 4,
        "pitch_range": (100, 350),
        "rhythm": "moderate",
        "characteristic_phonemes": ["zh", "ch", "sh", "r"]
    },
    "yue": {
        "tones": 9,
        "pitch_range": (80, 320),
        "rhythm": "fast",
        "characteristic_phonemes": ["gw", "kw", "-p", "-t", "-k", "-m", "-n", "-ng"]
    },
    "yue-sz": {
        "tones": 4,
        "pitch_range": (90, 330),
        "rhythm": "moderate",
        "characteristic_phonemes": ["平翘舌不分", "n/l不分", "h/f不分"]
    },
    "hsn": {
        "tones": 5,
        "pitch_range": (90, 340),
        "rhythm": "moderate",
        "characteristic_phonemes": ["n/l不分", "平翘舌不分"]
    },
    "nan": {
        "tones": 8,
        "pitch_range": (85, 330),
        "rhythm": "moderate",
        "characteristic_phonemes": ["-p", "-t", "-k", "-m", "-n", "-ng"]
    },
    "wuu": {
        "tones": 7,
        "pitch_range": (95, 340),
        "rhythm": "fast",
        "characteristic_phonemes": ["浊音", "入声", "尖团音"]
    },
}


class DialectDetector:
    def __init__(self):
        self.model_loaded = False
        self.classifier = None
        self.scaler = None
    
    def detect_from_features(self, audio_features: Dict[str, Any]) -> Tuple[str, float, List[Dict]]:
        candidates = []
        
        pitch = audio_features.get("avg_pitch_hz", 0)
        pitch_std = audio_features.get("pitch_variation", 0)
        speech_rate = audio_features.get("speech_rate_zcr", 0)
        duration = audio_features.get("duration_seconds", 0)
        
        for code, info in DIALECT_CONFIGS.items():
            features = DIALECT_PHONETIC_FEATURES.get(code, {})
            pitch_range = features.get("pitch_range", (100, 350))
            
            score = 0.5
            
            if pitch_range[0] <= pitch <= pitch_range[1]:
                score += 0.2
            
            if pitch_std > 20 and features.get("tones", 4) >= 6:
                score += 0.15
            
            if speech_rate > 0.15 and features.get("rhythm") == "fast":
                score += 0.15
            
            if code == "cmn":
                score += 0.1
            
            candidates.append({
                "dialect_code": code,
                "dialect_name": info.name,
                "confidence": round(min(score, 0.95), 4)
            })
        
        candidates.sort(key=lambda x: x["confidence"], reverse=True)
        
        return candidates[0]["dialect_code"], candidates[0]["confidence"], candidates[:3]
    
    def detect_from_text(self, text: str) -> Tuple[str, float, List[Dict]]:
        text_lower = text.lower()
        scores = {}
        
        dialect_indicators = {
            "yue": ["嘅", "咁", "嘅", "喺", "嘅", "係", "唔", "嘅", "睇", "食", "瞓", "咩", "嘞", "啦", "啰", "嘅话"],
            "yue-sz": ["啥子", "要得", "巴适", "安逸", "对头", "晓得", "瓜娃子", "啥子", "爪子", "莫得", "没得", "咋个", "咋子"],
            "wuu": ["阿拉", "伊", "侬", "伐", "呃", "呀", "噢", "伐", "嘞", "啦", "勿", "呒没", "蛮好"],
            "hsn": ["要得", "晓得", "莫", "冇", "咋个", "么子", "妹子", "堂客"],
            "nan": ["阮", "汝", "伊", "嘛", "啦", "噢", "袂", "欲", "敢"],
            "gan": ["晓得", "莫", "冇", "几多", "什哩", "个"],
            "hak": ["嘅", "係", "唔", "嘅", "涯", "汝", "佢", "脉介", "酿"],
            "jin": ["甚", "咋", "甚", "个", "哩", "咧", "啦"],
        }
        
        for code, indicators in dialect_indicators.items():
            score = 0.0
            for indicator in indicators:
                count = text_lower.count(indicator)
                if count > 0:
                    score += count * 0.05
            
            scores[code] = min(score, 0.9)
        
        if max(scores.values()) < 0.1:
            scores["cmn"] = 0.6
        
        candidates = []
        for code, score in scores.items():
            info = DIALECT_CONFIGS.get(code)
            if info:
                candidates.append({
                    "dialect_code": code,
                    "dialect_name": info.name,
                    "confidence": round(score, 4)
                })
        
        candidates.sort(key=lambda x: x["confidence"], reverse=True)
        
        return candidates[0]["dialect_code"], candidates[0]["confidence"], candidates[:3]
    
    def detect_combined(self, text: str, audio_features: Dict[str, Any]) -> Tuple[str, float, List[Dict]]:
        text_code, text_conf, text_candidates = self.detect_from_text(text)
        
        audio_code, audio_conf, audio_candidates = self.detect_from_features(audio_features)
        
        combined_scores = {}
        
        for cand in text_candidates:
            combined_scores[cand["dialect_code"]] = cand["confidence"] * 0.6
        
        for cand in audio_candidates:
            code = cand["dialect_code"]
            if code in combined_scores:
                combined_scores[code] += cand["confidence"] * 0.4
            else:
                combined_scores[code] = cand["confidence"] * 0.4
        
        candidates = []
        for code, score in combined_scores.items():
            info = DIALECT_CONFIGS.get(code)
            if info:
                candidates.append({
                    "dialect_code": code,
                    "dialect_name": info.name,
                    "confidence": round(min(score, 0.95), 4)
                })
        
        candidates.sort(key=lambda x: x["confidence"], reverse=True)
        
        if not candidates:
            return "cmn", 0.5, [{
                "dialect_code": "cmn",
                "dialect_name": "普通话",
                "confidence": 0.5
            }]
        
        return candidates[0]["dialect_code"], candidates[0]["confidence"], candidates[:3]


class MultiDialectASR:
    def __init__(self):
        self.model_loaded = False
        self.asr_pipeline = None
        self.current_model = None
    
    def _load_model(self, model_name: str = None):
        if self.model_loaded and self.current_model == model_name:
            return
        
        try:
            from transformers import pipeline
            import torch
            
            model = model_name or settings.asr_model
            
            logger.info(f"加载ASR模型: {model}")
            
            self.asr_pipeline = pipeline(
                "automatic-speech-recognition",
                model=model,
                device=settings.device
            )
            
            self.model_loaded = True
            self.current_model = model
            logger.info("ASR模型加载成功")
            
        except ImportError as e:
            logger.warning(f"Transformers库未安装: {e}")
            self.model_loaded = False
        except Exception as e:
            logger.warning(f"无法加载ASR模型: {e}")
            self.model_loaded = False
    
    def transcribe(self, audio_path: str, dialect_code: str = "cmn") -> str:
        if not self.model_loaded:
            self._load_model()
        
        if not self.model_loaded:
            logger.warning("ASR模型未加载，无法进行语音识别")
            return ""
        
        try:
            info = DIALECT_CONFIGS.get(dialect_code)
            language = info.language_code if info else "zh"
            
            result = self.asr_pipeline(
                audio_path,
                generate_kwargs={"language": language} if language else {}
            )
            
            transcription = result.get("text", "")
            logger.info(f"语音识别结果 ({dialect_code}): {transcription[:100]}...")
            
            return transcription
            
        except Exception as e:
            logger.error(f"语音识别失败: {e}")
            return ""
    
    def transcribe_with_dialect_detection(self, audio_path: str, audio_features: Dict = None) -> Tuple[str, str, float, List]:
        if not self.model_loaded:
            self._load_model()
        
        transcription = self.transcribe(audio_path, "cmn")
        
        detector = DialectDetector()
        features = audio_features or {}
        
        detected_code, confidence, candidates = detector.detect_combined(transcription, features)
        
        if detected_code != "cmn" and confidence > 0.3:
            better_transcription = self.transcribe(audio_path, detected_code)
            
            if len(better_transcription) > len(transcription) * 0.8:
                transcription = better_transcription
        
        return transcription, detected_code, confidence, candidates


dialect_detector = DialectDetector()
multi_dialect_asr = MultiDialectASR()


def get_all_dialects() -> List[Dict]:
    result = []
    for code, info in DIALECT_CONFIGS.items():
        result.append({
            "dialect_code": info.code,
            "dialect_name": info.name,
            "region": info.region,
            "language_code": info.language_code,
            "description": info.description,
            "sort_order": info.sort_order
        })
    return result


def get_dialect_info(code: str) -> Optional[Dict]:
    info = DIALECT_CONFIGS.get(code)
    if info:
        return {
            "dialect_code": info.code,
            "dialect_name": info.name,
            "region": info.region,
            "language_code": info.language_code,
            "description": info.description,
            "sort_order": info.sort_order
        }
    return None

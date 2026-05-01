import time
import re
import math
import hashlib
import logging
from typing import Optional, Dict, List, Tuple
from dataclasses import dataclass
from collections import OrderedDict

from config import settings

logger = logging.getLogger(__name__)


@dataclass
class SentimentResult:
    emotion_type: str
    depression_score: float
    anxiety_score: float
    loneliness_score: float
    happiness_score: float
    confidence: float
    need_alert: bool
    alert_message: Optional[str]
    processing_time_ms: float
    model_used: str


class NegationHandler:
    NEGATION_WORDS = [
        "不", "没", "没有", "无", "非", "别", "莫", "休",
        "不是", "不会", "不想", "不能", "不要", "不用",
        "不用担心", "不用担心", "没什么", "没关系", "无所谓",
        "不开心"
    ]
    
    NEGATION_SCOPE = 3
    
    @classmethod
    def check_negation(cls, text: str, keyword: str) -> Tuple[bool, int]:
        keyword_pos = text.find(keyword)
        if keyword_pos == -1:
            return False, 0
        
        negation_positions = []
        for neg_word in cls.NEGATION_WORDS:
            pos = text.find(neg_word, 0, keyword_pos)
            if pos != -1:
                negation_positions.append((pos, len(neg_word)))
        
        if not negation_positions:
            return False, 0
        
        negation_positions.sort(key=lambda x: x[0], reverse=True)
        for neg_pos, neg_len in negation_positions:
            distance = keyword_pos - (neg_pos + neg_len)
            char_count = len(re.sub(r'\s+', '', text[neg_pos + neg_len:keyword_pos]))
            
            if char_count <= cls.NEGATION_SCOPE * 2:
                return True, distance
        
        return False, 0


class ElderlyKeywordAnalyzer:
    DEPRESSION_KEYWORDS = [
        ("活着没意思", 1.0), ("不想活", 1.0), ("想死", 1.0),
        ("结束自己", 1.0), ("一了百了", 1.0),
        ("没用", 0.8), ("废物", 0.9), ("累赘", 0.85),
        ("没人要", 0.75), ("被抛弃", 0.8),
        ("绝望", 0.9), ("无望", 0.85), ("黑暗", 0.7),
        ("深渊", 0.8), ("痛苦不堪", 0.9),
        ("抑郁", 0.8), ("压抑", 0.7), ("闷闷不乐", 0.75),
        ("开心不起来", 0.7), ("高兴不起来", 0.7),
        ("孤单", 0.6), ("孤独", 0.65), ("没人陪", 0.6),
        ("一个人", 0.5), ("冷清", 0.55)
    ]
    
    ANXIETY_KEYWORDS = [
        ("担心", 0.6), ("害怕", 0.7), ("恐惧", 0.85),
        ("焦虑", 0.8), ("不安", 0.6),
        ("紧张", 0.7), ("心慌", 0.75), ("心跳快", 0.8),
        ("睡不着", 0.7), ("失眠", 0.8),
        ("忧虑", 0.65), ("发愁", 0.6), ("怕出事", 0.75),
        ("担心孩子", 0.7), ("担心家人", 0.7),
        ("烦躁", 0.65), ("易怒", 0.7), ("坐立不安", 0.8),
        ("心神不宁", 0.75)
    ]
    
    LONELINESS_KEYWORDS = [
        ("孤独", 0.7), ("孤单", 0.65), ("寂寞", 0.65),
        ("冷清", 0.6), ("空荡荡", 0.55),
        ("没人说话", 0.7), ("没人陪伴", 0.75),
        ("孤零零", 0.7),
        ("想念", 0.5), ("思念", 0.6), ("想孩子", 0.65),
        ("盼着回来", 0.6),
        ("老伙伴", 0.4), ("老朋友", 0.4), ("想聊天", 0.5)
    ]
    
    HAPPINESS_KEYWORDS = [
        ("开心", 0.7), ("高兴", 0.7), ("快乐", 0.75),
        ("幸福", 0.8), ("满足", 0.65),
        ("孩子们回来了", 0.9), ("孙辈", 0.7), ("孙子", 0.75),
        ("孙女", 0.75), ("外孙", 0.75),
        ("聚会", 0.7), ("热闹", 0.65), ("温馨", 0.75),
        ("暖心", 0.7),
        ("散步", 0.4), ("锻炼", 0.4), ("下棋", 0.45),
        ("打牌", 0.45), ("跳广场舞", 0.5),
        ("好吃", 0.45), ("美味", 0.5), ("满意", 0.55),
        ("感谢", 0.5)
    ]
    
    @classmethod
    def analyze(cls, text: str) -> Dict[str, float]:
        scores = {
            "depression": 0.0,
            "anxiety": 0.0,
            "loneliness": 0.0,
            "happiness": 0.0
        }
        
        text_lower = text.lower()
        
        for keyword, base_score in cls.DEPRESSION_KEYWORDS:
            if keyword in text_lower:
                is_negated, distance = NegationHandler.check_negation(text_lower, keyword)
                if is_negated:
                    scores["happiness"] += base_score * 0.3
                else:
                    scores["depression"] += base_score
        
        for keyword, base_score in cls.ANXIETY_KEYWORDS:
            if keyword in text_lower:
                is_negated, distance = NegationHandler.check_negation(text_lower, keyword)
                if is_negated:
                    scores["happiness"] += base_score * 0.2
                else:
                    scores["anxiety"] += base_score
        
        for keyword, base_score in cls.LONELINESS_KEYWORDS:
            if keyword in text_lower:
                is_negated, distance = NegationHandler.check_negation(text_lower, keyword)
                if is_negated:
                    scores["happiness"] += base_score * 0.3
                else:
                    scores["loneliness"] += base_score
        
        for keyword, base_score in cls.HAPPINESS_KEYWORDS:
            if keyword in text_lower:
                is_negated, distance = NegationHandler.check_negation(text_lower, keyword)
                if is_negated:
                    pass
                else:
                    scores["happiness"] += base_score
        
        for key in scores:
            scores[key] = min(scores[key], 1.0)
        
        return scores


class LRUCache:
    def __init__(self, capacity: int):
        self.cache = OrderedDict()
        self.capacity = capacity
    
    def get(self, key: str):
        if key not in self.cache:
            return None
        self.cache.move_to_end(key)
        return self.cache[key]
    
    def put(self, key: str, value):
        if key in self.cache:
            self.cache.move_to_end(key)
        self.cache[key] = value
        if len(self.cache) > self.capacity:
            self.cache.popitem(last=False)


class SentimentService:
    def __init__(self):
        self.model_loaded = False
        self.model = None
        self.tokenizer = None
        self.cache = LRUCache(settings.cache_max_size)
        self._init_model()
    
    def _init_model(self):
        try:
            logger.info(f"正在加载模型: {settings.sentiment_model_name}")
            
            try:
                from transformers import (
                    AutoTokenizer,
                    AutoModelForSequenceClassification,
                    pipeline
                )
                import torch
                
                self.tokenizer = AutoTokenizer.from_pretrained(
                    settings.sentiment_model_name,
                    local_files_only=False
                )
                
                self.model = AutoModelForSequenceClassification.from_pretrained(
                    settings.sentiment_model_name,
                    local_files_only=False
                )
                
                self.model.to(settings.device)
                self.model.eval()
                
                self.model_loaded = True
                logger.info(f"模型加载成功: {settings.sentiment_model_name}")
                
            except Exception as e:
                logger.warning(f"无法加载Transformers模型: {e}，将使用关键词分析器")
                self.model_loaded = False
                
        except ImportError as e:
            logger.warning(f"Transformers库未安装: {e}，将使用关键词分析器")
            self.model_loaded = False
    
    def analyze(self, text: str) -> SentimentResult:
        start_time = time.time()
        
        text_hash = hashlib.md5(text.encode()).hexdigest()
        if settings.enable_cache:
            cached = self.cache.get(text_hash)
            if cached:
                cached.cache_hit = True
                cached.processing_time_ms = (time.time() - start_time) * 1000
                return cached
        
        if self.model_loaded:
            result = self._analyze_with_transformer(text)
        else:
            result = self._analyze_with_keywords(text)
        
        if settings.enable_cache:
            self.cache.put(text_hash, result)
        
        return result
    
    def _analyze_with_keywords(self, text: str) -> SentimentResult:
        start_time = time.time()
        
        scores = ElderlyKeywordAnalyzer.analyze(text)
        
        depression = scores["depression"]
        anxiety = scores["anxiety"]
        loneliness = scores["loneliness"]
        happiness = scores["happiness"]
        
        total = depression + anxiety + loneliness + happiness
        if total > 0:
            depression = min(depression / total * 1.5, 1.0)
            anxiety = min(anxiety / total * 1.5, 1.0)
            loneliness = min(loneliness / total * 1.5, 1.0)
            happiness = min(happiness / total * 1.5, 1.0)
        
        if happiness > depression and happiness > anxiety and happiness > loneliness:
            emotion_type = "positive"
        elif depression > settings.threshold_depression or \
             anxiety > settings.threshold_anxiety or \
             loneliness > settings.threshold_loneliness:
            emotion_type = "negative"
        else:
            emotion_type = "neutral"
        
        need_alert, alert_message = self._check_alert(depression, anxiety, loneliness)
        
        confidence = 0.7 + (total * 0.15) if total > 0 else 0.5
        confidence = min(confidence, 0.95)
        
        processing_time = (time.time() - start_time) * 1000
        
        return SentimentResult(
            emotion_type=emotion_type,
            depression_score=round(depression, 4),
            anxiety_score=round(anxiety, 4),
            loneliness_score=round(loneliness, 4),
            happiness_score=round(happiness, 4),
            confidence=round(confidence, 4),
            need_alert=need_alert,
            alert_message=alert_message,
            processing_time_ms=processing_time,
            model_used="elderly-keyword-analyzer"
        )
    
    def _analyze_with_transformer(self, text: str) -> SentimentResult:
        start_time = time.time()
        
        try:
            from transformers import pipeline
            import torch
            
            inputs = self.tokenizer(
                text,
                truncation=True,
                max_length=settings.max_length,
                return_tensors="pt"
            )
            inputs = {k: v.to(settings.device) for k, v in inputs.items()}
            
            with torch.no_grad():
                outputs = self.model(**inputs)
                logits = outputs.logits
                probabilities = torch.softmax(logits, dim=-1)
                
                probs = probabilities[0].cpu().numpy()
                
                base_scores = ElderlyKeywordAnalyzer.analyze(text)
                
                if len(probs) >= 3:
                    transformer_positive = float(probs[2]) if len(probs) > 2 else float(probs[0])
                    transformer_negative = float(probs[0]) if len(probs) > 2 else float(probs[0])
                    transformer_neutral = float(probs[1]) if len(probs) > 2 else 0.0
                else:
                    transformer_positive = float(probs[1]) if len(probs) > 1 else 0.5
                    transformer_negative = float(probs[0])
                    transformer_neutral = 0.0
                
                transformer_score = transformer_negative - transformer_positive
                
                depression = base_scores["depression"] * 0.7 + max(transformer_score, 0) * 0.3
                anxiety = base_scores["anxiety"] * 0.7 + max(transformer_score * 0.8, 0) * 0.3
                loneliness = base_scores["loneliness"]
                happiness = base_scores["happiness"] * 0.7 + transformer_positive * 0.3
                
                depression = min(depression, 1.0)
                anxiety = min(anxiety, 1.0)
                loneliness = min(loneliness, 1.0)
                happiness = min(happiness, 1.0)
                
                if happiness > depression and happiness > anxiety and happiness > loneliness:
                    emotion_type = "positive"
                elif depression > settings.threshold_depression or \
                     anxiety > settings.threshold_anxiety or \
                     loneliness > settings.threshold_loneliness:
                    emotion_type = "negative"
                else:
                    emotion_type = "neutral"
                
                need_alert, alert_message = self._check_alert(depression, anxiety, loneliness)
                
                confidence = float(max(probs))
                
                processing_time = (time.time() - start_time) * 1000
                
                return SentimentResult(
                    emotion_type=emotion_type,
                    depression_score=round(depression, 4),
                    anxiety_score=round(anxiety, 4),
                    loneliness_score=round(loneliness, 4),
                    happiness_score=round(happiness, 4),
                    confidence=round(confidence, 4),
                    need_alert=need_alert,
                    alert_message=alert_message,
                    processing_time_ms=processing_time,
                    model_used=settings.sentiment_model_name
                )
                
        except Exception as e:
            logger.error(f"Transformer分析失败，回退到关键词分析: {e}")
            return self._analyze_with_keywords(text)
    
    def _check_alert(self, depression: float, anxiety: float, loneliness: float) -> Tuple[bool, Optional[str]]:
        need_alert = False
        alert_parts = []
        
        if depression > settings.threshold_depression:
            need_alert = True
            alert_parts.append(f"抑郁倾向(得分{depression:.2f})")
        
        if anxiety > settings.threshold_anxiety:
            need_alert = True
            alert_parts.append(f"焦虑倾向(得分{anxiety:.2f})")
        
        if loneliness > settings.threshold_loneliness:
            need_alert = True
            alert_parts.append(f"孤独倾向(得分{loneliness:.2f})")
        
        if need_alert:
            message = "检测到潜在心理问题风险：" + "、".join(alert_parts)
            return True, message
        
        return False, None
    
    def batch_analyze(self, texts: List[str]) -> List[SentimentResult]:
        return [self.analyze(text) for text in texts]


sentiment_service = SentimentService()

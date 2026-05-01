"""
老照片视觉分析服务 - 五感沉浸式回忆疗法
实现：基于规则的视觉特征模拟
功能：
- EXIF信息读取（获取拍摄年份）
- RGB均值分析（亮度与色温判断）
- 季节与氛围逻辑判断算法
- 视觉特征与知识库加权匹配
"""
import io
import logging
import re
from typing import Optional, Dict, Any, List, Tuple
from dataclasses import dataclass, field
from enum import Enum
from datetime import datetime

logger = logging.getLogger(__name__)

try:
    from PIL import Image
    from PIL.ExifTags import TAGS
    HAS_PIL = True
except ImportError:
    HAS_PIL = False
    logger.warning("PIL库未安装，图像分析功能受限")


class SceneCategory(Enum):
    INDUSTRY = "industrial"
    RESIDENTIAL = "residential"
    MARKET = "market"
    SCHOOL = "school"
    PARK = "park"
    STREET = "street"
    FAMILY = "family"
    WORKPLACE = "workplace"
    UNKNOWN = "unknown"


class Season(Enum):
    SPRING = "spring"
    SUMMER = "summer"
    AUTUMN = "autumn"
    WINTER = "winter"
    UNKNOWN = "unknown"


class ClothingEra(Enum):
    ERA_1950S = "1950s"
    ERA_1960S = "1960s"
    ERA_1970S = "1970s"
    ERA_1980S = "1980s"
    ERA_1990S = "1990s"
    ERA_2000S = "2000s"
    UNKNOWN = "unknown"


@dataclass
class EraTexture:
    contrast: float = 0.0
    color_variance: float = 0.0
    brightness_std: float = 0.0
    texture_label: str = "neutral"


@dataclass
class VisualEmotionMapping:
    emotion_tags: List[str] = field(default_factory=list)
    era_bias: Dict[str, float] = field(default_factory=dict)
    landmark_category_bias: Dict[str, float] = field(default_factory=dict)
    scent_bias: Dict[str, float] = field(default_factory=dict)
    mapping_reason: str = ""
    confidence: float = 0.0


@dataclass
class SynesthesiaMapping:
    cold_strength: float = 0.0
    warm_strength: float = 0.0
    green_strength: float = 0.0
    cold_scent_boost: Dict[str, float] = field(default_factory=dict)
    warm_scent_boost: Dict[str, float] = field(default_factory=dict)
    natural_scent_boost: Dict[str, float] = field(default_factory=dict)
    reasoning: List[str] = field(default_factory=list)


@dataclass
class VisualFeatures:
    has_exif: bool = False
    exif_year: Optional[int] = None
    exif_date: Optional[str] = None
    
    avg_r: float = 0.0
    avg_g: float = 0.0
    avg_b: float = 0.0
    
    brightness: float = 0.0
    color_temperature: float = 0.0
    saturation: float = 0.0
    contrast: float = 0.0
    
    is_monochrome: bool = False
    is_sepia: bool = False
    
    era_texture: EraTexture = field(default_factory=EraTexture)
    emotion_mapping: VisualEmotionMapping = field(default_factory=VisualEmotionMapping)
    synesthesia: SynesthesiaMapping = field(default_factory=SynesthesiaMapping)
    
    inferred_season: str = "unknown"
    inferred_era: str = "unknown"
    inferred_scene: str = "unknown"
    
    feature_scores: Dict[str, float] = field(default_factory=dict)


@dataclass
class WeightedMatch:
    landmark: Optional[Dict[str, Any]] = None
    scent: Optional[Dict[str, Any]] = None
    music: Optional[Dict[str, Any]] = None
    score: float = 0.0
    match_reasons: List[str] = field(default_factory=list)


@dataclass
class ChangchunLandmark:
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
    
    visual_hints: Dict[str, Any] = field(default_factory=dict)
    emotion_tags: List[str] = field(default_factory=list)
    texture_preferences: List[str] = field(default_factory=list)


CHANGCHUN_LANDMARKS: List[ChangchunLandmark] = [
    ChangchunLandmark(
        name="第一汽车制造厂",
        name_en="First Automobile Works",
        category="industrial",
        era_start=1953,
        era_end=2026,
        keywords=["一汽", "汽车厂", "解放卡车", "红旗轿车", "创业大街", "东风大街", "汽车城", "一号门"],
        region="长春",
        description="中国汽车工业的摇篮，长春最具标志性的工业地标",
        scents=["柴油味", "钢铁味", "机油味", "车间热气", "食堂饭菜香"],
        associated_sounds=["汽车喇叭", "机器轰鸣声", "工厂大喇叭广播", "工人们的欢声笑语"],
        visual_hints={
            "dominant_colors": ["灰色", "金属色", "深蓝色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.2,
        },
        emotion_tags=["坚毅", "奋斗", "工业", "创业", "自豪"],
        texture_preferences=["high_contrast", "low_saturation", "monochrome"],
    ),
    ChangchunLandmark(
        name="长春电影制片厂",
        name_en="Changchun Film Studio",
        category="culture",
        era_start=1945,
        era_end=2026,
        keywords=["长影", "电影制片厂", "红旗街", "长影世纪城", "老电影", "胶片"],
        region="长春",
        description="新中国电影的摇篮，无数经典电影在这里诞生",
        scents=["胶片味", "电影院爆米花", "电影胶片味道", "旧纸张味"],
        associated_sounds=["电影放映机声音", "观众掌声", "经典电影配乐", "导演喊'开始'"],
        visual_hints={
            "dominant_colors": ["黑色", "银色", "暖黄色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.1,
        },
        emotion_tags=["怀旧", "艺术", "浪漫", "梦想", "文艺"],
        texture_preferences=["sepia", "warm_tone", "medium_contrast"],
    ),
    ChangchunLandmark(
        name="红旗街",
        name_en="Hongqi Street",
        category="commercial",
        era_start=1950,
        era_end=2026,
        keywords=["红旗街", "商圈", "商店", "百货大楼", "亚细亚", "欧亚"],
        region="长春",
        description="长春最繁华的商业街之一，承载着几代长春人的购物记忆",
        scents=["新衣服味", "糖果味", "小吃摊香味", "电影院爆米花味"],
        associated_sounds=["叫卖声", "自行车铃声", "商店广播声", "讨价还价声"],
        visual_hints={
            "dominant_colors": ["多彩", "亮色调", "红色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.0,
        },
        emotion_tags=["温馨", "怀旧", "热闹", "生活", "甜蜜"],
        texture_preferences=["warm_tone", "low_contrast", "colorful"],
    ),
    ChangchunLandmark(
        name="重庆路",
        name_en="Chongqing Road",
        category="commercial",
        era_start=1950,
        era_end=2026,
        keywords=["重庆路", "步行街", "商店", "饭店", "老字号"],
        region="长春",
        description="长春另一条著名商业街，长春的'金街'",
        scents=["饭店油烟味", "烤串香味", "新衣服味", "糖果味"],
        associated_sounds=["叫卖声", "饭店招呼声", "自行车铃声"],
        visual_hints={
            "dominant_colors": ["暖色调", "红色", "金色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.0,
        },
        emotion_tags=["温馨", "热闹", "美食", "生活", "甜蜜"],
        texture_preferences=["warm_tone", "colorful", "medium_contrast"],
    ),
    ChangchunLandmark(
        name="伪满皇宫",
        name_en="Manchukuo Imperial Palace",
        category="historical",
        era_start=1932,
        era_end=2026,
        keywords=["伪满皇宫", "皇宫", "历史建筑", "溥仪", "光复路"],
        region="长春",
        description="伪满洲国皇帝溥仪的宫殿，重要历史建筑",
        scents=["古旧木质味", "蜡味", "旧纸张味", "历史气息"],
        associated_sounds=["导游讲解声", "游客脚步声"],
        visual_hints={
            "dominant_colors": ["暗红色", "金色", "深棕色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.0,
        },
        emotion_tags=["历史", "庄重", "怀旧", "文化", "沉淀"],
        texture_preferences=["high_contrast", "warm_tone", "sepia"],
    ),
    ChangchunLandmark(
        name="南湖公园",
        name_en="Nanhu Park",
        category="park",
        era_start=1933,
        era_end=2026,
        keywords=["南湖", "公园", "划船", "荷花", "滑冰"],
        region="长春",
        description="长春最大的市内公园，几代长春人休闲娱乐的好去处",
        scents=["花草香", "湖水味", "荷花香", "泥土味"],
        associated_sounds=["鸟鸣", "划船声", "孩子们的笑声"],
        visual_hints={
            "dominant_colors": ["绿色", "蓝色", "粉色"],
            "typical_seasons": ["spring", "summer", "autumn"],
            "era_weight": 1.0,
        },
        emotion_tags=["自然", "轻松", "浪漫", "家庭", "活力"],
        texture_preferences=["colorful", "high_saturation", "natural"],
    ),
    ChangchunLandmark(
        name="胜利公园",
        name_en="Shengli Park",
        category="park",
        era_start=1915,
        era_end=2026,
        keywords=["胜利公园", "公园", "动物园", "游乐设施"],
        region="长春",
        description="长春历史最悠久的公园之一",
        scents=["动物味", "花草香", "泥土味"],
        associated_sounds=["动物叫声", "孩子们的笑声", "游乐设施声"],
        visual_hints={
            "dominant_colors": ["绿色", "棕色", "多彩"],
            "typical_seasons": ["spring", "summer", "autumn"],
            "era_weight": 0.9,
        },
        emotion_tags=["童年", "欢乐", "自然", "家庭", "轻松"],
        texture_preferences=["colorful", "high_saturation", "medium_contrast"],
    ),
    ChangchunLandmark(
        name="吉林大学",
        name_en="Jilin University",
        category="education",
        era_start=1946,
        era_end=2026,
        keywords=["吉大", "吉林大学", "大学", "校园", "教学楼"],
        region="长春",
        description="中国著名高等学府",
        scents=["书本味", "粉笔灰味", "食堂饭菜香"],
        associated_sounds=["上课铃声", "读书声", "学生们的欢声笑语"],
        visual_hints={
            "dominant_colors": ["灰色", "白色", "绿色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.0,
        },
        emotion_tags=["知识", "青春", "奋斗", "理想", "成长"],
        texture_preferences=["medium_contrast", "natural", "academic"],
    ),
    ChangchunLandmark(
        name="东北师范大学",
        name_en="Northeast Normal University",
        category="education",
        era_start=1946,
        era_end=2026,
        keywords=["东师", "东北师大", "师范大学", "校园"],
        region="长春",
        description="著名师范类大学",
        scents=["书本味", "粉笔灰味", "食堂饭菜香"],
        associated_sounds=["上课铃声", "读书声"],
        visual_hints={
            "dominant_colors": ["灰色", "白色", "绿色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.0,
        },
        emotion_tags=["知识", "青春", "教育", "理想", "成长"],
        texture_preferences=["medium_contrast", "natural", "academic"],
    ),
    ChangchunLandmark(
        name="长春火车站",
        name_en="Changchun Railway Station",
        category="transportation",
        era_start=1907,
        era_end=2026,
        keywords=["火车站", "长春站", "火车", "铁轨", "候车室"],
        region="长春",
        description="长春重要的交通枢纽",
        scents=["柴油味", "煤烟味", "泡面味", "盒饭味"],
        associated_sounds=["火车鸣笛声", "广播声", "脚步声", "检票声"],
        visual_hints={
            "dominant_colors": ["灰色", "黑色", "红色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.1,
        },
        emotion_tags=["离别", "重逢", "旅行", "乡愁", "时代"],
        texture_preferences=["high_contrast", "low_saturation", "monochrome"],
    ),
    ChangchunLandmark(
        name="铁西区",
        name_en="Tiexi District",
        category="industrial",
        era_start=1930,
        era_end=2026,
        keywords=["铁西", "铁西区", "工厂区", "工人村"],
        region="长春",
        description="传统工业区，工人聚集地",
        scents=["钢铁味", "机油味", "食堂大锅饭味", "煤烟味"],
        associated_sounds=["机器轰鸣声", "工厂广播声", "工人们的笑声"],
        visual_hints={
            "dominant_colors": ["灰色", "黑色", "深蓝色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.0,
        },
        emotion_tags=["坚毅", "奋斗", "工业", "工人", "时代"],
        texture_preferences=["high_contrast", "low_saturation", "monochrome"],
    ),
    ChangchunLandmark(
        name="汽车城百货大楼",
        name_en="Auto City Department Store",
        category="commercial",
        era_start=1980,
        era_end=2000,
        keywords=["汽车城百货", "百货大楼", "商场", "柜台"],
        region="长春",
        description="一汽厂区附近的著名百货商店",
        scents=["新衣服味", "香皂味", "糖果味", "雪花膏味"],
        associated_sounds=["售货员吆喝声", "算盘声", "顾客讨价还价声"],
        visual_hints={
            "dominant_colors": ["多彩", "亮色调", "红色"],
            "typical_seasons": ["spring", "summer", "autumn", "winter"],
            "era_weight": 1.2,
        },
        emotion_tags=["温馨", "怀旧", "80年代", "生活", "甜蜜"],
        texture_preferences=["warm_tone", "colorful", "low_contrast"],
    ),
]

VISUAL_EMOTION_RULES: List[Dict[str, Any]] = [
    {
        "name": "高对比度低饱和度 → 坚毅奋斗",
        "conditions": {
            "contrast_high": 0.6,
            "saturation_low": 0.15,
        },
        "emotions": ["坚毅", "奋斗", "勇敢", "工业", "创业"],
        "era_bias": {"1950s": 1.6, "1960s": 1.5, "1970s": 1.3},
        "landmark_category_bias": {"industrial": 1.6, "historical": 1.3, "transportation": 1.4},
        "scent_bias": {"钢铁味": 1.4, "机油味": 1.4, "柴油味": 1.4, "煤烟味": 1.3, "大锅饭菜香": 1.2},
        "confidence": 0.85,
        "reason": "视觉-情感映射: 高对比度、低饱和度 → 坚毅、奋斗 (工业时代特征)",
    },
    {
        "name": "暖色调低对比度 → 温馨怀旧",
        "conditions": {
            "color_temperature_low": 3500,
            "color_temperature_high": 5000,
            "contrast_low": 0.2,
            "contrast_high": 0.5,
            "r_ratio_high": 1.05,
        },
        "emotions": ["温馨", "怀旧", "家庭", "生活", "甜蜜"],
        "era_bias": {"1980s": 1.6, "1970s": 1.4, "1990s": 1.3},
        "landmark_category_bias": {"commercial": 1.5, "culture": 1.4, "park": 1.3, "family": 1.6},
        "scent_bias": {"新衣服味": 1.4, "糖果味": 1.3, "雪花膏味": 1.3, "烤串味": 1.2, "电影胶片味": 1.3},
        "confidence": 0.80,
        "reason": "视觉-情感映射: 暖色调、低对比度 → 温馨、怀旧 (家庭生活特征)",
    },
    {
        "name": "黑白照片 → 坚毅怀旧",
        "conditions": {
            "is_monochrome": True,
        },
        "emotions": ["坚毅", "怀旧", "历史", "时代", "庄重"],
        "era_bias": {"1950s": 1.5, "1960s": 1.4, "1970s": 1.3},
        "landmark_category_bias": {"industrial": 1.5, "historical": 1.5, "transportation": 1.4},
        "scent_bias": {"钢铁味": 1.3, "机油味": 1.3, "煤烟味": 1.4, "窝窝头味": 1.2, "酸菜白肉味": 1.2},
        "confidence": 0.75,
        "reason": "视觉-情感映射: 黑白照片 → 坚毅、怀旧 (历史时代特征)",
    },
    {
        "name": "棕褐色照片 → 温馨怀旧",
        "conditions": {
            "is_sepia": True,
        },
        "emotions": ["温馨", "怀旧", "家庭", "老照片", "回忆"],
        "era_bias": {"1960s": 1.4, "1970s": 1.5, "1980s": 1.4},
        "landmark_category_bias": {"commercial": 1.4, "culture": 1.5, "park": 1.3, "education": 1.3},
        "scent_bias": {"旧纸张味": 1.4, "胶片味": 1.3, "雪花膏味": 1.2, "糖果味": 1.2},
        "confidence": 0.70,
        "reason": "视觉-情感映射: 棕褐色老照片 → 温馨、怀旧 (家庭回忆特征)",
    },
    {
        "name": "高饱和度多彩 → 活力甜蜜",
        "conditions": {
            "saturation_high": 0.3,
            "brightness_high": 0.4,
        },
        "emotions": ["活力", "甜蜜", "快乐", "青春", "多彩"],
        "era_bias": {"1980s": 1.3, "1990s": 1.5, "2000s": 1.6},
        "landmark_category_bias": {"park": 1.5, "commercial": 1.4, "education": 1.3, "culture": 1.3},
        "scent_bias": {"奶油雪糕味": 1.4, "果味汽水味": 1.3, "羊肉串味": 1.3, "火锅味": 1.2, "奶茶味": 1.2},
        "confidence": 0.75,
        "reason": "视觉-情感映射: 高饱和度、多彩 → 活力、甜蜜 (青春时代特征)",
    },
]

SYNESTHESIA_RULES: Dict[str, Any] = {
    "cold_tone": {
        "name": "冷色调 → 寒冷气味增强",
        "conditions": {
            "b_ratio_high": 1.08,
            "color_temperature_low": 4500,
        },
        "cold_scents": ["煤烟味", "冻梨味", "腌菜味", "蜂窝煤味", "柴油味", "钢铁味"],
        "boost_base": 1.3,
        "reason_template": "感官通感: 冷色调(蓝色分量高/色温低) → 提升寒冷相关气味权重: {scent}",
    },
    "warm_tone": {
        "name": "暖色调 → 温馨气味增强",
        "conditions": {
            "r_ratio_high": 1.08,
            "color_temperature_low": 4000,
            "color_temperature_high": 5500,
        },
        "warm_scents": ["烤串味", "火锅味", "糖果味", "奶油雪糕味", "新衣服味", "爆米花味"],
        "boost_base": 1.25,
        "reason_template": "感官通感: 暖色调(红色分量高) → 提升温馨相关气味权重: {scent}",
    },
    "green_tone": {
        "name": "高绿色分量 → 自然气味增强",
        "conditions": {
            "g_ratio_high": 1.08,
            "brightness_medium_low": 0.3,
            "brightness_medium_high": 0.7,
        },
        "natural_scents": ["青草香", "泥土味", "荷花香", "花草香", "树叶味"],
        "boost_base": 1.35,
        "reason_template": "感官通感: 高绿色分量 → 提升自然相关气味权重: {scent}",
    },
}

CHANGCHUN_SCENT_KNOWLEDGE: Dict[str, Dict[str, Any]] = {
    "1950s": {
        "description": "建国初期，工业建设热火朝天",
        "visual_match": {
            "brightness_range": (0.3, 0.6),
            "temp_range": (4000, 6000),
            "monochrome_weight": 1.5,
            "sepia_weight": 1.3,
        },
        "scents": [
            {"name": "钢铁机油味", "description": "一汽车间里的机油、钢铁、柴油混合气味", "intensity": 0.8, "region": "长春"},
            {"name": "大锅饭菜香", "description": "工厂食堂的大锅饭、炖菜、贴饼子", "intensity": 0.9, "region": "东北"},
            {"name": "煤烟味", "description": "平房取暖用煤燃烧的煤烟味", "intensity": 0.7, "region": "东北"},
        ],
        "food_scents": [
            {"name": "窝窝头", "description": "玉米面窝窝头的粗香味", "intensity": 0.6},
            {"name": "贴饼子", "description": "铁锅贴饼子的焦香味", "intensity": 0.7},
            {"name": "酸菜白肉", "description": "东北杀猪菜的酸香味", "intensity": 0.8},
        ]
    },
    "1960s": {
        "description": "计划经济时期，简朴而温暖",
        "visual_match": {
            "brightness_range": (0.3, 0.55),
            "temp_range": (3500, 5500),
            "monochrome_weight": 1.4,
            "sepia_weight": 1.2,
        },
        "scents": [
            {"name": "蜂窝煤味", "description": "冬天取暖的蜂窝煤燃烧味", "intensity": 0.8, "region": "东北"},
            {"name": "酸菜缸味", "description": "秋末腌酸菜的酸香味", "intensity": 0.7, "region": "东北"},
            {"name": "皂角味", "description": "洗衣服用的肥皂、皂角味", "intensity": 0.5},
        ],
        "food_scents": [
            {"name": "窝窝头", "description": "粗粮主食的香味", "intensity": 0.6},
            {"name": "炖菜味", "description": "东北乱炖的香味", "intensity": 0.7},
            {"name": "冻梨", "description": "冬天的冻梨味", "intensity": 0.5},
        ]
    },
    "1970s": {
        "description": "改革开放前夕，工业蓬勃发展",
        "visual_match": {
            "brightness_range": (0.35, 0.6),
            "temp_range": (3800, 5800),
            "monochrome_weight": 1.3,
            "sepia_weight": 1.1,
        },
        "scents": [
            {"name": "柴油味", "description": "解放卡车的柴油味", "intensity": 0.8, "region": "长春"},
            {"name": "机油味", "description": "车间里的机油味", "intensity": 0.7, "region": "长春"},
            {"name": "雪花膏味", "description": "化妆品的雪花膏香味", "intensity": 0.6},
        ],
        "food_scents": [
            {"name": "大白兔奶糖", "description": "奶糖的奶香味", "intensity": 0.9},
            {"name": "冰棍", "description": "老冰棍的清凉味", "intensity": 0.6},
            {"name": "杀猪菜", "description": "杀猪菜的香味", "intensity": 0.8},
        ]
    },
    "1980s": {
        "description": "改革开放初期，生活逐渐丰富",
        "visual_match": {
            "brightness_range": (0.4, 0.7),
            "temp_range": (4200, 6000),
            "monochrome_weight": 1.1,
            "sepia_weight": 1.0,
            "color_weight": 1.2,
        },
        "scents": [
            {"name": "新衣服味", "description": "的确良、化纤布料的味道", "intensity": 0.7},
            {"name": "烤串味", "description": "街边烤串的香味", "intensity": 0.8, "region": "长春"},
            {"name": "电影胶片味", "description": "长影老电影的胶片味", "intensity": 0.6, "region": "长春"},
        ],
        "food_scents": [
            {"name": "奶油雪糕", "description": "奶油雪糕的奶香味", "intensity": 0.8},
            {"name": "果味汽水", "description": "橘子汽水的酸甜味", "intensity": 0.7},
            {"name": "麻辣烫", "description": "长春麻辣烫的香味", "intensity": 0.8},
        ]
    },
    "1990s": {
        "description": "市场经济时期，生活日益丰富",
        "visual_match": {
            "brightness_range": (0.45, 0.75),
            "temp_range": (4500, 6500),
            "monochrome_weight": 0.8,
            "sepia_weight": 0.9,
            "color_weight": 1.5,
        },
        "scents": [
            {"name": "炸鸡味", "description": "KFC等洋快餐的香味", "intensity": 0.7},
            {"name": "网吧味", "description": "网吧里的烟味、泡面味", "intensity": 0.6},
            {"name": "新家电味", "description": "新彩电、新冰箱的塑料味", "intensity": 0.5},
        ],
        "food_scents": [
            {"name": "羊肉串", "description": "街边烤羊肉串的香味", "intensity": 0.9},
            {"name": "方便面", "description": "方便面的香味", "intensity": 0.7},
            {"name": "火锅", "description": "火锅的香味", "intensity": 0.8},
        ]
    },
    "2000s": {
        "description": "新世纪，数字化时代来临",
        "visual_match": {
            "brightness_range": (0.5, 0.8),
            "temp_range": (5000, 7000),
            "monochrome_weight": 0.5,
            "sepia_weight": 0.6,
            "color_weight": 1.8,
        },
        "scents": [
            {"name": "电子产品味", "description": "新手机、新电脑的塑料味", "intensity": 0.6},
            {"name": "快递纸箱味", "description": "网购快递的纸箱味", "intensity": 0.5},
            {"name": "外卖味", "description": "外卖餐盒的香味", "intensity": 0.7},
        ],
        "food_scents": [
            {"name": "奶茶味", "description": "珍珠奶茶的香味", "intensity": 0.8},
            {"name": "咖啡味", "description": "咖啡店的咖啡香", "intensity": 0.7},
            {"name": "烧烤味", "description": "烧烤摊的香味", "intensity": 0.8},
        ]
    },
}

SEASON_VISUAL_RULES: Dict[str, Dict[str, Any]] = {
    "winter": {
        "description": "灰暗的冬天",
        "visual_indicators": {
            "brightness_low": 0.25,
            "brightness_high": 0.45,
            "temp_low": 3500,
            "temp_high": 4800,
            "blue_ratio_high": 1.2,
        },
        "scents": [
            {"name": "煤烟味", "description": "冬天取暖的煤烟味", "intensity": 0.7, "region": "东北", "visual_match_weight": 1.5},
            {"name": "冻梨味", "description": "冬天冻梨的酸甜味", "intensity": 0.6, "region": "东北", "visual_match_weight": 1.3},
            {"name": "火锅味", "description": "冬天吃火锅的香味", "intensity": 0.8, "visual_match_weight": 1.2},
            {"name": "腌菜味", "description": "冬天腌酸菜的酸香味", "intensity": 0.7, "region": "东北", "visual_match_weight": 1.4},
        ],
    },
    "spring": {
        "description": "明亮的春天",
        "visual_indicators": {
            "brightness_low": 0.4,
            "brightness_high": 0.6,
            "temp_low": 4500,
            "temp_high": 5800,
            "green_ratio_high": 1.1,
        },
        "scents": [
            {"name": "青草香", "description": "春天青草发芽的清香味", "intensity": 0.6, "visual_match_weight": 1.5},
            {"name": "桃花香", "description": "桃花盛开的花香", "intensity": 0.7, "visual_match_weight": 1.4},
            {"name": "泥土味", "description": "春雨后的泥土清新味", "intensity": 0.5, "visual_match_weight": 1.3},
        ],
    },
    "summer": {
        "description": "明亮的夏天",
        "visual_indicators": {
            "brightness_low": 0.55,
            "brightness_high": 0.85,
            "temp_low": 5000,
            "temp_high": 6500,
            "blue_ratio_high": 1.15,
            "green_ratio_high": 1.05,
        },
        "scents": [
            {"name": "西瓜味", "description": "夏天西瓜的清香味", "intensity": 0.8, "visual_match_weight": 1.5},
            {"name": "花露水味", "description": "驱蚊花露水的香味", "intensity": 0.7, "visual_match_weight": 1.4},
            {"name": "冰棍味", "description": "老冰棍的清凉味", "intensity": 0.6, "visual_match_weight": 1.3},
        ],
    },
    "autumn": {
        "description": "温暖的秋天",
        "visual_indicators": {
            "brightness_low": 0.4,
            "brightness_high": 0.65,
            "temp_low": 4000,
            "temp_high": 5200,
            "red_ratio_high": 1.1,
            "yellow_ratio_high": 1.15,
        },
        "scents": [
            {"name": "桂花香", "description": "秋天桂花的香味", "intensity": 0.7, "visual_match_weight": 1.5},
            {"name": "落叶味", "description": "落叶的枯香味", "intensity": 0.5, "visual_match_weight": 1.3},
            {"name": "月饼味", "description": "中秋月饼的香味", "intensity": 0.8, "visual_match_weight": 1.4},
        ],
    },
}

NOSTALGIA_MUSIC_KNOWLEDGE: Dict[str, Dict[str, Any]] = {
    "1950s": {
        "description": "建国初期，红色歌曲为主",
        "visual_match_weight": 1.0,
        "songs": [
            {"name": "歌唱祖国", "artist": "王莘", "year": 1950, "mood": "激昂", "description": "新中国成立后的经典红歌", "era_match_weight": 1.5},
            {"name": "志愿军战歌", "artist": "麻扶摇", "year": 1950, "mood": "激昂", "description": "抗美援朝时期的歌曲", "era_match_weight": 1.4},
            {"name": "我的祖国", "artist": "郭兰英", "year": 1956, "mood": "深情", "description": "电影《上甘岭》插曲", "era_match_weight": 1.5},
        ],
        "music_style": ["红歌", "革命歌曲", "民歌"],
    },
    "1960s": {
        "description": "文革时期，革命样板戏为主",
        "visual_match_weight": 1.1,
        "songs": [
            {"name": "东方红", "artist": "陕北民歌", "year": 1960, "mood": "庄严", "description": "文革时期最流行的歌曲", "era_match_weight": 1.5},
            {"name": "大海航行靠舵手", "artist": "王双印", "year": 1964, "mood": "激昂", "description": "文革时期流行歌曲", "era_match_weight": 1.4},
            {"name": "北京的金山上", "artist": "藏族民歌", "year": 1964, "mood": "欢快", "description": "藏族民歌改编", "era_match_weight": 1.3},
        ],
        "music_style": ["样板戏", "革命歌曲", "红歌"],
    },
    "1970s": {
        "description": "改革开放前夕，抒情歌曲逐渐出现",
        "visual_match_weight": 1.2,
        "songs": [
            {"name": "红星照我去战斗", "artist": "李双江", "year": 1974, "mood": "激昂", "description": "电影《闪闪的红星》插曲", "era_match_weight": 1.5},
            {"name": "我爱北京天安门", "artist": "儿童歌曲", "year": 1970, "mood": "欢快", "description": "经典儿童歌曲", "era_match_weight": 1.4},
            {"name": "边疆的泉水清又纯", "artist": "李谷一", "year": 1973, "mood": "抒情", "description": "抒情歌曲代表作", "era_match_weight": 1.3},
        ],
        "music_style": ["抒情歌曲", "电影插曲", "民歌"],
    },
    "1980s": {
        "description": "改革开放，港台流行歌进入内地",
        "visual_match_weight": 1.3,
        "songs": [
            {"name": "甜蜜蜜", "artist": "邓丽君", "year": 1979, "mood": "甜蜜", "description": "邓丽君经典代表作", "era_match_weight": 1.5},
            {"name": "上海滩", "artist": "叶丽仪", "year": 1980, "mood": "深情", "description": "电视剧《上海滩》主题曲", "era_match_weight": 1.4},
            {"name": "万水千山总是情", "artist": "汪明荃", "year": 1982, "mood": "抒情", "description": "电视剧《万水千山总是情》主题曲", "era_match_weight": 1.3},
            {"name": "冬天里的一把火", "artist": "费翔", "year": 1987, "mood": "热情", "description": "春晚经典表演", "era_match_weight": 1.5},
            {"name": "故乡的云", "artist": "费翔", "year": 1987, "mood": "思乡", "description": "费翔代表作", "era_match_weight": 1.4},
        ],
        "music_style": ["港台流行", "抒情歌曲", "迪斯科"],
    },
    "1990s": {
        "description": "四大天王时代，华语流行繁荣",
        "visual_match_weight": 1.4,
        "songs": [
            {"name": "忘情水", "artist": "刘德华", "year": 1994, "mood": "深情", "description": "刘德华代表作", "era_match_weight": 1.5},
            {"name": "吻别", "artist": "张学友", "year": 1993, "mood": "伤感", "description": "张学友代表作", "era_match_weight": 1.5},
            {"name": "今夜你会不会来", "artist": "黎明", "year": 1991, "mood": "浪漫", "description": "黎明代表作", "era_match_weight": 1.4},
            {"name": "对你爱不完", "artist": "郭富城", "year": 1990, "mood": "动感", "description": "郭富城代表作", "era_match_weight": 1.4},
            {"name": "心太软", "artist": "任贤齐", "year": 1996, "mood": "抒情", "description": "任贤齐代表作", "era_match_weight": 1.3},
        ],
        "music_style": ["四大天王", "华语流行", "粤语歌"],
    },
    "2000s": {
        "description": "新世纪，华语流行多元化",
        "visual_match_weight": 1.5,
        "songs": [
            {"name": "双截棍", "artist": "周杰伦", "year": 2001, "mood": "动感", "description": "周杰伦代表作", "era_match_weight": 1.5},
            {"name": "勇气", "artist": "梁静茹", "year": 2000, "mood": "抒情", "description": "梁静茹代表作", "era_match_weight": 1.4},
            {"name": "童话", "artist": "光良", "year": 2005, "mood": "深情", "description": "光良代表作", "era_match_weight": 1.4},
        ],
        "music_style": ["华语流行", "R&B", "抒情"],
    },
}


@dataclass
class PhotoAnalysisResult:
    success: bool
    visual_features: Optional[VisualFeatures] = None
    landmark: Optional[Dict[str, Any]] = None
    scene: str = "unknown"
    season: str = "unknown"
    clothing_era: str = "unknown"
    detected_keywords: List[str] = None
    confidence: float = 0.0
    match_reasons: List[str] = None
    scent_suggestions: List[Dict[str, Any]] = None
    music_suggestions: List[Dict[str, Any]] = None
    era_context: Dict[str, Any] = None
    error_message: Optional[str] = None


class VisualFeatureAnalyzer:
    def __init__(self):
        logger.info("初始化视觉特征分析器")
    
    def extract_features(self, image_bytes: bytes) -> VisualFeatures:
        features = VisualFeatures()
        
        if not HAS_PIL:
            logger.warning("PIL不可用，无法提取视觉特征")
            return features
        
        try:
            img = Image.open(io.BytesIO(image_bytes))
            
            self._extract_exif_info(img, features)
            
            self._analyze_color_features(img, features)
            
            self._deduce_from_visual_features(features)
            
            self._compute_visual_emotion_mapping(features)
            
            self._compute_synesthesia_mapping(features)
            
            logger.info(f"视觉特征提取完成: 亮度={features.brightness:.3f}, 色温={features.color_temperature:.0f}K, "
                       f"单色={features.is_monochrome}, 棕褐色={features.is_sepia}, "
                       f"情感标签={features.emotion_mapping.emotion_tags}, "
                       f"寒冷强度={features.synesthesia.cold_strength:.2f}")
            
        except Exception as e:
            logger.error(f"视觉特征提取失败: {e}")
        
        return features
    
    def _extract_exif_info(self, img: Image.Image, features: VisualFeatures):
        try:
            exif_data = img._getexif()
            if exif_data:
                features.has_exif = True
                
                for tag_id, value in exif_data.items():
                    tag = TAGS.get(tag_id, tag_id)
                    
                    if tag in ['DateTimeOriginal', 'DateTime', 'DateTimeDigitized']:
                        try:
                            date_match = re.match(r'(\d{4}):(\d{2}):(\d{2})', str(value))
                            if date_match:
                                features.exif_year = int(date_match.group(1))
                                features.exif_date = value
                                logger.info(f"从EXIF获取拍摄年份: {features.exif_year}")
                        except Exception as e:
                            logger.debug(f"解析EXIF日期失败: {e}")
                    
                    if tag == 'Model':
                        camera_model = str(value).lower()
                        if any(kw in camera_model for kw in ['kodak', 'fuji', 'canon ae', 'nikon f']):
                            features.feature_scores['vintage_camera'] = 1.2
                            logger.info(f"检测到老式相机: {value}")
                
        except Exception as e:
            logger.debug(f"提取EXIF信息失败: {e}")
    
    def _analyze_color_features(self, img: Image.Image, features: VisualFeatures):
        try:
            small_img = img.resize((100, 100))
            rgb_img = small_img.convert('RGB')
            
            pixels = list(rgb_img.getdata())
            total_pixels = len(pixels)
            
            sum_r, sum_g, sum_b = 0, 0, 0
            for r, g, b in pixels:
                sum_r += r
                sum_g += g
                sum_b += b
            
            features.avg_r = sum_r / total_pixels
            features.avg_g = sum_g / total_pixels
            features.avg_b = sum_b / total_pixels
            
            features.brightness = (0.299 * features.avg_r + 0.587 * features.avg_g + 0.114 * features.avg_b) / 255.0
            
            brightness_values = []
            r_values, g_values, b_values = [], [], []
            for r, g, b in pixels:
                brightness = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                brightness_values.append(brightness)
                r_values.append(r / 255.0)
                g_values.append(g / 255.0)
                b_values.append(b / 255.0)
            
            import statistics
            if len(brightness_values) > 1:
                brightness_std = statistics.stdev(brightness_values)
                features.contrast = brightness_std * 3.0
                features.era_texture.brightness_std = brightness_std
                features.era_texture.contrast = features.contrast
            
            if len(r_values) > 1:
                r_std = statistics.stdev(r_values)
                g_std = statistics.stdev(g_values)
                b_std = statistics.stdev(b_values)
                color_variance = (r_std + g_std + b_std) / 3.0
                features.era_texture.color_variance = color_variance
            
            avg_gray = (features.avg_r + features.avg_g + features.avg_b) / 3.0
            if avg_gray > 0:
                r_ratio = features.avg_r / avg_gray
                g_ratio = features.avg_g / avg_gray
                b_ratio = features.avg_b / avg_gray
                
                features.color_temperature = self._estimate_color_temperature(
                    features.avg_r, features.avg_g, features.avg_b
                )
                
                variance = ((r_ratio - 1)**2 + (g_ratio - 1)**2 + (b_ratio - 1)**2) / 3
                features.saturation = variance ** 0.5
                
                if variance < 0.01:
                    features.is_monochrome = True
                    logger.info("检测到黑白/单色照片")
                
                sepia_threshold_r = 1.1
                sepia_threshold_b = 0.9
                if r_ratio > sepia_threshold_r and b_ratio < sepia_threshold_b:
                    features.is_sepia = True
                    logger.info("检测到棕褐色/老照片色调")
                
                features.feature_scores['r_ratio'] = r_ratio
                features.feature_scores['g_ratio'] = g_ratio
                features.feature_scores['b_ratio'] = b_ratio
            
            if features.contrast > 0.6:
                features.era_texture.texture_label = "high_contrast"
            elif features.contrast < 0.35:
                features.era_texture.texture_label = "low_contrast"
            else:
                features.era_texture.texture_label = "medium_contrast"
            
            logger.info(f"颜色分析: R={features.avg_r:.1f}, G={features.avg_g:.1f}, B={features.avg_b:.1f}, "
                       f"亮度={features.brightness:.3f}, 色温={features.color_temperature:.0f}K, "
                       f"饱和度={features.saturation:.3f}, 对比度={features.contrast:.3f}")
            
        except Exception as e:
            logger.error(f"颜色特征分析失败: {e}")
    
    def _estimate_color_temperature(self, r: float, g: float, b: float) -> float:
        try:
            r_norm = r / 255.0
            g_norm = g / 255.0
            b_norm = b / 255.0
            
            if r_norm <= 0.0:
                r_norm = 0.0001
            if g_norm <= 0.0:
                g_norm = 0.0001
            if b_norm <= 0.0:
                b_norm = 0.0001
            
            if r_norm <= 0.04045:
                r_linear = r_norm / 12.92
            else:
                r_linear = ((r_norm + 0.055) / 1.055) ** 2.4
            
            if g_norm <= 0.04045:
                g_linear = g_norm / 12.92
            else:
                g_linear = ((g_norm + 0.055) / 1.055) ** 2.4
            
            if b_norm <= 0.04045:
                b_linear = b_norm / 12.92
            else:
                b_linear = ((b_norm + 0.055) / 1.055) ** 2.4
            
            X = 0.4124 * r_linear + 0.3576 * g_linear + 0.1805 * b_linear
            Y = 0.2126 * r_linear + 0.7152 * g_linear + 0.0722 * b_linear
            Z = 0.0193 * r_linear + 0.1192 * g_linear + 0.9505 * b_linear
            
            if X <= 0.0:
                X = 0.0001
            if Y <= 0.0:
                Y = 0.0001
            if Z <= 0.0:
                Z = 0.0001
            
            x = X / (X + Y + Z)
            y = Y / (X + Y + Z)
            
            n = (x - 0.3320) / (0.1858 - y)
            cct = 437 * (n ** 3) + 3601 * (n ** 2) + 6861 * n + 5517
            
            cct = max(2000, min(10000, cct))
            
            return cct
            
        except Exception as e:
            logger.debug(f"色温估算失败，使用默认值: {e}")
            
            avg_gray = (r + g + b) / 3
            if avg_gray < 85:
                return 3500
            elif avg_gray < 170:
                return 5000
            else:
                return 6500
    
    def _deduce_from_visual_features(self, features: VisualFeatures):
        season_score = {}
        for season, rules in SEASON_VISUAL_RULES.items():
            indicators = rules.get('visual_indicators', {})
            score = 0.5
            
            if 'brightness_low' in indicators and 'brightness_high' in indicators:
                if indicators['brightness_low'] <= features.brightness <= indicators['brightness_high']:
                    score += 0.2
            
            if 'temp_low' in indicators and 'temp_high' in indicators:
                if indicators['temp_low'] <= features.color_temperature <= indicators['temp_high']:
                    score += 0.2
            
            if features.is_monochrome:
                if season == 'winter':
                    score += 0.3
                else:
                    score -= 0.1
            
            season_score[season] = score
        
        features.inferred_season = max(season_score, key=season_score.get)
        features.feature_scores['season_scores'] = season_score
        
        era_score = {}
        for era, data in CHANGCHUN_SCENT_KNOWLEDGE.items():
            vm = data.get('visual_match', {})
            score = 0.5
            
            if features.exif_year:
                era_year = int(era[:4])
                if abs(features.exif_year - era_year) < 10:
                    score += 0.4
                elif abs(features.exif_year - era_year) < 20:
                    score += 0.2
            
            if features.is_monochrome:
                score += vm.get('monochrome_weight', 0) * 0.1
            
            if features.is_sepia:
                score += vm.get('sepia_weight', 0) * 0.1
            
            if features.color_temperature > 0:
                temp_range = vm.get('temp_range', (4000, 6000))
                if temp_range[0] <= features.color_temperature <= temp_range[1]:
                    score += 0.15
            
            bright_range = vm.get('brightness_range', (0.4, 0.7))
            if bright_range[0] <= features.brightness <= bright_range[1]:
                score += 0.15
            
            era_score[era] = score
        
        features.inferred_era = max(era_score, key=era_score.get)
        features.feature_scores['era_scores'] = era_score
        
        logger.info(f"视觉推断: 季节={features.inferred_season}, 年代={features.inferred_era}")
    
    def _compute_visual_emotion_mapping(self, features: VisualFeatures):
        best_match = None
        best_score = 0.0
        
        r_ratio = features.feature_scores.get('r_ratio', 1.0)
        g_ratio = features.feature_scores.get('g_ratio', 1.0)
        b_ratio = features.feature_scores.get('b_ratio', 1.0)
        
        for rule in VISUAL_EMOTION_RULES:
            conditions = rule.get('conditions', {})
            score = 0.0
            matched = True
            mapping_reasons = []
            
            if 'contrast_high' in conditions:
                if features.contrast >= conditions['contrast_high']:
                    score += 0.3
                    mapping_reasons.append(f"对比度={features.contrast:.3f} >= {conditions['contrast_high']}")
                else:
                    matched = False
            
            if 'contrast_low' in conditions and matched:
                if conditions['contrast_low'] <= features.contrast <= conditions.get('contrast_high', 1.0):
                    score += 0.2
                    mapping_reasons.append(f"对比度={features.contrast:.3f} 在范围内")
                else:
                    matched = False
            
            if 'saturation_low' in conditions and matched:
                if features.saturation <= conditions['saturation_low']:
                    score += 0.25
                    mapping_reasons.append(f"饱和度={features.saturation:.3f} <= {conditions['saturation_low']}")
                else:
                    matched = False
            
            if 'saturation_high' in conditions and matched:
                if features.saturation >= conditions['saturation_high']:
                    score += 0.25
                    mapping_reasons.append(f"饱和度={features.saturation:.3f} >= {conditions['saturation_high']}")
                else:
                    matched = False
            
            if 'color_temperature_low' in conditions and matched:
                if 'color_temperature_high' in conditions:
                    if conditions['color_temperature_low'] <= features.color_temperature <= conditions['color_temperature_high']:
                        score += 0.2
                        mapping_reasons.append(f"色温={features.color_temperature:.0f}K 在范围内")
                    else:
                        matched = False
                else:
                    if features.color_temperature <= conditions['color_temperature_low']:
                        score += 0.2
                        mapping_reasons.append(f"色温={features.color_temperature:.0f}K <= {conditions['color_temperature_low']}")
                    else:
                        matched = False
            
            if 'r_ratio_high' in conditions and matched:
                if r_ratio >= conditions['r_ratio_high']:
                    score += 0.15
                    mapping_reasons.append(f"红/灰比={r_ratio:.2f} >= {conditions['r_ratio_high']}")
            
            if 'is_monochrome' in conditions and matched:
                if features.is_monochrome == conditions['is_monochrome']:
                    score += 0.3
                    mapping_reasons.append("黑白照片")
                else:
                    matched = False
            
            if 'is_sepia' in conditions and matched:
                if features.is_sepia == conditions['is_sepia']:
                    score += 0.25
                    mapping_reasons.append("棕褐色老照片")
                else:
                    matched = False
            
            if matched and score > best_score:
                best_score = score
                best_match = rule
                best_match['_reasons'] = mapping_reasons
        
        if best_match:
            emotions = best_match.get('emotions', [])
            era_bias = best_match.get('era_bias', {})
            landmark_category_bias = best_match.get('landmark_category_bias', {})
            scent_bias = best_match.get('scent_bias', {})
            confidence = best_match.get('confidence', 0.7)
            reason = best_match.get('reason', '')
            mapping_reasons = best_match.get('_reasons', [])
            
            full_reason = reason
            if mapping_reasons:
                full_reason += " [" + ", ".join(mapping_reasons) + "]"
            
            features.emotion_mapping = VisualEmotionMapping(
                emotion_tags=emotions,
                era_bias=era_bias,
                landmark_category_bias=landmark_category_bias,
                scent_bias=scent_bias,
                mapping_reason=full_reason,
                confidence=confidence,
            )
            
            logger.info(f"视觉-情感映射: 情感标签={emotions}, 置信度={confidence:.2f}")
            logger.info(f"映射原因: {full_reason}")
        else:
            features.emotion_mapping = VisualEmotionMapping(
                emotion_tags=["中性"],
                era_bias={},
                landmark_category_bias={},
                scent_bias={},
                mapping_reason="未匹配到特定情感规则，使用中性情感",
                confidence=0.5,
            )
            logger.info("未匹配到特定情感规则，使用中性情感")
    
    def _compute_synesthesia_mapping(self, features: VisualFeatures):
        synesthesia = SynesthesiaMapping()
        
        r_ratio = features.feature_scores.get('r_ratio', 1.0)
        g_ratio = features.feature_scores.get('g_ratio', 1.0)
        b_ratio = features.feature_scores.get('b_ratio', 1.0)
        temperature = features.color_temperature
        
        cold_rule = SYNESTHESIA_RULES.get('cold_tone', {})
        cold_conditions = cold_rule.get('conditions', {})
        
        is_cold_tone = False
        cold_strength = 0.0
        
        if cold_conditions.get('b_ratio_high', 1.08) and b_ratio >= cold_conditions.get('b_ratio_high', 1.08):
            is_cold_tone = True
            cold_strength += (b_ratio - 1.0) * 2
        
        if cold_conditions.get('color_temperature_low', 4500) and temperature <= cold_conditions.get('color_temperature_low', 4500):
            is_cold_tone = True
            cold_strength += max(0, (4500 - temperature) / 1000)
        
        if is_cold_tone:
            synesthesia.cold_strength = min(1.0, cold_strength)
            boost_base = cold_rule.get('boost_base', 1.3)
            cold_scents = cold_rule.get('cold_scents', [])
            reason_template = cold_rule.get('reason_template', '')
            
            for scent in cold_scents:
                boost = boost_base + (cold_strength * 0.3)
                synesthesia.cold_scent_boost[scent] = boost
                if reason_template:
                    synesthesia.reasoning.append(reason_template.format(scent=scent))
            
            logger.info(f"感官通感: 冷色调检测，寒冷强度={synesthesia.cold_strength:.2f}")
            logger.info(f"寒冷气味增强: {list(synesthesia.cold_scent_boost.keys())}")
        
        warm_rule = SYNESTHESIA_RULES.get('warm_tone', {})
        warm_conditions = warm_rule.get('conditions', {})
        
        is_warm_tone = False
        warm_strength = 0.0
        
        if warm_conditions.get('r_ratio_high', 1.08) and r_ratio >= warm_conditions.get('r_ratio_high', 1.08):
            is_warm_tone = True
            warm_strength += (r_ratio - 1.0) * 2
        
        temp_low = warm_conditions.get('color_temperature_low', 4000)
        temp_high = warm_conditions.get('color_temperature_high', 5500)
        if temp_low <= temperature <= temp_high:
            is_warm_tone = True
            warm_strength += 0.3
        
        if is_warm_tone:
            synesthesia.warm_strength = min(1.0, warm_strength)
            boost_base = warm_rule.get('boost_base', 1.25)
            warm_scents = warm_rule.get('warm_scents', [])
            reason_template = warm_rule.get('reason_template', '')
            
            for scent in warm_scents:
                boost = boost_base + (warm_strength * 0.25)
                synesthesia.warm_scent_boost[scent] = boost
                if reason_template:
                    synesthesia.reasoning.append(reason_template.format(scent=scent))
            
            logger.info(f"感官通感: 暖色调检测，温暖强度={synesthesia.warm_strength:.2f}")
            logger.info(f"温暖气味增强: {list(synesthesia.warm_scent_boost.keys())}")
        
        green_rule = SYNESTHESIA_RULES.get('green_tone', {})
        green_conditions = green_rule.get('conditions', {})
        
        is_green_tone = False
        green_strength = 0.0
        
        if green_conditions.get('g_ratio_high', 1.08) and g_ratio >= green_conditions.get('g_ratio_high', 1.08):
            is_green_tone = True
            green_strength += (g_ratio - 1.0) * 2
        
        bright_low = green_conditions.get('brightness_medium_low', 0.3)
        bright_high = green_conditions.get('brightness_medium_high', 0.7)
        if bright_low <= features.brightness <= bright_high:
            green_strength += 0.2
        
        if is_green_tone:
            synesthesia.green_strength = min(1.0, green_strength)
            boost_base = green_rule.get('boost_base', 1.35)
            natural_scents = green_rule.get('natural_scents', [])
            reason_template = green_rule.get('reason_template', '')
            
            for scent in natural_scents:
                boost = boost_base + (green_strength * 0.2)
                synesthesia.natural_scent_boost[scent] = boost
                if reason_template:
                    synesthesia.reasoning.append(reason_template.format(scent=scent))
            
            logger.info(f"感官通感: 高绿色分量检测，自然强度={synesthesia.green_strength:.2f}")
            logger.info(f"自然气味增强: {list(synesthesia.natural_scent_boost.keys())}")
        
        features.synesthesia = synesthesia


class WeightedMatcher:
    def __init__(self):
        logger.info("初始化加权匹配器")
    
    def match_landmark(self, features: VisualFeatures, user_region: str = "长春") -> Tuple[Optional[ChangchunLandmark], float, List[str]]:
        match_scores = []
        match_reasons = []
        
        emotion_mapping = features.emotion_mapping
        era_bias = emotion_mapping.era_bias if emotion_mapping else {}
        category_bias = emotion_mapping.landmark_category_bias if emotion_mapping else {}
        emotion_tags = emotion_mapping.emotion_tags if emotion_mapping else []
        
        texture_label = features.era_texture.texture_label
        
        for landmark in CHANGCHUN_LANDMARKS:
            score = 0.5
            reasons = []
            
            if landmark.region == user_region:
                score += 0.3
                reasons.append(f"地域匹配: {user_region}")
            elif landmark.region == "东北":
                score += 0.2
                reasons.append("地域匹配: 东北地区")
            
            era_scores = features.feature_scores.get('era_scores', {})
            inferred_era = features.inferred_era
            if inferred_era != "unknown":
                era_year = int(inferred_era[:4])
                if landmark.era_start <= era_year <= landmark.era_end:
                    visual_hints = landmark.visual_hints
                    era_weight = visual_hints.get('era_weight', 1.0)
                    
                    extra_bias = era_bias.get(inferred_era, 1.0)
                    if extra_bias > 1.0:
                        era_weight *= extra_bias
                        reasons.append(f"年代情感偏置: {inferred_era} (权重×{extra_bias:.1f})")
                    
                    score += 0.2 * era_weight
                    reasons.append(f"年代匹配: {inferred_era}")
            
            if landmark.category in category_bias:
                cat_bias = category_bias[landmark.category]
                score += 0.15 * cat_bias
                reasons.append(f"类别情感偏置: {landmark.category} (权重×{cat_bias:.1f})")
            
            if emotion_tags and landmark.emotion_tags:
                common_emotions = set(emotion_tags) & set(landmark.emotion_tags)
                if common_emotions:
                    emotion_match_score = len(common_emotions) * 0.08
                    score += emotion_match_score
                    reasons.append(f"情感标签匹配: {', '.join(common_emotions)}")
            
            if texture_label and landmark.texture_preferences:
                if texture_label in landmark.texture_preferences:
                    score += 0.12
                    reasons.append(f"质感偏好匹配: {texture_label}")
                
                if features.is_monochrome and "monochrome" in landmark.texture_preferences:
                    score += 0.1
                    reasons.append("质感偏好匹配: 黑白照片风格")
                
                if features.is_sepia and "sepia" in landmark.texture_preferences:
                    score += 0.08
                    reasons.append("质感偏好匹配: 棕褐色老照片风格")
            
            if features.is_monochrome:
                if landmark.category in ['industrial', 'historical', 'transportation']:
                    score += 0.15
                    reasons.append("视觉风格匹配: 黑白老照片，适合工业/历史场景")
            
            if features.season:
                visual_hints = landmark.visual_hints
                typical_seasons = visual_hints.get('typical_seasons', [])
                if features.season in typical_seasons:
                    score += 0.1
                    reasons.append(f"季节匹配: {features.season}")
            
            match_scores.append((landmark, score, reasons))
        
        if not match_scores:
            return None, 0.0, []
        
        match_scores.sort(key=lambda x: x[1], reverse=True)
        
        best_match = match_scores[0]
        return best_match[0], best_match[1], best_match[2]
    
    def match_scents(self, features: VisualFeatures, era: str, season: str, 
                      landmark: Optional[ChangchunLandmark]) -> Tuple[List[Dict[str, Any]], List[str]]:
        scents = []
        match_reasons = []
        
        synesthesia = features.synesthesia
        emotion_mapping = features.emotion_mapping
        
        cold_boost = synesthesia.cold_scent_boost if synesthesia else {}
        warm_boost = synesthesia.warm_scent_boost if synesthesia else {}
        natural_boost = synesthesia.natural_scent_boost if synesthesia else {}
        synesthesia_reasons = synesthesia.reasoning if synesthesia else []
        
        scent_bias = emotion_mapping.scent_bias if emotion_mapping else {}
        
        if synesthesia_reasons:
            match_reasons.extend(synesthesia_reasons)
        
        def apply_boosts(scent_name: str, base_score: float) -> Tuple[float, List[str]]:
            final_score = base_score
            boost_reasons = []
            
            if scent_name in cold_boost:
                boost = cold_boost[scent_name]
                final_score *= boost
                boost_reasons.append(f"感官通感[冷色调]: {scent_name} ×{boost:.2f}")
            
            if scent_name in warm_boost:
                boost = warm_boost[scent_name]
                final_score *= boost
                boost_reasons.append(f"感官通感[暖色调]: {scent_name} ×{boost:.2f}")
            
            if scent_name in natural_boost:
                boost = natural_boost[scent_name]
                final_score *= boost
                boost_reasons.append(f"感官通感[自然色调]: {scent_name} ×{boost:.2f}")
            
            for key, bias in scent_bias.items():
                if key in scent_name or scent_name in key:
                    final_score *= bias
                    boost_reasons.append(f"情感偏置: {scent_name} ×{bias:.2f}")
                    break
            
            return final_score, boost_reasons
        
        if era in CHANGCHUN_SCENT_KNOWLEDGE:
            era_data = CHANGCHUN_SCENT_KNOWLEDGE[era]
            vm = era_data.get('visual_match', {})
            
            for scent in era_data.get('scents', []):
                score = scent.get('intensity', 0.5)
                
                if features.is_monochrome:
                    score *= vm.get('monochrome_weight', 1.0)
                
                if features.is_sepia:
                    score *= vm.get('sepia_weight', 1.0)
                
                scent_name = scent.get('name', '')
                final_score, boost_reasons = apply_boosts(scent_name, score)
                
                if boost_reasons:
                    match_reasons.extend(boost_reasons)
                
                scents.append({
                    **scent,
                    "score": final_score,
                    "source": "era",
                    "boost_applied": len(boost_reasons) > 0,
                })
            
            for scent in era_data.get('food_scents', []):
                scent_name = scent.get('name', '')
                base_score = scent.get('intensity', 0.5) * 0.9
                final_score, boost_reasons = apply_boosts(scent_name, base_score)
                
                if boost_reasons:
                    match_reasons.extend(boost_reasons)
                
                scents.append({
                    **scent,
                    "score": final_score,
                    "source": "food",
                    "boost_applied": len(boost_reasons) > 0,
                })
        
        if season in SEASON_VISUAL_RULES:
            season_data = SEASON_VISUAL_RULES[season]
            indicators = season_data.get('visual_indicators', {})
            
            visual_match = 0.5
            if 'brightness_low' in indicators and 'brightness_high' in indicators:
                if indicators['brightness_low'] <= features.brightness <= indicators['brightness_high']:
                    visual_match += 0.25
            
            if 'temp_low' in indicators and 'temp_high' in indicators:
                if indicators['temp_low'] <= features.color_temperature <= indicators['temp_high']:
                    visual_match += 0.25
            
            for scent in season_data.get('scents', []):
                weight = scent.get('visual_match_weight', 1.0)
                scent_name = scent["name"]
                base_score = scent.get('intensity', 0.5) * weight * visual_match
                final_score, boost_reasons = apply_boosts(scent_name, base_score)
                
                if boost_reasons:
                    match_reasons.extend(boost_reasons)
                
                scents.append({
                    "name": scent["name"],
                    "description": scent["description"],
                    "intensity": scent["intensity"],
                    "region": scent.get("region"),
                    "score": final_score,
                    "source": "season",
                    "boost_applied": len(boost_reasons) > 0,
                })
        
        if landmark:
            for scent_name in landmark.scents:
                base_score = 0.7
                final_score, boost_reasons = apply_boosts(scent_name, base_score)
                
                if boost_reasons:
                    match_reasons.extend(boost_reasons)
                
                scents.append({
                    "name": scent_name,
                    "description": f"与{landmark.name}相关的气味",
                    "intensity": 0.7,
                    "region": landmark.region,
                    "score": final_score,
                    "source": "landmark",
                    "boost_applied": len(boost_reasons) > 0,
                })
        
        scents.sort(key=lambda x: x.get('score', 0), reverse=True)
        
        seen = set()
        unique_scents = []
        for s in scents:
            name = s.get('name', '')
            if name and name not in seen:
                seen.add(name)
                unique_scents.append(s)
        
        return unique_scents[:10], match_reasons
    
    def match_music(self, era: str, features: VisualFeatures) -> List[Dict[str, Any]]:
        music_list = []
        
        if era in NOSTALGIA_MUSIC_KNOWLEDGE:
            music_data = NOSTALGIA_MUSIC_KNOWLEDGE[era]
            vm_weight = music_data.get('visual_match_weight', 1.0)
            
            for song in music_data.get('songs', []):
                era_weight = song.get('era_match_weight', 1.0)
                score = 0.8 * vm_weight * era_weight
                
                if features.is_monochrome:
                    if era in ['1950s', '1960s', '1970s']:
                        score *= 1.2
                
                music_list.append({
                    **song,
                    "style": music_data.get("music_style", []),
                    "score": score,
                })
        
        music_list.sort(key=lambda x: x.get('score', 0), reverse=True)
        return music_list


class PhotoAnalysisService:
    def __init__(self):
        self.visual_analyzer = VisualFeatureAnalyzer()
        self.matcher = WeightedMatcher()
        logger.info("初始化基于规则的老照片视觉分析服务")
    
    def analyze_photo(self, image_bytes: bytes, user_region: str = "长春") -> PhotoAnalysisResult:
        try:
            if not HAS_PIL:
                return self._create_result_with_fallback(
                    error_message="PIL库未安装，无法进行图像分析",
                    user_region=user_region
                )
            
            features = self.visual_analyzer.extract_features(image_bytes)
            
            landmark, landmark_score, match_reasons = self.matcher.match_landmark(
                features, user_region
            )
            
            era = features.inferred_era
            if era == "unknown":
                if features.exif_year:
                    era = f"{(features.exif_year // 10) * 10}s"
                else:
                    era = "1980s"
            
            season = features.inferred_season
            if season == "unknown":
                season = self._get_current_season()
            
            scents, scent_reasons = self.matcher.match_scents(
                features, era, season, landmark
            )
            
            music_suggestions = self.matcher.match_music(era, features)
            
            all_reasons = match_reasons + scent_reasons
            confidence = landmark_score * 0.5 + 0.5
            
            result = PhotoAnalysisResult(
                success=True,
                visual_features=features,
                landmark={
                    "name": landmark.name if landmark else "未识别",
                    "name_en": landmark.name_en if landmark else "",
                    "category": landmark.category if landmark else "unknown",
                    "region": landmark.region if landmark else "",
                    "description": landmark.description if landmark else "",
                    "keywords": landmark.keywords if landmark else [],
                } if landmark else None,
                scene=landmark.category if landmark else "unknown",
                season=season,
                clothing_era=era,
                detected_keywords=self._extract_keywords(features, landmark, era, season),
                confidence=min(0.95, max(0.5, confidence)),
                match_reasons=all_reasons,
                scent_suggestions=scents,
                music_suggestions=music_suggestions,
                era_context={
                    "decade": era,
                    "region": user_region,
                    "description": CHANGCHUN_SCENT_KNOWLEDGE.get(era, {}).get("description", ""),
                    "visual_features": {
                        "brightness": round(features.brightness, 3) if features.brightness else None,
                        "color_temperature": round(features.color_temperature, 0) if features.color_temperature else None,
                        "is_monochrome": features.is_monochrome,
                        "is_sepia": features.is_sepia,
                        "exif_year": features.exif_year,
                    }
                }
            )
            
            logger.info(f"照片分析完成: 年代={era}, 季节={season}, 地标={landmark.name if landmark else '无'}, "
                       f"置信度={confidence:.2f}")
            logger.info(f"匹配原因: {all_reasons}")
            
            return result
            
        except Exception as e:
            logger.error(f"照片分析失败: {e}")
            return PhotoAnalysisResult(
                success=False,
                error_message=str(e)
            )
    
    def analyze_by_context(self, era: str, region: str = "长春", 
                           season: str = None,
                           landmark_name: str = None) -> PhotoAnalysisResult:
        if season is None:
            season = self._get_current_season()
        
        landmark = None
        match_reasons = []
        
        if landmark_name:
            for lm in CHANGCHUN_LANDMARKS:
                if landmark_name in lm.name or any(landmark_name in kw for kw in lm.keywords):
                    landmark = lm
                    match_reasons.append(f"用户指定地标: {landmark_name}")
                    break
        
        if not landmark:
            region_landmarks = [lm for lm in CHANGCHUN_LANDMARKS 
                              if lm.region == region or lm.region == "东北"]
            if region_landmarks:
                import random
                landmark = random.choice(region_landmarks)
                match_reasons.append(f"地域随机选择: {region}")
            else:
                import random
                landmark = random.choice(CHANGCHUN_LANDMARKS)
                match_reasons.append("全局随机选择")
        
        features = VisualFeatures()
        features.inferred_era = era
        features.inferred_season = season
        
        scents, scent_reasons = self.matcher.match_scents(
            features, era, season, landmark
        )
        
        music_suggestions = self.matcher.match_music(era, features)
        
        return PhotoAnalysisResult(
            success=True,
            visual_features=features,
            landmark={
                "name": landmark.name,
                "name_en": landmark.name_en,
                "category": landmark.category,
                "region": landmark.region,
                "description": landmark.description,
                "keywords": landmark.keywords,
            },
            scene=landmark.category,
            season=season,
            clothing_era=era,
            detected_keywords=landmark.keywords,
            confidence=0.65,
            match_reasons=match_reasons + scent_reasons,
            scent_suggestions=scents,
            music_suggestions=music_suggestions,
            era_context={
                "decade": era,
                "region": region,
                "description": CHANGCHUN_SCENT_KNOWLEDGE.get(era, {}).get("description", ""),
            }
        )
    
    def _get_current_season(self) -> str:
        month = datetime.now().month
        if 3 <= month <= 5:
            return "spring"
        elif 6 <= month <= 8:
            return "summer"
        elif 9 <= month <= 11:
            return "autumn"
        else:
            return "winter"
    
    def _extract_keywords(self, features: VisualFeatures, landmark: Optional[ChangchunLandmark], 
                          era: str, season: str) -> List[str]:
        keywords = []
        
        if landmark:
            keywords.extend(landmark.keywords[:5])
        
        era_keywords = {
            "1950s": ["建国初期", "工业建设", "新中国"],
            "1960s": ["计划经济", "简朴生活", "文革"],
            "1970s": ["改革开放前夕", "工业发展"],
            "1980s": ["改革开放", "港台流行", "新生活"],
            "1990s": ["市场经济", "四大天王", "多元化"],
            "2000s": ["新世纪", "数字化", "网络"],
        }
        
        if era in era_keywords:
            keywords.extend(era_keywords[era])
        
        season_keywords = {
            "spring": ["春天", "万物复苏", "花开"],
            "summer": ["夏天", "炎热", "清凉"],
            "autumn": ["秋天", "丰收", "落叶"],
            "winter": ["冬天", "寒冷", "取暖"],
        }
        
        if season in season_keywords:
            keywords.extend(season_keywords[season])
        
        if features.is_monochrome:
            keywords.append("黑白照片")
        if features.is_sepia:
            keywords.append("老照片色调")
        if features.exif_year:
            keywords.append(f"{features.exif_year}年")
        
        return list(set(keywords))
    
    def _create_result_with_fallback(self, error_message: str, user_region: str) -> PhotoAnalysisResult:
        era = "1980s"
        season = self._get_current_season()
        
        import random
        region_landmarks = [lm for lm in CHANGCHUN_LANDMARKS 
                          if lm.region == user_region or lm.region == "东北"]
        landmark = random.choice(region_landmarks) if region_landmarks else random.choice(CHANGCHUN_LANDMARKS)
        
        features = VisualFeatures()
        features.inferred_era = era
        features.inferred_season = season
        
        scents, _ = self.matcher.match_scents(features, era, season, landmark)
        music_suggestions = self.matcher.match_music(era, features)
        
        return PhotoAnalysisResult(
            success=True,
            visual_features=features,
            landmark={
                "name": landmark.name,
                "name_en": landmark.name_en,
                "category": landmark.category,
                "region": landmark.region,
                "description": landmark.description,
                "keywords": landmark.keywords,
            },
            scene=landmark.category,
            season=season,
            clothing_era=era,
            detected_keywords=landmark.keywords,
            confidence=0.5,
            match_reasons=["使用备用方案（PIL不可用）"],
            scent_suggestions=scents,
            music_suggestions=music_suggestions,
            era_context={
                "decade": era,
                "region": user_region,
                "description": CHANGCHUN_SCENT_KNOWLEDGE.get(era, {}).get("description", ""),
            },
            error_message=error_message
        )
    
    def get_all_landmarks(self, region: str = None) -> List[Dict[str, Any]]:
        landmarks = []
        for lm in CHANGCHUN_LANDMARKS:
            if region and lm.region != region and lm.region != "东北":
                continue
            landmarks.append({
                "name": lm.name,
                "name_en": lm.name_en,
                "category": lm.category,
                "era_start": lm.era_start,
                "era_end": lm.era_end,
                "keywords": lm.keywords,
                "region": lm.region,
                "description": lm.description,
                "scents": lm.scents,
                "associated_sounds": lm.associated_sounds,
                "visual_hints": lm.visual_hints,
            })
        return landmarks
    
    def get_scent_knowledge(self, era: str = None, season: str = None) -> Dict[str, Any]:
        result = {}
        
        if era:
            result["era_scents"] = CHANGCHUN_SCENT_KNOWLEDGE.get(era, {})
        
        if season:
            result["season_scents"] = {
                "season": season,
                "description": SEASON_VISUAL_RULES.get(season, {}).get("description", ""),
                "visual_indicators": SEASON_VISUAL_RULES.get(season, {}).get("visual_indicators", {}),
                "scents": SEASON_VISUAL_RULES.get(season, {}).get("scents", []),
            }
        
        if not era and not season:
            result["all_scents"] = CHANGCHUN_SCENT_KNOWLEDGE
            result["season_rules"] = SEASON_VISUAL_RULES
        
        return result
    
    def get_music_knowledge(self, era: str = None) -> Dict[str, Any]:
        if era:
            return NOSTALGIA_MUSIC_KNOWLEDGE.get(era, {})
        return NOSTALGIA_MUSIC_KNOWLEDGE


photo_analysis_service = PhotoAnalysisService()

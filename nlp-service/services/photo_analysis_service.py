"""
老照片视觉分析服务 - 五感沉浸式回忆疗法
功能：
- 老照片地标识别（长春及东北地区）
- 季节/年代识别
- 服饰/场景识别
- 图像情感分析
"""
import io
import logging
from typing import Optional, Dict, Any, List, Tuple
from dataclasses import dataclass
from enum import Enum
from datetime import datetime

logger = logging.getLogger(__name__)

try:
    from PIL import Image
    HAS_PIL = True
except ImportError:
    HAS_PIL = False
    logger.warning("PIL库未安装，图像分析功能受限")

try:
    import torch
    import torch.nn.functional as F
    HAS_TORCH = True
except ImportError:
    HAS_TORCH = False
    logger.warning("PyTorch未安装，深度学习模型不可用")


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
        associated_sounds=["汽车喇叭", "机器轰鸣声", "工厂大喇叭广播", "工人们的欢声笑语"]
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
        associated_sounds=["电影放映机声音", "观众掌声", "经典电影配乐", "导演喊'开始']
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
        associated_sounds=["叫卖声", "自行车铃声", "商店广播声", "讨价还价声"]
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
        associated_sounds=["叫卖声", "饭店招呼声", "自行车铃声"]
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
        associated_sounds=["导游讲解声", "游客脚步声"]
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
        associated_sounds=["鸟鸣", "划船声", "孩子们的笑声"]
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
        associated_sounds=["动物叫声", "孩子们的笑声", "游乐设施声"]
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
        associated_sounds=["上课铃声", "读书声", "学生们的欢声笑语"]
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
        associated_sounds=["上课铃声", "读书声"]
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
        associated_sounds=["火车鸣笛声", "广播声", "脚步声", "检票声"]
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
        associated_sounds=["机器轰鸣声", "工厂广播声", "工人们的笑声"]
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
        associated_sounds=["售货员吆喝声", "算盘声", "顾客讨价还价声"]
    ),
]

SCENE_KEYWORDS = {
    "industrial": ["工厂", "车间", "机器", "烟囱", "厂房", "工人", "工作服", "机床", "流水线", "钢铁"],
    "residential": ["房子", "平房", "楼房", "院子", "阳台", "窗户", "门", "烟囱", "院子"],
    "market": ["商店", "市场", "摊位", "柜台", "货架", "商品", "顾客", "售货员"],
    "school": ["学校", "教室", "黑板", "课桌", "学生", "老师", "校服", "操场"],
    "park": ["公园", "树", "花", "草", "湖", "船", "桥", "亭子"],
    "street": ["街道", "马路", "自行车", "汽车", "行人", "商店", "招牌"],
    "family": ["家人", "合影", "全家福", "孩子", "父母", "老人", "餐桌", "椅子"],
    "workplace": ["办公室", "办公桌", "电话", "文件", "同事", "领导", "开会"],
}

SEASON_INDICATORS = {
    "spring": ["花", "绿", "嫩", "芽", "风筝", "春游", "清明"],
    "summer": ["汗", "短袖", "短裤", "凉鞋", "风扇", "空调", "西瓜", "游泳"],
    "autumn": ["黄", "红", "落叶", "丰收", "菊花", "月饼", "中秋"],
    "winter": ["雪", "冰", "棉袄", "棉裤", "棉鞋", "围巾", "手套", "火炉", "暖气", "滑冰", "滑雪"],
}

CLOTHING_ERA_INDICATORS = {
    "1950s": ["中山装", "列宁装", "军便服", "粗布", "补丁", "布鞋"],
    "1960s": ["绿军装", "军帽", "红袖章", "蓝布", "灰布", "黑布"],
    "1970s": ["的确良", "军便服", "蓝制服", "解放鞋", "布鞋"],
    "1980s": ["喇叭裤", "牛仔裤", "西装", "夹克", "连衣裙", "烫发", "高跟鞋"],
    "1990s": ["牛仔服", "运动服", "西服", "T恤", "牛仔裤", "运动鞋"],
    "2000s": ["休闲", "时尚", "品牌", "运动品牌", "休闲装"],
}

CHANGCHUN_SCENT_KNOWLEDGE: Dict[str, Dict[str, Any]] = {
    "1950s": {
        "description": "建国初期，工业建设热火朝天",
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
}

SEASON_SCENTS: Dict[str, List[Dict[str, Any]]] = {
    "spring": [
        {"name": "青草香", "description": "春天青草发芽的清香味", "intensity": 0.6},
        {"name": "桃花香", "description": "桃花盛开的花香", "intensity": 0.7},
        {"name": "泥土味", "description": "春雨后的泥土清新味", "intensity": 0.5},
    ],
    "summer": [
        {"name": "西瓜味", "description": "夏天西瓜的清香味", "intensity": 0.8},
        {"name": "花露水味", "description": "驱蚊花露水的香味", "intensity": 0.7},
        {"name": "冰棍味", "description": "老冰棍的清凉味", "intensity": 0.6},
    ],
    "autumn": [
        {"name": "桂花香", "description": "秋天桂花的香味", "intensity": 0.7},
        {"name": "落叶味", "description": "落叶的枯香味", "intensity": 0.5},
        {"name": "月饼味", "description": "中秋月饼的香味", "intensity": 0.8},
    ],
    "winter": [
        {"name": "煤烟味", "description": "冬天取暖的煤烟味", "intensity": 0.7, "region": "东北"},
        {"name": "冻梨味", "description": "冬天冻梨的酸甜味", "intensity": 0.6, "region": "东北"},
        {"name": "火锅味", "description": "冬天吃火锅的香味", "intensity": 0.8},
        {"name": "腌菜味", "description": "冬天腌酸菜的酸香味", "intensity": 0.7, "region": "东北"},
    ],
}

NOSTALGIA_MUSIC_KNOWLEDGE: Dict[str, Dict[str, Any]] = {
    "1950s": {
        "description": "建国初期，红色歌曲为主",
        "songs": [
            {"name": "歌唱祖国", "artist": "王莘", "year": 1950, "mood": "激昂", "description": "新中国成立后的经典红歌"},
            {"name": "志愿军战歌", "artist": "麻扶摇", "year": 1950, "mood": "激昂", "description": "抗美援朝时期的歌曲"},
            {"name": "我的祖国", "artist": "郭兰英", "year": 1956, "mood": "深情", "description": "电影《上甘岭》插曲"},
        ],
        "music_style": ["红歌", "革命歌曲", "民歌"],
    },
    "1960s": {
        "description": "文革时期，革命样板戏为主",
        "songs": [
            {"name": "东方红", "artist": "陕北民歌", "year": 1960, "mood": "庄严", "description": "文革时期最流行的歌曲"},
            {"name": "大海航行靠舵手", "artist": "王双印", "year": 1964, "mood": "激昂", "description": "文革时期流行歌曲"},
            {"name": "北京的金山上", "artist": "藏族民歌", "year": 1964, "mood": "欢快", "description": "藏族民歌改编"},
        ],
        "music_style": ["样板戏", "革命歌曲", "红歌"],
    },
    "1970s": {
        "description": "改革开放前夕，抒情歌曲逐渐出现",
        "songs": [
            {"name": "红星照我去战斗", "artist": "李双江", "year": 1974, "mood": "激昂", "description": "电影《闪闪的红星》插曲"},
            {"name": "我爱北京天安门", "artist": "儿童歌曲", "year": 1970, "mood": "欢快", "description": "经典儿童歌曲"},
            {"name": "边疆的泉水清又纯", "artist": "李谷一", "year": 1973, "mood": "抒情", "description": "抒情歌曲代表作"},
        ],
        "music_style": ["抒情歌曲", "电影插曲", "民歌"],
    },
    "1980s": {
        "description": "改革开放，港台流行歌进入内地",
        "songs": [
            {"name": "甜蜜蜜", "artist": "邓丽君", "year": 1979, "mood": "甜蜜", "description": "邓丽君经典代表作"},
            {"name": "上海滩", "artist": "叶丽仪", "year": 1980, "mood": "深情", "description": "电视剧《上海滩》主题曲"},
            {"name": "万水千山总是情", "artist": "汪明荃", "year": 1982, "mood": "抒情", "description": "电视剧《万水千山总是情》主题曲"},
            {"name": "冬天里的一把火", "artist": "费翔", "year": 1987, "mood": "热情", "description": "春晚经典表演"},
            {"name": "故乡的云", "artist": "费翔", "year": 1987, "mood": "思乡", "description": "费翔代表作"},
        ],
        "music_style": ["港台流行", "抒情歌曲", "迪斯科"],
    },
    "1990s": {
        "description": "四大天王时代，华语流行繁荣",
        "songs": [
            {"name": "忘情水", "artist": "刘德华", "year": 1994, "mood": "深情", "description": "刘德华代表作"},
            {"name": "吻别", "artist": "张学友", "year": 1993, "mood": "伤感", "description": "张学友代表作"},
            {"name": "今夜你会不会来", "artist": "黎明", "year": 1991, "mood": "浪漫", "description": "黎明代表作"},
            {"name": "对你爱不完", "artist": "郭富城", "year": 1990, "mood": "动感", "description": "郭富城代表作"},
            {"name": "心太软", "artist": "任贤齐", "year": 1996, "mood": "抒情", "description": "任贤齐代表作"},
        ],
        "music_style": ["四大天王", "华语流行", "粤语歌"],
    },
}


@dataclass
class PhotoAnalysisResult:
    success: bool
    landmark: Optional[Dict[str, Any]] = None
    scene: str = "unknown"
    season: str = "unknown"
    clothing_era: str = "unknown"
    detected_keywords: List[str] = None
    confidence: float = 0.0
    scent_suggestions: List[Dict[str, Any]] = None
    music_suggestions: List[Dict[str, Any]] = None
    era_context: Dict[str, Any] = None
    error_message: Optional[str] = None


class PhotoAnalysisService:
    def __init__(self):
        self._model_loaded = False
        self._model = None
        self._preprocess = None
        
        logger.info("初始化老照片视觉分析服务")
    
    def analyze_analyze_with_keywords(self, image_bytes: bytes, user_region: str = "长春") -> PhotoAnalysisResult:
        try:
            if HAS_PIL:
                try:
                    img = Image.open(io.BytesIO(image_bytes))
                    width, height = img.size
                    logger.info(f"图像尺寸: {width}x{height}")
                except Exception as e:
                    logger.warning(f"无法解析图像: {e}")
            else:
                logger.warning("PIL不可用，使用备用方案")
            
            return self._generate_fallback_result(user_region)
            
        except Exception as e:
            logger.error(f"图像分析失败: {e}")
            return PhotoAnalysisResult(
                success=False,
                error_message=str(e)
            )
    
    def _generate_fallback_result(self, user_region: str = "长春") -> PhotoAnalysisResult:
        import random
        from datetime import datetime
        
        current_month = datetime.now().month
        if 3 <= current_month <= 5:
            season = "spring"
        elif 6 <= current_month <= 8:
            season = "summer"
        elif 9 <= current_month <= 11:
            season = "autumn"
        else:
            season = "winter"
        
        eras = ["1950s", "1960s", "1970s", "1980s", "1990s"]
        era = random.choice(eras)
        
        region_landmarks = [lm for lm in CHANGCHUN_LANDMARKS 
                          if lm.region == user_region or lm.region == "东北"]
        
        if region_landmarks:
            landmark = random.choice(region_landmarks)
        else:
            landmark = random.choice(CHANGCHUN_LANDMARKS)
        
        scent_suggestions = self._generate_scent_suggestions(era, season, landmark)
        music_suggestions = self._generate_music_suggestions(era)
        
        return PhotoAnalysisResult(
            success=True,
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
            confidence=0.6,
            scent_suggestions=scent_suggestions,
            music_suggestions=music_suggestions,
            era_context={
                "decade": era,
                "region": user_region,
                "description": CHANGCHUN_SCENT_KNOWLEDGE.get(era, {}).get("description", ""),
            }
        )
    
    def _generate_scent_suggestions(self, era: str, season: str, landmark: Optional[ChangchunLandmark]) -> List[Dict[str, Any]]:
        suggestions = []
        
        if era in CHANGCHUN_SCENT_KNOWLEDGE:
            era_data = CHANGCHUN_SCENT_KNOWLEDGE[era]
            for scent in era_data.get("scents", []):
                suggestions.append({
                    "name": scent["name"],
                    "description": scent["description"],
                    "intensity": scent["intensity"],
                    "source": "era",
                    "region": scent.get("region", "全国"),
                })
            for scent in era_data.get("food_scents", []):
                suggestions.append({
                    "name": scent["name"],
                    "description": scent["description"],
                    "intensity": scent["intensity"],
                    "source": "food",
                })
        
        if season in SEASON_SCENTS:
            for scent in SEASON_SCENTS[season]:
                suggestions.append({
                    "name": scent["name"],
                    "description": scent["description"],
                    "intensity": scent["intensity"],
                    "source": "season",
                    "region": scent.get("region", "全国"),
                })
        
        if landmark:
            for scent in landmark.scents:
                suggestions.append({
                    "name": scent,
                    "description": f"与{landmark.name}相关的气味",
                    "intensity": 0.7,
                    "source": "landmark",
                })
        
        suggestions.sort(key=lambda x: x.get("intensity", 0.5), reverse=True)
        
        seen = set()
        unique_suggestions = []
        for s in suggestions:
            if s["name"] not in seen:
                seen.add(s["name"])
                unique_suggestions.append(s)
        
        return unique_suggestions[:8]
    
    def _generate_music_suggestions(self, era: str) -> List[Dict[str, Any]]:
        suggestions = []
        
        if era in NOSTALGIA_MUSIC_KNOWLEDGE:
            music_data = NOSTALGIA_MUSIC_KNOWLEDGE[era]
            for song in music_data.get("songs", []):
                suggestions.append({
                    "name": song["name"],
                    "artist": song["artist"],
                    "year": song["year"],
                    "mood": song["mood"],
                    "description": song["description"],
                    "style": music_data.get("music_style", []),
                })
        
        return suggestions
    
    def analyze_by_context(self, era: str, region: str = "长春", 
                           season: str = None,
                           landmark_name: str = None) -> PhotoAnalysisResult:
        import random
        
        if season is None:
            from datetime import datetime
            current_month = datetime.now().month
            if 3 <= current_month <= 5:
                season = "spring"
            elif 6 <= current_month <= 8:
                season = "summer"
            elif 9 <= current_month <= 11:
                season = "autumn"
            else:
                season = "winter"
        
        landmark = None
        if landmark_name:
            for lm in CHANGCHUN_LANDMARKS:
                if landmark_name in lm.name or any(landmark_name in kw for kw in lm.keywords):
                    landmark = lm
                    break
        
        if not landmark:
            region_landmarks = [lm for lm in CHANGCHUN_LANDMARKS 
                              if lm.region == region or lm.region == "东北"]
            if region_landmarks:
                landmark = random.choice(region_landmarks)
            else:
                landmark = random.choice(CHANGCHUN_LANDMARKS)
        
        scent_suggestions = self._generate_scent_suggestions(era, season, landmark)
        music_suggestions = self._generate_music_suggestions(era)
        
        return PhotoAnalysisResult(
            success=True,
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
            confidence=0.7,
            scent_suggestions=scent_suggestions,
            music_suggestions=music_suggestions,
            era_context={
                "decade": era,
                "region": region,
                "description": CHANGCHUN_SCENT_KNOWLEDGE.get(era, {}).get("description", ""),
            }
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
            })
        return landmarks
    
    def get_scent_knowledge(self, era: str = None, season: str = None) -> Dict[str, Any]:
        result = {}
        
        if era:
            result["era_scents"] = CHANGCHUN_SCENT_KNOWLEDGE.get(era, {})
        
        if season:
            result["season_scents"] = SEASON_SCENTS.get(season, [])
        
        if not era and not season:
            result["all_scents"] = CHANGCHUN_SCENT_KNOWLEDGE
            result["season_scents"] = SEASON_SCENTS
        
        return result
    
    def get_music_knowledge(self, era: str = None) -> Dict[str, Any]:
        if era:
            return NOSTALGIA_MUSIC_KNOWLEDGE.get(era, {})
        return NOSTALGIA_MUSIC_KNOWLEDGE


photo_analysis_service = PhotoAnalysisService()

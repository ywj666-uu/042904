"""
老年情感语料数据集模块 - 定义数据格式、数据加载和预处理
"""
import json
import csv
import re
from typing import List, Dict, Any, Optional, Tuple
from dataclasses import dataclass, asdict
from enum import Enum
from pathlib import Path
import logging

logger = logging.getLogger(__name__)


class EmotionLabel(Enum):
    DEPRESSION = "depression"
    ANXIETY = "anxiety"
    LONELINESS = "loneliness"
    HAPPINESS = "happiness"
    NEUTRAL = "neutral"


@dataclass
class ElderlyEmotionSample:
    text: str
    depression_score: float = 0.0
    anxiety_score: float = 0.0
    loneliness_score: float = 0.0
    happiness_score: float = 0.0
    primary_label: Optional[str] = None
    source_type: Optional[str] = None
    age_group: Optional[str] = None
    gender: Optional[str] = None
    metadata: Dict[str, Any] = None

    def __post_init__(self):
        if self.metadata is None:
            self.metadata = {}
        
        if self.primary_label is None:
            scores = {
                "depression": self.depression_score,
                "anxiety": self.anxiety_score,
                "loneliness": self.loneliness_score,
                "happiness": self.happiness_score,
            }
            max_label = max(scores.items(), key=lambda x: x[1])
            if max_label[1] > 0:
                self.primary_label = max_label[0]
            else:
                self.primary_label = "neutral"

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)

    @classmethod
    def from_dict(cls, data: Dict[str, Any]) -> 'ElderlyEmotionSample':
        return cls(
            text=data.get("text", ""),
            depression_score=data.get("depression_score", 0.0),
            anxiety_score=data.get("anxiety_score", 0.0),
            loneliness_score=data.get("loneliness_score", 0.0),
            happiness_score=data.get("happiness_score", 0.0),
            primary_label=data.get("primary_label"),
            source_type=data.get("source_type"),
            age_group=data.get("age_group"),
            gender=data.get("gender"),
            metadata=data.get("metadata"),
        )

    def validate(self) -> Tuple[bool, List[str]]:
        errors = []
        
        if not self.text or len(self.text.strip()) < 2:
            errors.append("文本内容过短或为空")
        
        for score_name, score_value in [
            ("depression_score", self.depression_score),
            ("anxiety_score", self.anxiety_score),
            ("loneliness_score", self.loneliness_score),
            ("happiness_score", self.happiness_score),
        ]:
            if not (0 <= score_value <= 1):
                errors.append(f"{score_name} 必须在 [0, 1] 范围内")
        
        total_score = self.depression_score + self.anxiety_score + self.loneliness_score + self.happiness_score
        if total_score > 4.01:
            errors.append(f"所有情感分数之和不能超过4.0，当前值: {total_score}")
        
        return len(errors) == 0, errors


class ElderlyEmotionDataset:
    def __init__(self):
        self.samples: List[ElderlyEmotionSample] = []
        self._stats: Dict[str, Any] = {}

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, idx: int) -> ElderlyEmotionSample:
        return self.samples[idx]

    def add_sample(self, sample: ElderlyEmotionSample) -> bool:
        is_valid, errors = sample.validate()
        if not is_valid:
            logger.warning(f"样本验证失败: {errors}")
            return False
        self.samples.append(sample)
        return True

    def load_from_json(self, file_path: str) -> int:
        path = Path(file_path)
        if not path.exists():
            logger.error(f"JSON文件不存在: {file_path}")
            return 0

        loaded_count = 0
        try:
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
            
            if isinstance(data, list):
                for item in data:
                    sample = ElderlyEmotionSample.from_dict(item)
                    if self.add_sample(sample):
                        loaded_count += 1
            elif isinstance(data, dict):
                if "samples" in data:
                    for item in data["samples"]:
                        sample = ElderlyEmotionSample.from_dict(item)
                        if self.add_sample(sample):
                            loaded_count += 1
            
            logger.info(f"从JSON文件加载了 {loaded_count} 个样本: {file_path}")
            return loaded_count

        except Exception as e:
            logger.error(f"加载JSON文件失败: {e}")
            return 0

    def load_from_csv(self, file_path: str, 
                       text_column: str = "text",
                       depression_column: str = "depression",
                       anxiety_column: str = "anxiety",
                       loneliness_column: str = "loneliness",
                       happiness_column: str = "happiness") -> int:
        path = Path(file_path)
        if not path.exists():
            logger.error(f"CSV文件不存在: {file_path}")
            return 0

        loaded_count = 0
        try:
            with open(path, "r", encoding="utf-8-sig") as f:
                reader = csv.DictReader(f)
                for row in reader:
                    sample = ElderlyEmotionSample(
                        text=row.get(text_column, ""),
                        depression_score=float(row.get(depression_column, 0) or 0),
                        anxiety_score=float(row.get(anxiety_column, 0) or 0),
                        loneliness_score=float(row.get(loneliness_column, 0) or 0),
                        happiness_score=float(row.get(happiness_column, 0) or 0),
                        source_type=row.get("source_type"),
                        age_group=row.get("age_group"),
                        gender=row.get("gender"),
                    )
                    if self.add_sample(sample):
                        loaded_count += 1

            logger.info(f"从CSV文件加载了 {loaded_count} 个样本: {file_path}")
            return loaded_count

        except Exception as e:
            logger.error(f"加载CSV文件失败: {e}")
            return 0

    def save_to_json(self, file_path: str, indent: int = 2) -> bool:
        path = Path(file_path)
        try:
            path.parent.mkdir(parents=True, exist_ok=True)
            
            data = {
                "metadata": {
                    "total_samples": len(self.samples),
                    "statistics": self.get_statistics(),
                },
                "samples": [s.to_dict() for s in self.samples]
            }
            
            with open(path, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False, indent=indent)
            
            logger.info(f"数据集已保存到: {file_path}")
            return True

        except Exception as e:
            logger.error(f"保存数据集失败: {e}")
            return False

    def get_statistics(self, force_refresh: bool = False) -> Dict[str, Any]:
        if self._stats and not force_refresh:
            return self._stats

        if not self.samples:
            return {}

        stats = {
            "total_samples": len(self.samples),
            "average_text_length": 0,
            "label_distribution": {
                "depression": 0,
                "anxiety": 0,
                "loneliness": 0,
                "happiness": 0,
                "neutral": 0,
            },
            "score_statistics": {
                "depression": {"mean": 0.0, "min": 1.0, "max": 0.0},
                "anxiety": {"mean": 0.0, "min": 1.0, "max": 0.0},
                "loneliness": {"mean": 0.0, "min": 1.0, "max": 0.0},
                "happiness": {"mean": 0.0, "min": 1.0, "max": 0.0},
            },
        }

        total_length = 0
        score_sums = {"depression": 0.0, "anxiety": 0.0, "loneliness": 0.0, "happiness": 0.0}

        for sample in self.samples:
            total_length += len(sample.text)
            
            if sample.primary_label:
                stats["label_distribution"][sample.primary_label] = \
                    stats["label_distribution"].get(sample.primary_label, 0) + 1

            for score_name in ["depression", "anxiety", "loneliness", "happiness"]:
                score_value = getattr(sample, f"{score_name}_score")
                score_sums[score_name] += score_value
                
                if score_value < stats["score_statistics"][score_name]["min"]:
                    stats["score_statistics"][score_name]["min"] = score_value
                if score_value > stats["score_statistics"][score_name]["max"]:
                    stats["score_statistics"][score_name]["max"] = score_value

        stats["average_text_length"] = total_length / len(self.samples)
        
        for score_name in ["depression", "anxiety", "loneliness", "happiness"]:
            stats["score_statistics"][score_name]["mean"] = \
                score_sums[score_name] / len(self.samples)

        self._stats = stats
        return stats

    def split(self, train_ratio: float = 0.8, val_ratio: float = 0.1, 
              test_ratio: float = 0.1, shuffle: bool = True, 
              random_seed: int = 42) -> Tuple['ElderlyEmotionDataset', 'ElderlyEmotionDataset', 'ElderlyEmotionDataset']:
        import random
        
        indices = list(range(len(self.samples)))
        if shuffle:
            random.seed(random_seed)
            random.shuffle(indices)
        
        n = len(indices)
        train_end = int(n * train_ratio)
        val_end = train_end + int(n * val_ratio)
        
        train_dataset = ElderlyEmotionDataset()
        val_dataset = ElderlyEmotionDataset()
        test_dataset = ElderlyEmotionDataset()
        
        for i in indices[:train_end]:
            train_dataset.samples.append(self.samples[i])
        for i in indices[train_end:val_end]:
            val_dataset.samples.append(self.samples[i])
        for i in indices[val_end:]:
            test_dataset.samples.append(self.samples[i])
        
        logger.info(f"数据集划分完成: 训练集={len(train_dataset)}, 验证集={len(val_dataset)}, 测试集={len(test_dataset)}")
        return train_dataset, val_dataset, test_dataset

    def filter_by_score(self, min_score: float, emotion_type: str = None) -> 'ElderlyEmotionDataset':
        filtered = ElderlyEmotionDataset()
        for sample in self.samples:
            if emotion_type:
                score_value = getattr(sample, f"{emotion_type}_score", 0)
                if score_value >= min_score:
                    filtered.samples.append(sample)
            else:
                total_score = sample.depression_score + sample.anxiety_score + sample.loneliness_score
                if total_score >= min_score:
                    filtered.samples.append(sample)
        
        logger.info(f"过滤后样本数: {len(filtered)}")
        return filtered


SAMPLE_DATA_TEMPLATE = [
    {
        "text": "最近总是睡不着，心里很不安，担心孩子在外面工作不顺利，感觉自己老了帮不上什么忙",
        "depression_score": 0.3,
        "anxiety_score": 0.8,
        "loneliness_score": 0.4,
        "happiness_score": 0.1,
        "source_type": "diary",
        "age_group": "65-75",
        "gender": "female"
    },
    {
        "text": "今天孙子来看我了，还给我买了爱吃的水果，心里真高兴，好久没这么热闹了",
        "depression_score": 0.0,
        "anxiety_score": 0.0,
        "loneliness_score": 0.1,
        "happiness_score": 0.9,
        "source_type": "diary",
        "age_group": "70-80",
        "gender": "male"
    },
    {
        "text": "老伴走了之后，家里空荡荡的，连个说话的人都没有，有时候觉得活着没什么意思",
        "depression_score": 0.85,
        "anxiety_score": 0.3,
        "loneliness_score": 0.9,
        "happiness_score": 0.0,
        "source_type": "forum",
        "age_group": "75-85",
        "gender": "female"
    },
    {
        "text": "不用担心，我身体好着呢，老伙计们约了明天去公园下棋",
        "depression_score": 0.0,
        "anxiety_score": 0.0,
        "loneliness_score": 0.0,
        "happiness_score": 0.6,
        "source_type": "forum_comment",
        "age_group": "60-70",
        "gender": "male"
    },
]


def create_sample_dataset() -> ElderlyEmotionDataset:
    dataset = ElderlyEmotionDataset()
    for sample_data in SAMPLE_DATA_TEMPLATE:
        sample = ElderlyEmotionSample.from_dict(sample_data)
        dataset.add_sample(sample)
    return dataset

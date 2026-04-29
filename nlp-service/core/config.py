"""
配置中心模块 - 统一管理所有配置，支持热更新
"""
import os
import json
from typing import Dict, Any, Optional, List
from dataclasses import dataclass, field
from pathlib import Path
from datetime import timedelta
import logging

logger = logging.getLogger(__name__)


@dataclass
class ModelConfig:
    name: str = "hfl/chinese-roberta-wwm-ext"
    path: Optional[str] = None
    max_length: int = 512
    batch_size: int = 8
    device: str = "cpu"
    confidence_threshold: float = 0.7
    enable_finetuned: bool = False
    finetuned_path: Optional[str] = None
    num_labels: int = 4
    label_names: List[str] = field(default_factory=lambda: ["depression", "anxiety", "loneliness", "happiness"])


@dataclass
class ASRConfig:
    enabled: bool = True
    model_name: str = "openai/whisper-small"
    language: str = "zh"
    enable_vad: bool = True
    max_duration_seconds: int = 300
    extract_features: bool = True


@dataclass
class FusionConfig:
    enabled: bool = True
    text_weight: float = 0.6
    voice_weight: float = 0.4
    use_attention: bool = True
    decision_threshold: float = 0.5


@dataclass
class CacheConfig:
    enabled: bool = True
    backend: str = "memory"
    ttl_seconds: int = 86400
    max_size: int = 10000
    key_prefix: str = "emotion:analysis:"
    redis_url: Optional[str] = None


@dataclass
class ThresholdConfig:
    depression: float = 0.65
    anxiety: float = 0.60
    loneliness: float = 0.55
    happiness: float = 0.50
    alert_depression: float = 0.75
    alert_anxiety: float = 0.70
    alert_loneliness: float = 0.60


@dataclass
class AlertLevelConfig:
    severe_single_threshold: float = 0.90
    severe_combined_threshold: float = 1.5
    moderate_single_threshold: float = 0.80
    duplicate_check_hours: int = 1
    auto_notify_guardian: bool = True


@dataclass
class LoggingConfig:
    level: str = "INFO"
    format: str = "%(asctime)s - %(name)s - %(levelname)s - %(process)d - %(message)s"
    file_enabled: bool = False
    file_path: Optional[str] = None
    max_file_size_mb: int = 100
    backup_count: int = 5


@dataclass
class TrainingConfig:
    epochs: int = 5
    learning_rate: float = 2e-5
    warmup_steps: int = 100
    weight_decay: float = 0.01
    max_grad_norm: float = 1.0
    eval_steps: int = 100
    save_steps: int = 500
    logging_steps: int = 50
    early_stopping_patience: int = 3
    early_stopping_threshold: float = 0.001


class ConfigurationManager:
    _instance: Optional['ConfigurationManager'] = None
    _config: Dict[str, Any] = {}
    _last_modified: float = 0
    _config_file: Optional[Path] = None

    def __new__(cls):
        if cls._instance is None:
            cls._instance = super().__new__(cls)
            cls._instance._initialize()
        return cls._instance

    def _initialize(self):
        self.model_config = ModelConfig()
        self.asr_config = ASRConfig()
        self.fusion_config = FusionConfig()
        self.cache_config = CacheConfig()
        self.threshold_config = ThresholdConfig()
        self.alert_level_config = AlertLevelConfig()
        self.logging_config = LoggingConfig()
        self.training_config = TrainingConfig()
        
        self._load_from_env()
        self._load_from_file()

    def _load_from_env(self):
        env_map = {
            "MODEL_NAME": ("model_config", "name"),
            "MODEL_PATH": ("model_config", "path"),
            "DEVICE": ("model_config", "device"),
            "MAX_LENGTH": ("model_config", "max_length"),
            "CONFIDENCE_THRESHOLD": ("model_config", "confidence_threshold"),
            "FINETUNED_PATH": ("model_config", "finetuned_path"),
            "ENABLE_FINETUNED": ("model_config", "enable_finetuned"),
            "ASR_ENABLED": ("asr_config", "enabled"),
            "ASR_MODEL": ("asr_config", "model_name"),
            "CACHE_ENABLED": ("cache_config", "enabled"),
            "CACHE_BACKEND": ("cache_config", "backend"),
            "CACHE_TTL_SECONDS": ("cache_config", "ttl_seconds"),
            "CACHE_MAX_SIZE": ("cache_config", "max_size"),
            "REDIS_URL": ("cache_config", "redis_url"),
            "THRESHOLD_DEPRESSION": ("threshold_config", "depression"),
            "THRESHOLD_ANXIETY": ("threshold_config", "anxiety"),
            "THRESHOLD_LONELINESS": ("threshold_config", "loneliness"),
            "THRESHOLD_HAPPINESS": ("threshold_config", "happiness"),
            "ALERT_DEPRESSION": ("threshold_config", "alert_depression"),
            "ALERT_ANXIETY": ("threshold_config", "alert_anxiety"),
            "ALERT_LONELINESS": ("threshold_config", "alert_loneliness"),
            "LOG_LEVEL": ("logging_config", "level"),
            "TRAINING_EPOCHS": ("training_config", "epochs"),
            "LEARNING_RATE": ("training_config", "learning_rate"),
        }

        for env_key, (config_attr, field_name) in env_map.items():
            value = os.getenv(env_key)
            if value is not None:
                try:
                    config_obj = getattr(self, config_attr)
                    current_value = getattr(config_obj, field_name)
                    if isinstance(current_value, bool):
                        setattr(config_obj, field_name, value.lower() in ("true", "1", "yes"))
                    elif isinstance(current_value, int):
                        setattr(config_obj, field_name, int(value))
                    elif isinstance(current_value, float):
                        setattr(config_obj, field_name, float(value))
                    else:
                        setattr(config_obj, field_name, value)
                    logger.info(f"从环境变量加载配置: {env_key}={value}")
                except Exception as e:
                    logger.warning(f"解析环境变量失败 {env_key}: {e}")

    def _load_from_file(self):
        config_paths = [
            Path("./config.json"),
            Path("./config.yaml"),
            Path("./config.yml"),
            Path("../config/config.json"),
            Path(os.getenv("CONFIG_FILE", "")),
        ]

        for config_path in config_paths:
            if config_path and config_path.exists():
                try:
                    self._config_file = config_path
                    self._last_modified = config_path.stat().st_mtime
                    
                    if config_path.suffix == ".json":
                        with open(config_path, "r", encoding="utf-8") as f:
                            config_data = json.load(f)
                        self._apply_config_dict(config_data)
                        logger.info(f"从配置文件加载配置: {config_path}")
                        break
                except Exception as e:
                    logger.warning(f"加载配置文件失败 {config_path}: {e}")

    def _apply_config_dict(self, config_data: Dict[str, Any]):
        mappings = {
            "model": ("model_config", ModelConfig),
            "asr": ("asr_config", ASRConfig),
            "fusion": ("fusion_config", FusionConfig),
            "cache": ("cache_config", CacheConfig),
            "threshold": ("threshold_config", ThresholdConfig),
            "alert_level": ("alert_level_config", AlertLevelConfig),
            "logging": ("logging_config", LoggingConfig),
            "training": ("training_config", TrainingConfig),
        }

        for key, (attr_name, config_class) in mappings.items():
            if key in config_data:
                try:
                    config_obj = getattr(self, attr_name)
                    for field_name, value in config_data[key].items():
                        if hasattr(config_obj, field_name):
                            setattr(config_obj, field_name, value)
                    logger.info(f"应用配置: {key}")
                except Exception as e:
                    logger.warning(f"应用配置失败 {key}: {e}")

    def reload_if_changed(self) -> bool:
        if self._config_file and self._config_file.exists():
            current_mtime = self._config_file.stat().st_mtime
            if current_mtime > self._last_modified:
                logger.info("检测到配置文件变化，重新加载...")
                self._load_from_file()
                return True
        return False

    def get_all_config(self) -> Dict[str, Any]:
        return {
            "model": {
                "name": self.model_config.name,
                "path": self.model_config.path,
                "max_length": self.model_config.max_length,
                "batch_size": self.model_config.batch_size,
                "device": self.model_config.device,
                "confidence_threshold": self.model_config.confidence_threshold,
                "enable_finetuned": self.model_config.enable_finetuned,
                "finetuned_path": self.model_config.finetuned_path,
            },
            "asr": {
                "enabled": self.asr_config.enabled,
                "model_name": self.asr_config.model_name,
                "language": self.asr_config.language,
            },
            "fusion": {
                "enabled": self.fusion_config.enabled,
                "text_weight": self.fusion_config.text_weight,
                "voice_weight": self.fusion_config.voice_weight,
            },
            "cache": {
                "enabled": self.cache_config.enabled,
                "backend": self.cache_config.backend,
                "ttl_seconds": self.cache_config.ttl_seconds,
            },
            "threshold": {
                "depression": self.threshold_config.depression,
                "anxiety": self.threshold_config.anxiety,
                "loneliness": self.threshold_config.loneliness,
                "happiness": self.threshold_config.happiness,
                "alert_depression": self.threshold_config.alert_depression,
                "alert_anxiety": self.threshold_config.alert_anxiety,
                "alert_loneliness": self.threshold_config.alert_loneliness,
            },
            "alert_level": {
                "severe_single_threshold": self.alert_level_config.severe_single_threshold,
                "moderate_single_threshold": self.alert_level_config.moderate_single_threshold,
                "duplicate_check_hours": self.alert_level_config.duplicate_check_hours,
                "auto_notify_guardian": self.alert_level_config.auto_notify_guardian,
            },
        }

    def update_threshold(self, emotion_type: str, value: float) -> bool:
        valid_types = ["depression", "anxiety", "loneliness", "happiness", 
                       "alert_depression", "alert_anxiety", "alert_loneliness"]
        if emotion_type in valid_types and 0 <= value <= 1:
            setattr(self.threshold_config, emotion_type, value)
            logger.info(f"更新阈值: {emotion_type}={value}")
            return True
        return False


config_manager = ConfigurationManager()

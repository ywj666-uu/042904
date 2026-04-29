"""
模型管理器 - 负责模型加载、保存、热更新和推理
"""
import os
import json
import shutil
import hashlib
from pathlib import Path
from typing import Optional, Dict, Any, List, Tuple, Callable
from dataclasses import dataclass
from datetime import datetime
import logging
import threading

logger = logging.getLogger(__name__)

try:
    import torch
    import torch.nn as nn
    from transformers import (
        AutoTokenizer,
        AutoModelForSequenceClassification,
        AutoConfig,
        PreTrainedModel,
        PreTrainedTokenizer
    )
    HAS_TRANSFORMERS = True
except ImportError:
    HAS_TRANSFORMERS = False
    logger.warning("Transformers库未安装，将使用备用方案")


@dataclass
class ModelInfo:
    name: str
    path: str
    version: str
    is_finetuned: bool
    num_labels: int
    label_names: List[str]
    created_at: datetime
    metrics: Dict[str, float] = None
    hash: str = ""
    
    def __post_init__(self):
        if self.metrics is None:
            self.metrics = {}


class ModelLoadError(Exception):
    """模型加载异常"""
    pass


class ModelNotAvailableError(Exception):
    """模型不可用异常"""
    pass


class ElderlyEmotionModel(nn.Module):
    def __init__(self, base_model: PreTrainedModel, num_labels: int, dropout_rate: float = 0.1):
        super().__init__()
        self.base_model = base_model
        self.num_labels = num_labels
        self.dropout = nn.Dropout(dropout_rate)
        self.classifier = nn.Linear(base_model.config.hidden_size, num_labels)
        self.sigmoid = nn.Sigmoid()

    def forward(self, input_ids, attention_mask, labels=None):
        outputs = self.base_model(input_ids=input_ids, attention_mask=attention_mask)
        pooled_output = outputs.pooler_output
        pooled_output = self.dropout(pooled_output)
        logits = self.classifier(pooled_output)
        probabilities = self.sigmoid(logits)
        
        loss = None
        if labels is not None:
            loss_fct = nn.BCELoss()
            loss = loss_fct(probabilities.view(-1), labels.view(-1))
        
        return {"loss": loss, "logits": logits, "probabilities": probabilities}


class ModelManager:
    _instance: Optional['ModelManager'] = None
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
        self.config = config_manager
        
        self.model: Optional[ElderlyEmotionModel] = None
        self.tokenizer: Optional[PreTrainedTokenizer] = None
        self.model_info: Optional[ModelInfo] = None
        self.is_loaded: bool = False
        
        self._fallback_handler: Optional[Callable] = None
        self._on_model_updated: List[Callable] = []

    def register_fallback_handler(self, handler: Callable):
        self._fallback_handler = handler
        logger.info("已注册备用处理器")

    def register_update_callback(self, callback: Callable):
        self._on_model_updated.append(callback)
        logger.info("已注册模型更新回调")

    def _notify_model_updated(self):
        for callback in self._on_model_updated:
            try:
                callback(self.model_info)
            except Exception as e:
                logger.error(f"模型更新回调执行失败: {e}")

    def load_model(self, force_reload: bool = False) -> Tuple[bool, str]:
        if self.is_loaded and not force_reload:
            return True, "模型已加载"

        if not HAS_TRANSFORMERS:
            msg = "Transformers库未安装，无法加载深度学习模型"
            logger.warning(msg)
            return False, msg

        try:
            model_config = self.config.model_config
            
            if model_config.enable_finetuned and model_config.finetuned_path:
                model_path = model_config.finetuned_path
                is_finetuned = True
                logger.info(f"尝试加载微调模型: {model_path}")
            else:
                model_path = model_config.name
                is_finetuned = False
                logger.info(f"加载基础模型: {model_path}")

            self.tokenizer = AutoTokenizer.from_pretrained(model_path)
            
            config = AutoConfig.from_pretrained(model_path)
            config.num_labels = model_config.num_labels
            config.id2label = {i: name for i, name in enumerate(model_config.label_names)}
            config.label2id = {name: i for i, name in enumerate(model_config.label_names)}

            base_model = AutoModelForSequenceClassification.from_pretrained(
                model_path,
                config=config,
                ignore_mismatched_sizes=True
            )

            self.model = ElderlyEmotionModel(
                base_model=base_model,
                num_labels=model_config.num_labels
            )

            self.model.to(model_config.device)
            self.model.eval()

            self.model_info = ModelInfo(
                name=model_config.name,
                path=model_path,
                version=self._generate_version(),
                is_finetuned=is_finetuned,
                num_labels=model_config.num_labels,
                label_names=model_config.label_names.copy(),
                created_at=datetime.now(),
                hash=self._compute_model_hash(model_path)
            )

            self.is_loaded = True
            self._notify_model_updated()
            
            msg = f"模型加载成功: {model_path} (device={model_config.device})"
            logger.info(msg)
            return True, msg

        except Exception as e:
            msg = f"模型加载失败: {e}"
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
            
            if self.tokenizer is not None:
                del self.tokenizer
                self.tokenizer = None

            if HAS_TRANSFORMERS:
                import gc
                gc.collect()
                if torch.cuda.is_available():
                    torch.cuda.empty_cache()

            self.is_loaded = False
            self.model_info = None
            logger.info("模型已卸载")

        except Exception as e:
            logger.error(f"模型卸载失败: {e}")

    def predict(self, text: str) -> Dict[str, Any]:
        if not self.is_loaded:
            if self._fallback_handler:
                logger.warning("模型未加载，使用备用处理器")
                return self._fallback_handler(text)
            raise ModelNotAvailableError("模型未加载且无备用处理器")

        try:
            model_config = self.config.model_config
            device = model_config.device

            inputs = self.tokenizer(
                text,
                truncation=True,
                max_length=model_config.max_length,
                padding="max_length",
                return_tensors="pt"
            )

            inputs = {k: v.to(device) for k, v in inputs.items()}

            with torch.no_grad():
                outputs = self.model(**inputs)
                probabilities = outputs["probabilities"][0].cpu().numpy()

            label_names = model_config.label_names
            result = {
                "scores": {label: float(probabilities[i]) for i, label in enumerate(label_names)},
                "confidence": float(max(probabilities)),
                "model_info": {
                    "name": self.model_info.name,
                    "version": self.model_info.version,
                    "is_finetuned": self.model_info.is_finetuned
                }
            }

            return result

        except Exception as e:
            logger.error(f"模型推理失败: {e}")
            if self._fallback_handler:
                return self._fallback_handler(text)
            raise

    def predict_batch(self, texts: List[str]) -> List[Dict[str, Any]]:
        if not self.is_loaded:
            if self._fallback_handler:
                return [self._fallback_handler(text) for text in texts]
            raise ModelNotAvailableError("模型未加载且无备用处理器")

        try:
            model_config = self.config.model_config
            device = model_config.device
            batch_size = model_config.batch_size

            all_results = []
            for i in range(0, len(texts), batch_size):
                batch_texts = texts[i:i + batch_size]
                
                inputs = self.tokenizer(
                    batch_texts,
                    truncation=True,
                    max_length=model_config.max_length,
                    padding="max_length",
                    return_tensors="pt"
                )

                inputs = {k: v.to(device) for k, v in inputs.items()}

                with torch.no_grad():
                    outputs = self.model(**inputs)
                    probabilities = outputs["probabilities"].cpu().numpy()

                label_names = model_config.label_names
                for probs in probabilities:
                    all_results.append({
                        "scores": {label: float(probs[j]) for j, label in enumerate(label_names)},
                        "confidence": float(max(probs)),
                    })

            return all_results

        except Exception as e:
            logger.error(f"批量推理失败: {e}")
            if self._fallback_handler:
                return [self._fallback_handler(text) for text in texts]
            raise

    def save_finetuned_model(self, save_path: str, metrics: Dict[str, float] = None) -> bool:
        if not self.is_loaded:
            logger.error("没有已加载的模型可保存")
            return False

        try:
            path = Path(save_path)
            path.parent.mkdir(parents=True, exist_ok=True)

            if path.exists():
                backup_path = path.with_suffix(f".{datetime.now().strftime('%Y%m%d_%H%M%S')}.backup")
                shutil.move(str(path), str(backup_path))
                logger.info(f"旧模型已备份: {backup_path}")

            self.tokenizer.save_pretrained(str(path))
            self.model.base_model.save_pretrained(str(path))

            model_info = {
                "name": self.model_info.name,
                "version": self._generate_version(),
                "finetuned_at": datetime.now().isoformat(),
                "label_names": self.config.model_config.label_names,
                "metrics": metrics or {}
            }

            info_path = path / "model_info.json"
            with open(info_path, "w", encoding="utf-8") as f:
                json.dump(model_info, f, ensure_ascii=False, indent=2)

            logger.info(f"微调模型已保存: {save_path}")
            return True

        except Exception as e:
            logger.error(f"保存微调模型失败: {e}")
            return False

    def hot_reload_model(self, new_path: str) -> Tuple[bool, str]:
        """热更新模型 - 加载新模型后无缝切换"""
        logger.info(f"开始热更新模型: {new_path}")

        if not HAS_TRANSFORMERS:
            return False, "Transformers库不可用"

        try:
            temp_model_info = self.config.model_config
            original_path = temp_model_info.finetuned_path
            
            temp_model_info.finetuned_path = new_path
            temp_model_info.enable_finetuned = True

            success, message = self.load_model(force_reload=True)
            
            if not success:
                temp_model_info.finetuned_path = original_path
                if original_path:
                    self.load_model(force_reload=True)
                return False, message

            return True, f"模型热更新成功: {new_path}"

        except Exception as e:
            msg = f"热更新失败: {e}"
            logger.error(msg)
            return False, msg

    def get_model_status(self) -> Dict[str, Any]:
        return {
            "is_loaded": self.is_loaded,
            "model_info": {
                "name": self.model_info.name if self.model_info else None,
                "path": self.model_info.path if self.model_info else None,
                "version": self.model_info.version if self.model_info else None,
                "is_finetuned": self.model_info.is_finetuned if self.model_info else False,
                "created_at": self.model_info.created_at.isoformat() if self.model_info else None,
            } if self.model_info else None,
            "device": self.config.model_config.device if HAS_TRANSFORMERS else None,
            "has_transformers": HAS_TRANSFORMERS,
            "has_fallback_handler": self._fallback_handler is not None,
        }

    def _generate_version(self) -> str:
        return datetime.now().strftime("%Y%m%d_%H%M%S")

    def _compute_model_hash(self, path: str) -> str:
        try:
            model_path = Path(path)
            if model_path.exists():
                hasher = hashlib.md5()
                for f in sorted(model_path.glob("*.bin")):
                    hasher.update(f.read_bytes())
                return hasher.hexdigest()[:16]
        except Exception:
            pass
        return "unknown"


model_manager = ModelManager()

import os
from typing import List, Optional
from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    app_name: str = "Silver Guardian NLP Service"
    version: str = "1.0.0"
    debug: bool = False
    
    model_name: str = "hfl/chinese-roberta-wwm-ext"
    sentiment_model_name: str = "hfl/chinese-roberta-wwm-ext"
    use_finetuned_model: bool = False
    finetuned_model_path: Optional[str] = None
    
    max_length: int = 512
    batch_size: int = 8
    device: str = "cpu"
    
    threshold_depression: float = 0.7
    threshold_anxiety: float = 0.6
    threshold_loneliness: float = 0.5
    threshold_happiness: float = 0.5
    
    enable_cache: bool = True
    cache_ttl_seconds: int = 86400
    cache_max_size: int = 10000
    
    asr_model: str = "openai/whisper-small"
    enable_asr: bool = True
    
    class Config:
        env_file = ".env"
        extra = "ignore"


settings = Settings()

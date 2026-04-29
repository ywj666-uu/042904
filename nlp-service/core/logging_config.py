"""
增强的日志记录与异常处理模块 - 为每个分析步骤添加详细日志、分级异常处理、优雅降级机制
"""
import sys
import os
import json
import logging
import traceback
from pathlib import Path
from typing import Optional, Dict, Any, Callable, List, Tuple
from dataclasses import dataclass, asdict
from datetime import datetime, timedelta
from enum import Enum
from contextlib import contextmanager
import threading
import functools


class LogLevel(Enum):
    DEBUG = 10
    INFO = 20
    WARNING = 30
    ERROR = 40
    CRITICAL = 50


class ErrorCategory(Enum):
    CONFIG_ERROR = "config_error"
    MODEL_ERROR = "model_error"
    DATA_ERROR = "data_error"
    NETWORK_ERROR = "network_error"
    SERVICE_ERROR = "service_error"
    VALIDATION_ERROR = "validation_error"
    UNKNOWN_ERROR = "unknown_error"


class ErrorSeverity(Enum):
    LOW = "low"
    MEDIUM = "medium"
    HIGH = "high"
    CRITICAL = "critical"


@dataclass
class ErrorInfo:
    error_type: str
    error_category: ErrorCategory
    error_severity: ErrorSeverity
    message: str
    traceback: Optional[str] = None
    context: Optional[Dict[str, Any]] = None
    timestamp: datetime = None
    can_recover: bool = True
    retry_count: int = 0
    max_retries: int = 3

    def __post_init__(self):
        if self.timestamp is None:
            self.timestamp = datetime.now()
        if self.context is None:
            self.context = {}

    def to_dict(self) -> Dict[str, Any]:
        return {
            "error_type": self.error_type,
            "error_category": self.error_category.value,
            "error_severity": self.error_severity.value,
            "message": self.message,
            "traceback": self.traceback,
            "context": self.context,
            "timestamp": self.timestamp.isoformat() if self.timestamp else None,
            "can_recover": self.can_recover,
            "retry_count": self.retry_count,
            "max_retries": self.max_retries,
        }


@dataclass
class AnalysisStep:
    step_name: str
    step_description: str
    start_time: datetime
    end_time: Optional[datetime] = None
    duration_ms: float = 0.0
    status: str = "pending"
    result_summary: Optional[str] = None
    error_info: Optional[ErrorInfo] = None
    metrics: Dict[str, Any] = None

    def __post_init__(self):
        if self.metrics is None:
            self.metrics = {}

    def to_dict(self) -> Dict[str, Any]:
        return {
            "step_name": self.step_name,
            "step_description": self.step_description,
            "start_time": self.start_time.isoformat(),
            "end_time": self.end_time.isoformat() if self.end_time else None,
            "duration_ms": self.duration_ms,
            "status": self.status,
            "result_summary": self.result_summary,
            "error_info": self.error_info.to_dict() if self.error_info else None,
            "metrics": self.metrics,
        }


@dataclass
class AnalysisTrace:
    trace_id: str
    request_id: Optional[str]
    user_id: Optional[str]
    source: str
    start_time: datetime
    steps: List[AnalysisStep] = None
    overall_status: str = "pending"
    total_duration_ms: float = 0.0
    final_result: Optional[Dict[str, Any]] = None
    errors: List[ErrorInfo] = None
    metadata: Dict[str, Any] = None

    def __post_init__(self):
        if self.steps is None:
            self.steps = []
        if self.errors is None:
            self.errors = []
        if self.metadata is None:
            self.metadata = {}

    def add_step(self, step: AnalysisStep):
        self.steps.append(step)

    def add_error(self, error: ErrorInfo):
        self.errors.append(error)

    def to_dict(self) -> Dict[str, Any]:
        return {
            "trace_id": self.trace_id,
            "request_id": self.request_id,
            "user_id": self.user_id,
            "source": self.source,
            "start_time": self.start_time.isoformat(),
            "steps": [s.to_dict() for s in self.steps],
            "overall_status": self.overall_status,
            "total_duration_ms": self.total_duration_ms,
            "final_result": self.final_result,
            "errors": [e.to_dict() for e in self.errors],
            "metadata": self.metadata,
        }


class FallbackStrategy(Enum):
    NONE = "none"
    USE_CACHE = "use_cache"
    USE_BACKUP_MODEL = "use_backup_model"
    USE_KEYWORD_BASED = "use_keyword_based"
    RETURN_DEFAULT = "return_default"


@dataclass
class FallbackConfig:
    strategy: FallbackStrategy = FallbackStrategy.USE_KEYWORD_BASED
    enabled: bool = True
    max_retries: int = 2
    retry_delay_ms: int = 100
    default_result: Optional[Dict[str, Any]] = None


class EnhancedLogger:
    _instance: Optional['EnhancedLogger'] = None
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
        logging_config = config_manager.logging_config
        
        self.log_dir = Path(logging_config.log_dir)
        self.log_dir.mkdir(parents=True, exist_ok=True)
        
        self.level = getattr(logging, logging_config.level.upper(), logging.INFO)
        self.enable_file = logging_config.enable_file
        self.max_file_size = logging_config.max_file_size
        self.max_backup_files = logging_config.max_backup_files
        
        self._traces: Dict[str, AnalysisTrace] = {}
        self._current_trace: Optional[AnalysisTrace] = None
        self._trace_lock = threading.Lock()

        self._setup_logger()

    def _setup_logger(self):
        self.logger = logging.getLogger("elderly_emotion_analysis")
        self.logger.setLevel(self.level)
        self.logger.handlers.clear()

        formatter = logging.Formatter(
            "%(asctime)s [%(levelname)s] [%(name)s] %(message)s",
            datefmt="%Y-%m-%d %H:%M:%S"
        )

        console_handler = logging.StreamHandler(sys.stdout)
        console_handler.setFormatter(formatter)
        console_handler.setLevel(self.level)
        self.logger.addHandler(console_handler)

        if self.enable_file:
            log_file = self.log_dir / "nlp_service.log"
            file_handler = logging.handlers.RotatingFileHandler(
                str(log_file),
                maxBytes=self.max_file_size,
                backupCount=self.max_backup_files,
                encoding="utf-8"
            )
            file_handler.setFormatter(formatter)
            file_handler.setLevel(self.level)
            self.logger.addHandler(file_handler)

        error_log_file = self.log_dir / "error.log"
        error_handler = logging.handlers.RotatingFileHandler(
            str(error_log_file),
            maxBytes=self.max_file_size,
            backupCount=self.max_backup_files,
            encoding="utf-8"
        )
        error_handler.setFormatter(formatter)
        error_handler.setLevel(logging.ERROR)
        self.logger.addHandler(error_handler)

    def debug(self, msg: str, extra: Dict[str, Any] = None):
        self.logger.debug(msg, extra=extra or {})

    def info(self, msg: str, extra: Dict[str, Any] = None):
        self.logger.info(msg, extra=extra or {})

    def warning(self, msg: str, extra: Dict[str, Any] = None):
        self.logger.warning(msg, extra=extra or {})

    def error(self, msg: str, extra: Dict[str, Any] = None):
        self.logger.error(msg, extra=extra or {})

    def critical(self, msg: str, extra: Dict[str, Any] = None):
        self.logger.critical(msg, extra=extra or {})

    def exception(self, msg: str, exc_info=None):
        self.logger.exception(msg, exc_info=exc_info)

    def start_trace(self, 
                    trace_id: Optional[str] = None,
                    request_id: Optional[str] = None,
                    user_id: Optional[str] = None,
                    source: str = "unknown") -> AnalysisTrace:
        import uuid
        
        if trace_id is None:
            trace_id = str(uuid.uuid4())

        trace = AnalysisTrace(
            trace_id=trace_id,
            request_id=request_id,
            user_id=user_id,
            source=source,
            start_time=datetime.now()
        )

        with self._trace_lock:
            self._traces[trace_id] = trace
            self._current_trace = trace

        self.info(f"Trace started: trace_id={trace_id}, source={source}")
        return trace

    def end_trace(self, 
                  trace_id: Optional[str] = None,
                  status: str = "completed",
                  final_result: Optional[Dict[str, Any]] = None,
                  save_to_file: bool = True) -> AnalysisTrace:
        trace = None
        
        if trace_id:
            trace = self._traces.get(trace_id)
        elif self._current_trace:
            trace = self._current_trace
        
        if not trace:
            self.warning("No active trace to end")
            return None

        end_time = datetime.now()
        trace.total_duration_ms = (end_time - trace.start_time).total_seconds() * 1000
        trace.overall_status = status
        trace.final_result = final_result

        with self._trace_lock:
            if trace_id in self._traces:
                del self._traces[trace_id]
            if self._current_trace == trace:
                self._current_trace = None

        if save_to_file:
            self._save_trace(trace)

        self.info(f"Trace ended: trace_id={trace.trace_id}, "
                  f"status={status}, duration={trace.total_duration_ms:.2f}ms")

        return trace

    def _save_trace(self, trace: AnalysisTrace):
        try:
            trace_dir = self.log_dir / "traces"
            trace_dir.mkdir(exist_ok=True)
            
            date_str = datetime.now().strftime("%Y%m%d")
            trace_file = trace_dir / f"trace_{date_str}.jsonl"

            with open(trace_file, "a", encoding="utf-8") as f:
                f.write(json.dumps(trace.to_dict(), ensure_ascii=False) + "\n")

        except Exception as e:
            self.warning(f"Failed to save trace: {e}")

    @contextmanager
    def trace_step(self, 
                   step_name: str,
                   step_description: str = "",
                   context: Dict[str, Any] = None):
        if not self._current_trace:
            yield
            return

        step = AnalysisStep(
            step_name=step_name,
            step_description=step_description,
            start_time=datetime.now(),
            status="running"
        )
        
        if context:
            step.metrics.update(context)

        self.info(f"Step started: {step_name}")

        try:
            yield step
            
            step.end_time = datetime.now()
            step.duration_ms = (step.end_time - step.start_time).total_seconds() * 1000
            step.status = "completed"
            
            self.info(f"Step completed: {step_name}, duration={step.duration_ms:.2f}ms")

        except Exception as e:
            step.end_time = datetime.now()
            step.duration_ms = (step.end_time - step.start_time).total_seconds() * 1000
            step.status = "failed"
            
            error_info = ErrorInfo(
                error_type=type(e).__name__,
                error_category=self._categorize_error(e),
                error_severity=self._determine_severity(e),
                message=str(e),
                traceback=traceback.format_exc(),
                context=context or {}
            )
            
            step.error_info = error_info
            self._current_trace.add_error(error_info)
            
            self.error(f"Step failed: {step_name}, error={str(e)}")
            self.exception(f"Exception in step {step_name}")
            
            raise

        finally:
            self._current_trace.add_step(step)

    def _categorize_error(self, error: Exception) -> ErrorCategory:
        error_type = type(error).__name__
        
        if "config" in error_type.lower() or "configuration" in error_type.lower():
            return ErrorCategory.CONFIG_ERROR
        elif "model" in error_type.lower():
            return ErrorCategory.MODEL_ERROR
        elif "data" in error_type.lower() or "dataset" in error_type.lower():
            return ErrorCategory.DATA_ERROR
        elif "network" in error_type.lower() or "connection" in error_type.lower():
            return ErrorCategory.NETWORK_ERROR
        elif "validation" in error_type.lower() or "valid" in error_type.lower():
            return ErrorCategory.VALIDATION_ERROR
        elif "service" in error_type.lower() or "api" in error_type.lower():
            return ErrorCategory.SERVICE_ERROR
        
        return ErrorCategory.UNKNOWN_ERROR

    def _determine_severity(self, error: Exception) -> ErrorSeverity:
        error_type = type(error).__name__
        
        if "model" in error_type.lower() and "load" in error_type.lower():
            return ErrorSeverity.HIGH
        elif "network" in error_type.lower() or "connection" in error_type.lower():
            return ErrorSeverity.MEDIUM
        elif "validation" in error_type.lower():
            return ErrorSeverity.LOW
        
        return ErrorSeverity.MEDIUM

    def get_current_trace(self) -> Optional[AnalysisTrace]:
        return self._current_trace

    def get_trace_by_id(self, trace_id: str) -> Optional[AnalysisTrace]:
        return self._traces.get(trace_id)


class ErrorHandler:
    _instance: Optional['ErrorHandler'] = None

    def __new__(cls):
        if cls._instance is None:
            cls._instance = super().__new__(cls)
            cls._instance._initialized = False
        return cls._instance

    def __init__(self):
        if self._initialized:
            return
        self._initialized = True
        
        self.logger = EnhancedLogger()
        self._fallback_handlers: Dict[FallbackStrategy, Callable] = {}
        self._error_history: List[ErrorInfo] = []
        self._max_history = 1000

    def register_fallback_handler(self, strategy: FallbackStrategy, handler: Callable):
        self._fallback_handlers[strategy] = handler
        self.logger.info(f"Registered fallback handler for strategy: {strategy.value}")

    def handle_error(self,
                     error: Exception,
                     context: Dict[str, Any] = None,
                     fallback_config: FallbackConfig = None) -> Tuple[Optional[Any], bool]:
        if fallback_config is None:
            fallback_config = FallbackConfig()

        error_info = ErrorInfo(
            error_type=type(error).__name__,
            error_category=self.logger._categorize_error(error),
            error_severity=self.logger._determine_severity(error),
            message=str(error),
            traceback=traceback.format_exc(),
            context=context or {},
            max_retries=fallback_config.max_retries
        )

        with threading.Lock():
            self._error_history.append(error_info)
            if len(self._error_history) > self._max_history:
                self._error_history = self._error_history[-self._max_history:]

        self.logger.error(f"Error handled: {error_info.error_type} - {error_info.message}")

        if not fallback_config.enabled:
            return None, False

        if fallback_config.strategy == FallbackStrategy.NONE:
            return None, False

        if error_info.retry_count < error_info.max_retries:
            error_info.retry_count += 1
            self.logger.info(f"Retry attempt {error_info.retry_count}/{error_info.max_retries}")
            return None, True

        result = self._execute_fallback(fallback_config, context)
        return result, False

    def _execute_fallback(self,
                          fallback_config: FallbackConfig,
                          context: Dict[str, Any]) -> Optional[Any]:
        strategy = fallback_config.strategy
        self.logger.info(f"Executing fallback strategy: {strategy.value}")

        if strategy == FallbackStrategy.RETURN_DEFAULT:
            self.logger.info("Using default result as fallback")
            return fallback_config.default_result

        if strategy in self._fallback_handlers:
            try:
                handler = self._fallback_handlers[strategy]
                result = handler(context)
                self.logger.info(f"Fallback strategy {strategy.value} executed successfully")
                return result
            except Exception as e:
                self.logger.error(f"Fallback handler failed: {e}")

        if fallback_config.default_result is not None:
            self.logger.info("Using default result as final fallback")
            return fallback_config.default_result

        self.logger.warning("No fallback handler available and no default result")
        return None

    def get_error_stats(self, window_hours: int = 24) -> Dict[str, Any]:
        from collections import defaultdict
        
        cutoff_time = datetime.now() - timedelta(hours=window_hours)
        
        category_counts = defaultdict(int)
        severity_counts = defaultdict(int)
        recent_errors = []

        for error in self._error_history:
            if error.timestamp >= cutoff_time:
                category_counts[error.error_category.value] += 1
                severity_counts[error.error_severity.value] += 1
                recent_errors.append(error)

        return {
            "window_hours": window_hours,
            "total_errors": len(recent_errors),
            "by_category": dict(category_counts),
            "by_severity": dict(severity_counts),
            "critical_errors_count": severity_counts.get("critical", 0),
        }

    def clear_history(self):
        self._error_history.clear()
        self.logger.info("Error history cleared")


def log_step(step_name: str, step_description: str = ""):
    def decorator(func):
        @functools.wraps(func)
        def wrapper(*args, **kwargs):
            logger = EnhancedLogger()
            
            if logger.get_current_trace():
                with logger.trace_step(step_name, step_description):
                    return func(*args, **kwargs)
            else:
                return func(*args, **kwargs)
        
        return wrapper
    return decorator


def handle_error(fallback_strategy: FallbackStrategy = FallbackStrategy.USE_KEYWORD_BASED,
                 default_result: Dict[str, Any] = None,
                 max_retries: int = 2):
    def decorator(func):
        @functools.wraps(func)
        def wrapper(*args, **kwargs):
            error_handler = ErrorHandler()
            logger = EnhancedLogger()

            fallback_config = FallbackConfig(
                strategy=fallback_strategy,
                enabled=True,
                max_retries=max_retries,
                default_result=default_result
            )

            retry_count = 0
            while retry_count <= max_retries:
                try:
                    return func(*args, **kwargs)
                except Exception as e:
                    context = {
                        "function": func.__name__,
                        "args_count": len(args),
                        "kwargs_keys": list(kwargs.keys()),
                        "retry_count": retry_count
                    }

                    result, should_retry = error_handler.handle_error(
                        error=e,
                        context=context,
                        fallback_config=fallback_config
                    )

                    if should_retry:
                        retry_count += 1
                        import time
                        time.sleep(fallback_config.retry_delay_ms / 1000.0)
                        continue

                    if result is not None:
                        logger.warning(f"Using fallback result for {func.__name__}")
                        return result

                    raise

            return default_result

        return wrapper
    return decorator


logger = EnhancedLogger()
error_handler = ErrorHandler()

# 银发守护 NLP 情感分析微服务

基于 FastAPI 和 Hugging Face Transformers 的中文情感分析微服务，专为老年人心理健康检测优化。

## 功能特性

### 文本情感分析
- 使用 BERT-wwm/RoBERTa 等预训练中文模型
- 支持四种情感维度：抑郁倾向、焦虑倾向、孤独倾向、幸福倾向
- **智能否定词识别**：能理解"不用担心"、"不开心"等否定句
- 混合模式：Transformer模型 + 老年人专用关键词库
- 内置 LRU 缓存提升高频查询响应速度

### 语音情感分析（级联架构）
- **ASR自动语音识别**：使用 Whisper 模型将语音转文字
- **文本情感分析**：对转录结果进行情感分析
- **语音特征提取**：语速、音量、语调变化等声学特征
- 支持 URL 和文件上传两种方式

### 预警系统
- 可配置的情感阈值
- 自动检测潜在心理风险
- 返回预警建议

## 快速开始

### 环境要求
- Python 3.8+
- pip

### 安装依赖

```bash
cd nlp-service
pip install -r requirements.txt
```

### 运行服务

```bash
# 开发模式（热重载）
python main.py

# 或使用 uvicorn
uvicorn main:app --host 0.0.0.0 --port 8001 --reload
```

服务将在 http://localhost:8001 启动

### API 文档

启动后访问：
- Swagger UI: http://localhost:8001/docs
- ReDoc: http://localhost:8001/redoc

## API 使用示例

### 健康检查

```bash
curl http://localhost:8001/health
```

### 文本情感分析

```bash
curl -X POST http://localhost:8001/sentiment/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "text": "最近总是睡不着，担心孩子们的工作，感觉没人关心自己",
    "user_id": 1,
    "source_type": 1
  }'
```

**响应示例：**
```json
{
  "emotion_type": "negative",
  "depression_score": 0.75,
  "anxiety_score": 0.85,
  "loneliness_score": 0.70,
  "happiness_score": 0.10,
  "confidence": 0.82,
  "need_alert": true,
  "alert_message": "检测到潜在心理问题风险：焦虑倾向(得分0.85)、抑郁倾向(得分0.75)",
  "processing_time_ms": 156.23,
  "model_used": "hfl/chinese-roberta-wwm-ext",
  "cache_hit": false
}
```

### 批量文本分析

```bash
curl -X POST http://localhost:8001/sentiment/batch \
  -H "Content-Type: application/json" \
  -d '{
    "texts": [
      "今天和老朋友们下棋很开心",
      "最近总是失眠，心里不安"
    ]
  }'
```

### 语音情感分析

```bash
# 通过URL分析
curl -X POST http://localhost:8001/voice/analyze \
  -F "voice_url=http://example.com/voice.wav" \
  -F "language=zh"

# 上传文件分析
curl -X POST http://localhost:8001/voice/analyze \
  -F "file=@/path/to/voice.wav" \
  -F "language=zh"
```

## 配置说明

可以通过环境变量或 `.env` 文件配置：

```env
# 模型配置
MODEL_NAME=hfl/chinese-roberta-wwm-ext
SENTIMENT_MODEL_NAME=hfl/chinese-roberta-wwm-ext
DEVICE=cpu  # 或 cuda

# 阈值配置
THRESHOLD_DEPRESSION=0.7
THRESHOLD_ANXIETY=0.6
THRESHOLD_LONELINESS=0.5
THRESHOLD_HAPPINESS=0.5

# 缓存配置
ENABLE_CACHE=true
CACHE_TTL_SECONDS=86400
CACHE_MAX_SIZE=10000

# ASR配置
ASR_MODEL=openai/whisper-small
ENABLE_ASR=true
```

## 否定词识别示例

系统能够智能识别否定句，避免误判：

| 原文 | 传统关键词匹配 | 本系统（带否定识别） |
|------|---------------|-------------------|
| "我很孤独，没人陪" | 孤独得分高 ✓ | 孤独得分高 ✓ |
| "不用担心我，我很好" | 焦虑得分高 ✗ | 幸福得分高 ✓ |
| "不是不开心，只是一般" | 幸福得分低 ✗ | 中性情感 ✓ |
| "别想太多，没事的" | 焦虑得分可能高 ✗ | 中性/积极 ✓ |

## 与 Java 后端集成

在 Java 后端的 `application.yml` 中配置：

```yaml
emotion:
  nlp-service:
    mode: "hybrid"  # hybrid: 混合模式, python: 仅Python服务, keyword: 仅关键词
    python-service-url: "http://localhost:8001"
    timeout: 30000
    fallback-to-keyword: true  # Python服务不可用时回退到关键词匹配
    confidence-threshold: 0.7
```

## 推荐模型

| 模型名称 | 来源 | 说明 |
|---------|------|------|
| hfl/chinese-roberta-wwm-ext | 哈工大讯飞 | 推荐，综合效果好 |
| hfl/chinese-bert-wwm-ext | 哈工大讯飞 | BERT版本 |
| uer/roberta-base-chinese-cluecorpussmall | UER | 轻量快速 |
| IDEA-CCNL/Erlangshen-Roberta-110M-Sentiment | 封神榜 | 专门针对情感分类 |

## 生产环境部署

### 使用 Docker

```dockerfile
FROM python:3.9-slim

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

EXPOSE 8001
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8001"]
```

### 性能优化建议

1. **使用 GPU 加速**：设置 `DEVICE=cuda`
2. **启用缓存**：默认已启用，高频重复文本直接返回缓存
3. **批量接口**：大量文本使用 `/sentiment/batch`
4. **模型量化**：生产环境可使用量化模型减少内存占用

## 目录结构

```
nlp-service/
├── main.py              # FastAPI 主入口
├── config.py            # 配置管理
├── requirements.txt     # Python依赖
├── README.md           # 本文档
├── models/
│   ├── __init__.py
│   └── schemas.py       # Pydantic数据模型
└── services/
    ├── __init__.py
    ├── sentiment_service.py  # 情感分析核心逻辑
    └── voice_service.py      # 语音分析服务
```

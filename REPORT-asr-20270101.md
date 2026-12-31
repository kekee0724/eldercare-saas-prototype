# ASR 真识别报告（2027-01-01）

## 方案取舍
- 选本地 whisper.cpp 1.9.6（Homebrew，Apple M4 Metal）+ `ggml-large-v3-turbo-q5_0` 量化模型（547MB，不入库，存 `~/.eldercare-demo/models/`）：零费用、不绑卡、音频不出 Mac。
- 对比 faster-whisper：Apple Silicon 无 Metal、CPU int8，需 Python/CTranslate2 常驻服务；whisper.cpp 无 Python 依赖、进程级调用更适合当前 Java 后端。
- 云免费额度未采用：需注册/额度/音频出境，演示长期可用性不如本地。

## 接入
- 后端 `LocalWhisperAsrService`（`app.asr.enabled` / `ASR_*` 环境启用，未启用走 Noop 诚实不可用）：WAV 直转，m4a/aac 经 afconvert（macOS）或 ffmpeg 转 16kHz 单声道 WAV；串行闸门防并发抢占；60 秒超时杀进程；临时文件转写后删除；中文 `zh` + 健康词 prompt。
- 安伴 2.0.14：有系统识别优先系统识别；无系统识别录 m4a（16kHz AAC，最长 30 秒）上传 `/api/voice/asr`，转写成功自动查询，失败降级打字。

## 验证证据
- 本地 CLI：macOS 中文 TTS「帮我查一下上次量的血压」→ 转写逐字准确；首跑约 12.7s（含 Metal 编译），热跑约 1.3s。
- 公网接口：WAV 3.03s、m4a 4.81s，均返回 `asrAvailable=true`、transcript「帮我查一下上次量的血压」。
- `scripts/python/voice_query_check.py --audio` 8 项 PASS，证据 `docs/evidence/scripts-tooling-20261231/python-voice-check.txt`。
- 后端全量测试 53/53 PASS（含 `LocalWhisperAsrServiceTest` 3 项）；Android `assembleDebug` BUILD SUCCESSFUL。

## 限制
- 整段录音转写，非流式实时字幕；并发串行排队，繁忙时等待。
- 真机麦克风录音效果待装 2.0.14 实测（本次为 TTS 合成语音 + 公网接口验证）。
- 模型文件与 whisper-cli 为 Mac 本机依赖，换机需重装并注入 `ASR_*` 环境。

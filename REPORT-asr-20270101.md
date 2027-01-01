# ASR 真识别报告（2027-01-01）

## 方案取舍
- 选本地 whisper.cpp 1.9.6（Homebrew，Apple M4 Metal）+ `ggml-large-v3-turbo-q5_0` 量化模型（547MB，不入库，存 `~/.eldercare-demo/models/`）：零费用、不绑卡、音频不出 Mac。
- 对比 faster-whisper：Apple Silicon 无 Metal、CPU int8，需 Python/CTranslate2 常驻服务；whisper.cpp 无 Python 依赖、进程级调用更适合当前 Java 后端。
- 云免费额度未采用：需注册/额度/音频出境，演示长期可用性不如本地。

## 接入
- 后端 `LocalWhisperAsrService`（`app.asr.enabled` / `ASR_*` 环境启用，未启用走 Noop 诚实不可用）：WAV 直转，m4a/aac 经 afconvert（macOS）或 ffmpeg 转 16kHz 单声道 WAV；串行闸门防并发抢占；60 秒超时杀进程；临时文件转写后删除；中文 `zh` + 健康词 prompt。
- 安伴 2.0.14：有系统识别优先系统识别；无系统识别录 m4a（16kHz AAC，最长 30 秒）上传 `/api/voice/asr`，转写成功自动查询，失败降级打字。

## 实测录屏（2027-01-01 09:24–09:27）
- 证据目录：`docs/evidence/asr-live-20270101/`（录屏 `asr-live-demo-20270101.mp4`，21.7 秒 / 1280×797；页面 `asr-live.html`；关键帧 `frames/`；说明 `evidence.txt`）。
- 链路：Chromium 159 无头 + 伪麦克风设备注入真实 WAV（`say` 合成中文语音「帮我查一下上次量的血压」）→ 页面 `getUserMedia` 采集 6.0 秒 → 编码 WAV 184.0 KB → 公网 `POST /api/voice/asr` 返回 `asrAvailable=true`、`transcript="帮我查一下上次量的血压"`（上传+转写 7086 ms）→ `POST /api/voice/query` 返回 `intent=LATEST_BLOOD_PRESSURE`、`engine=deepseek-intent-and-answer`、回答「您最近一次血压是138比86毫米汞柱，测量时间是2026年12月31日凌晨2点40分。」（2034 ms）。
- 录屏内可见状态：录音中（6.0s 计时 + 波形）→ 录音完成·正在上传公网 /api/voice/asr → 转写文本 → AI 回答 → 实测完成。
- 费用：未绑卡、未开通/未调用任何付费服务；ASR 为本机免费模型；无云额度账户，积分/额度读取不到（如实标注）。

## 验证证据
- 本地 CLI：macOS 中文 TTS「帮我查一下上次量的血压」→ 转写逐字准确；首跑约 12.7s（含 Metal 编译），热跑约 1.3s。
- 公网接口：WAV 3.03s、m4a 4.81s，均返回 `asrAvailable=true`、transcript「帮我查一下上次量的血压」。
- `scripts/python/voice_query_check.py --audio` 8 项 PASS，证据 `docs/evidence/scripts-tooling-20261231/python-voice-check.txt`。
- 后端全量测试 53/53 PASS（含 `LocalWhisperAsrServiceTest` 3 项）；Android `assembleDebug` BUILD SUCCESSFUL。

## 限制
- 整段录音转写，非流式实时字幕；并发串行排队，繁忙时等待。
- 本次录屏为「浏览器实测台 + Chromium 伪麦克风注入真实 WAV」，非产品原生界面、非真人对着麦克风说话；调用的仍是公网真实接口与同一后端 whisper。
- Android 模拟器补充实测：AOSP 35 arm64 镜像（无 GMS/无系统语音识别）安装安伴 2.0.14，已走通「浏览页 → AI 语音查数据 → 手机号+验证码 → 选机构 → 语音页 → 点我说话 → 正在录音 → 完成 → 真实上传 /api/voice/asr」；但模拟器虚拟声卡未接宿主音频输入（`tinycap` 实测 rms≈5/32768 静音，`-audio coreaudio`、Oray 虚拟声卡回环、物理声学路径、窗口模式均无效），服务端对静音产生幻觉文本（「谢谢」等），无法在模拟器完成「说一句→转写正确」；真机麦克风录音效果待有真机后实测。
- 模型文件与 whisper-cli 为 Mac 本机依赖，换机需重装并注入 `ASR_*` 环境。

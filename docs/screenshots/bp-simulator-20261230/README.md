# 安伴 · 模拟血压计 App 截图预览清单（2026-12-30）

本目录按第 6) 条汇总模拟血压计 App 的界面预览与公网实拍截图。**逐张标注「实拍 / 渲染」，不冒充模拟器或真机实拍**：

- **渲染**：本机无 Android 模拟器与 `adb`（`adb not found`、`NO_DEVICES`），App 界面图按 `android-bp-simulator/` 的 Kotlin + Jetpack Compose / Material3 视觉令牌渲染，可编辑预览稿同步入仓；其中主界面/结果屏配合**公网真实接口联调数据**（老人/设备目录、上报与回读结果），倒计时屏只读公网目录，不写演示库。
- **公网实拍**：通过无头 Chrome 直接访问 `https://eldercare.0520888.xyz/` 对应页面截取，是真实线上页面，不是 APK 运行结果。
- **图标状态**：全目录已统一换用 **Gemini 定版横排屋檐安伴图标**（`docs/design/anban-icon-gemini-horizontal-eave.jpg` 派生，SHA-256 `1e35e2b4...`）；旧 Grok 竖排图标与哈希引用已清零。2026-12-31 按定版重截含旧图标的 6 张（01/02/03/04/06/07）；05 下载卡不含旧图标，保留原阶段实拍。

| 文件 | 内容 | 尺寸 | 标注 | 数据来源与生成脚本 |
|---|---|---|---|---|
| `01-main-sliders-presets.png` | 主界面：适老 LCD 大数字、4 组异常预设、滑块 + ±2 步进 + 数字输入、范围提示、老人/设备目录与来源标注、MQTT/HTTP 模式说明、定时自动上报开关 | 500×1800 | **渲染**（按 Compose / Material3 视觉令牌；非模拟器实拍；Gemini 定版横排屋檐安伴图标） | 目录取自公网 `GET /api/users`（ELDER）与 `GET /api/iot/devices`；`deploy/capture-bp-simulator-preview.mjs`；可编辑稿 `docs/bp-simulator-preview.html` |
| `02-inflating-countdown.png` | 第一段「充气加压 3 秒」倒计时：圆环与进度条 70%、约 2 秒、取消按钮、测量中防重复点击与数值锁定提示 | 500×1320 | **渲染**（按 Compose / Material3 视觉令牌；非模拟器实拍；Gemini 定版横排屋檐安伴图标） | 「偏高 152/96/88」预设进入动画的瞬间；只读公网目录，零写操作；`deploy/capture-bp-countdown-preview.mjs`；可编辑稿 `docs/bp-simulator-countdown-preview.html` |
| `03-deflating-countdown.png` | 第二段「放气测量 2 秒」倒计时：圆环与进度条 90%、约 1 秒、取消按钮与锁定提示 | 500×1320 | **渲染**（按 Compose / Material3 视觉令牌；非模拟器实拍；Gemini 定版横排屋檐安伴图标） | 同上，`deploy/capture-bp-countdown-preview.mjs` |
| `04-report-success-result.png` | 上报成功结果：投递路径、MQTT 主题、记录标记 `IOT:MQTT:BP-DEMO-002`、告警与「已通知家属（演示）」、最新血压与 AI 语音回读一致、「AI 回答」+「AI 生成说明：」 | 500×1800 | **渲染 + 真接口联调**（非模拟器实拍；Gemini 定版横排屋檐安伴图标） | 按公网 `/iot-api/device/heartbeat` → `/iot-api/device/report`（`protocol=MQTT`，仅老人 #4 / `BP-DEMO-002` / `152/96/88`）与 `/api/health/elder/4/latest-blood-pressure`、`/api/voice/query` 的真实回读渲染；`deploy/capture-bp-simulator-preview.mjs` |
| `05-download-bp-card.png` | 下载页 `/download/#bp-simulator` 新增独立 APK 卡：版本、大小、SHA-256、安装说明、与安伴机器人 App 关系说明、当时页面标注预览版待确认（本图不含旧图标，保留原阶段实拍） | 430×1200 | **公网实拍**（真实线上页面，非 APK 运行截图） | `https://eldercare.0520888.xyz/download/#bp-simulator`；`deploy/capture-bp-download-card.mjs` |
| `06-site-demo-entry.png` | 官网 `#demo` 演示入口「安伴健康 · 多指标模拟上报」直达链接，顶部导航为 Gemini 定版横排屋檐安伴图标 | 1440×900 | **公网实拍**（真实线上页面，非 APK 运行截图） | `https://eldercare.0520888.xyz/`；`deploy/capture-bp-download-card.mjs` |
| `07-icon-preview.png` | 安伴健康三方案图标对照，全部换用 Gemini 定版横排屋檐安伴图标 | 1180×760 | **渲染 · Gemini 定版横排屋檐安伴图标 · 非实拍** | `deploy/render-bp-simulator-icon-preview.mjs`；可编辑稿 `docs/bp-simulator-icon-preview.html` |

## 诚实边界

1. 本目录**没有** Android 模拟器或真机运行截图；4 张 App 界面图与图标对照图均为视觉令牌渲染，画面内已标注「按 Compose / Material3 视觉令牌渲染 · 非模拟器实拍 · Gemini 定版横排屋檐安伴图标」。
2. 主界面与结果屏中的老人姓名、设备 ID、血压数值与 AI 回答来自公网真实演示接口联调（不记录令牌，面试主链路老人 #1 最新血压仍为 `138/86`）；倒计时屏的 `152/96/88` 为「偏高」预设演示值，不是真实袖带测量。
3. 充气/放气动画、TTS 语音播报、失败重试与定时自动上报的真机交互仍待小乐安装 APK 实测，详见 `REPORT-bp-simulator-20261230.md` 第 7 节；告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。
4. 安伴机器人 App 的 `2.0.1` APK 字节与历史哈希未变；血压计展示图标与全站定版 Gemini 横排屋檐安伴图标一致。

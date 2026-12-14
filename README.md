# 看板娘 · 安卓桌面宠物 (Kanban Musume Desktop Pet)

![characters](docs/characters.png)

把博客 [blog.iorzn.com](https://blog.iorzn.com) 的看板娘们（GPT 娘、Gemini 娘、Grok 娘、Claude 娘、大肥鱼）搬到安卓手机桌面上：悬浮在桌面和任何 App 上层，能拖、能贴边、能换表情，还能语音/打字和她们聊天。

**下载 APK：** [kanbanmusume-pet.apk](https://blog.iorzn.com/downloads/kanbanmusume-pet.apk?v=1) ·  或见 [Releases](../../releases)

## 功能

- 悬浮桌宠（`TYPE_APPLICATION_OVERLAY` + 前台服务常驻通知，通知里有「停止」）
- 拖动到任意位置，松手自动贴边，位置会记住
- **单击**：打开聊天小面板——默认立刻开始语音识别，也可以打字
- **双击**：换表情 + 换姿势，并说一句角色台词；表情每 6 秒自动轮换，姿势每 9 秒轮换（可关）
- **长按**：菜单——聊天 / 换角色 / 大小（小中大）/ 转一圈（360° 转身图）/ 设置 / 隐藏 / 调试导出节点
- 回复显示在气泡里（长回复可滚动），并用系统 TTS 朗读（可关）

### 三种聊天方式（每个角色单独设置）

| 方式 | 说明 | 需要 |
|---|---|---|
| 直接打开 App | 点她就打开对应官方 App（ChatGPT / Gemini / Grok / Claude），尽量进语音/助手入口 | 装好官方 App |
| 免费模式（模拟操作，实验） | 无障碍服务替你在官方 App 里填字、点发送、等回复读完，再把回复带回气泡；支持的手机优先用小窗打开，完成后自动返回 | 官方 App 已登录 + 开启无障碍 |
| API | 用自己的 Key 直接调用：OpenAI 兼容（OpenAI / xAI / DeepSeek / 中转站）、Google Gemini、Anthropic Claude。AI 会返回 `{"text","face","pose"}` 自己挑表情和姿势 | 自己的 API Key |

默认：开了无障碍就是「免费模式」，否则「直接打开 App」。大肥鱼没有官方 App，默认「仅桌宠」，也可以给她配 API。

**本 App 不内置任何 Key。** Key 只保存在你手机上（Android Keystore AES-GCM 加密），不会上传。

### 语音

- 优先用系统 `SpeechRecognizer`（zh-CN）
- 很多国产手机没有谷歌语音服务：识别不可用时自动改为录音，再用你配置的 OpenAI（whisper-1）或 Gemini Key 转文字；都没有就提示打字
- 需要麦克风权限（首次会引导授权）

## 权限设置

1. **显示在其他应用上层（悬浮窗）**：必需。App 首页点按钮去开。
2. **通知**（Android 13+）：显示常驻通知和「停止」按钮。
3. **麦克风**：可选，用于语音聊天。
4. **无障碍服务「看板娘·免费模式（模拟操作）」**：可选，仅免费模式需要。设置 → 无障碍 → 已下载的应用 → 打开。Android 13+ 若提示「受限设置」，先在 应用信息 → ⋮ → 允许受限制的设置。

国产系统额外注意：
- 小米/红米：应用设置 → 看板娘 → 权限里打开「显示悬浮窗」「后台弹出界面」；省电策略「无限制」；最近任务里锁定。
- 华为/荣耀：应用启动管理 → 关闭自动管理，允许后台活动；悬浮窗开关。
- OPPO/vivo：悬浮窗 + 允许后台运行 / 后台高耗电。

### 免费模式的说明与风险

- 通过无障碍读取/操作的只有你发消息时目标 App 的界面，以及前台 App 包名（用于完成后切回）。不读取其他 App 内容，不联网上传。
- 界面识别规则在 [`app/src/main/assets/selectors.json`](app/src/main/assets/selectors.json)，官方 App 改版后可能失效；长按桌宠 →「调试：导出当前界面节点」会把节点树存到 下载/ 目录，发给开发者即可调整规则。
- 自动化操作第三方 App 可能违反其服务条款，请自行判断。

## 编译

需要 JDK 17+、Android SDK（platform 34、build-tools 34）。

```bash
echo "sdk.dir=/path/to/Android/sdk" > local.properties
./gradlew assembleDebug          # 调试包
# 正式包：在 app/build.gradle 里改成你自己的 keystore 路径和密码后
./gradlew assembleRelease
```

纯 Java + 系统控件，无 AndroidX、无第三方依赖，APK 约 1.4 MB。minSdk 24，targetSdk 34。

## 已知限制

- 免费模式和语音入口没在真机的已登录官方 App 上实测过，可能需要按导出的节点调整 selectors.json。
- 第三方 App 用 `setLaunchBounds` 请求小窗，只在系统支持自由窗口时生效；MIUI/HyperOS、ColorOS 等厂商小窗没有公开接口，可能会全屏打开再自动切回。
- 后续可能：用 Shizuku / 虚拟屏幕实现真正的后台操作。

---

## English

An Android floating desktop pet featuring the mascots from blog.iorzn.com (GPT-chan, Gemini-chan, Grok-chan, Claude-chan, Dafeiyu). Drag her anywhere (snaps to edges), double-tap to change expression/pose, long-press for a menu (chat, switch character, size, spin, settings, hide). Single tap opens a chat panel with voice (Android SpeechRecognizer, with Whisper/Gemini transcription fallback using your own key) or typing; replies appear in a bubble and are read aloud with TTS.

Chat modes per character: **Open official app** (launcher), **Free mode** (experimental AccessibilityService that types into the official ChatGPT/Gemini/Grok/Claude app, waits for the reply and brings it back; small freeform window when supported), or **API** (OpenAI-compatible / Gemini / Anthropic with your own key, stored encrypted on-device). No keys ship in the app.

Build: JDK 17+, Android SDK 34, `./gradlew assembleRelease` (set your own signing config). License: MIT for code; character artwork © blog.iorzn.com.

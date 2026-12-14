# 看板娘 · 安卓桌面宠物

![五位看板娘](docs/images/characters.png)

把博客 [blog.iorzn.com](https://blog.iorzn.com) 的看板娘（GPT 娘、Gemini 娘、Grok 娘、Claude 娘、大肥鱼）搬到安卓桌面上：悬浮在任何 App 上层，能聊天、换表情，v1.1 起还能**帮你操控手机**。

## 下载安装

- 下载：[kanbanmusume-pet.apk](https://blog.iorzn.com/downloads/kanbanmusume-pet.apk?v=3)，或到 [Releases](https://github.com/dsf-df/kanban-musume-pet/releases) 下载
- 安装时允许「安装未知来源应用」
- 打开 App，按提示授权：悬浮窗（必需）、通知、麦克风（语音可选）、无障碍（免费模式 / 代理模式需要）。Android 13+ 开无障碍提示「受限设置」时，先到 设置 → 应用 → 看板娘 → 右上角 ⋮ →「允许受限制的设置」

## 怎么玩

- **单击**：聊天（语音或打字）　**双击**：换表情　**长按**：菜单　**拖动**：松手自动贴边
- 每个角色可在 设置 里选单击方式：**直接打开 App** / **免费模式**（无障碍替你操作官方 App）/ **API**（自己的 Key）/ **仅桌宠**

![表情](docs/images/expressions.png)

## 🤖 代理模式（v1.1 新增）

长按她 →「🤖 代理模式（操控手机）」，说一句要做的事，比如「打开设置把亮度调低」「在 Chrome 搜索今天天气」。她会读屏幕 → 问大模型下一步 → 点按 / 输入 / 滑动，最多 25 步，气泡里随时「⏹ 停止代理」。付款、转账、发消息、删除、安装卸载、输入密码前会先弹「确认 / 取消」。

**设置 Muse 大脑**：长按她 → ⚙️ 设置 →「🤖 代理模式大脑」→ 接口类型选「Muse（Meta，默认）」→ 填 API Key（在 [dev.meta.ai](https://dev.meta.ai) 创建）→「💾 保存代理模式设置」→「🔌 测试连接」。默认地址 `https://api.meta.ai/v1`、模型 `muse-ember-1.1`；也支持 OpenAI、Gemini 和任意 OpenAI 兼容中转。

> Key 只加密保存在手机本地，App 不内置任何 Key。代理模式会把屏幕内容发给你选的模型接口，请勿在涉及隐私的界面使用。

![360° 转身](docs/images/turnaround.png)

小米 / 华为 / OPPO / vivo 等系统容易杀后台：给看板娘开「后台弹出界面」、省电策略选「无限制」。

开源协议：代码 MIT。纯 Java、无第三方依赖，`./gradlew assembleDebug` 即可编译。

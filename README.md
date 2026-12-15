# 看板娘 · 安卓桌面宠物

![五位看板娘](docs/images/characters.png)

把博客 [blog.iorzn.com](https://blog.iorzn.com) 的看板娘（GPT 娘、Gemini 娘、Grok 娘、Claude 娘、大肥鱼）搬到安卓桌面上：悬浮在任何 App 上层，能聊天、换表情，v1.1 起还能**帮你操控手机**，v1.2 起还能让 **Muse 等 AI 通过 MCP 操控手机**，v1.4 起**一键让 Muse App 连接手机当远程助手**，v1.6 起可以**用自己的图片做看板娘**、**显示在锁屏上**。

## 下载安装

- 下载：[kanbanmusume-pet.apk](https://blog.iorzn.com/downloads/kanbanmusume-pet.apk?v=11)，或到 [Releases](https://github.com/dsf-df/kanban-musume-pet/releases) 下载
- 安装时允许「安装未知来源应用」
- 打开 App，按提示授权：悬浮窗（必需）、通知、麦克风（语音可选）、无障碍（免费模式 / 代理模式需要）。Android 13+ 开无障碍提示「受限设置」时，先到 设置 → 应用 → 看板娘 → 右上角 ⋮ →「允许受限制的设置」

## 怎么玩

- **单击**：调戏（随机换表情或动作，她回一句符合性格的话）　**按住来回晃**：手机振动，松手她会头晕（设置可关）　**双击**：换表情说台词　**长按**：菜单（聊天、打开她对应的 App 等）　**按住 3 秒**：语音聊天（她会回答并朗读）　**拖动**：松手自动贴边
- 每个角色可在 设置 里选单击方式：**直接打开 App** / **免费模式**（无障碍替你操作官方 App）/ **API**（自己的 Key）/ **仅桌宠**

![表情](docs/images/expressions.png)

## 🤖 代理模式（v1.1 新增）

长按她 →「🤖 代理模式（操控手机）」，说一句要做的事，比如「打开设置把亮度调低」「在 Chrome 搜索今天天气」。她会读屏幕 → 问大模型下一步 → 点按 / 输入 / 滑动，最多 25 步，气泡里随时「⏹ 停止代理」。付款、转账、发消息、删除、安装卸载、输入密码前会先弹「确认 / 取消」。

**设置 Muse 大脑**：长按她 → ⚙️ 设置 →「🤖 代理模式大脑」→ 接口类型选「Muse（Meta，默认）」→ 填 API Key（在 [dev.meta.ai](https://dev.meta.ai) 创建）→「💾 保存代理模式设置」→「🔌 测试连接」。默认地址 `https://api.meta.ai/v1`、模型 `muse-ember-1.1`；也支持 OpenAI、Gemini 和任意 OpenAI 兼容中转。

> Key 只加密保存在手机本地，App 不内置任何 Key。代理模式会把屏幕内容发给你选的模型接口，请勿在涉及隐私的界面使用。

## 🆓 看板娘 ↔ Muse App（免 Key，v1.3 新增）

1. 手机装好并登录 Google Play 上的「Muse from Meta」（包名 `com.facebook.aura`），开启看板娘的无障碍服务
2. 和她聊天：设置 → 选角色 → 聊天方式「免费模式（模拟操作 App）」→「免费模式 / 直接打开 使用的 App」选「Muse App」→「💾 保存这个角色的设置」
3. 让 Muse 当代理大脑：设置 →「🤖 代理模式大脑」→ 接口类型选「Muse App（免费，模拟操作）」→「💾 保存代理模式设置」。每一步她都会切到 Muse 问下一步再切回来执行，**很慢、实验性**
4. 识别不了 Muse 的输入框或回复时：设置里点「🐞 调试：打开当前角色的 App，5 秒后导出界面节点」，把「下载」目录里的节点文件发给开发者

## 🎨 自定义角色 · 🔒 锁屏 · 🔀 随机轮换（v1.6）

- **自定义角色**：设置 →「🎨 自定义角色」，从相册选 360° 分镜（拖动时她会转向移动方向）、表情、动作（序列帧或 GIF / WebP 动图），写几句台词就是一个新看板娘；可导出 / 导入 zip 角色包分享。图片只存本机，云同步只带名字和台词
- **锁屏**（默认关闭）：锁屏壁纸定时换成看板娘；亮屏时她出现在锁屏上说一句话，解锁后消失
- **随机轮换**：每隔 20~60 秒随机换表情或做个动作（默认开，可关）；也可以按时间或每次解锁随机换角色（默认关）

## 🔄 更新、内容库、云同步（v1.5）

- **检查更新**：打开 App 时每天最多查一次新版本，有新版弹窗给下载按钮；设置 →「🔄 更新与内容库」可关掉或手动检查
- **内容库**：新表情、新台词放在博客服务器，后台自动下载（Wi-Fi 下才下图片）、sha256 校验后缓存；没网就用自带内容。现已上线「冬日台词」❄️
- **云同步**（默认关闭，**不用注册登录**）：设置 →「☁️ 云同步」→ 开启后得到一串同步码，换手机时输入同步码恢复设置和聊天记忆。数据在手机上用同步码 AES-GCM 加密，服务器看不到内容；不同步 API Key 和远程助手设置。可随时「🗑 删除我的云端备份」。同步码丢了就找不回备份，请自己保存好

## 🔒 远程助手默认关闭（v1.4.1）

MCP 服务、「连接 Muse」隧道、代理模式**默认全部关闭**，从旧版升级后也会关闭，不会自动开启。要用时：设置 → 打开「允许远程助手（默认关闭）」→ 连续确认 3 次（说明风险 → 防骗提醒 → 输入「我确认」并等 5 秒）。用完点「⛔ 关闭所有远程功能」。隧道 30 分钟没人用会自动断开。

> ⚠️ 防骗提醒：任何人拿到「网址 + 访问密钥」都能通过远程助手操作这台手机。骗子常冒充客服、公检法等让人打开远程控制类应用。**如果是陌生人让你打开，请立即停止。**

## 🌐 让 Muse App 使用远程助手（v1.4）

Muse App 的连接器跑在 Meta 云端，连不到手机本机端口，所以看板娘内置了 Cloudflare 免费临时隧道（不用注册账号），一键生成 https 公网地址：

1. 先按上一节打开「允许远程助手」。开启无障碍服务，长按她 →「🌐 连接 Muse（免费隧道）」（或 设置 →「🔌 MCP 服务」里的同名按钮），等 5~20 秒
2. 连上后 Muse 设置已自动复制，打开 Muse App 粘贴发送（之后也能长按她 →「📋 复制 Muse 设置」）
3. Muse 弹出「添加自定义连接器 / 安全凭据」时，到 设置 →「📋 复制访问密钥」粘贴进去，**别发在聊天里**
4. 对 Muse 说「用看板娘手机打开设置把亮度调低」。敏感操作照样在她气泡里等你「确认」；不用时长按她 →「⛔ 断开隧道」

> ⚠️ 网址每次重连都会变，变了要把新设置再发给 Muse。拿到「网址 + 访问密钥」的人就能操控手机，泄露了就「🔄 重新生成 Token」。没有密钥的请求一律 401，同一来源连续 8 次密钥错误封 15 分钟。国内网络可能连不上 Cloudflare。

## 🔌 让 Muse 使用远程助手（MCP，v1.2 新增）

长按她 → ⚙️ 设置 →「🔌 MCP 服务（给 Muse 等 AI 用）」→ 打开「启用 MCP 服务」。她会在手机本机 `127.0.0.1:8765` 开一个 MCP 服务（需开启无障碍；保持桌宠运行，敏感操作的「确认 / 取消」显示在她气泡里，气泡里也有「⏹ 断开 MCP」）。点「📋 复制 settings.json 配置」得到：

```json
{
  "schema_version": 1,
  "mcpServers": {
    "kanban-phone": {
      "type": "streamable-http",
      "url": "http://127.0.0.1:8765/mcp",
      "headers": { "Authorization": "Bearer <你的 Token>" }
    }
  }
}
```

**A. 全本地（Termux + Muse Code）**：把上面内容写进 Termux 里的 `~/.config/muse/settings.json`，再运行 `muse`，对它说「打开设置把亮度调低」。⚠️ Muse Code 官方只支持 macOS / Linux / Windows，官方安装包在安卓上可能因系统限制跑不起来（未实测）；可以试 `proot-distro` 装 Debian 后用官方脚本 `curl -fsSL https://dev.meta.ai/install.sh | bash`，或社区非官方打包 [Twilight0/muse-code](https://github.com/Twilight0/muse-code)（风险自负）。电脑上的 Muse Code 也行：打开「允许局域网访问」，把地址换成手机局域网 IP。

**B. 云端 Muse App**：直接用上面 v1.4 的「🌐 连接 Muse（免费隧道）」。

## v1.6.2

- 单击统一为「调戏」；按住来回晃她 → 手机振动 + 头晕台词（设置「晃动振动」，默认开）
- 聊天缺什么（无障碍 / 没装 App / 没填 Key）就在气泡里给按钮，不再是死胡同；「直接打开 App」模式的聊天和语音聊天自动走免费模式
- Muse 隧道掉线会自动重启；网址变了会弹通知，点一下复制新的 Muse 设置

![360° 转身](docs/images/turnaround.png)

小米 / 华为 / OPPO / vivo 等系统容易杀后台：给看板娘开「后台弹出界面」、省电策略选「无限制」。

协议：代码采用 [PolyForm Noncommercial 1.0.0](https://polyformproject.org/licenses/noncommercial/1.0.0)，**禁止商用**，个人学习、修改、非商业分享随意；角色立绘版权归 blog.iorzn.com 所有，不在授权范围内。纯 Java、无第三方 Java 依赖。编译前先运行 `sh tools/fetch-cloudflared.sh` 下载隧道程序，再 `./gradlew assembleDebug`。

第三方：安装包内置 [cloudflared](https://github.com/cloudflare/cloudflared)（Copyright Cloudflare, Inc.，[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)，许可证全文见 `app/src/main/assets/cloudflared-LICENSE.txt`），使用 [Termux](https://github.com/termux/termux-packages/tree/master/packages/cloudflared) 为 Android 编译的未修改版本 2026.12.0。临时隧道受 Cloudflare 服务条款约束，无可用性保证。

---

制作：代码 by **Grok**（Grok Bot）· 角色图片 by **GPT** · 视频 by **Gemini**

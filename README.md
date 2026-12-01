# PhoneBrowser（手机版指纹浏览器）

对标 **RoxyBrowser / AdsPower** 的 Android 原生手机指纹浏览器。免去高昂维护成本的 Chromium C++ 魔改编译，采用 **Mozilla GeckoView 153 独立引擎 + 独立 `:browser0` 进程物理隔离 + 本地多端口动态 IP 代理引擎 + C++ 原生 FPP 与内置 WebExtension 双层防检测** 架构。

---

## 核心特性

1. **进程级物理隔离与无缝热接力（`:browser0` 独立引擎进程）**
   - 每个环境独享物理隔离的磁盘 `--profile` 目录（Cookie / LocalStorage / IndexedDB / Cache 互不串染）。
   - 采用单活跃 `:browser0` 进程串行热接力机制，彻底规避同一 Android UID 下 GeckoView `:gpu` 子进程争抢，一键切换环境自动优雅回收旧引擎并拉起新环境的独立时区（`env.TZ`）、语言与代理隧道。
2. **全量对标 RoxyBrowser / AdsPower 的双层指纹防检测**
   - 内置 15 套移动真机指纹模板（Firefox 原生纯净全绿模式、Pixel / Galaxy / Xiaomi / OnePlus / OPPO / vivo、iPhone Safari 模拟）。
   - **C++ 原生引擎层（`geckoview-config.yaml` + `user.js` 双写）**：进程级 `TZ` 时区、原生 C++ FPP（SipHash Canvas/WebGL 微扰，覆盖主线程与全部 Worker，零 JS 原型链痕迹）、AOSP 字体白名单过滤 OEM 品牌字体、BCP-47 语言与 SpiderMonkey `Intl` 严格对齐、WebRTC C++ ICE `proxy_only` 防虚拟网卡泄漏、原生 Geolocation 注入。
   - **内置 WebExtension 层（`fingerprint_ext`）**：`webRequestBlocking` 请求头对齐（`Accept-Language`、`Sec-CH-UA*` Client Hints）、本地/局域网端口扫描拦截、按需启用 `document_start` 页面指纹微扰（非纯净模拟模式）以及真实 Cookie 导入导出同步。
3. **动态 IP 导入与零泄漏本地代理引擎**
   - **前置网络环境自检**：自动识别系统 VPN / 隧道分流与本机链式中转代理状态（`ProxyPrerequisiteMonitor`），冲突或漏开时支持顶部胶囊一键诊断与切换。
   - **多模式代理接入**：支持剪贴板智能解析批量导入、主流动态住宅模板（BrightData / Oxylabs / IPRoyal / LunaProxy / Decodo 等占位符自动展开）及动态 API 提取池（纯文本 / JSON 路径提取 + TTL 自动刷新）。
   - **热切换与熔断保护**：每个运行环境分配独立 `127.0.0.1:<port>` 本地 SOCKS5 隧道，支持浏览器内一键热换 IP 不重启网页；默认开启 **Kill Switch 断流熔断**、强制远端 DNS（`ATYP=0x03`）与禁 QUIC。

---

## 快速开始（Windows PowerShell）

> **环境要求**：JDK 17、Android SDK（`compileSdk 36` / `minSdk 26`），真机调试需开启 USB 调试（`arm64-v8a`）。

```powershell
# 1. 运行全量单元测试（含本地 SOCKS5 回环、Kill Switch 熔断、配置生成与并发压力测试）
.\gradlew.bat testDebugUnitTest

# 2. 构建 Debug APK（默认仅编译 arm64-v8a 加速构建）
.\gradlew.bat assembleDebug

# 3. 安装到已连接的 Android 真机
adb install -r app\build\outputs\apk\debug\app-debug.apk

# 4. 启动真机桌面投屏（需已安装 scrcpy）
.\启动手机投屏.bat
```

> **模拟器 / 多架构编译说明**：如需在 `x86_64` 模拟器或 `armeabi-v7a` 设备运行，请将 `app/build.gradle.kts` 中的 `geckoview-omni-arm64-v8a` 改为 `geckoview-omni` 并移除 `ndk.abiFilters` 限制。

---

## 工程规范与 AI 协作文档导航

本项目已建立完整的维护文档与多 AI 交接规范体系。**任何新开发者或 AI 代理接手项目时，请先阅读 [`AGENTS.md`](AGENTS.md)**：

| 文档 | 说明 |
| :--- | :--- |
| [`AGENTS.md`](AGENTS.md) / [`CLAUDE.md`](CLAUDE.md) | **AI 接手第一入口**：目录地图、标准命令、**7 条严禁触碰的架构红线**与交付标准 |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | **架构与技术决策（ADR）**：进程模型、`ProxyControlServer` IPC 协议、双层指纹映射、代理链路与 SQLite JSON 存储演进规则 |
| [`docs/WORKFLOW_AND_SOP.md`](docs/WORKFLOW_AND_SOP.md) | **标准开发与验收 SOP**：6 步开发闭环、Git 分支与提交规范、单测门禁与真机防泄漏验收清单 |
| [`docs/UI_DESIGN_SYSTEM.md`](docs/UI_DESIGN_SYSTEM.md) | **视觉与交互设计规范**：`Atelier Vertex` 配色/字体/动效 Token、通用组件库、`界面打板/` 前置流程与文案字数规范 |
| [`docs/TROUBLESHOOTING.md`](docs/TROUBLESHOOTING.md) | **常见排障手册**：构建环境、代理前置链路、GeckoView 配置覆盖与 WebExtension 调试指南 |
| [`CHANGELOG.md`](CHANGELOG.md) | **版本变更记录**：各版本核心特性、架构演进与修复台账 |

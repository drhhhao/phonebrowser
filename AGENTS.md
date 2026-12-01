# AGENTS.md — PhoneBrowser AI 协作与工程总入口

本文件是所有 AI 编程代理（Antigravity / Claude Code / Codex / Cursor 等）及新开发者接手 `PhoneBrowser` 时的**第一优先级指令契约**。动手修改任何代码前，请先阅读本文件并按路由表查阅对应规范文档。

---

## 0. 最高协作准则：防幻觉与高频需求校准协议（必守）

针对大模型容易脑补需求、虚构 API 或长链路跑偏的问题，所有 AI 代理在本项目中必须严格执行以下 4 条校准铁律：

1. **先读源码再开口（零幻觉实证原则）**
   - **严禁凭印象编造**任何类名、方法签名、字段、Gecko `pref` 键值或运行逻辑。提及、分析或修改任何代码前，**必须先读取真实源码核实**。
   - 遇到不确定的底层行为直说“需查证/实测”，**严禁自信瞎编**；未亲手运行过的命令与测试，**严禁声称“已验证通过”**。
2. **动手前先对准需求（前置对齐门禁）**
   - 除单行明显笔误或纯查询问答外，凡涉及**功能开发、逻辑修改、跨文件调整、UI 变动或存在 2 种以上实现方案**时，**严禁直接上手改代码**。
   - 必须先摸清相关源码现状，向用户输出简明的**《动手前对齐摘要》**并等待用户点头确认：
     - **理解目标**：一句话复述本次要解决的核心问题与预期结果；
     - **拟改范围**：列出核实后准备修改的具体文件与核心思路；
     - **不碰边界**：明确哪些既有功能/样式保持原样不动；
     - **待定分歧**：把模糊点或方案取舍摆在明面请用户拍板，**绝不私自替用户做假设**。
3. **复杂任务分阶段停靠校准（防中途跑偏）**
   - 跨模块或步骤较多的任务**严禁一口气闷头改完所有文件**。必须拆分为小阶段推进；每完成一个关键节点，或发现源码实情与原计划有出入时，**必须立即停下向用户同步实情并重新对准方向**，绝不硬着头皮“将错就错”。
4. **严格最小改动（禁止擅自加戏）**
   - 用户让改哪里就精准改哪里。**严禁顺手重构、改名、调整文案或“优化”用户未要求触碰的周边代码**；若发现周边潜在隐患，仅在回复中提醒，未经授权绝不动手。

---

## 1. 项目定位与技术栈

- **定位**：对标 RoxyBrowser / AdsPower 的 Android 原生手机版指纹浏览器。
- **核心路线**：不走高维护成本的 Chromium C++ 魔改，基于 **Mozilla GeckoView 153 独立引擎 + 独立 `:browser0` 进程物理隔离 + 本地多端口 SOCKS5 动态代理引擎 + C++ 原生 FPP 与内置 WebExtension 双层防检测**。
- **技术栈**：Kotlin（JVM 17）、Jetpack Compose（`Atelier Vertex` 设计系统）、GeckoView `153.0`、SQLite + `kotlinx.serialization` JSON、OkHttp 4、JUnit 4 + Coroutines Test。

---

## 2. 按需必读文档路由表（Progressive Disclosure）

为避免盲改源码，请根据当前任务类型**先读取对应子文档**：

| 你当前要做的事 | 动手前必读文档 |
| :--- | :--- |
| 修改浏览器槽位、跨进程通信、代理转发、指纹伪装、数据表结构 | `docs/ARCHITECTURE.md` |
| 新功能开发、修 Bug、Git 分支/提交、跑测试、真机验收发版 | `docs/WORKFLOW_AND_SOP.md` |
| 修改界面布局、配色、字体、弹窗抽屉、文案、新增页面 | `docs/UI_DESIGN_SYSTEM.md` |
| 排查编译失败、代理不通、IP/DNS/WebRTC 泄漏、指纹异常 | `docs/TROUBLESHOOTING.md` |
| 查看历次版本演进与重要变更记录 | `CHANGELOG.md` |

---

## 3. 工程目录地图

```text
phonebrowser/
├── AGENTS.md / CLAUDE.md          # AI 协作总入口与红线契约（本文件）
├── README.md                      # 项目概览、快速启动与文档导航
├── CHANGELOG.md                   # 版本演进与架构变更台账
├── docs/                          # 核心工程规范文档库
│   ├── ARCHITECTURE.md            # 进程模型、IPC 协议、指纹与代理架构、ADR 决策记录
│   ├── WORKFLOW_AND_SOP.md        # 6 步开发闭环、分支提交规范、单测与真机验收清单
│   ├── UI_DESIGN_SYSTEM.md        # Atelier Vertex 视觉 Token、组件库、打板流程与文案铁律
│   └── TROUBLESHOOTING.md         # 编译、代理链路、GeckoView 与真机调试排障手册
├── scripts/
│   └── verify.ps1                 # 一键门禁自检脚本（敏感文件拦截 + 全量单测 + 可选打包）
├── 界面打板/                       # UI 改版前置 HTML 打板原稿与 Chrome Headless 渲染脚本
├── 启动手机投屏.bat                 # Windows 下 scrcpy 真机投屏快捷脚本
└── app/
    ├── build.gradle.kts           # 依赖版本、JDK 17、GeckoView 153、ABI 过滤（默认 arm64-v8a）
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/fingerprint_ext/        # 内置防检测 WebExtension（manifest / background / page_hook）
        │   └── java/com/phonebrowser/app/
        │       ├── PhoneBrowserApp.kt         # Application 入口（区分主进程与 :browserX 子进程初始化）
        │       ├── MainActivity.kt            # 主管理端 UI 宿主
        │       ├── browser/                   # 独立浏览器进程 Activity、BrowserSlotManager、GeckoConfigBuilder
        │       ├── proxy/                     # LocalSocks5Server、ProxyManager、ProxyControlServer、前置检测与提取器
        │       ├── data/model/                # @Serializable 核心数据模型、15 套真机指纹模板、国家/语言目录
        │       ├── data/storage/              # SQLite + JSON 持久化层（AppDatabaseHelper / ProfileRepository）
        │       └── ui/                        # Atelier Vertex 主题（theme/）、通用组件（components/）、业务页面（screens/）
        └── test/java/com/phonebrowser/app/    # 核心逻辑、SOCKS5 回环、熔断、解析器与并发压力单元测试
```

---

## 4. 标准开发与验证命令（Windows PowerShell）

```powershell
# 0. 一键运行工程门禁自检（推荐提交前必跑；加 -BuildApk 同时验证 APK 打包）
powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1

# 1. 运行全量单元测试（每次修改代码后必跑门禁）
.\gradlew.bat testDebugUnitTest

# 2. 构建 Debug 安装包（默认 arm64-v8a 真机包）
.\gradlew.bat assembleDebug

# 3. 覆盖安装到已连接 USB 调试的 Android 真机
adb install -r app\build\outputs\apk\debug\app-debug.apk

# 4. 启动 scrcpy 真机投屏窗口
.\启动手机投屏.bat
```

---

## 5. 绝对禁止违反的 7 条架构红线（Hard Invariants）

1. **严禁在浏览器子进程直接访问主进程内存单例**
   `PhoneBrowserApp.onCreate()` 仅在主进程（`!processName.contains(":")`）初始化 `repository`、`proxyManager`、`slotManager`、`prerequisiteMonitor`。独立进程 `:browser0` 中直接调用 `PhoneBrowserApp.instance.repository` 会立即触发 `UninitializedPropertyAccessException` 崩溃。跨进程交互**只能**通过启动 `Intent` Extras 与 `ProxyControlServer`（`127.0.0.1:<port>`，`X-PB-Token` 鉴权）完成。
2. **严禁同时并发运行多个 GeckoRuntime 进程**
   虽然 `AndroidManifest.xml` 预留了 `:browser0` ~ `:browser2`，但同一 Android UID 下 GeckoView 共享唯一 `:gpu` 子服务，多进程并发运行多个 `GeckoRuntime` 会引发 `:gpu` 争抢与 Binder 耗尽崩溃。必须保持 `BrowserSlotManager` 的**单活跃 `:browser0` 进程串行热接力模型**（`launchMutex` + `ACTION_CLOSE_SLOT` 优雅关闭 + 独立磁盘 `--profile` 目录隔离）。
3. **严禁破坏本地代理零泄漏链路（Kill Switch / 远端 DNS / 禁 QUIC / WebRTC）**
   - `LocalSocks5Server` 开启 `killSwitchEnabled` 时，上游代理不可用必须直接拒绝请求，**绝不允许**静默降级回手机直连网络；
   - `GeckoConfigBuilder` 必须保持 `network.proxy.socks_remote_dns = true`、禁用 HTTP/3 QUIC（防 UDP 绕过 SOCKS5 泄漏真实 IP）；
   - WebRTC 在 `PROXY_ONLY` 与 `REPLACE` 模式下必须在 C++ ICE 层强制 `proxy_only + relay_only + no_host`，防止系统 VPN/TUN 虚拟网卡（如 `198.18.0.1`）暴露在 `getStats()` 中。
4. **严禁修改 Gecko 偏好时遗漏 `user.js` 双写或反向状态重置**
   Firefox 会将运行期偏好缓存进环境目录的 `prefs.js`。在 `GeckoConfigBuilder.collectPrefs()` 中新增或调整任何 `prefs` 项时，必须确保所有分支（如从 `CUSTOM` 切回 `REAL`）都显式写入重置值，并通过 `writeConfigFile()` 同时生成 `geckoview-config.yaml` 与环境目录下的 `user.js`。
5. **严禁破坏 `zeroJsHookMode` 纯净模式与反自动化隐蔽性**
   默认 `zeroJsHookMode = true` 依靠 GeckoView 153 原生 C++ FPP（`privacy.fingerprintingProtection`）与 AOSP 字体白名单实现零 JS 原型链篡改，禁止在纯净模式下强行注册 `page_hook_template.js` 内容脚本；严禁开启 `geo.prompt.testing = true` 或 `dom.webdriver.enabled = true`；Firefox UA 下严禁开启 `dom.battery.enabled = true`。
6. **严禁向 `@Serializable` 模型新增无默认值的字段**
   `AppDatabaseHelper` 将 `BrowserProfile`、`ProxyNode`、`DynamicProxyTemplate`、`DynamicApiPool` 序列化为 JSON 存入 SQLite。在 `FingerprintModels.kt` 中新增任何属性**必须带默认值**，且不得随意重命名已有字段或枚举常量名，否则旧版用户数据反序列化会失败。
7. **严禁跳过视觉打板或违反 `Atelier Vertex` 界面文案铁律**
   - 涉及布局、配色、组件形态改版时，必须先在 `界面打板/`（或通过 `ui-designer` 子代理）产出 HTML 效果图经用户确认后，再修改 Compose 源码；
   - 严禁写入默认深色或高饱和 Material 样式，所有颜色、字体、圆角与弹簧动效必须复用 `Theme.kt` 与 `CommonComponents.kt`；
   - **二级标签铁律**：说明性灰字/副标题 **≤ 12 字**，状态小标签/徽章 **2～4 字**，只说一件事，不塞字。

---

## 6. 任务交付完成定义（Definition of Done）

每次完成代码修改并准备向用户汇报前，必须逐项核对：
- [ ] 已与用户完成需求对齐，且实际改动严格控制在约定边界内（无擅自扩展范围）；
- [ ] 所有陈述均基于真实源码与命令输出，零猜测、零虚构结果；
- [ ] `.\gradlew.bat testDebugUnitTest` 全量通过（新增核心解析/代理/配置逻辑已补对应单测）；
- [ ] 若修改了原生代码或资源，`.\gradlew.bat assembleDebug` 编译零报错；
- [ ] `git diff` 自查无残留调试代码、无误改的无关文件、无硬编码敏感凭证；
- [ ] 未触犯上述 7 条架构红线；
- [ ] 若改变了模块结构、配置协议或对外功能，已同步更新 `docs/` 对应文档及 `CHANGELOG.md`。

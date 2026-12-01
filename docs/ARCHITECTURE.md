# PhoneBrowser 核心架构与技术契约手册

本文档沉淀 `PhoneBrowser` 的进程拓扑、跨进程协议、双层防检测映射、本地代理转发链路、数据兼容演进规则及关键架构决策记录（ADR）。修改底层核心模块前请务必通读相关章节。

---

## 1. 系统拓扑与双进程隔离模型

应用在运行期严格划分为**主管理进程**与**独立浏览器引擎进程**，二者内存完全隔离：

```mermaid
flowchart TB
    subgraph MainProc["主进程 com.phonebrowser.app"]
        UI["MainActivity + Compose UI<br/>(Profiles / Editor / Monitor)"]
        SM["BrowserSlotManager<br/>(launchMutex 串行热接力)"]
        PM["ProxyManager + ProxyEngineService"]
        CTRL["ProxyControlServer<br/>127.0.0.1:&lt;controlPort&gt; (X-PB-Token)"]
        SOCKS["LocalSocks5Server (每环境独立端口)<br/>127.0.0.1:&lt;localPort&gt;"]
        DB["ProfileRepository / AppDatabaseHelper<br/>(SQLite + JSON Payload)"]
        PRE["ProxyPrerequisiteMonitor<br/>(VPN / 本机链式中转检测)"]
    end

    subgraph BrowserProc["独立引擎进程 com.phonebrowser.app:browser0"]
        BA["BrowserSlot0Activity<br/>(BrowserActivity 子类)"]
        GR["GeckoRuntime (GeckoView 153)<br/>独立 --profile 磁盘目录 + env.TZ"]
        EXT["内置 WebExtension<br/>fingerprint-shield@phonebrowser.app"]
    end

    UI --> SM
    SM -->|"1. 生成 yaml + user.js"| GR
    SM -->|"2. 启动隧道"| PM
    PM --> SOCKS
    PM --> CTRL
    SM -->|"3. Intent Extras 拉起"| BA
    BA <-->|"NativeMessaging"| EXT
    BA -->|"HTTP Loopback (状态/换IP/存Cookie/关闭)"| CTRL
    GR -->|"SOCKS5 (ATYP=0x03 远端DNS)"| SOCKS
    SOCKS -->|"UpstreamDialer (VPN 或链式中转)"| RemoteProxy["海外静态 / 动态住宅代理"]
```

### 进程职责边界（硬性约束）
- **`PhoneBrowserApp.kt`**：`onCreate()` 通过 `!processName.contains(":")` 判断进程身份。**仅在主进程**初始化 `repository`、`proxyManager`、`slotManager` 与 `prerequisiteMonitor`。
- **`:browser0` 子进程**：保持绝对轻量，专供 `GeckoRuntime` 使用。**严禁**在 `BrowserActivity` 及其调用的工具类中读取 `PhoneBrowserApp.instance.repository / proxyManager`（会直接抛出 `UninitializedPropertyAccessException`）。

---

## 2. 跨进程通信协议（IPC Contract）

主进程与 `:browser0` 之间通过以下三阶段机制协同工作：

1. **启动传参阶段（`BrowserSlotManager.launchProfile`）**
   - 准备代理隧道并获取 `localPort` 与实测 `ExitIpInfo`；
   - 调用 `GeckoConfigBuilder.writeConfigFile()` 写入：
     - 启动配置：`filesDir/gecko_configs/<profileId>.yaml`
     - 偏好覆盖：`filesDir/gecko_profiles/<profileId>/user.js`
   - 通过 `Intent` Extras 向 `BrowserSlot0Activity` 传入环境展示信息、`configYamlPath`、序列化后的 `RuntimePayloadForExtension`、规范化后的初始 Cookie JSON，以及回环控制面的 `controlPort` 与一次性随机 `controlToken`。
2. **运行期控制面（`ProxyControlServer`）**
   - 监听 `127.0.0.1:<ephemeralPort>`，所有请求必须携带请求头 `X-PB-Token: <controlToken>`（否则返回 `403 Forbidden`）：
     - `GET /status?profileId=<id>`：查询隧道实时上下行字节数、活跃连接数、当前出口 IP 与异常信息。
     - `POST /rotate?profileId=<id>`：不重启浏览器直接热切换上游动态 IP，返回最新的 `updatedPayloadJson` 供浏览器端同步更新状态栏与扩展载荷。
     - `POST /save_cookies?profileId=<id>`：将浏览器端导出的 Cookie JSON（严格按 UTF-8 字节 `Content-Length` 读取）回写至主进程 SQLite。
     - `POST /slot_closed?profileId=<id>&slot=0`：浏览器主动退出时通知主进程关闭对应 `LocalSocks5Server` 并释放槽位。
3. **热接力回收阶段（切换环境时）**
   - 当环境 A 正在 `:browser0` 运行而用户点击启动环境 B 时，`BrowserSlotManager` 在 `launchMutex` 锁保护下先向应用包内广播 `BrowserActivity.ACTION_CLOSE_SLOT`，等待最多 `2.5s` 让 `:browser0` 保存状态并退出；若遇卡死网页未退出，兜底调用 `Process.killProcess(browser0Pid)` 精确清理 `:browser0` 后再以全新进程拉起环境 B。

---

## 3. 双层指纹防检测映射表

系统默认启用 **`zeroJsHookMode = true`**（零 JS 原型链篡改纯净模式），尽可能在 GeckoView C++ 引擎层完成伪装，避免触发 Cloudflare Turnstile / CreepJS / Pixelscan 的原型链与 Worker 一致性检测：

| 指纹维度 | 实现层级与核心文件 | 技术要点与防检测红线 |
| :--- | :--- | :--- |
| **时区（Timezone）** | C++ 进程环境层（`GeckoConfigBuilder`） | 通过 YAML `env.TZ` 在进程级注入时区 ID，`Date` 与 `Intl.DateTimeFormat` 在主线程及所有 Worker 中原生一致。 |
| **语言与区域（Locale）** | C++ 引擎层 + WebExtension 请求头 | `alignLanguagesToGeckoLocales()` 将语言对齐至 GeckoView 153 内置 `multilocale.txt`，并强制 `intl.regional_prefs.use_os_locales = false`，彻底消除 `navigator.language` 与 `Intl` 区域不一致。 |
| **UA / Platform / CPU 核数** | C++ 引擎层（`general.*` / `dom.maxHardwareConcurrency`） | 同步设置 `useragent.override`、`appversion.override`、`platform.override`（Firefox UA 下含 `oscpu.override`），天然覆盖 `window` 与全部 Worker。 |
| **Canvas / WebGL / Audio / Math** | C++ 原生 FPP 层（`privacy.fingerprintingProtection`） | 使用 Gecko 153 原生 SipHash 随机化与 `fppOverrides`（按 64-bit `seed` 确定性位运算开关 `+CanvasRandomization`、`+WebGLRandomization`、`+JSMathFdlibm` 等），关闭每日重置（`daily_reset.enabled = false`）。 |
| **系统字体（Fonts）** | C++ 渲染层（`font.system.whitelist`） | 过滤小米 `MiSans`、华为 `HarmonyOS Sans` 等国产 ROM 品牌字体，仅按 `seed` 与语种开放真实 AOSP 字体子集及字号度量。 |
| **屏幕 DPR / 音频采样率 / 存储配额** | C++ 引擎层 | 基于 `SplitMix64(seed)` 确定性派生移动端整数步进 DPR（`60.0 / apd`）、音频采样率与 `< 10 GiB` 非整数源站存储配额，避免多环境同机雷同。 |
| **WebGL 渲染器元数据** | C++ 引擎层（`webgl.override-unmasked-*`） | `REAL` 模式下必须显式写入空字符串 `""` 清空历史残留覆盖；Firefox 原生模板默认采用 `REAL` 保持硬件自洽。 |
| **WebRTC 防泄漏** | C++ ICE 层（`media.peerconnection.*`） | `PROXY_ONLY` 与 `REPLACE` 均强制开启 `ice.proxy_only`、`ice.relay_only`、`ice.no_host`，杜绝枚举出本机局域网或 VPN `198.18.x.x` 虚拟网卡地址。 |
| **地理位置（Geolocation）** | C++ Network Provider（`geo.provider.network.url`） | 使用 `data:application/json,...` 注入随 IP 抖动后的经纬度；**严禁**开启 `geo.prompt.testing = true`（会导致未授权站点 `Permissions.query` 异常返回 `granted`）。 |
| **Client Hints / 端口扫描拦截** | WebExtension 网络层（`background.js`） | `webRequestBlocking` 统一修正 `Sec-CH-UA*` 请求头（Firefox UA 下自动剥离），并拦截网页对 `localhost` / 内网段的暗中端口扫描（与 `LocalSocks5Server` 形成双保险）。 |
| **非纯净模式 JS 注入** | WebExtension 内容脚本（`page_hook_template.js`） | **仅当 `zeroJsHookMode == false`**（如强行模拟 Chrome / iOS Safari 专属属性）时动态注册 `document_start` 脚本，并跳过 Cloudflare / hCaptcha / reCAPTCHA 挑战域名。 |

---

## 4. 本地零泄漏代理与前置网络链路

### 4.1 流量转发路径
```text
GeckoView (:browser0)
  ──▶ LocalSocks5Server (127.0.0.1:<localPort>, SOCKS5 ATYP=0x03 远端域名解析)
  ──▶ UpstreamDialer (根据前置网络自动走系统 VPN TUN 或本机链式代理中转)
  ──▶ 上游代理节点 (手动节点 / 代理池 / 动态住宅模板 / 动态 API 提取池)
  ──▶ 目标网站
```

### 4.2 核心保护机制
1. **前置网络监控（`ProxyPrerequisiteMonitor` / `ProxyPrerequisiteChecker`）**
   针对国内网络无法直连海外住宅代理入口网关的场景，自动探测手机当前是否具备有效前置通道（系统 VPN TUN 代理本应用、或本机 Clash/v2rayN 等链式代理端口在线），检测VPN分流绕过与双重代理冲突。
2. **原子热换 IP（`LocalSocks5Server.swapUpstream`）**
   更换动态 IP 时本地监听端口不变，原子替换 `upstreamRef` 并主动断开存量长连接（`dropExistingConnections = true`），迫使浏览器后续请求立即走新出口 IP，无需重启 GeckoView。
3. **Kill Switch 熔断**
   只要 `killSwitchEnabled = true`（默认开启），当提取池失效或上游代理握手失败时，`LocalSocks5Server` 立即返回 SOCKS5 连接失败码，绝不降级使用本机移动/Wi-Fi 真实 IP。

---

## 5. 数据持久化与向后兼容规则

- **SQLite 数据库（`AppDatabaseHelper.kt`）**：包含 `profiles`、`proxy_nodes`、`dynamic_templates`、`dynamic_api_pools` 四张表，主键之外统一以 `payload TEXT` 存储 `kotlinx.serialization` JSON（配置 `ignoreUnknownKeys = true, encodeDefaults = true`）。
- **演进铁律**：
  1. 在 `FingerprintModels.kt` 的任何 `@Serializable` 数据类中**新增字段必须声明默认值**；
  2. 已发布的字段名与枚举项名称不得直接改名（如需废弃，保留带默认值的旧字段或使用 `@SerialName` 兼容）；
  3. 环境物理数据（Cookie 数据库、IndexedDB、缓存）存储在 `filesDir/gecko_profiles/<profileId>/`，删除环境时须由 `ProfileRepository.deleteProfile()` 同步递归清理该目录。

---

## 6. 关键架构决策记录（ADR）

- **ADR-001：采用单活跃 `:browser0` 进程热接力，而非多进程同时驻留**
  - *背景*：早期设计了 `:browser0` ~ `:browser2` 三槽位并发，但实测发现 GeckoView 在同一 Android UID 下共享唯一的 `:gpu` 渲染子服务，同时存活两个 `GeckoRuntime` 会导致 `:gpu` 绑定争抢与偶发黑屏/Binder 耗尽。
  - *决策*：保留每个环境独立的磁盘 `--profile` 目录，但运行期由 `BrowserSlotManager` 串行复用 `:browser0` 进程（切环境时优雅关闭旧进程再秒开新进程），兼顾 100% 物理存储隔离与工业级稳定性。
- **ADR-002：每次启动同时生成 `geckoview-config.yaml` 与环境内 `user.js`**
  - *背景*：Firefox 引擎退出时会把运行期偏好持久化到 `--profile` 目录下的 `prefs.js`。若用户在编辑器里将某项配置从“自定义”改回“真实”，仅靠启动 YAML 可能被旧 `prefs.js` 覆盖。
  - *决策*：`GeckoConfigBuilder.collectPrefs()` 对每个开关的正反状态均显式赋值，并每次启动覆写 `profileDir/user.js`，确保最新环境配置 100% 生效。
- **ADR-003：默认采用 Firefox 原生 UA + `zeroJsHookMode = true`**
  - *背景*：在 Firefox 引擎上强挂 Chrome UA 并注入大量 JS Hook 会产生引擎特征与声明身份的深层矛盾（如 SpiderMonkey 堆栈/CSS 特性 vs V8），易被高级反爬识别。
  - *决策*：默认推荐原生 Firefox Android 模板配合 C++ FPP 实现“引擎、HTTP 头、TLS 指纹、JS 环境”全栈天然自洽；仅在业务明确要求 Chrome/iOS UA 时按需关闭 `zeroJsHookMode`。

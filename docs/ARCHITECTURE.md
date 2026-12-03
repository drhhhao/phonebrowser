# PhoneBrowser 核心架构与技术契约手册

本文档沉淀 `PhoneBrowser` 的进程拓扑、跨进程协议、双层防检测映射、本地代理转发链路、数据兼容演进规则及关键架构决策记录（ADR）。修改底层核心模块前请务必通读相关章节。

---

## 1. 系统拓扑与双进程隔离模型

应用在运行期严格划分为**主管理进程**与**独立浏览器引擎进程**，二者内存完全隔离：

```mermaid
flowchart TB
    subgraph MainProc["主进程 com.phonebrowser.app"]
        UI["MainActivity + Compose UI<br/>(Profiles / Editor / Monitor)"]
        SW["ContainerSwitchActivity<br/>(前台热接力过渡页 / 同IP强阻断抽屉)"]
        SM["BrowserSlotManager<br/>(三态多开工作台 + 两阶段零损热接力)"]
        PM["ProxyManager + ProxyEngineService"]
        CTRL["ProxyControlServer<br/>127.0.0.1:&lt;controlPort&gt; (X-PB-Token)"]
        SOCKS["LocalSocks5Server (每环境独立端口)<br/>127.0.0.1:&lt;localPort&gt;"]
        DB["ProfileRepository / AppDatabaseHelper<br/>(SQLite + JSON Payload)"]
        PRE["ProxyPrerequisiteMonitor<br/>(VPN / 本机链式中转检测)"]
    end

    subgraph BrowserProc["独立引擎进程 :browser0 及 GeckoView :tab* 内容子进程"]
        BA["BrowserSlot0Activity<br/>(BrowserActivity 子类)"]
        GR["GeckoRuntime (GeckoView 153)<br/>独立 --profile 磁盘目录 + env.TZ + active_locales.txt"]
        EXT["内置 WebExtension<br/>fingerprint-shield@phonebrowser.app"]
    end

    UI --> SM
    UI -->|"跨容器切号"| SW
    BA -->|"前台拉起热接力 (防 Android 14-16 BAL)"| SW
    SW --> SM
    SM -->|"1. 生成 yaml + user.js + active_locales.txt"| GR
    SM -->|"2. 启动隧道"| PM
    PM --> SOCKS
    PM --> CTRL
    SM -->|"3. Intent Extras 拉起"| BA
    BA <-->|"NativeMessaging"| EXT
    BA -->|"HTTP Loopback (状态/工作台列表/关挂起/存Cookie/存书签/关闭)"| CTRL
    GR -->|"SOCKS5 (ATYP=0x03 远端DNS)"| SOCKS
    SOCKS -->|"UpstreamDialer (VPN 或链式中转)"| RemoteProxy["海外静态 / 动态住宅代理"]
```

### 进程职责边界（硬性约束）
- **`PhoneBrowserApp.kt`**：`onCreate()` 通过 `!processName.contains(":")` 判断进程身份。**仅在主进程**初始化 `repository`、`proxyManager`、`slotManager` 与 `prerequisiteMonitor`。
- **`ContainerSwitchActivity.kt`**：显式部署在**主进程**（不声明 `android:process`，`excludeFromRecents = true`），用于在浏览器内或首页发起多开热切时承接前台过渡页与同 IP 强阻断抽屉；既合法访问主进程 `slotManager`（不触碰红线 #1），又由前台 `:browser0` 拉起前台 `ContainerSwitchActivity` 再由前台拉起新 `:browser0`，彻底规避 Android 14–16 后台启动 Activity（BAL）拦截。
- **`:browser0` 与 GeckoView `:tab*` 内容子进程**：保持绝对轻量，**严禁**访问 `PhoneBrowserApp.instance.repository / proxyManager` 等主进程内存单例（否则会直接抛出 `UninitializedPropertyAccessException`）。在 `:browser*` / `:tab*` 进程启动阶段，`PhoneBrowserApp.onCreate()` 仅读取纯磁盘文件 `filesDir/gecko_configs/active_locales.txt`（`GeckoConfigBuilder.readActiveLocalesFile(filesDir)`），在 GeckoView 加载前提前执行 `Locale.setDefault()`、`LocaleList.setDefault()` 与 `resources.updateConfiguration()`，防止内容子进程继承宿主机 `zh-CN` 区域导致 SpiderMonkey `Intl` 及无 `lang` 文档的 `langGroup` 泄漏。

---

## 2. 跨进程通信协议（IPC Contract）

主进程与 `:browser0` 之间通过以下三阶段机制协同工作：

1. **启动传参阶段（`BrowserSlotManager.launchProfile`）**
   - 准备代理隧道并获取 `localPort` 与实测 `ExitIpInfo`；
   - 调用 `GeckoConfigBuilder.writeConfigFile()` 写入：
     - 启动配置：`filesDir/gecko_configs/<profileId>.yaml`
     - 偏好覆盖：`filesDir/gecko_profiles/<profileId>/user.js`
     - 子进程区域同步文件：`filesDir/gecko_configs/active_locales.txt`（有序 BCP-47 列表，供 `:browser0` 与 `:tab*` 进程在启动前同步 `LocaleList`）
   - 通过 `Intent` Extras 向 `BrowserSlot0Activity` 传入环境展示信息、`configYamlPath`、序列化后的 `RuntimePayloadForExtension`、规范化后的初始 Cookie JSON，以及回环控制面的 `controlPort` 与一次性随机 `controlToken`。
2. **运行期控制面（`ProxyControlServer`）**
   - 监听 `127.0.0.1:<ephemeralPort>`，所有请求必须携带请求头 `X-PB-Token: <controlToken>`（否则返回 `403 Forbidden`）：
     - `GET /status?profileId=<id>`：查询隧道实时上下行字节数、活跃连接数、当前出口 IP、实时工作台已开容器数（`workspaceCount`）与异常信息。
     - `GET /containers?currentProfileId=<id>`：返回 `ContainerListResponse`，包含多开工作台已开容器（`ACTIVE` / `SUSPENDED` + `tabCount`）、快速新开已关闭容器列表、工作台隔离健康报告（`零关联` / `同C段` / `双直连` / `同IP`）及逐项关联预览。
     - `POST /workspace_close?profileId=<id>`：将指定挂起（或活跃）容器彻底关闭迁回 `CLOSED` 态并解除 IP 锁定（关闭挂起容器时不影响当前活跃 `:browser0`）。
     - `POST /switch_container?targetProfileId=<id>&forceCloseConflictId=<opt>`：发起两阶段零损热接力切号，遇精确同 IP 碰撞返回结构化 `IpCollisionConflict` 供调用端强阻断处理。
     - `POST /rotate?profileId=<id>`：委托 `ProxyManager.rotateClosedProfileIp()`，**硬性拦截**所有处于 `ACTIVE` 或 `SUSPENDED` 态的容器，仅允许严格处于 `CLOSED` 态的动态代理容器轮换 IP。
     - `POST /save_cookies?profileId=<id>`：将浏览器端导出的 Cookie JSON（严格按 UTF-8 字节 `Content-Length` 读取）回写至主进程 SQLite。
     - `POST /save_bookmarks?profileId=<id>`：将浏览器端编辑/收藏的自定义书签同步回写至主进程 SQLite（`BrowserProfile.customBookmarks`）。
     - `POST /slot_closed?profileId=<id>&slot=0&launchSeq=<seq>`：浏览器通过 `BrowserSlotCloseNotifier`（直连 `HttpURLConnection(Proxy.NO_PROXY)` + JVM ShutdownHook 幂等兜底）在 Gecko XPCOM 落盘后通知主进程释放槽位；主进程按 `launchSeq` 校验防旧实例迟到回调误杀新隧道，并在 `:browser0` 退出后收割孤儿 `:crashhelper` / `:media` 子进程、清理 `gecko_temp`，且在无活跃容器及无 `SUSPENDED` 挂起容器时自动停止 `ProxyEngineService` 与 `ProxyControlServer`。
3. **三态多开工作台与两阶段零损热接力（`BrowserSlotManager`）**
   - 容器在运行期划分为三态：**`ACTIVE`（使用中，独占唯一 `:browser0` 进程）**、**`SUSPENDED`（已挂起，保留标签页、Cookie 与锁定粘性 IP 会话，不占 Gecko 内存）**、**`CLOSED`（已关闭，解除 IP 锁定，动态代理允许安全换 IP）**。
   - 切号严格遵循两阶段事务，杜绝误杀当前运行容器：
     - **Phase 1（前置预检）**：在不触碰当前活跃容器 A 进程与隧道的前提下，独立为目标容器 B 启动隧道、验证真实出口 IP、执行 `stopOpenOnNetworkError/IpChange/RegionChange` 守卫以及**工作台精确同 IP 强阻断校验**（`IpCollisionException`）。任一校验不通过仅回收 B 隧道，A 零感知继续运行。
     - **Phase 2（优雅挂起与全子进程清场）**：Phase 1 通过后，向 A 发送携带 `EXTRA_KEEP_TABS_FOR_SUSPEND = true` 的定向 `ACTION_CLOSE_SLOT` 广播（即便关闭 `keepTabsOnClose` 也会在挂起时保留标签），最长等待 `6.5s` 让 `:browser0` 刷盘并优雅退出，随后校验并清理全部残余 Gecko 子进程（`:browser*` / `:tab*` / `:gpu*` / `:rdd*` / `:socket*`），并在确认 0 子进程窗口期内清理共享 `cacheDir/gecko_temp`。
     - **Phase 3（拉起目标容器）**：挂起恢复自动升级为 `WORKSPACE_RESUME`（严禁触发 `randomFingerprintOnLaunch` 与 `clearCookie/Cache/LocalStorageOnLaunch`），由前景 `ContainerSwitchActivity` 拉起全新 `:browser0`；若 `MainActivity.onResume()` 检测到 LMK 杀进程则由 `reconcileProcessState()` 自动自愈为 `SUSPENDED`。

---

## 3. 双层指纹防检测映射表

系统默认启用 **`zeroJsHookMode = true`**（零 JS 原型链篡改纯净模式），尽可能在 GeckoView C++ 引擎层完成伪装，避免触发 Cloudflare Turnstile / CreepJS / Pixelscan 的原型链与 Worker 一致性检测：

| 指纹维度 | 实现层级与核心文件 | 技术要点与防检测红线 |
| :--- | :--- | :--- |
| **时区（Timezone）** | C++ 进程环境层（`GeckoConfigBuilder`） | 通过 YAML `env.TZ` 在进程级注入时区 ID，`Date` 与 `Intl.DateTimeFormat` 在主线程及所有 Worker 中原生一致。 |
| **语言与区域（Locale）** | C++ 引擎层 + 子进程 `LocaleList` + WebExtension 请求头 | `alignLanguagesToGeckoLocales()` 保留与官方 Android Firefox（Fenix）一致的完整区域主标签（如 `tr-TR, tr, en-US`）写入 `intl.accept_languages` 与 `active_locales.txt`，同时 `intl.locale.requested` 通过 `resolveGeckoCanonicalLocale()` 映射至 GeckoView 153 `multilocale.txt` 规范标签（如 `tr`）并保持 `intl.regional_prefs.use_os_locales = false`；配合 `PhoneBrowserApp.onCreate()` 在 `:browser*` 与 `:tab*` 子进程提前同步 `LocaleList`，使 `navigator.language`、`Accept-Language` 与 SpiderMonkey `Intl` 全栈一致为 `tr-TR` 且零宿主机 `zh-CN` 泄漏。 |
| **UA / Platform / CPU 核数** | C++ 引擎层（`general.*` / `dom.maxHardwareConcurrency`） | 同步设置 `useragent.override`（Firefox Android 遵循 Bugzilla 1865766 冻结为 `Android 10`）、`appversion.override`（`5.0 (Android 10)`）、`platform.override`（Firefox UA 下含 `oscpu.override`），18 套安卓模板均分 `4 / 6 / 8` 核，天然覆盖 `window` 与全部 Worker。 |
| **Canvas / WebGL / 抗锯齿（重启稳定层）** | C++ 引擎层（`webgl.msaa-samples` + 显式关闭 RAM-Key FPP） | Stock GeckoView 153 AAR 的 FPP 随机化密钥仅存内存（`nsRFPService::GetBrowsingSessionKey`，每次重启 `:browser0` 均变化）、会产生 CreepJS 标红的 13% rgba 像素噪点且 `+WebGLRenderCapability` 与真机 Adreno 硬件上限冲突。因此 `GeckoConfigBuilder` 显式关闭 FPP（`privacy.fingerprintingProtection = false`、`overrides = ""`、`remoteOverrides.enabled = false`）以保证跨重启 Canvas/WebGL 100% 稳定、真机 GPU 能力自洽与 CreepJS 0 标红；WebGL C++ 差异化由按 `seed` 派生的 `webgl.msaa-samples`（`2`/`4`）与 `webgl.default-antialias = true` 提供；像素级噪点仅在非纯净 JS 模式生效。 |
| **系统字体（Fonts）** | C++ 渲染层（`layout.css.font-visibility` + 官方默认度量） | `NOISE` 模式下保持 `font.system.whitelist = ""`（保留 `src: local()` 以恢复 CreepJS `Fonts 7/51`）+ `layout.css.font-visibility = 1`（屏蔽 `MiSans` / `MI Lan Pro VF` 等 OEM `User=3` 字体并保留 170+ Base AOSP/Noto 语种零豆腐块），强制 `font.name.sans-serif.{x-western, x-unicode, zh-CN} = "Roboto"`；其余通用字体与字号严格对齐 GeckoView 153 `greprefs.js` 官方安卓默认值（`serif = "Noto Serif"`、`monospace = "Droid Sans Mono"`、`size.variable = 16`、`size.monospace = 12`、`minimum-size = 0`），避免触发 `fontPreferences` / `getComputedStyle(html).fontSize` 异常与 `Rare Device` 标记（`REAL` 模式全量复位）。 |
| **屏幕 DPR / 音频采样率 / 存储配额 / 动效偏好** | C++ 引擎层（`BrowserSlotManager` 物理屏宽适配 + `SplitMix64(seed)`） | `BrowserSlotManager` 读取宿主机物理短边像素，由 `GeckoConfigBuilder.deriveRealisticMobileDprBuckets()` 动态筛出使 CSS 视口宽严格落在 `360..410 px` 的整数 `apd` 档位（`1080×2400` 屏精确保留经 Fingerprint.com 实测全绿的 3 档：`3.0` → `360×800`、`2.8571` → `378×840`、`2.7273` → `396×880`，剔除触发 `Rare Device: Yes` 的 `342px`、`414×920` 与 `486×1080` 档）；`media.cubeb.force_sample_rate`（`NOISE` 派生 `44100`/`48000`，`REAL` 复位 `0`）；`15_000_000..52_400_000` KiB 连续非整数存储配额（`< 10 GiB` 单源上限）；`ui.prefersReducedMotion` 显式固定为 `0`（对齐真实安卓默认并覆盖旧 `prefs.js` 残留）。 |
| **WebGL 渲染器元数据 / WebGPU** | C++ 引擎层（`webgl.override-unmasked-*` / `dom.webgpu.enabled`） | `REAL` 模式显式写入空字符串 `""` 清空历史残留覆盖；默认关闭 `dom.webgpu.enabled`（仅 `WebGpuMode.REAL` 开启），与 Android Firefox Release 行为一致。 |
| **WebRTC 防泄漏** | C++ ICE 层（`media.peerconnection.*`） | `PROXY_ONLY` 与 `REPLACE` 均强制开启 `ice.proxy_only`、`ice.relay_only`、`ice.no_host`，杜绝枚举出本机局域网或 VPN `198.18.x.x` 虚拟网卡地址。 |
| **地理位置（Geolocation）** | C++ Network Provider（`geo.provider.network.url`） | 使用百分号编码引号（`%22`）的 `data:application/json,...` 注入随 IP 抖动后的经纬度（避免 `$MOZ_DEFAULT_PREFS` YAML 解析告警）；**严禁**开启 `geo.prompt.testing = true`（会导致未授权站点 `Permissions.query` 异常返回 `granted`）。 |
| **Client Hints / 端口扫描拦截** | WebExtension 网络层（`background.js`） | `webRequestBlocking` 统一修正 `Sec-CH-UA*` 请求头（Firefox UA 下自动剥离），并拦截网页对 `localhost` / 内网段的暗中端口扫描（与 `LocalSocks5Server` 形成双保险）。 |
| **外部应用唤起防泄漏拦截** | `BrowserActivity` (`onLoadRequest`) + `ExternalAppUriParser` | 拦截网页触发的 `intent://`、`tg://`、`market://`、`mailto:` 等非浏览器内建协议，默认拒绝静默跳出并弹出防泄漏确认框（标识 `com.google.android.gms` 等高风险系统目标，提示跳出将脱离独立代理与指纹隔离）；提供「保持隔离（默认）」「网页内打开安全 `http(s)` 回退链接」与「仍要唤起本机应用（清除 `component`/`selector` 与 URI 授权 flag + `CATEGORY_BROWSABLE` 加固）」。 |
| **非纯净模式 JS 注入与 UI 分层** | `page_hook_template.js` + `ProfileEditorScreen` / `DeviceModelPickerSheet` | **仅当 `zeroJsHookMode == false`** 动态注册 `document_start` 脚本（含主线程与 Worker 一致化、复杂边缘扰动、堆栈清洗，并跳过 Cloudflare / hCaptcha / reCAPTCHA 挑战域名）。纯净模式下编辑器将 `渲染与媒体` 真实分层为「3 项全原生 + 2 项部分原生 + 4 项仅 JS（置灰锁定）」，并在基础页与机型抽屉锁定跨内核 `iOS 模拟` / `Apple iPhone`（开启纯净模式自动切回安卓同源模板）。 |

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
2. **运行期 IP 锁定与关闭态安全换 IP（`ProxyManager.rotateClosedProfileIp`）**
   彻底移除浏览器运行期与挂起态的热换 IP 入口及后台定时轮换，避免会话中途出口 IP 突变引发目标站点风控；仅在容器严格处于 `CLOSED` 态且代理具备动态轮换能力（动态住宅模板、动态 API 提取池、含 `refreshUrl` 或内嵌 `-sid-`/`-session-` 凭证）时开放一键换 IP，先校验新 IP 连通性（含 Webhook 延迟重试）通过后再落盘。静态代理节点在关闭态操作菜单提供「更换代理节点」而不伪造换 IP。
3. **多开防关联四重防线**
   - **单容器会话隔离**：`POOL_NODE` 的 `-sid-` 轮换写入单容器 `poolSessionOverrideUser/Pass`，`DYNAMIC_API_POOL` 提取结果锁定到单容器 `pinnedEndpoint`，杜绝修改共享节点或同池兄弟容器；新建、克隆与批量创建自动去重分配独立 `-sid-` 凭证；
   - **硬件指纹桶去重分配（`ProfileRepository.allocateAntiCollisionFingerprint`）**：新建、克隆与批量创建优先选择同分组及全局占用最少的 `(DPR 档位, CPU 核数, Audio 采样率, WebGL MSAA)` 四元组与真机机型，最大化多开硬件去关联度；
   - **工作台同 IP 强阻断与同段分级预警**：多开工作台内任意容器精确共享同一出口 IP 时在 Phase 1 强制阻断并弹出 `IpCollisionBlockSheet`（支持「关闭冲突容器并切换」或零损返回）；同 `/24` C 段或双直连提供非阻断琥珀色预警；
   - **零残留磁盘与子进程隔离**：切换容器在 0 子进程窗口清理共享 `cacheDir/gecko_temp`，`clearCacheOnLaunch` 同步清理 `cacheDir/<profileId>/cache2` 与 `startupCache`，删除/清空/停止隧道前一律先通过 `BrowserSlotManager` 优雅关闭容器进程。
4. **Kill Switch 熔断**
   只要 `killSwitchEnabled = true`（默认开启），当提取池失效或上游代理握手失败时，`LocalSocks5Server` 立即返回 SOCKS5 连接失败码，绝不降级使用本机移动/Wi-Fi 真实 IP。

---

## 5. 数据持久化与向后兼容规则

- **SQLite 数据库（`AppDatabaseHelper.kt`）**：包含 `profiles`、`proxy_nodes`、`dynamic_templates`、`dynamic_api_pools` 四张表，主键之外统一以 `payload TEXT` 存储 `kotlinx.serialization` JSON（配置 `ignoreUnknownKeys = true, encodeDefaults = true`）。
- **演进铁律**：
  1. 在 `FingerprintModels.kt` 的任何 `@Serializable` 数据类中**新增字段必须声明默认值**；
  2. 已发布的字段名与枚举项名称不得直接改名（如需废弃，保留带默认值的旧字段或使用 `@SerialName` 兼容）；
  3. 环境物理数据（Cookie 数据库、IndexedDB、缓存）存储在 `filesDir/gecko_profiles/<profileId>/` 及 `cacheDir/<profileId>/`，每环境独立浏览器业务状态（标签页快照与 `SessionState`、浏览历史、已保存登录密码、Cookie 同步哈希标记）通过原子写文件存储于 `filesDir/profile_browser_data/<profileId>/`（`ProfileBrowserDataStore`），删除环境时同步彻底清理，清理缓存时仅清除易失会话产物（`tabs.json` 与 `cookie_sync_state.json`）。

---

## 6. 关键架构决策记录（ADR）

- **ADR-001：采用单活跃 `:browser0` 进程热接力，而非多进程同时驻留**
  - *背景*：早期设计了 `:browser0` ~ `:browser2` 三槽位并发，但实测发现 GeckoView 在同一 Android UID 下共享唯一的 `:gpu` 渲染子服务，同时存活两个 `GeckoRuntime` 会导致 `:gpu` 绑定争抢与偶发黑屏/Binder 耗尽。
  - *决策*：保留每个环境独立的磁盘 `--profile` 目录，但运行期由 `BrowserSlotManager` 串行复用 `:browser0` 进程（切环境时优雅关闭旧进程再秒开新进程），兼顾 100% 物理存储隔离与工业级稳定性。
- **ADR-002：每次启动同时生成 `geckoview-config.yaml` 与环境内 `user.js`**
  - *背景*：Firefox 引擎退出时会把运行期偏好持久化到 `--profile` 目录下的 `prefs.js`。若用户在编辑器里将某项配置从“自定义”改回“真实”，仅靠启动 YAML 可能被旧 `prefs.js` 覆盖。
  - *决策*：`GeckoConfigBuilder.collectPrefs()` 对每个开关的正反状态均显式赋值，并每次启动覆写 `profileDir/user.js`，确保最新环境配置 100% 生效。
- **ADR-003：默认采用 Firefox 原生 UA + `zeroJsHookMode = true`**
  - *背景*：在 Firefox 引擎上强挂 Chrome/iOS Safari UA 并注入大量 JS Hook 会产生引擎特征与声明身份的深层矛盾（如 SpiderMonkey 堆栈/TLS/CSS 特性 vs V8/WebKit），易被高级反爬识别。
  - *决策*：默认推荐原生 Firefox Android 模板配合 C++ 引擎层实现“引擎、HTTP 头、TLS 指纹、JS 环境”全栈天然自洽；纯净模式下在编辑器锁定跨内核 iOS 选项，仅在关闭 `zeroJsHookMode` 时按需启用跨内核模拟与 JS 注入。
- **ADR-004：在官方 Stock GeckoView 153 AAR 上关闭内存态 FPP，改用重启稳定的 C++ 信号 + `font-visibility = 1` + `:tab*` 子进程区域同步**
  - *背景*：实机复验（Xiaomi Android 16 + CreepJS + Fingerprint.com）证实官方 GeckoView 153 的 `nsRFPService` FPP 会话密钥仅存 RAM（每次重启变化导致 Canvas/WebGL 不稳），且会触发 CreepJS 13% rgba 像素噪点标红与 Adreno WebGL 能力上限冲突；此外 `font.system.whitelist` 非空会禁用 `src: local()`（CreepJS Fonts 跌至 `0/51`）并引发缺字豆腐块；GeckoView `:tab_*` 内容子进程若未同步 `LocaleList`，会继承宿主机 `zh-CN` 导致 `Intl` 与 `langGroup` 泄漏。
  - *决策*：显式关闭 Stock FPP（保留跨重启 100% 稳定的 Canvas/WebGL 与真实 Adreno 上限），通过 `layout.css.font-visibility = 1` + 空白名单 + 官方默认字体度量（`16/12/0/Droid Sans Mono`）+ 物理屏自适应 `360..410px` 安全 DPR 档位（`1080p` 为 `3.0 / 2.8571 / 2.7273`）+ 固定 `prefersReducedMotion = 0` + 连续非整数存储配额 + MSAA/采样率 + `active_locales.txt` 子进程区域同步，在不改 C++ 编译产物的前提下实现零红标、`Rare Device: Not detected`、零豆腐块、零宿主机语言泄漏与跨独立 IP 稳定去关联。
- **ADR-005：移除运行期热换 IP，采用三态多开工作台 + 主进程前台热接力切换（`ContainerSwitchActivity`）与多开防关联体系**
  - *背景*：在浏览器活跃会话期间中途切换出口 IP 极易触发登录态风控；而实际多账号运营更需要的是在浏览器内流畅切换多个隔离容器，同时确保多开容器之间既不触发 Android 14–16 后台启动限制（BAL），又不存在同 IP / 共享凭证 / 硬件桶撞车 / 残余子进程与临时目录交叉污染。
  - *决策*：全面收口运行期与挂起态换 IP 入口，仅在 `CLOSED` 态开放动态代理一键换 IP（静态节点提供关闭态「更换代理节点」）；引入 `ACTIVE / SUSPENDED / CLOSED` 三态多开工作台，浏览器内底栏中位与环境盾统一接入 `ContainerSwitcherSheet`，通过主进程前台 `ContainerSwitchActivity` 驱动两阶段零损热接力（Phase 1 预检与同 IP 强阻断 `IpCollisionBlockSheet` → Phase 2 全子进程清场与 `gecko_temp` 清理 → Phase 3 独立进程重启），配合单容器凭证/提取池隔离与四元组硬件指纹桶分配构建完整多开防关联闭环。
- **ADR-006：阶段 1 零风控妥协内存治理（`omni.ja` 共享映射 + 禁预热 + 2 会话 LRU 休眠 + 完整关闭收割与方案 A 停服务）**
  - *背景*：真机 `smaps`/`meminfo` 剖析证实，GeckoView 153 默认压缩打包 `omni.ja`（每进程多耗 `14.53 MB` Private Dirty）、默认预热空载 `:tab_*` 进程（~55–92 MB）、无上限保活多标签会话、C++ fast-shutdown `_exit(0)` 绕过 `onShutdown()` 导致 `/slot_closed` 丢失以及容器关闭后残留 `:crashhelper` 与 `START_STICKY` 前台服务是主要内存冗余来源；同时 `_workspace` 中的挂起容器纯内存持有，若存在 `SUSPENDED` 容器时直接停前台服务会令 LMK 杀主进程丢工作区。
  - *决策*：启用 `androidResources.noCompress += listOf("ja", "xpi")`；在 `GeckoConfigBuilder` 双写禁预热/保活 prefs 与 `toolkit.shutdown.fastShutdownStage = 0`；通过 `BrowserSessionLifecycleController` 将活跃 `GeckoSession` 封顶 2 个并结合 `onTrimMemory()`、起始页 `releaseSession()` 与 15s 媒体保护后台降活释放冗余渲染/内容进程；通过 `BrowserSlotCloseNotifier`（`Proxy.NO_PROXY`）+ `launchSeq` 校验确保退出与 LMK 恢复均彻底收割孤儿 `:crashhelper`/`:media`，并采用方案 A 仅在无活跃容器且无 `SUSPENDED` 挂起容器时自动停止 `ProxyEngineService`（`START_NOT_STICKY`）与 `ProxyControlServer`。

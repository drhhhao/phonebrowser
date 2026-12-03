# Changelog

本项目的所有重要特性新增、架构调整、缺陷修复与工程规范演进均记录在本文件中。
格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循 [语义化版本 SemVer](https://semver.org/lang/zh-CN/)。

---

## [Unreleased]

---

## [1.2.0] - 2026-12-03

### Added
- **多开容器工作台、浏览器内热接力切号与多开防关联体系（Atelier Vertex 五屏完整落地）**：
  - **三态工作台与两阶段零损热接力（`BrowserSlotManager` / `ContainerSwitchActivity`）**：引入 `ACTIVE / SUSPENDED / CLOSED` 三态模型，在主进程新增前台过渡页 `ContainerSwitchActivity`（`excludeFromRecents` + `singleTop`），彻底解决 Android 14–16 后台拉起限制（BAL）并严格遵守跨进程单例红线；切号执行 Phase 1 前置预检（连通性、启动守卫、工作台同 IP 精确强阻断）→ Phase 2 优雅挂起（强制保活标签页、最长 `6.5s` 等待并清理全部 `:browser*`/`:tab*`/`:gpu*`/`:rdd*`/`:socket*` 残余子进程、0 子进程窗口清理共享 `cache/gecko_temp`）→ Phase 3 拉起全新隔离进程（挂起恢复自动 `WORKSPACE_RESUME`，绝不触发冷启动清理或随机指纹）；
  - **同 IP 强阻断底部抽屉（`IpCollisionBlockSheet`）与工作台切换抽屉（`ContainerSwitcherSheet`）**：浏览器内底栏中位替换为叠层容器图标（`workspaceCount >= 2` 时显示炭黑等宽角标），环境盾抽屉收敛为「IP锁定中 · 关闭后可换」+「切换容器」+「关闭容器」；`ContainerSwitcherSheet` 经由 `ProxyControlServer` 回环控制面（`GET /containers`、`POST /workspace_close`、`GET /status` 新增 `workspaceCount` 与每容器 `tabCount`）展示已开工作台状态、隔离健康徽标（`零关联` / `同C段` / `双直连` / `同IP`）、挂起容器独立关闭与快速新开搜索列表；
  - **首页三态卡片与关闭态分层换 IP（`ProfilesScreen` / `ProfileActionSheet`）**：首页顶部实时状态胶囊同步展示 `运行中 · 挂起` 数量；卡片清晰区分运行中（`进入`）、已挂起（`N 标签 · IP` + `关闭`/`切入`）、已关闭动态代理（紧凑 `⟳ 换IP` 胶囊 + `打开`）与已关闭静态/直连代理（无换 IP 按钮，静态节点在 `⋯` 菜单置顶提供「更换代理节点」快捷入口）；
  - **多开防关联底层加固（`ProxyManager` / `ProfileRepository` / `ProfileEditorScreen`）**：单容器级 `POOL_NODE` 凭证覆盖（`poolSessionOverride*`）与 `DYNAMIC_API_POOL` 节点锁定（`pinnedEndpoint`），杜绝跨容器串联；新建、克隆与批量创建自动去重 `-sid-` 会话并调用 `allocateAntiCollisionFingerprint` 按 `(DPR, CPU, Audio, WebGL MSAA)` 四元组低冲突分配硬件指纹桶；首页碰撞提醒改用 ID 映射（`getIpCollisionByIdMap`）且仅对关闭态动态容器执行换 IP。

### Changed
- **单包 DEX 深度瘦身与多开热接力零泄漏切号提速（Step 1 全量落地）**：
  - **DEX 瘦身与零拷贝 mmap（`app/build.gradle.kts` / `app/proguard-rules.pro` / `AppIcons.kt`）**：移除 `material-icons-extended`（裁剪 11,078 个无用类），新增精准收录 48 枚 Material Outlined 矢量的轻量 `AppIcons.kt`；开启 `packaging.dex.useLegacyPackaging = false`（APK 内 DEX 全量非压缩存储以启用 Android 9+ 零拷贝共享 mmap）与 Release `isMinifyEnabled = true` + `isShrinkResources = true` 及完整 `kotlinx.serialization` / GeckoView JNI R8 规则（Debug 原始 DEX 从 `70.13 MB / 36,515 类` 降至 `40.17 MB / 25,437 类`，Release 单 DEX 降至 `6.41 MB / 6,877 类`）；
  - **切号交互与会话刷盘去重（`ContainerSwitcherSheet.kt` / `BrowserActivity.kt`）**：点选非活跃工作台卡片或快速新开项立即派发切号与关闭抽屉（跳过约 335ms `sheetState.hide()` 阻塞）；对 `persistTabsNow()` / `persistTabsAsync()` 增加快照指纹去重，消除切号链路中 5 次重复同步写盘；
  - **Phase 1 并行测速与短 TTL 预热缓存（`ProxyChecker.kt` / `UpstreamDialer.kt` / `ProxyManager.kt` / `BrowserSlotManager.kt` / `ProxyPrerequisiteMonitor.kt` / `ProfileRepository.kt`）**：`ProxyChecker` 默认通道与降级链路并行竞速双 HTTPS GeoIP 源并在胜出瞬间关闭慢连接防泄漏（显式单通道选择仍优先遵循）；`ProxyManager` 新增按 `(profileId, endpointSignature, checkChannel, networkEpoch)` 键控的 `25s` 短期预检缓存（网络/VPN/链式代理变更或代理配置修改即时递增 `networkEpoch` 失效），并在 `GET /containers` 仅对最近 3 个 `SUSPENDED` 容器做限频只读后台预热（绝不触碰已关闭容器、不消耗动态 API 池额度，且 Phase 1 命中缓存后仍完整执行全部断网/变 IP/变地区与工作台同 IP 强阻断守卫）；
  - **Phase 2 Cookie 导出并行重叠与即时唤醒（`BrowserActivity.kt` / `BrowserSlotManager.kt`）**：在 `launchContainerSwitch()` 启动过渡页前即并行触发静默 Cookie 导出与 `flushSessionState()`，关停阶段取消 200ms 硬延迟（已刷盘即 `0ms`，否则 `50ms`；5s 内无新导航且已落盘则 `0ms` 跳过，进行中则上限 `800ms` 汇合）；`BrowserSlotManager` 新增 `/slot_closed` `CompletableDeferred` 即时唤醒与更紧凑轮询（`30ms` / `25ms`），立即清理残余子进程并保持 0 子进程窗口清理 `gecko_temp` 与原子写 `active_locales.txt`；
  - **内置扩展同进程化与无闪烁转场（`BrowserActivity.kt` / `GeckoConfigBuilder.kt` / `ContainerSwitchActivity.kt` / `themes.xml`）**：启用 `GeckoRuntimeSettings.Builder.extensionsProcessEnabled(false)` 并双写 `extensions.webextensions.remote = false`（省去独立扩展子进程开销，同时严格保留 `extensionApplied` 阻断门禁防本机端口扫描泄漏）；窗口底色统一为 Alabaster `#FAFAFA` 并禁用切号过渡闪烁动画，修正纯净模式启动遮罩误导文案（区分「正在启动独立隔离引擎」/「正在初始化隔离通道」/「正在加载隐私隔离脚本」）；新增 `SwitchAccelerationAndSlimmingTest` 全覆盖单测套件。
- **全面移除运行期与挂起态热换 IP，收口僵尸进程与代理库泄漏点**：
  - 移除浏览器底栏、环境盾抽屉及监控页活跃隧道卡中的运行期「换 IP」按钮，停用后台定时轮换；`ProxyManager.rotateClosedProfileIp()` 与 `POST /rotate` 严格拒绝运行/挂起容器与静态/直连代理，并坚持先测通再落盘；
  - `MonitorScreen` 的「断开」「停止隧道」「清空缓存」及 `ProfilesScreen` 的删除/清缓存统一接入 `BrowserSlotManager.closeProfileCompletely()` / `deleteProfileSafely()` / `clearProfileStorageSafely()` / `clearAllBrowserCachesSafely()`，杜绝残留 `:browser0` 僵尸进程；
  - `ProxyLibrarySheet` 节点换 IP 增加已开容器占用校验、Webhook 结果校验与新出口连通性前置校验；`MainActivity.onResume()` 接入 `slotManager.reconcileProcessState()` 实现 Android LMK 杀进程即时自愈；
  - 修复浏览器断网熔断错误页过时文案与 `clearCacheOnLaunch` 清理 `cacheDir/<profileId>/cache2` 路径。
- **阶段 1 运行内存深度优化与多标签 / 退出生命周期治理（零风控妥协，Xiaomi 13 真机实测闭环）**：
  - **`omni.ja` 零拷贝共享映射（`app/build.gradle.kts`）**：新增 `androidResources { noCompress += listOf("ja", "xpi") }`，消除每个 Gecko 进程约 `14.53 MB` 的 `omni.ja` Private Dirty 解压副本；
  - **禁用空载预热进程与 Release 日志开销（`GeckoConfigBuilder.kt` / `BrowserActivity.kt`）**：双写 `dom.ipc.processPrelaunch.enabled = false`、`dom.ipc.keepProcessesAlive.{web,extension,privilegedabout} = 0`，消除常驻空载 `:tab_*` 预热进程；Release 下自动关闭 `.consoleOutput(BuildConfig.DEBUG)`、`consoleservice.logcat` 与 `devtools.console.stdout.chrome`，且 `GeckoRuntime.create` 改传 `applicationContext`；
  - **多标签生命周期、2 活跃会话 LRU 自动休眠与 `onTrimMemory()`（`BrowserSessionLifecycleController.kt` / `BrowserActivity.kt`）**：补齐切标签、新建标签、子窗口、起始页（`releaseSession()` 分离渲染面防 `onSurfaceChanged` 误激活）与 `onStop()`/`onStart()`（带 15s 后台宽限与 `MediaSession.Delegate` 音视频保护）的 `setActive` + `setPriorityHint` 管控；启动 `initialExtraUrls` 改为按需懒加载占位；同容器活跃 `GeckoSession` 严格封顶 2 个，超限自动保存 `SessionState` 并关闭最久未访问后台会话，切回时无感懒恢复；重写 `onTrimMemory()` 清理内存 `faviconBitmaps` 并按压级休眠后台标签；
  - **闲置前台服务与孤儿进程零残留（`BrowserSlotManager.kt` / `ProxyEngineService.kt` / `ProxyManager.kt`）**：`ProxyEngineService` 改为 `START_NOT_STICKY` 并延后至隧道就绪后再拉起（消除通知栏闪现 `0 个隧道`）；采用方案 A 在无活跃隧道、无活跃/启动中 `:browser0` 且无 `SUSPENDED` 挂起容器时自动停止 `ProxyEngineService` 与 `ProxyControlServer`；`releaseSlot()`、`closeProfileCompletely()` 与 `reconcileProcessState()` 统一收割孤儿 `:crashhelper` / `:media` 并清理 `gecko_temp`（单容器 Debug 实测总 PSS 从 `682.7 MB` 降至 `532.6 MB`、4 跨站标签封顶 `739.7 MB`、关闭回桌面实现 0 孤儿进程与 0 前台服务）。

### Fixed
- **修复 Gecko C++ fast-shutdown 跳过 `onShutdown` 导致退出容器误标「已挂起」与孤儿进程残留**：
  - 在 `GeckoConfigBuilder.kt` 双写 `toolkit.shutdown.fastShutdownStage = 0`（避免 GeckoView 153 C++ `MaybeFastShutdown` 直接 `_exit(0)` 绕过 `GeckoRuntime.Delegate.onShutdown()`），并新增 `BrowserSlotCloseNotifier.kt`（直连 `HttpURLConnection(Proxy.NO_PROXY)` + JVM ShutdownHook 幂等兜底）与 `launchSeq` 关联校验（`ProxyControlServer.kt` / `ProxyManager.kt` / `BrowserSlotManager.kt`），同时对 `BrowserActivity.controlHttp` 强制设置 `Proxy.NO_PROXY` 防系统 Wi-Fi 代理劫持回环 IPC；
  - 修复 `BrowserActivity.onDestroy()` 在切号 `JOIN_IN_FLIGHT` 窗口内取消回调导致 `:browser0` 挂起的隐患，并补齐 `MemoryOptimizationStage1Test.kt` 14 项全链路单测（全仓 19 套 / 128 项单元测试全部通过）。

---

## [1.1.0] - 2026-12-02

### Added
- **浏览器起始页搜索框、AI 官网图标体系、登录态智能直达与地址栏全选优化**：
  - **起始页中心搜索框与下拉联想抽屉**：在 `BrowserActivity.kt` 起始页 `PhoneBrowser` 标题下方新增 `48dp` 全圆搜索输入框（带当前搜索引擎微标），点击顺滑向下展开圆润下拉联想抽屉（适配软键盘高度、支持背板点击与上滑收起）；点击底部地址栏进入搜索抽屉时通过 `TextFieldValue` 自动全选当前网址（浅蓝高亮，首字输入直接覆盖且不误触发历史筛选）；
  - **默认 8 席 AI/主流官网图标 + 全端统一图标组件**：默认快捷访问升级为 `ChatGPT / Grok / Claude / Gemini / Google / Perplexity / DeepSeek / YouTube`，内置 13 套高清矢量图标（`ic_site_*.xml`）与 `SiteBrandIcon.kt`，统一覆盖起始页网格（支持右上角 `+ 添加` 与自定义后末尾虚线 `添加` 格）、下拉搜索浮层、多标签页切换网格及书签抽屉（含输入网址实时匹配预览）；
  - **零泄漏代理 Favicon 抓取与隔离缓存**：在 `background.js` 新增 `FETCH_FAVICON`（经 Gecko 当前环境代理栈抓取并原生光栅化为 `64×64` PNG，拦截局域网/本机地址），通过 `ProfileFaviconCache.kt` 按环境目录 `profile_browser_data/<profileId>/favicons/` 物理隔离落盘；
  - **三层登录态智能直达**：新增纯逻辑引擎 `QuickAccessEngine.kt` 及单元测试 `QuickAccessEngineTest.kt`、`ProfileFaviconCacheTest.kt`，结合应用工作台直达 URL、优先切换已打开同站标签页（严格隔离 `gemini.google.com` 与 `google.com` 等多应用子域），以及 `background.js` `GET_COOKIE_SUMMARY` 识别有效登录 Cookie 后优先回跳登录态站内页（自动过滤登录/验证页并保护自定义深链书签）。
- **GitHub Releases 应用内更新检查与安全安装**：
  - 新增主进程 `AppUpdateManager.kt`、`AppUpdateModels.kt`、`AppUpdateParser.kt` 及单元测试 `AppUpdateParserTest.kt`，对接 `drhhhao/phonebrowser` GitHub Releases 自动检查新版本、下载 APK 并校验 SHA-256；
  - 新增 `AppUpdateSheet.kt`、`MonitorScreen.kt` 检查更新入口、`AndroidManifest.xml` 作用域 `FileProvider`（`res/xml/file_paths.xml`）与 `REQUEST_INSTALL_PACKAGES` 权限适配（严格仅在主进程初始化，绝不触碰 `:browser*` 子进程）。
- **GitHub Actions CI 与自动签名发版流水线**：
  - 新增 [`.github/workflows/ci.yml`](.github/workflows/ci.yml)（`main` 分支 push / PR 自动执行敏感文件拦截、全量单元测试、Debug APK 构建与产物归档）；
  - 新增 [`.github/workflows/release.yml`](.github/workflows/release.yml)（推送 `v*` SemVer 标签或手动 `workflow_dispatch` 自动运行单测门禁、注入 GitHub Secrets Release 签名构建 `arm64-v8a` APK、`apksigner` 验签、生成 `SHA256SUMS.txt` 并发布 GitHub Release）；
  - 增强 `app/build.gradle.kts` 支持环境变量 / 本地 `keystore.properties` 签名注入及 `-PversionName` / `-PversionCode` 构建期版本号覆盖，并修正 `gradlew` Linux 可执行权限位。
- **对标 RoxyBrowser 补齐环境本地数据与会话保留全链路（标签页 / 历史 / 书签 / 密码 / 优雅退出刷盘与 Cookie 自动双向同步）**：
  - 新增纯 Kotlin 原子持久化存储 `ProfileBrowserDataStore.kt`（按环境隔离存放于 `files/profile_browser_data/<profileId>/`，不跨进程触碰主进程单例）及配套单元测试 `ProfileBrowserDataStoreTest.kt`、`ProxyControlServerTest.kt`；
  - **保留标签页（`keepTabsOnClose`）**：接入 GeckoView `ProgressDelegate.onSessionStateChange`、`flushSessionState()` 与 `restoreState(SessionState)`，实时及退前持久化标签页列表、活跃索引与后退/前进会话栈；下次启动在指纹扩展就绪后恢复上次全部标签（非活跃标签采用按需懒恢复，避免多标签同时加载导致代理突发与内存峰值），关闭开关时自动清空旧快照并按预设启动页打开；
  - **记录浏览历史（`saveHistory`）**：接入 GeckoView `GeckoSession.HistoryDelegate`（`onVisited` / `getVisited`）与 `onTitleChange` 标题回填，按环境独立持久化访问记录；新增浏览器内 `BrowserHistorySheet`（搜索、直达、单条删除、清空）与地址栏实时历史联想建议；
  - **加载自定义书签（`enableBookmarks`）**：支持窗口级 `BrowserProfile.customBookmarks` 与全局共享书签 `ProfileRepository.globalBookmarks`（纳入全量备份导出/恢复），新增 `BookmarkManagerSheet`（单条添加、一键收藏当前页、支持 Chrome/Firefox HTML 与 `标题|网址` 批量导入）及控制面 `POST /save_bookmarks` 跨进程同步；开启后起始页与地址栏加载用户自定义书签；
  - **密码保存与自动填充（`forbidSavePassword`）**：在 `GeckoConfigBuilder` 双写 `signon.rememberSignons` 与 `signon.autofillForms`，接入 `GeckoRuntimeSettings.Builder.loginAutofillEnabled`、`Autocomplete.StorageDelegate`（含防钓鱼域名匹配与窗口预设平台账号融合）及 `GeckoSession.PromptDelegate`（`onLoginSave` 原生保存确认 + `onLoginSelect` 键盘上方非模态悬浮填充条，零 JS 注入且不抢焦点）；在 `BrowserActivity` 与 `GeckoView` 禁用宿主机 Android/OEM Autofill 框架防止跨环境凭据泄漏与双重弹窗，并在浏览器抽屉新增 `BrowserPasswordsSheet`（支持显隐、复制、2FA 验证码复制、手动新增与清理）；
  - **优雅退出刷盘与防覆盖智能 Cookie 同步**：新增 `BrowserCookieSyncCoordinator.kt` 及单测 `BrowserCookieSyncCoordinatorTest.kt`，收口启动 `CONFIG_APPLIED` 双发竞态、端口未就绪延后导入与未就绪退出误覆盖防护；监听 `GeckoRuntime.Delegate.onShutdown()`（真机实测 `sessionCheckpoints.json` 全量完成至 `profile-before-change: true`、`cookies.sqlite-wal` 刷盘归零，搭配 `3s`/`2.5s` 兜底超时并将切环境等待上限增至 `5s`）；退出与切后台自动静默导出最新 Cookie 回写主进程 SQLite，启动时通过规范化 SHA-256 哈希比对仅在首次导入、手动修改或 `cookies.sqlite` 缺失时注入（严格遵守 `clearCookieOnLaunch`）；
  - **真机实测收口（Xiaomi 13 / GeckoView 153）**：过滤 `VISIT_REDIRECT_SOURCE` / `VISIT_REDIRECT_SOURCE_PERMANENT` 避免 301 重定向重复记录并在 `onPageStart` 及时复位标题消除旧页标题污染与无标题页残留「新标签页」；优化地址栏弹层首次展开即展示「最近浏览」与 2 行防挤压「自定义书签」卡片（编辑输入后再实时过滤联想）。
- **外部应用唤起防泄漏拦截机制（`intent://` 与外部 Scheme 安全门禁）**：
  - 新增纯逻辑解析器 `ExternalAppUriParser.kt` 及单元测试 `ExternalAppUriParserTest.kt`，精准区分浏览器内建协议与外部应用唤起（`intent://`、`tg://`、`market://`、`mailto:` 等），提取目标包名、校验安全 `http(s)` 回退链接（过滤 `javascript:`/`file:` 等恶意回退），并标记 `com.google.android.gms` 等高风险系统服务；
  - `BrowserActivity.kt` 实现 `NavigationDelegate.onLoadRequest()`，拦截所有外部应用唤起并弹出 `Atelier Vertex` 风格防泄漏确认框（默认「保持隔离」、可选「网页内打开」或经 `component = null` + `CATEGORY_BROWSABLE` + 去授权 flag 加固的「仍要唤起本机」），同时防止被拦截的外部 URI 污染底部地址栏。
- **纯净模式 UI 分层与强风控 iOS 锁定（Atelier Vertex）**：
  - 增强 `CommonComponents.kt` 中的 `InlineMiniSegmented` 与 `InsetSegmentedRow`，支持整组禁用态（扁平低饱和轨道与无阴影选中胶囊）、单项禁用态（`disabledValues` 锁定图标 `Icons.Outlined.Lock` 与不可点击）及自定义 `subtitleContent`；
  - `ProfileEditorScreen.kt` Tab 3「渲染与媒体」按引擎真实能力分层展示：纯净模式下顶部展示 `5项原生 · 4项仅JS`，依次为 **3 项全原生**（`WebGL 元数据`、`WebGPU`、`字体` 上移紧随其后，翡翠绿菱形点）、**2 项部分原生**（`WebGL 图像` 仅 MSAA、`AudioContext` 仅采样率，琥珀色菱形点），底部以 `#F5F5F7` 分隔条（`纯净未启用 / 仅JS生效`）收纳 **4 项仅 JS 置灰禁用项**（`Canvas`、`ClientRects`、`SpeechVoices`、`媒体设备`）；更新「风控对抗模式」绿条为 `C++ 原生防关联 / 零JS注入`，更新顶部概要卡 `Canvas/GL` 为 `原生防关联`；
  - 纯净模式下在 Tab 0「操作系统」与 `DeviceModelPickerSheet` 中锁定跨内核 `iOS 模拟` / `Apple iPhone`（平铺浅灰卡片、`已禁用` 徽章、`强风控禁跨内核` 副标题与锁标，底部状态切换为 `纯净模式仅限安卓`）；从 iOS 开启纯净模式时自动切回随机安卓同源模板（保留 `seed`）并弹出提示，同时将 `Canvas BLOCK` 回退为 `NOISE`。
- **多进程区域同步与 C++ 防关联引擎增强（完成 `REPORT.md` + `RECHECK.md` 实机验收闭环）**：
  - `PhoneBrowserApp.kt` + `GeckoConfigBuilder.kt` + `BrowserActivity.kt`：在启动前落盘 `files/gecko_configs/active_locales.txt`，由 `:browser*` 及 GeckoView `:tab*` 内容子进程在 `PhoneBrowserApp.onCreate()` 读取并同步 `Locale.setDefault()` / `LocaleList.setDefault()` / `resources`（严格遵守零访问主进程单例红线），彻底消除 `:tab_*` 继承宿主机 `zh-CN` 导致的 `Intl` 与 `langGroup` 泄漏；
  - C++ 字体防检测重构：`NOISE` 模式采用 `layout.css.font-visibility = 1` + 空 `font.system.whitelist` + 强制 `font.name.sans-serif.{x-western,x-unicode,zh-CN} = "Roboto"` + 按 `seed` 派生的 `font.name.{serif,monospace}`、`font.size.{variable,monospace}` 与 `font.minimum-size`（彻底屏蔽 `MiSans` / `MI Lan Pro VF`，零多语种/中文错误页豆腐块，恢复 CreepJS `Fonts 7/51` 并激活各环境差异化 `font_preferences`）；
  - 重启稳定与高熵原生信号：在官方 Stock GeckoView 153 AAR 上显式关闭 RAM-key FPP（`privacy.fingerprintingProtection = false`、`overrides = ""`、`remoteOverrides.enabled = false`），实现跨重启 Canvas/WebGL 100% 稳定、真机 Adreno 硬件能力自洽与 CreepJS 0 标红；升级 9 档精确整数 `apd`（`60/apd`，`apd=19..27`）移动端 DPR 桶、连续非整数存储配额（`15_000_000..52_400_000` KiB）、`SplitMix64` 派生 `webgl.msaa-samples`（`2`/`4`）、`media.cubeb.force_sample_rate`（`44100`/`48000`）、`ui.prefersReducedMotion`，并将 18 套安卓模板均分 `4 / 6 / 8` 核；
  - Fenix 同源区域对齐：`alignLanguagesToGeckoLocales()` 与 `ProxyManager` 保留完整区域主标签（如 `tr-TR, tr, en-US`）同时映射 `intl.locale.requested = "tr"`，使 `navigator.language`、`Accept-Language` 与 SpiderMonkey `Intl` 统一解析为 `tr-TR`。
- 建立面向多 AI 无缝接手与长期维护的完整工程化规范体系：
  - 新增根目录 [`AGENTS.md`](AGENTS.md) 与 [`CLAUDE.md`](CLAUDE.md) AI 自动入口契约，置顶**防幻觉与高频需求校准协议**（先查源码零脑补、《动手前对齐摘要》、分阶段停靠校准、最小改动原则）及 7 条硬性架构红线；
  - 新增 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)（双进程拓扑、`ProxyControlServer` IPC 协议、双层防检测映射、SQLite JSON 演进规则与 ADR 决策记录）；
  - 新增 [`docs/WORKFLOW_AND_SOP.md`](docs/WORKFLOW_AND_SOP.md)（含三道强制人机校准门禁的 6 步开发闭环、分支与提交规范、高频场景操作手册与真机 8 项防泄漏验收清单）；
  - 新增 [`docs/UI_DESIGN_SYSTEM.md`](docs/UI_DESIGN_SYSTEM.md)（`Atelier Vertex` 视觉 Token、三轨字体、弹簧动效、打板前置流程与二级标签字数铁律）；
  - 新增 [`docs/TROUBLESHOOTING.md`](docs/TROUBLESHOOTING.md) 实战排障指南；
  - 初始化 Git 仓库与 `.gitignore`，校准并升级 [`README.md`](README.md)。

### Fixed
- 修复 `RECHECK2` 审计暴露的非真机配置异常（消除 Fingerprint.com `Rare Device: Yes` 与 `Suspect Score` 异常抬升）：
  - `BrowserSlotManager.kt` + `GeckoConfigBuilder.kt`：读取宿主机物理屏短边像素并动态收敛整数 `apd` DPR 档位，确保 CSS 视口宽严格落在经真机实测零红灯的 `360..410 px` 区间（`1080×2400` 屏精确保留 `3.0 / 2.8571 / 2.7273` 三档即 `360×800 / 378×840 / 396×880`，剔除触发 `Rare Device: Yes` 的 `342px`、`414×920` 与 `486×1080` 档）；
  - 对齐官方 GeckoView 153 `greprefs.js` 安卓默认值：保留 `layout.css.font-visibility = 1`、`font.system.whitelist = ""` 与 `sans-serif = "Roboto"`（继续屏蔽 `MiSans`/`MI Lan Pro VF` 且零豆腐块、CreepJS `Fonts 7/51`），将 `font.size.variable` 固定 `16`、`font.size.monospace` 固定 `12`、`font.minimum-size` 固定 `0`、`font.name.monospace` 固定 `"Droid Sans Mono"`（移除 `"Cutive Mono"`）；
  - 将 `ui.prefersReducedMotion` 显式固定写入 `0`（同步覆盖旧环境 `prefs.js` 中已持久化的 `1`）。
- 修复 `geo.provider.network.url` 中 JSON 双引号在 `$MOZ_DEFAULT_PREFS` YAML 序列化时触发的解析告警（改用 `%22` 百分号编码），并移除无效的 `font.size-adjust.*` 偏好键；
- 确保 `ProfileRepository.clearProfileStorageDir()` 在删除或重置环境时同步递归清理 `cache/<profileId>` 目录（与 `gecko_profiles/<id>`、`gecko_configs/<id>.yaml` 保持一致）；
- 保持非纯净 Hook 模式（`page_hook_template.js`）下主线程与 Worker 确定性钩子、错误堆栈清洗及 Firefox UA 免 JS 像素扰动策略与引擎层对齐。

---

## [1.0.0] - 2026-12-01

### Added
- **隔离引擎与热接力槽位**：基于 Mozilla GeckoView 153 实现独立 `--profile` 磁盘目录物理隔离与 `:browser0` 进程串行无缝热接力切换（`BrowserSlotManager`）。
- **双层防检测指纹体系**：
  - 内置 15 套主流移动真机模板（含 Firefox 原生纯净全绿模板、Android 旗舰机型与 iOS 模拟）；
  - C++ 原生引擎层（`GeckoConfigBuilder` 双写 `geckoview-config.yaml` + `user.js`）：进程 `env.TZ` 时区、Gecko 153 C++ FPP 随机化、AOSP 字体白名单、BCP-47 与 `multilocale.txt` 对齐、WebRTC C++ ICE `proxy_only` 防泄漏、原生 Geolocation 注入；
  - 内置 WebExtension（`fingerprint_ext`）：`webRequestBlocking` 请求头对齐、局域网端口扫描防护、`zeroJsHookMode` 纯净开关及真实 Cookie 导入导出同步。
- **零泄漏本地代理与前置自检引擎**：
  - 每环境独立 `LocalSocks5Server`（远端 DNS `ATYP=0x03`、原子热换 IP `swapUpstream`、Kill Switch 断流熔断）；
  - 支持手动代理、代理池节点、主流动态住宅模板（BrightData / Oxylabs / IPRoyal / LunaProxy / Decodo）与动态 API 提取池；
  - 内置 `ProxyPrerequisiteMonitor` 实时检测系统 VPN TUN 与本机链式中转代理状态。
- **Atelier Vertex 移动端界面与单元测试基线**：
  - 完成环境卡片管理、抽屉式选择器、环境编辑器、代理库抽屉、实时流量监控页与内置多标签浏览器栏；
  - 建立涵盖配置生成、本地 SOCKS5 回环、代理语法解析、前置状态机、工具集与并发压力的 7 套单元测试套件。

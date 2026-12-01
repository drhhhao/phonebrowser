# PhoneBrowser 标准开发与验收流程（SOP）

本文档定义本项目从接到需求到交付归档的标准操作规程，确保无论是人工开发还是不同 AI 代理接力，都能保持代码干净、测试全绿、零架构回退。

---

## 1. 标准 6 步开发闭环（含三道防幻觉校准门禁）

任何功能新增、问题修复或重构均按以下 6 步推进，其中 **★ 标记处为强制人机对齐停靠点**：

```text
① 读码定界与需求对齐(★) ──▶ ② 方案/UI打板确认(★) ──▶ ③ 分支小步开发(异常即停★) ──▶ ④ 自动门禁自检 ──▶ ⑤ 真机闭环验收 ──▶ ⑥ 提交与文档同步
```

1. **读码定界与前置需求对齐（★ 校准门禁 1：未对齐不动代码）**
   - **先查源码**：严禁凭印象猜测实现，先读取涉及的真实源码文件与 [`AGENTS.md`](../AGENTS.md) 7 条架构红线；
   - **发出《动手前对齐摘要》**：向用户简明列出以下 4 点并等待确认（仅明显单行笔误修复可豁免）：
     ```markdown
     - **理解目标**：[一句话说明要达成的效果]
     - **拟改文件**：[基于真实源码列出会动哪几个文件及核心改法]
     - **不碰边界**：[明确哪些关联逻辑/界面保持不动]
     - **待确认点**：[列出歧义项或方案 A/B 选项；若完全明确则写“无”]
     ```
   - **确认后再动手**：收到用户明确同意（或解答待确认点）后，才允许开始修改业务代码。复杂方案也可配合聊天框 `/grill-me`（交互式问答对齐细节）或 `/plan`（分步计划审批）指令进行深度校准。
2. **前置设计 / UI 视觉打板（★ 校准门禁 2：先看样子再写界面）**
   - **数据或协议改动**：先确认 `@Serializable` 默认值兼容性与跨进程 `ProxyControlServer` 字段兼容性；
   - **界面视觉改动**：必须先按 [`docs/UI_DESIGN_SYSTEM.md`](UI_DESIGN_SYSTEM.md) 在 `界面打板/` 目录产出 HTML 效果图渲染 PNG，交用户确认视觉与字数后再改 Compose 代码。
3. **Git 分支隔离与分阶段开发（★ 校准门禁 3：遇偏即停、严禁加戏）**
   - 从干净的 `main` 分支切出功能或修复分支，严格遵守**最小改动原则**（绝不顺手修改用户未提及的周边代码）；
   - 若跨多个模块，每完成一个子阶段主动向用户同步进展；一旦发现源码实情与原计划冲突，**立即暂停汇报并重新对准方案**，严禁自行绕弯硬改。
4. **本地自动化门禁自检（必过实证，禁止口头声称通过）**
   - 运行 `powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1`（或 `.\gradlew.bat testDebugUnitTest`）确保全量单测 100% 真实通过；
   - 为新增的解析、配置生成、代理转发或状态判断逻辑补充单元测试；
   - 运行 `.\gradlew.bat assembleDebug` 确认 APK 完整构建通过。
5. **代码差异自审与真机验收**
   - 执行 `git status` 与 `git diff` 逐文件审查，清理临时日志与无关改动；
   - 安装至 Android 真机（配合 `.\启动手机投屏.bat`），按本文第 5 节《真机验收清单》逐项核验。
6. **规范提交与台账归档**
   - 按 Conventional Commits 规范提交代码；
   - 若涉及架构策略调整、新增配置维度或阶段发版，同步更新 `docs/` 与 [`CHANGELOG.md`](../CHANGELOG.md)，合并回 `main`。

---

## 2. Git 分支与提交信息规范

### 2.1 分支命名
- `main`：稳定主干，要求任何时刻均可编译且单测全绿。
- `feat/<short-name>`：新功能（例如 `feat/socks5-udp-guard`）。
- `fix/<short-name>`：缺陷修复（例如 `fix/cookie-utf8-length`）。
- `ui/<short-name>`：界面改版与交互调优（例如 `ui/proxy-drawer-polish`）。
- `refactor/<short-name>`：不改变外部行为的内部重构。
- `docs/<short-name>`：工程文档与规范维护。

### 2.2 Commit Message 格式
采用 `<type>(<scope>): <简明中文或英文摘要>`：
- **type**：`feat` | `fix` | `ui` | `refactor` | `test` | `docs` | `chore`
- **scope**：`browser` | `proxy` | `fingerprint` | `storage` | `editor` | `profiles` | `monitor`
- **示例**：
  - `feat(fingerprint): 新增音频采样率随环境 Seed 确定性派生`
  - `fix(proxy): 修复多字节中文 Cookie 回写 ControlServer 长度截断超时`
  - `ui(profiles): 按打板稿收紧首页环境卡片二级标签字数`

---

## 3. 高频开发场景操作手册（Playbooks）

### 场景 A：新增一个指纹伪装项或窗口偏好开关
1. **模型定义**：在 `data/model/FingerprintModels.kt` 的 `FingerprintConfig` 或 `WindowPreferences` 中新增属性，**必须赋予安全默认值**。
2. **载荷透传**：检查 `ProxyManager.buildRuntimePayload()` 是否需要结合 `ExitIpInfo` 计算动态生效值（如 `FOLLOW_IP` 模式）。
3. **引擎落地**：
   - 优先在 `browser/GeckoConfigBuilder.kt` 的 `collectPrefs()` 中使用 Gecko C++ 原生 `prefs` 实现，**务必同时写明开启态与关闭/真实态的显式重置值**；
   - 若需网络请求头或非纯净模式 JS 配合，同步更新 `assets/fingerprint_ext/background.js` 或 `page_hook_template.js`。
4. **编辑器 UI**：在 `ui/screens/ProfileEditorScreen.kt` 对应分组中添加配置控件，遵循二级标签 `≤ 12 字` 规范。
5. **单测锁死**：在 `app/src/test/.../GeckoConfigBuilderTest.kt` 中补充正反分支断言（验证 YAML 与 `user.js` 均生成预期键值）。

### 场景 B：新增代理提取格式或动态住宅服务商模板
1. 内置服务商模板在 `data/model/DeviceTemplates.kt` 中注册占位符规则（支持 `{user}`、`{country}`、`{COUNTRY}`、`{city}`、`{session}`、`{ttl}`、`{rand8}`）；
2. 文本/链接智能识别规则在 `proxy/ProxyParser.kt` 中扩展；
3. 在 `app/src/test/.../ProxyParserTest.kt` 中补充正常格式、边界异常格式与会话轮换单测。

---

## 4. 自动化单元测试门禁说明

运行命令：`.\gradlew.bat testDebugUnitTest`

| 测试套件 | 守护的核心边界 |
| :--- | :--- |
| `GeckoConfigBuilderTest.kt` | 验证 `geckoview-config.yaml` 与 `user.js` 双写一致性、Locale 对齐、FPP 开关、WebRTC 防泄漏参数、正反模式状态重置 |
| `LocalSocks5ServerTest.kt` | 验证本地 SOCKS5 协议握手、远端域名解析转发、`swapUpstream` 原子热切换、Kill Switch 断流熔断、本地端口扫描拦截 |
| `ProxyParserTest.kt` | 验证多格式代理粘贴批量解析、动态住宅占位符展开、嵌入式 Session Token 轮换 |
| `ProxyPrerequisiteCheckerTest.kt` | 验证系统 VPN / 隧道 / 本机链式中转状态机判定与冲突诊断 |
| `LocaleCatalogTest.kt` | 验证全球国家/地区、时区与语言映射完整性 |
| `RoxyUtilsTest.kt` | 验证多格式 Cookie 自动识别与归一化、端口白名单解析、TOTP 等工具函数 |
| `StressEngineTest.kt` | 验证高并发连接与频繁热切换下的端口/线程资源零泄漏 |

---

## 5. 真机闭环验收清单（QA Checklist）

涉及浏览器引擎、代理链路或重大 UI 变更时，发版前需在 Android 真机逐项验证：

- [ ] **1. 前置网络胶囊自检**：顶部前置状态胶囊能准确反映 VPN / 链式代理状态，点击可正常弹出诊断抽屉。
- [ ] **2. 环境秒开与热接力切换**：打开环境 A 后返回主界面直接打开环境 B，旧 `:browser0` 平稳退出、环境 B 正常加载且无黑屏或卡死。
- [ ] **3. 出口 IP 与归属地一致**：访问 `https://browserleaks.com/ip`，页面显示的 IP、国家、时区与环境顶栏状态胶囊一致。
- [ ] **4. WebRTC 零泄漏**：访问 `https://browserleaks.com/webrtc`，确认无本机局域网 IP、无运营商真实公网 IP、无 `198.18.x.x` 虚拟网卡地址泄漏。
- [ ] **5. 语言与时区自洽**：检查 `navigator.language`、`Accept-Language` 请求头、`Intl.DateTimeFormat().resolvedOptions()` 时区及语言完全对齐，不暴露宿主机中文系统特征。
- [ ] **6. 浏览器内一键热换 IP**：在动态代理环境下点击浏览器工具栏“换 IP”，页面刷新后出口 IP 更新且浏览器无需重启。
- [ ] **7. Kill Switch 熔断有效**：故意填入不可达代理端口并开启熔断，浏览器必须阻断联网，绝不回退显示手机真实网络 IP。
- [ ] **8. Cookie 隔离与持久化**：在环境 A 登录/写入测试 Cookie 并关闭保存，打开环境 B 确认完全隔离无残留，重开环境 A 确认登录态完整恢复。

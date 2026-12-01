# Changelog

本项目的所有重要特性新增、架构调整、缺陷修复与工程规范演进均记录在本文件中。
格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循 [语义化版本 SemVer](https://semver.org/lang/zh-CN/)。

---

## [Unreleased]

### Added
- 建立面向多 AI 无缝接手与长期维护的完整工程化规范体系：
  - 新增根目录 [`AGENTS.md`](AGENTS.md) 与 [`CLAUDE.md`](CLAUDE.md) AI 自动入口契约，置顶**防幻觉与高频需求校准协议**（先查源码零脑补、《动手前对齐摘要》、分阶段停靠校准、最小改动原则）及 7 条硬性架构红线；
  - 新增 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)（双进程拓扑、`ProxyControlServer` IPC 协议、双层防检测映射、SQLite JSON 演进规则与 ADR 决策记录）；
  - 新增 [`docs/WORKFLOW_AND_SOP.md`](docs/WORKFLOW_AND_SOP.md)（含三道强制人机校准门禁的 6 步开发闭环、分支与提交规范、高频场景操作手册与真机 8 项防泄漏验收清单）；
  - 新增 [`docs/UI_DESIGN_SYSTEM.md`](docs/UI_DESIGN_SYSTEM.md)（`Atelier Vertex` 视觉 Token、三轨字体、弹簧动效、打板前置流程与二级标签字数铁律）；
  - 新增 [`docs/TROUBLESHOOTING.md`](docs/TROUBLESHOOTING.md) 实战排障指南；
  - 初始化 Git 仓库与 `.gitignore`，校准并升级 [`README.md`](README.md)。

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

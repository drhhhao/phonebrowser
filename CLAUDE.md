# CLAUDE.md

请完整遵循项目根目录的 AI 协作与工程总入口契约：

@AGENTS.md

## 快速提醒
0. **防幻觉与高频校准第一**：先读真实源码再说话，严禁脑补 API 或需求细节；除极小单点修复外，动手写代码前必须先向用户发出《动手前对齐摘要》（目标、拟改文件、不碰边界、待定分歧），经用户确认后再改码；复杂任务分阶段停靠校准，严禁顺手乱改无关代码。
1. 动手前先读 `AGENTS.md` 中的 **7 条架构红线** 与 **按需必读文档路由表**（`docs/ARCHITECTURE.md`、`docs/WORKFLOW_AND_SOP.md`、`docs/UI_DESIGN_SYSTEM.md`、`docs/TROUBLESHOOTING.md`）。
2. 任何界面视觉改版必须先遵循打板确认流程与 `Atelier Vertex` 设计规范（二级说明 ≤ 12 字，小标签 2～4 字）。
3. 交付代码前必须运行 `.\gradlew.bat testDebugUnitTest` 确保全量单测通过，并在结构或功能变更时同步更新 `docs/` 与 `CHANGELOG.md`。

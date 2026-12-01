# PhoneBrowser 视觉与交互设计系统规范（Atelier Vertex）

本项目界面采用定制的 **`Atelier Vertex`（静奢日光 · 液态奶白毛玻璃 + 瑞士极细网格）** 设计语言，彻底区别于常规深色极客工具或原生默认 Material 3 模板。任何开发者或 AI 修改 UI 前必须遵守本规范。

---

## 1. 界面变更前置铁律：先打板，后改码

涉及**页面布局重构、新弹窗/新屏幕设计、配色调整、组件样式改版**时，严禁直接上手盲改 Compose 代码：

1. **视觉打板阶段**：
   - 在 `界面打板/<改动主题>/` 下编写 `proof.html` 与 `render.py`（或交由专职 `ui-designer` 子代理完成），通过本机 Chrome Headless 渲染出高清对照效果图 PNG（参考 `界面打板/roxy-v2/` 与 `界面打板/roxy-v2-sheets/`）；
   - 将效果图交由用户审阅确认。
2. **Compose 落地阶段**：
   - 效果图拍板后，严格复用 `ui/theme/Theme.kt`、`ui/components/CommonComponents.kt` 与 `ui/components/VertexPickerSheets.kt` 中的既有 Token 与组件实现，禁止在业务 Screen 文件内私自拼凑风格不统一的卡片或弹窗。

---

## 2. 色彩语义 Token（严禁硬编码陌生色值）

所有颜色统一从 `com.phonebrowser.app.ui.theme.*` 引用：

| 层级分类 | Token 名称 | 色值 | 标准用途 |
| :--- | :--- | :--- | :--- |
| **日光画布层** | `PaperWhite` | `#FFFFFF` | 核心卡片底色、纯白主容器 |
| | `Alabaster` | `#FAFAFA` | 页面主背景、输入框浅底 |
| | `WarmSand` / `WarmMist` | `#F6F4F0` / `#F3F1ED` | 暖调次级衬底、分组背景过渡 |
| **液态毛玻璃** | `LiquidGlass` / `LiquidGlassStrong` | `80% ~ 92% 白` | 悬浮顶栏、底部导航栏、抽屉弹窗蒙层 |
| | `LiquidGlassBorder` | `#E8FFFFFF` | 毛玻璃高光白边描边 |
| **墨色文字层级** | `InkPrimary` | `#171717` | 一级标题、正文主色、主操作实心黑按钮（CTA） |
| | `InkSecondary` | `#525252` | 次级说明正文、常规图标 |
| | `InkTertiary` | `#8C8C8C` | 分组小标题、占位提示、时间戳 |
| **瑞士极细线** | `SwissLine` / `SwissLineSoft` | `#E8E8E8` / `#F1F1F1` | `1dp` 卡片边框、列表内嵌分割线 |
| **克制语义点缀** | `VertexSky` | `#2563EB` | 选中焦点、链接与信息态点缀（低饱和度背景用 `VertexSkySoft`） |
| | `DiamondEmerald` | `#10B981` | 代理连通、环境运行中、前置就绪 |
| | `DiamondAmber` | `#EA580C` | 延迟偏高、待开启链式中转提醒 |
| | `DiamondRose` | `#E11D48` | 连接失败、阻断报错、危险删除操作 |
| | `DiamondViolet` | `#7C3AED` | 动态提取池 / 特殊高级标签点缀 |

---

## 3. 三轨排版字体体系

在 `Theme.kt` 中定义了明确分工的三轨字体族，严禁混用：

1. **`AtelierSerifFamily`（衬线体）**：仅用于页面大标题（`displayLarge` / 品牌抬头 / 核心计数大字），营造静奢编辑感。
2. **`AtelierSansFamily`（无衬线体）**：用于绝大多数卡片标题、表单项名称、按钮文案与说明文字，保证移动端高可读性。
3. **`AtelierMonoFamily`（等宽字体）**：**凡涉及 IP 地址、端口号、延迟毫秒数（`ms`）、流量统计、指纹 Seed、槽位编号**，一律使用等宽字体对齐展示。

---

## 4. 核心组件与 120Hz 动效规范

优先复用 `CommonComponents.kt` 与 `VertexPickerSheets.kt` 中的标准积木：

- **容器与装饰**：`SwissCard`（瑞士细线卡片）、`LiquidGlassSurface`（毛玻璃容器）、`CrosshairFrame`（精密十字准星角标框）、`InsetDivider`（内缩极细分割线）、`DiamondDot`（菱形微状态点）。
- **按钮与输入**：`VertexPrimaryButton`（炭黑主按钮）、`VertexSecondaryButton`（细边次级按钮）、`CompactTextField`（紧凑型单行/多行输入）。
- **选择器弹窗**：统一采用底部抽屉式搜索/分组弹窗（`VertexPickerSheets.kt`、`DeviceModelPickerSheet.kt`、`ProxyLibrarySheet.kt`），禁止弹出原生简陋的 `AlertDialog` 单选列表。
- **物理弹簧动效（`AtelierMotion`）**：所有可点击卡片、胶囊与按钮优先挂载 `Modifier.springClickable()`（按压微缩 `0.965f` + `PressSpring` 回弹），抽屉与卡组切换统一使用 `AtelierMotion.DeckSpring / SheetSpring`。

---

## 5. 界面文案与二级标签铁律

移动端屏幕寸土寸金，界面文字必须克制、精准、言简意赅：

1. **二级说明灰字 ≤ 12 个汉字**（包括标题下方副标题、设置项解释说明、卡片次行摘要、顶部状态横幅）：
   - ✅ 正确示例：`随出口 IP 自动匹配时区`（11 字）、`系统 VPN 已生效`（8 字）、`断流熔断保护已开启`（9 字）
   - ❌ 错误示例：`开启此选项后系统将会在每次启动浏览器时根据当前代理的出口IP地址自动为您设置对应的时区`（冗长塞字，严禁出现）
2. **状态小标签 / 胶囊徽章 2～4 个汉字**：
   - ✅ 正确示例：`已通过`、`检测中`、`随IP`、`纯净态`、`粘性`、`直连`
   - ❌ 错误示例：`当前代理检测已通过`、`跟随代理IP自动设置`
3. **单行原则**：二级标签只说一件事，一律设置 `maxLines = 1` + `TextOverflow.Ellipsis`，严禁在紧凑行内折行撑坏卡片高度。

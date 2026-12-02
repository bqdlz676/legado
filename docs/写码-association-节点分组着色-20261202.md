# 写码-association-节点分组着色与图例状态机（WB94）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/NodeColorState.kt`（203 物理行 / 有效 56）
  - 作用：节点模型（`ColorNode`：id、分组键）、归属快照（`ColorAssignment`）、图例条目（`LegendEntry`：分组键、色档键、节点数）、四态 sealed（`Idle` / `Colored` / `Ungrouped` / `Rejected`）、事件（`ColorNodes` / `RecolorNode` / `Reset`）、拒绝原因码与集中阈值；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`ColorNode` :24、`ColorAssignment` :36、`LegendEntry` :48、`ColorRejectReason` :60、`NodeColorLimits` :82、`NodeColorState` :136、`NodeColorEvent` :187。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/NodeColorAssigner.kt`（181 物理行 / 有效 128）
  - 作用：纯函数分配器 `assign`（分组键 trim 归一、非空分组按字典序取档、超档循环复用并回报复用次数、空白键归默认档、重复 id / 空调色板 / 默认档越册拒绝、图例字典序稳定输出带计数、同输入幂等、不依赖 hash 序）+ `reduce` 事件归约；拒绝带原因码，复用不静默。
  - 符号行号：`NodeColorAssigner` :17、`assign` :27、`reduce` :95、`onRecolor` :107、`findDuplicateIds` :139、`buildLegend` :154。
- 单测：`app/src/test/java/io/legado/app/ui/association/NodeColorAssignerTest.kt`（282 物理行 / 有效 213，20 个 `@Test`）
  - 覆盖：单组一档、两组两档、超档复用并回报、空白键默认档、单节点、图例节点计数、字典序稳定、幂等、乱序同果、调色板正好用满、色档键在册、大节点集（300 节点 / 12 组）抽样、全未分组、重复 id 拒绝留痕、空调色板拒绝、默认档越册拒绝、复用次数累计、重着色空白拒绝、重着色未在册拒绝、重置回空闲。

### 阈值锚点（W21）

- 调色板档数 `PALETTE_SLOT_COUNT = 6`：兜底——`docs/路线-D15-现代小说人物关系.md:143` 只定节点暖金 / 铜色细线 / 朱砂虚线的单点视觉口径，未列分组配色档数；`docs/契约-设计token.json` 冻结 12 色 token 中可作节点分组前景色的在册色共六枚，档数取 6，与下档清单一一对应。
- 六档键名回源 `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt`（禁自造色值）：`brand_gold` BRAND_GOLD:40、`text_accent` TEXT_ACCENT:37、`stone_blue` STONE_BLUE:59、`brand_copper` BRAND_COPPER:43、`text_secondary` TEXT_SECONDARY:31、`text_tertiary` TEXT_TERTIARY:34。
- 默认档键 `DEFAULT_SLOT_KEY = "text_tertiary"`：取在册灰褐（ComponentPalette.kt:34，辅助 / 占位灰褐），中性不抢分组色；默认档键必须在调色板内，否则按 `EMPTY_PALETTE` 拒绝。
- 色值口径：D15:144「色值只取既有 token（InkTokens / CardTokens / ComponentPalette），禁内联 hex、禁新造色值」；本件只持键名串，Long ARGB 换算与描色归视觉层另单。

### 预算（W20b）

- R 值：公开入口 2（`assign` / `reduce`）+ sealed 分支 7（状态 4 + 事件 3）= R=9，标准件档。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。
- 实测：主件有效 56+128=184，单测有效 213；三件均 IN-BAND，无超档，无需拆件说明。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/NodeColorState.kt app/src/main/java/io/legado/app/ui/association/NodeColorAssigner.kt app/src/test/java/io/legado/app/ui/association/NodeColorAssignerTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：764 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*` / `kotlin.random`）三个新文件 0 命中；主件无 import，单测仅 `org.junit.*`；同包类型直接引用，未跨包 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/NodeColorAssignerTest.kt` → `20`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；20 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 既有件 `app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt`（:119 铜色边、:147 金 / 墨节点）
     - 本件口径：`ui/association` 分组色档分配 + 图例计数状态机，只出档键快照，不持 ARGB。
     - 逐项差异：既有画布直接取 InkTokens 铜 / 金 / 墨绘节点与边，无分组、无图例概念；本件补分组键→色档映射、超档复用回报与图例条目。重叠面：节点配色必须同走冻结 token，禁另造色值。
     - 建议裁决人：B 段验收 / 调度层；接线时画布按本件档键回查 token，不在画布内另造色值，本件未复制其绘制逻辑。
  2. 既有件 `app/src/main/java/io/legado/app/ui/map/globe/host/ReplayConsole.kt:101`（势力图例：暖金 / 石青 / 古铜 / 灰褐）与 `GlobeTokens.kt`
     - 逐项差异：军事地图域的势力图例四色先例，与人物关系图分组着色不同域；无代码复用，仅取「图例小圆点走在册 token」口径备查。
     - 建议裁决人：同上；不合并两套图例模型。
  3. 旧 `help/relation/` 包（RelationExtractor 门面 / 扁平档案 / 同名分组持久化）已整包拆除（`docs/落文-模块契约索引.md:164`），无遗留着色实现与本件冲突。
- 口径留痕（待 B 段确认）：批量 `assign` 中空白分组键按规则归一到默认档；`BLANK_GROUP_KEY` 拒绝码用于显式重着色事件 `RecolorNode` 携带空白分组键（防空标签静默挂色）。若 B 段要求批量入口也拒空白键，应在接线层加严格模式开关，本件未改归一口径。
- 越界记录：未改同包既有文件（`RelationLayoutStepper` / `RelationLayoutState` / `FacetSearch*` / `ZoomPan*` / `NodeLabel*` 只读）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号暂无外部接线引用，档键→token 换算、图例视图与画布描色归后续接线单。

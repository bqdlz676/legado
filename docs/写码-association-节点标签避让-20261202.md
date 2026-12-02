# 写码-association-节点标签避让排布状态机（WB82）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/NodeLabelLayoutState.kt`（214 物理行 / 有效 89）
  - 作用：节点模型（id、圆心坐标、标签估算宽高、原文回显）、标签框模型（左上坐标、宽高、落位方位）、六方位枚举与固定试位序、三态 sealed（已排布 / 已降级 / 拒绝）、两类事件与集中阈值；纯 Kotlin，不接 Compose、不碰 Canvas。
  - 符号行号：`LabelNodeInput` :22、`LabelBox` :35、`LabelDirection` :64、`DIRECTION_ORDER` :82、`LabelRejectReason` :94、`LabelDegradeReason` :115、`LabelLayoutLimits` :129、`LabelLayoutConfig` :152、`LabelLayoutState` :165、`LabelLayoutEvent` :199。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/NodeLabelPlacer.kt`（187 物理行 / 有效 129）
  - 作用：纯函数排布器 `NodeLabelPlacer.place`（按 id 字典序遍历、六方位依次试位、含间距矩形相交判定、全撞进降级集、预算阀门）+ `LabelLayoutReducer` 事件迁移纯函数；拒绝带原因码，降级集显式回报，禁静默丢弃。
  - 符号行号：`NodeLabelPlacer` :15、`LabelLayoutReducer` :168。
- 单测：`app/src/test/java/io/legado/app/ui/association/NodeLabelPlacerTest.kt`（412 物理行 / 有效 334，24 个 `@Test`）
  - 覆盖：单节点右侧默认位、右侧被占改左侧、上方位、下方位、右上斜角、右下斜角、六方位全撞降级、遮挡计数回报、间距正好等于间距不算撞、两节点不重叠、多节点堆叠、NaN 拒绝、无穷大拒绝、宽高非正拒绝、重复 id 拒绝、空表拒绝、非法配置拒绝、幂等、输入打乱一致、降级集与排布集互斥、40 节点抽样账实相符、预算耗尽降级、reducer 布局事件、reducer 复位。

### 阈值锚点（W21）

- `DEFAULT_GAP_PX = 6.0`（避让间距，px）：兜底——`docs/路线-D15-现代小说人物关系.md` 与规格切片未给关系图标签间距条目；对齐既有关系图投影留白 `core/src/main/java/io/legado/app/core/globe/RelationGraphProjection.kt:514` `DEFAULT_LABEL_PAD = 6.0` 与舆图注记留白 `core/src/main/java/io/legado/app/core/globe/MapLabelLayout.kt:32` `DEFAULT_GAP_PX = 6.0`，取同一 6.0 px 参考量级。
- `DEFAULT_MAX_OCCLUSIONS = 200`（遮挡计数预算）：兜底——规格未给遮挡预算口径；取 200 作为病理堆叠帧安全阀，超过即把当前与后续节点隐藏进降级集，避免 O(n²) 碰撞试次无界耗散。
- 方位优先级（右 → 左 → 上 → 下 → 右上 → 右下）：兜底——规格未给试位次序；右侧为阅读首见位（单节点默认落右），次序写死在 `DIRECTION_ORDER`，不依赖 hash 序。
- 本件为纯排布内核，不涉动效时长与曲线，未引 motion 单与规格曲线表（P3 不适用）。

### 预算（W20b）

- R 值：公开入口 2（`place` / `reduce`）+ sealed 分支 5（状态 3 + 事件 2）+ 关键私有不变量 3（字典序确定遍历、间距严格不等式贴边放行、预算阀门关阀即停试位）= R=10。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。
- 实测：主件有效 89+129=218，单测有效 334；三件均 IN-BAND，无超档，无需拆件说明。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/NodeLabelLayoutState.kt app/src/main/java/io/legado/app/ui/association/NodeLabelPlacer.kt app/src/test/java/io/legado/app/ui/association/NodeLabelPlacerTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：743 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 退出码 1，无输出行）；同包类型直接引用，未跨包 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/NodeLabelPlacerTest.kt` → `24`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；24 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。夹具坐标由同口径 Python 参考实现预演锁定（W23），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 既有件 `core/src/main/java/io/legado/app/core/globe/MapLabelLayout.kt`（舆图地名注记排布内核）
     - 本件口径：`ui/association` 关系图节点标签避让状态机，六方位、字典序确定遍历、全撞隐藏降级。
     - 逐项差异：既有件八候选位、按优先级降序排队、带字号/缩短名/省略名降档链、网格抽稀与注记上限、版心越界判定；本件无降档链、无抽稀、无版心边界入参，降级口径为六方位全撞进显式降级集。重叠面：AABB 试位思路与拒绝原因码清单。
     - 建议裁决人：B 段验收 / 调度层；若后续合并需先统一接口，本件未复制其实现。
  2. 既有件 `core/src/main/java/io/legado/app/core/globe/RelationGraphProjection.kt`（私有 `placeLabels` / `resolveSlot`，:238–318）
     - 逐项差异：既有件为投影层四位试位（右上 → 左上 → 右下 → 左下），超密按 `maxLabeledNodes` 只标簇代表；本件为 ui 层六方位（右 / 左 / 上 / 下 / 右上 / 右下），降级集带被隐藏 id 集与原因码，配状态机事件迁移。重叠面：标签矩形避让与全冲突隐藏口径。
     - 建议裁决人：同上。
  3. 既有件 `core/src/main/java/io/legado/app/core/layers/CardinalAnchorGeometry.kt`（:293、:334 锚点推离）
     - 逐项差异：既有件按固定序两两比较、沿屏幕连线把后序锚点推离；本件为轴对齐标签矩形候选位试位，不移动节点锚点。机制不同，无实现面重叠，登记备查。
- 越界记录：未改同包既有文件（`RelationLayoutStepper` / `RelationLayoutState` / `FacetSearch*` / `ZoomPan*` 只读）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号暂无外部接线引用，待 B 段接线层回填节点坐标与文字实测宽高。

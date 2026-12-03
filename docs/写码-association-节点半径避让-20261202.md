# 写码-association-节点半径档位与标签贴圆几何（WB253）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/NodeRadiusState.kt`（223 物理行 / 有效 80）
  - 作用：节点输入 / 拟合快照 / 贴圆锚点模型、饱和留痕枚举、十类拒绝原因码、集中阈值、两态 sealed（已拟合 / 拒绝）与两类事件；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`NodeRadiusInput` :22、`NodeRadiusLabelAnchor` :34、`NodeRadiusFit` :45、`RadiusSaturation` :60、`NodeRadiusRejectReason` :77、`NodeRadiusLimits` :115、`NodeRadiusConfig` :166、`NodeRadiusState` :183、`NodeRadiusEvent` :208。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/NodeRadiusFitter.kt`（206 物理行 / 有效 145）
  - 作用：纯函数 `fit`——度数夹进上限 → 原始半径 → 上下限夹取 → 标签宽与直径比对 → 贴圆锚点偏移；`NodeRadiusReducer` 做事件迁移；输出按 id 字典序稳定，幂等、不依赖 hash 序。
  - 符号行号：`NodeRadiusFitter` :18、`NodeRadiusReducer` :187。
- 单测：`app/src/test/java/io/legado/app/ui/association/NodeRadiusFitterTest.kt`（316 物理行 / 有效 245，24 个 `@Test`）
  - 覆盖：基线半径、度数递增、上限 / 下限夹取、度数上限夹回留痕、正好达上限不夹、饱和计数、右方位锚点偏移、标签未超直径落位；空表 / 负度数 / 半径非正 / 倒挂 / 标签超直径 / 非有限宽 / 非正高 / 重复 id / 配置负值九类拒绝；字典序稳定、幂等、reducer 拟合与复位迁移。

### W19 撞车三查结论（不等价，落码）

- ① grep `Radius|radius|避让|Overlap|degree|度数` 扫 `app/src/main/java/io/legado/app/ui/association/`：半径仅作为 `AssociationOverlapResolver` 的入参被消费（:63 校验非正、:183 间距判定），无任何「度数 → 半径」换算；度数关键词仅命中边标签密度与过滤件，与节点几何无关。
- ② 读既有件正文：`NodeLabelPlacer` / `NodeLabelLayoutState` 做标签框六方位试位与框-框相交避让，输入只给标签宽高，不与节点直径比对；`RelationLayoutStepper` / `RelationLayoutState` 是斥力弹簧阻尼的坐标迭代，无半径档位；`EdgeLabelDensityResolver`、`NodeColorAssigner`、`GroupFoldMachine`、`GraphZoomResolver` 分属密度 / 配色 / 折叠 / 缩放域；core 层 `RelationGraphProjection.kt:109` 的 degreeWeight 只用于聚簇代表排序。
- ③ 判定：派单要求的「按连接度数算节点半径（含上下限夹取）」「标签宽超节点直径边界」既有件均未实现，非等价撞车；本件新增，未改任何既有件。

### 阈值锚点（W21）

- `DEFAULT_BASE_RADIUS = 9.0`（基线半径 dp）：锚 `app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:288` `NODE_RADIUS_BASE = 9f`。
- `DEFAULT_PER_DEGREE = 0.6`（每度增量 dp/度）：锚 `RelationForceModel.kt:291` `NODE_RADIUS_PER_COUNT = 0.6f`。
- `DEFAULT_MAX_RADIUS = 15.0`（半径上限 dp）：锚 `RelationForceModel.kt:38` KDoc「基线 9dp，count 每档 +0.6dp，封顶 15dp」。
- `DEFAULT_DEGREE_CAP = 30`（度数上限条）：锚 `RelationForceModel.kt:40` `min(count, 30)`。
- `DEFAULT_MIN_RADIUS = 9.0`（半径下限 dp）：兜底——规格未给独立下限条目，取基线同值保证孤立节点不缩成点；基线锚 `RelationForceModel.kt:288`。
- `DEFAULT_LABEL_CLEARANCE = 6.0`（标签到圆轮廓留白 px）：锚同包 `NodeLabelLayoutState.kt:137` `LabelLayoutLimits.DEFAULT_GAP_PX = 6.0`。
- 本件为纯几何内核，不涉动效时长与曲线，未引 motion 单与规格曲线表（P3 不适用）。

### 预算（W20b）

- 脚本估：`NodeRadiusState.kt` standard R=4 有效 80；`NodeRadiusFitter.kt` light R=2 有效 145；测试 R=1 有效 245。三件均 IN-BAND，无超档，无需拆件说明。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py`（三件）末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：976 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py`（三件）末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- `check-top-level-dup.py --files` 末行原文：`TOP-LEVEL-DUP: PASS`；`--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/NodeRadiusFitterTest.kt` → `24`。
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.book.*`）三件 0 命中；无 `@Ignore`、无 `assertTrue(true)`；本包内类型直接引用，未跨包 import。
- `git status --porcelain` 单次实跑：本件三件均为 untracked 新增；`data_scripts/gen-acceptance-cards.py`、`docs/规则基线.md` 的 tracked 修改为他槽在途改动，本棒未触碰既有件。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；24 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。夹具数值按同口径几何推演锁定（W23 参考预演），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. `EdgeLabelDensityResolver.kt` / `EdgeLabelState.kt`（连线标签密度抽稀档）
     - 本件口径：节点圆半径档位与标签贴圆锚点；不管边标签显隐。差异：既有件按可见边数落全显 / 抽稀 / 全隐，不读节点度数，不产半径。分域不重叠。
  2. `AssociationFilterPlanner.kt` / `AssociationFilterState.kt`（类型勾选可见集）
     - 本件口径：只算几何；可见 / 隐藏节点集由过滤件产出，本件不做类型筛选与隐藏计数。分域不重叠。
  3. `AssociationOverlapResolver.kt` / `AssociationOverlapState.kt`（节点-节点、节点-连线重叠检测与推开）
     - 本件口径：半径是本件产出量；重叠检测不读本件内部档位，本件也不做圆-圆、圆-线段距离判定与位移重排。分域不重叠。
  4. `NodeLabelPlacer.kt` / `NodeLabelLayoutState.kt`（标签框框-框六方位试位避让）
     - 本件口径：只算标签相对节点圆的候选方位与外推留白；框与框相交、全撞隐藏降级归既有件。方位枚举复用 `LabelDirection` 与 `DIRECTION_ORDER`，试位检测不共用。
  5. `AssocPin2DensityContractTest` / `AssocPin2FilterContractTest` / `AssocPin2OverlapContractTest` / `AssocPinEdgeLabelContractTest` / `AssocPinLayoutStepperContractTest` / `AssocPinNodeLabelContractTest`
     - 本件口径：均为既有域契约测试，本件未新增 pin2 契约件；接线时半径快照作为下游重叠 / 标签件输入。建议裁决人：B 段验收 / 调度层。
- 交接一条：既有 `RelationForceModel.kt:38` KDoc 称半径封顶 15dp，但 `:40` 公式 `min(count, 30) * 0.6` 未做上限夹取（饱和值 27dp）；本件按 KDoc 口径夹到 `DEFAULT_MAX_RADIUS = 15.0`，两处口径差异回传 B 段 / 调度层裁定是否回修力模型。

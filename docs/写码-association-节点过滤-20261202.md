# 写码-association-节点类型过滤与可见集状态机（WB169）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/AssociationFilterState.kt`（172 物理行 / 有效 46）
  - 作用：节点模型（标识 + 类型键）、集中阈值、五类拒绝原因码、两态 sealed（已计算 / 拒绝）与 Apply 事件；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`AssociationFilterNode` :35、`AssociationFilterLimits` :46、`MAX_NODE_COUNT` :55、`MAX_TYPE_COUNT` :65、`AssociationFilterRejectReason` :71、`AssociationFilterState` :98、`Computed` :113、`Rejected` :129、`snapshotVisibleNodeIds` :139、`snapshotHiddenCount` :148、`AssociationFilterEvent` :158、`Apply` :168。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/AssociationFilterPlanner.kt`（135 物理行 / 有效 81）
  - 作用：纯函数 `compute` + `reduce`；按勾选类型键归出可见标识清单、显式回报隐藏数量与全隐标记；空勾选集走显式全隐态、全选等于全可见、未知类型键拒绝；可见标识按节点标识字典序稳定输出，同输入幂等、结果确定、不依赖集合 hash 序。
  - 符号行号：`AssociationFilterPlanner` :19、`compute` :32、`reduce` :126。
- 单测：`app/src/test/java/io/legado/app/ui/association/AssociationFilterPlannerTest.kt`（322 物理行 / 有效 240，20 个 `@Test`）
  - 覆盖：单选一类、多选两类、全选全可见、全不选全隐、隐藏计数对账、未知类型键拒绝、空节点集拒绝、节点类型键空白拒绝、勾选集空白键拒绝、节点数超上限拒绝、类型数超上限拒绝、字典序稳定序、幂等逐字段一致、不同插入序确定序、单节点命中 / 未命中、节点数恰为上限、类型数恰为上限、27 条大样本抽样对账、reduce 拒绝态回退前快照留痕、拒绝态快照取值口径。

### 阈值锚点（W21）

- `MAX_NODE_COUNT = 30`（在册节点数上限）：锚点 `docs/落文-模块契约索引.md:209` D14/D15 行「力导向 ≤30 节点」；`docs/路线-D15-现代小说人物关系.md:153` 记载 D14 现状 60、契约索引口径 30，30/60 差异回传总控裁定，本件取登记口径 30，裁定落地后只改本常量。
- `MAX_TYPE_COUNT = 8`（在册类型键数上限）：兜底——`docs/路线-D15-现代小说人物关系.md` §3.2（:75-87）只定主角 / 重要配角 / 路人三档分层阈值（路人不进图），`docs/落文-规格切片/` 全目录检索「类型 / 分类 / 勾选条数」无可勾选类型键条数条目。取 8：覆盖分层档叠加阵营 / 势力标签双轴后仍留余量，又不至于类型键多到勾选面板失收敛；规格补口径后只改本常量。
- 本件为纯状态机内核，不涉动效时长与曲线，未引 motion 单与规格曲线表（P3 不适用）。

### 预算（W20b）

- R 值：脚本估 `AssociationFilterState.kt` R=3（light 建议档）、`AssociationFilterPlanner.kt` R=2（light 建议档）、测试 R=1；主件有效 46+81=127，单测有效 240，三件均 IN-BAND，无超档，无需拆件说明。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/AssociationFilterState.kt app/src/main/java/io/legado/app/ui/association/AssociationFilterPlanner.kt app/src/test/java/io/legado/app/ui/association/AssociationFilterPlannerTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：868 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 顶层查重：`python3 /home/user/.doubao/agent_mode/workspace/check-top-level-dup.py --new-only` 末行原文 `TOP-LEVEL-DUP: FAIL`；命中两组（`core.render` 的 `RejectReason` / `SegmentLayout`）均为本工作区他槽未跟踪件（FindLocatorState / LineHeightState / PageHeaderState / TableLayoutState / TablePageState / ProsodyRenderSegment），本三件 `AssociationFilter*` 未入任何重名组。隔离复核 `--files` 本三件末行原文：`TOP-LEVEL-DUP: PASS`。
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*` / `io.legado.app.ui.book.*`）：主件 0 行 import，单测仅 `org.junit.*` 三断言 + `org.junit.Test`；KDoc 内出现的禁令字样不算 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/AssociationFilterPlannerTest.kt` → `20`。
- W19 三查：符号名 grep `Filter|过滤|Visible|可见|NodeType|节点类型` 覆盖 `app/src/main/java/io/legado/app/ui/association` 与 `app/src/main/java/io/legado/app/ui`；近义名 grep `Relation|Graph|Layer|Visibility|显隐`；`ls` 目录列举。既有 `GroupFoldMachine` 按分组簇折叠、`EdgeLabelDensityResolver` 按边数抽稀、`GraphZoomResolver` 按比例定档、`NodeColorAssigner` 按分组着色，均非「按节点类型勾选集计算可见集」，无等价实现，落码。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；20 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。夹具条数与类型分布由同口径推演锁定（W23 参考预演），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 同包既有件 `GroupFoldMachine.kt` / `GroupFoldState.kt`（分组簇折叠 / 展开回填）
     - 本件口径：按节点类型键勾选过滤可见集；既有件按家族 / 门派簇收展成员。
     - 逐项差异：既有件做簇归属迁移与回填计数；本件不碰簇归属，只按类型键命中 / 隐藏。建议裁决人：B 段验收 / 调度层，无需合并。
  2. 同包既有件 `NodeColorAssigner.kt` / `NodeColorState.kt`（节点分组着色）
     - 逐项差异：既有件分配色板；本件不涉颜色，正交分域，登记备查。
  3. 同包既有件 `GraphZoomResolver.kt` / `GraphZoomState.kt`（视口缩放定档）
     - 逐项差异：既有件按比例落离散档位；本件为类型勾选可见集，正交分域，登记备查。
  4. 同包既有件 `EdgeLabelDensityResolver.kt` / `EdgeLabelState.kt`（连线标签密度抽稀）
     - 逐项差异：既有件按可见边数抽稀标签；本件不改连线标签密度，正交分域，登记备查。
  5. 同包既有件 `SourceImportFilter.kt`（导入来源过滤）
     - 逐项差异：既有件筛导入来源；本件筛关系图节点类型，数据源与出口均不同，仅命名含 Filter，登记备查。
- 越界记录：未改同包既有文件（上述既有件只读）；未碰 `data_scripts/` 与 assets；未做 git 写操作；新符号暂无外部接线引用，待 B 段接线层把类型勾选事件接入本状态机并回填可见集 / 隐藏计数给画布层。

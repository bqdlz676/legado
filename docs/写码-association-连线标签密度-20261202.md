# 写码-association-关系图连线标签显示密度状态机（WB155）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/EdgeLabelState.kt`（163 物理行 / 有效 47）
  - 作用：连线标签密度四态 sealed（全显 / 抽稀 / 全隐 / 拒绝）、观测事件、四类拒绝原因码与集中阈值配置；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`EdgeLabelRejectReason` :19、`EdgeLabelLimits` :40、`EdgeLabelBudget` :83、`EdgeLabelState` :98、`FullShown` :105、`Sparse` :117、`Hidden` :129、`Rejected` :139、`EdgeLabelEvent` :148、`Observe` :158。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/EdgeLabelDensityResolver.kt`（105 物理行 / 有效 57）
  - 作用：纯函数求解器 `resolve`；按缩放档开关与边数 / 节点数落三档；抽稀间隔 = 向上取整(边数 / 密度上限)，显示数 = 向上取整(边数 / 间隔)，隐藏数 = 边数 − 显示数；幂等、结果确定、不依赖 hash 序。
  - 符号行号：`EdgeLabelDensityResolver` :15、`resolve` :32、`ceilDiv` :104。
- 单测：`app/src/test/java/io/legado/app/ui/association/EdgeLabelDensityResolverTest.kt`（327 物理行 / 有效 254，22 个 `@Test`）
  - 覆盖：小图全显、中图抽稀、大图全隐、档位开关关闭隐藏、抽稀间隔上取整、显示 / 隐藏守恒、间隔为 1、节点超上限降级、边界等于全显阈值、边界等于抽稀上限、null 档拒绝、野档序号拒绝、边数负拒绝、节点数负拒绝、密度上限 0 / 负拒绝、拒绝详情带回输入、单边、无边、幂等、确定序、大样本抽样守恒。

### 阈值锚点（W21）

- `FULL_MAX_EDGES = 12`（全显边数上限）：兜底——`docs/路线-D15-现代小说人物关系.md:143` 只定节点 / 边视觉色，`:145` 只写「两指缩放」交互；`docs/落文-规格切片/切片-19-3D地球仪细节.md:55`、`切片-20-3D沙盘与地球仪合并.md:72` 仅定性写「近距浮现、远距淡出、按重要性分级」，全目录检索无 ego-network 边标签密度数值条目。取 12：一期只做「当前人物 + 直连一层」ego-network（`docs/路线-D15-现代小说人物关系.md:214`），一层直连 12 条关系词在一屏内不堆字；B 段若规格补条目，只改本常量。
- `SPARSE_MAX_EDGES = 40`（抽稀边数上限）：兜底——规格未给抽稀上限；超过 40 条边标签即便抽稀仍叠压成字团，整层隐藏，待放大到更高档再露出。
- `NODE_FULL_MAX = 24`（全显节点数上限）：兜底——规格未给节点规模分级；节点过密时全显边标签会被节点名挤撞，降级抽稀；框位避让归节点标签层，本件不越界。
- `DENSITY_CAP = 12`（密度上限 / 一屏可读边标签条数）：兜底——规格未给可读标签条数；取 12 与全显上限同量级，保证抽稀后同屏留存标签不超一屏可读条数。
- 本件为纯状态机内核，不涉动效时长与曲线（P3 不适用）。

### 预算（W20b）

- R 值：脚本估 `EdgeLabelState.kt` R=5（standard 建议档）、`EdgeLabelDensityResolver.kt` R=1（light 建议档）、测试 R=1；主件有效 47+57=104，单测有效 254，三件均 IN-BAND，无超档，无需拆件说明。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/EdgeLabelState.kt app/src/main/java/io/legado/app/ui/association/EdgeLabelDensityResolver.kt app/src/test/java/io/legado/app/ui/association/EdgeLabelDensityResolverTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：851 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 无输出行）；主件零 import，测试仅引 `org.junit.*`；同包类型（`ZoomTier` / `GraphZoomLimits`）直接引用，未跨包 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/EdgeLabelDensityResolverTest.kt` → `22`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；22 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。抽稀间隔 / 显示数 / 隐藏数夹具由同口径 Python 推演锁定（W23 参考预演：13→间隔 2 / 显 7 / 藏 6，20→间隔 2 / 显 10 / 藏 10，40→间隔 4 / 显 10 / 藏 30，守恒均成立），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 同包既有件 `GraphZoomResolver.kt` / `GraphZoomState.kt`（缩放定档与档位开关）
     - 本件口径：消费档位上的 `showEdgeLabel` 布尔，在开档内按边数 / 节点数 / 密度分全显 / 抽稀 / 全隐；不反推档位，合法档序号集回源 `GraphZoomLimits.DEFAULT_TIERS`。
     - 逐项差异：既有件管比例落档与滞后带宽，出口是定档 / 保持 / 拒绝；本件出口是密度三档 + 拒绝。建议裁决人：B 段接线层确认本件输入 `tier` 取自 Resolver 的 `Decided` / `Kept` 态，两件不合并。
  2. 同包既有件 `NodeLabelPlacer.kt` / `NodeLabelLayoutState.kt`（节点标签避让排布）
     - 本件口径：登记「连线标签」一套密度（全显 / 抽稀 / 全隐 + 报数）；既有件登记「节点标签」一套密度（试位避让 + 遮挡降级集）。
     - 逐项差异：既有件做候选位试位与矩形相交判定；本件不碰坐标与框位，两套计数分域、互不引用，正交备查。
  3. 同包既有件 `GroupFoldMachine.kt`（WB149 分组折叠展开）
     - 本件口径：不碰分组成员收折 / 回填；只吃上一层回填后的可见边数，折叠隐藏成员的边不计入本件 `edgeCount`，口径由接线层定。
     - 逐项差异：既有件出簇 / 成员快照与回填数；本件出标签密度快照与隐藏数，无分组键维度，正交备查。
- 越界记录：未改同包既有文件（WB16/45/82/94/109/133/149 等既有件只读）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号暂无外部接线引用，待 B 段接线层把关系图可见节点 / 边计数与当前档位接入 `Observe` / `resolve`，并按密度快照决定边标签绘制与抽稀取样。

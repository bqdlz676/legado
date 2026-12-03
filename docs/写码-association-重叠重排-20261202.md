# 写码-association-关系图节点与连线重叠检测及最小间距重排状态机（WB191）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/AssociationOverlapState.kt`（222 物理行 / 有效 79）
  - 作用：节点 / 连线输入模型、重叠对与种类、九类拒绝原因码、集中阈值、三态 sealed（已重排 / 已无重叠 / 拒绝）与两类事件；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`AssociationOverlapNode` :23、`AssociationOverlapEdge` :34、`AssociationOverlapPairKind` :42、`AssociationOverlapPair` :58、`AssociationOverlapRejectReason` :68、`AssociationOverlapLimits` :104、`AssociationOverlapConfig` :140、`AssociationOverlapResult` :162、`Resolved` :171、`NoOverlap` :180、`Rejected` :188、`AssociationOverlapEvent` :209、`Resolve` :214、`Reset` :221。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/AssociationOverlapResolver.kt`（328 物理行 / 有效 263）
  - 作用：纯函数 `resolve`；先节点对两两重叠、再点到线段距离判节点-连线重叠；按位移量最小者优先逐对推开；收敛回传已重排 / 原样无重叠；超迭代显式拒绝并带残余重叠对，不静默部分放行；中心完全重合在任何向量除法前拒入（除零护栏）；输出按节点键字典序稳定序，幂等、不依赖 hash 序。
  - 符号行号：`AssociationOverlapResolver` :17、`resolve` :28。
- 单测：`app/src/test/java/io/legado/app/ui/association/AssociationOverlapResolverTest.kt`（358 物理行 / 有效 270，21 个 `@Test`）
  - 覆盖：无重叠原样、两节点轻叠推开、三节点链式推开、迭代收敛、节点压线推开、连线不重叠不动、中心完全重合拒绝带键对、半径 0 拒绝、半径负拒绝、键重复拒绝、悬空边拒绝带连线与缺失键、非有限坐标拒绝、非法线宽拒绝、非法配置拒绝、超迭代拒绝带残余对、稳定序、幂等（重排结果再求解落 NoOverlap）、同输入两次逐字段一致、轻叠对推开量小于强叠对、二十节点网格大样本无残余、空图原样。

### 阈值锚点（W21）

- `MAX_NODES = 60`（节点硬上限）：锚 `docs/路线-D14-力导向Compose.md:20`「节点数上限 60」；同包 `RelationLayoutState.kt:110` 同值口径。
- `MAX_ITERATIONS = 300`（迭代轮次上限）：锚 `app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:72` `MAX_STEPS = 300`；同包 `RelationLayoutState.kt:117` 兜底步数上限同值。
- `DEFAULT_NODE_MIN_GAP_PX = 4.0`（节点轮廓间最小留白，px）：兜底——规格未在册（`docs/路线-D15-现代小说人物关系.md:154` 物理参数属 F-73 待裁，禁自拟常数条目尚未登记）；取值对齐既有力模型最小间距守卫 MIN_DIST 4px（`RelationForceModel.kt:87`）。
- `DEFAULT_NODE_LINE_MIN_GAP_PX = 2.0`（节点轮廓到连线中心线最小留白，px）：兜底——规格未在册（同上 F-73 待裁）；小于节点间留白，避免边贴圆即被推开。
- `COINCIDENT_EPS = 1e-9`：对齐同包 `RelationLayoutStepper` 重合判定阈值。
- 本件为纯几何内核，不涉动效时长与曲线，未引 motion 单与规格曲线表（P3 不适用）。

### 预算（W20b）

- R 值：脚本估 `AssociationOverlapState.kt` R=5（standard 建议档）、`AssociationOverlapResolver.kt` R=1（light 建议档）、测试 R=1；主件有效 79+263=342，单测有效 270，三件均 IN-BAND，无超档，无需拆件说明。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/AssociationOverlapState.kt app/src/main/java/io/legado/app/ui/association/AssociationOverlapResolver.kt app/src/test/java/io/legado/app/ui/association/AssociationOverlapResolverTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：898 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- `python3 /home/user/.doubao/agent_mode/workspace/check-top-level-dup.py --files <三个新文件>`
  - 末行原文：`TOP-LEVEL-DUP: PASS`（`--new-only` 复核末行同为 `TOP-LEVEL-DUP: PASS`）。
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.book.*`）三个新文件 0 命中；本包内类型直接引用，未跨包 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/AssociationOverlapResolverTest.kt` → `21`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；21 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。夹具距离与穿透量由同口径几何推演锁定（W23 参考预演），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 同包既有件 `RelationLayoutStepper.kt` / `RelationLayoutState.kt`（力导布局单步迭代器与五态）
     - 本件口径：节点圆两两 + 节点-连线线段的显式重叠检测，按最小间距推开至无重叠，超迭代带残余对拒绝。
     - 逐项差异：既有件是斥力 / 弹簧 / 阻尼 / 边界钳位的连续合力迭代，以最大位移 < 0.5px 判收敛，无半径-半径间距判定、无点到线段距离判定、无残余重叠对清单；本件不做合力与连续迭代。建议裁决人：B 段验收 / 调度层，两套分域并存。
  2. 同包既有件 `NodeLabelPlacer.kt` / `NodeLabelLayoutState.kt`（节点标签矩形六方位试位避让）
     - 逐项差异：既有件避让对象是节点周围的标签估算矩形，试位不成功即隐藏降级；本件避让对象是节点圆与连线线段，直接挪动节点位置，不碰标签框与文字测量。分域不重叠。
  3. 同包既有件 `EdgeLabelDensityResolver.kt` / `EdgeLabelState.kt`（连线标签按计数抽稀 / 隐藏）
     - 逐项差异：既有件只做边数 / 节点数整数算术分档，无任何几何距离判定；本件不涉标签显隐密度。正交分域。
  4. core 域既有件 `core/relation/ForceLayoutStepper.kt`、`core/globe/RelationForceLayout.kt`（二维 / 三维投影力导向内核）
     - 逐项差异：既有件为力导向步进器，属 core 功能内核；本件在 app/ui/association 层做重叠后处理重排，不复制其力学实现，分域不重叠。
  5. core 域既有件 `core/globe/MapLabelLayout.kt`（地名注记矩形槽位避让）
     - 逐项差异：既有件按优先级八候选位试位与降档剔除；本件为圆-圆 / 圆-线段间距重排，仅命名层面相近，域不同，登记备查。
- 越界记录：未改同包既有文件（上述既有件与 `FacetSearch*` / `ZoomPan*` / `GroupFold*` / `GraphZoom*` / `NodeColor*` 等只读）；未碰 assets 与 data_scripts；未做 git 写操作；新符号暂无外部接线引用，待 B 段接线层在力导落位后调用 `AssociationOverlapResolver.resolve`，并把已重排快照接回画布重绘。

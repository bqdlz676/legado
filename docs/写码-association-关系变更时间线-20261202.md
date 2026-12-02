# 写码-association-人物关系变更时间线与回滚状态机（WB133）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/RelationTimelineState.kt`（203 物理行 / 有效 59）
  - 作用：变更模型（边 id、动作封闭集 Added / Removed / Relabeled、时刻）、集中阈值、四类拒绝原因码、三态 sealed（已记录 / 已回滚 / 拒绝）与三类事件；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`RelationChangeAction` :26、`Added` :29、`Removed` :32、`Relabeled` :38、`RelationChange` :51、`RelationTimelineLimits` :63、`RelationTimelineRejectReason` :87、`RelationTimelineState` :110、`Recorded` :122、`RolledBack` :138、`Rejected` :152、`snapshot` :162、`RelationTimelineEvent` :173、`Append` :180、`AppendBatch` :190、`Rollback` :200。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/RelationTimelineMachine.kt`（173 物理行 / 有效 92）
  - 作用：纯函数归约器 `reduce` + `initial` / `append` / `appendBatch` / `rollback`；按时刻单调追加、深度满淘汰最旧并回报淘汰数、回滚到在册时刻撤销其后变更并回报撤销数；四类边界落拒绝态带前快照；同输入幂等、结果确定、不依赖 hash 序。
  - 符号行号：`RelationTimelineMachine` :15、`initial` :22、`reduce` :37、`append` :53、`appendBatch` :69、`rollback` :135。
- 单测：`app/src/test/java/io/legado/app/ui/association/RelationTimelineMachineTest.kt`（386 物理行 / 有效 294，23 个 `@Test`）
  - 覆盖：单条追加、多条追加、新增与删除混合、改标签留存、同刻批量、时刻倒退（跨基线 / 批内回落）拒绝、边 id 空白拒绝、单批超上限拒绝、拒绝态保留前快照可重试、深度满淘汰、淘汰数回报、回滚中间时刻、三条回滚两条、回滚最末撤销 0、回滚时刻不存在拒绝、空线回滚拒绝、回滚后追加以留存快照为基线、时刻跨度、300 条大样本抽样、幂等、独立序列确定序、空批次原样返回。

### 阈值锚点（W21）

- `MAX_DEPTH = 128`（时间线深度上限）：兜底——`docs/路线-D15-现代小说人物关系.md:143` 只定节点 / 边视觉色，`:145` 只写三条交互口径，`:97` 只写边按 weight 截断 220（`PersonGraphExtractor.kt:199-212`），规格切片均未给历史回滚窗口深度条目；取 128 覆盖单章整轮边改动的回滚窗口，量级对齐边截断 220 的过半余量，避免无限累积。
- `MAX_BATCH = 32`（单批变更上限）：兜底——规格未给单批写入口径；一次章节重扫产出的边 diff 为几十条量级，取 32 作单批软顶，超限整批拒绝不落半批，宿主可分批重放。
- 本件为纯状态机内核，不涉动效时长与曲线，未引 motion 单与规格曲线表（P3 不适用）。

### 预算（W20b）

- R 值：脚本估 `RelationTimelineState.kt` R=9（heavy 建议档）、`RelationTimelineMachine.kt` R=5（standard 建议档）、测试 R=1；主件有效 59+92=151，单测有效 294，三件均 IN-BAND，无超档，无需拆件说明。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/RelationTimelineState.kt app/src/main/java/io/legado/app/ui/association/RelationTimelineMachine.kt app/src/test/java/io/legado/app/ui/association/RelationTimelineMachineTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：821 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 无输出行）；同包类型直接引用，未跨包 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/RelationTimelineMachineTest.kt` → `23`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；23 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。夹具时刻与条数由同口径推演锁定（W23 参考预演），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 同包既有件 `NodeLabelPlacer.kt` / `NodeLabelLayoutState.kt`（节点标签框位避让排布）
     - 本件口径：边变更按时刻记入时间线、按时刻回滚；与标签避让无职责重叠，互不引用。
     - 逐项差异：既有件做六方位试位与遮挡降级；本件做变更追加、淘汰、撤销计数，不碰坐标与框位。建议裁决人：B 段验收 / 调度层，无需合并。
  2. 同包既有件 `NodeColorAssigner.kt` / `NodeColorState.kt`（节点分组着色）
     - 逐项差异：既有件按分组分配色板；本件不涉颜色，正交分域，登记备查。
  3. 同包既有件 `GraphZoomResolver.kt` / `GraphZoomState.kt`（视口缩放定档与标签显隐）
     - 逐项差异：既有件按比例落离散档位；本件为变更历史回滚，正交分域，登记备查。
  4. core 域既有件 `core/annotate/AnnotationMerger.kt`（批注相邻区间合并）、`core/sync/ProgressMergePolicy.kt`（阅读进度合并）
     - 逐项差异：既有件做区间 / 进度口径合并；本件为 UI 层边变更时间线，不做区间归集与进度仲裁，分域不重叠。
  5. core 域既有件 `core/campaign/BattleReplayTimeline.kt`、`core/anomaly/AnomalyDirector.kt`（`AnomalyTimeline`）
     - 逐项差异：既有件为推演回放帧序列与异象史源索引；本件为关系边增删改的可回滚时间线，域不同，仅命名相近，登记备查。
- 越界记录：未改同包既有文件（`RelationLayoutStepper` / `RelationLayoutState` / `FacetSearch*` / `ZoomPan*` / 上述既有件只读）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号暂无外部接线引用，待 B 段接线层把边增删改事件接入本状态机并回填回滚入口。

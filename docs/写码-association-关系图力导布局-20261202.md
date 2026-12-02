# 写码-association-关系图力导布局状态机（WB11）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/RelationLayoutState.kt`（232 物理行 / 有效 93）
  - 作用：节点/边/图/边界/快照模型、五态 sealed（未初始化 / 迭代中携带代数 / 已收敛 / 超量拒绝 / 失败）、三类事件与集中阈值 `LayoutLimits`；纯 Kotlin，不接 Compose、不碰 Canvas。
  - 符号行号：`LayoutNode` :18、`LayoutEdge` :24、`LayoutGraph` :31、`LayoutBounds` :37、`LayoutPoint` :49、`LayoutSnapshot` :57；`LayoutRejectReason` :66、`LayoutFailureCode` :93；`LayoutLimits` :107；`RelationLayoutState` :141（`Uninitialized` :144 / `Iterating` :156 / `Converged` :172 / `RejectedOverLimit` :185 / `Failed` :198）；`RelationLayoutEvent` :208（`BuildGraph` :217 / `Step` :228 / `Reset` :231）。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/RelationLayoutStepper.kt`（430 物理行 / 有效 306）
  - 作用：纯单步迭代器（斥力 + 弹簧 + 阻尼 + 边界钳制，返回新坐标快照与收敛标记）+ `RelationLayoutReducer` 事件迁移纯函数；`StepOutcome` 合法步进 / 拒绝两出口，拒绝带原因码。
  - 符号行号：`LayoutConfig` :31、`StepOutcome` :47（`Stepped` :50 / `Rejected` :56）；`RelationLayoutStepper` :65（`validate` :74、`seedSnapshot` :115、`step` :138）；`RelationLayoutReducer` :333（`reduce` :342）。
- 单测：`app/src/test/java/io/legado/app/ui/association/RelationLayoutStepperTest.kt`（377 物理行 / 有效 279，25 个 `@Test`）
  - 覆盖：两节点斥力推开、三节点两两分离、远距离弹簧拉近、速度帽位移上限、边界钳制留痕、同输入两次幂等一致、零权重边、单点收敛、收敛阈值上下界、空图、超量、重复 id、悬空边、NaN 快照、退化边界、负权重，以及 reducer 建图 / 代数丢弃 / 推进一步 / 收敛 / 复位 / 超量态 / 失败态 / 二次建图代数递增。

### 阈值锚点（W21）

- `MAX_NODES = 60`：路线 §三.3 节点数上限 60，`docs/路线-D14-力导向Compose.md:20`。
- `CONVERGENCE_EPS = 0.5`：路线 §三.2 连续小位移 < 0.5px 判收敛，`docs/路线-D14-力导向Compose.md:19`。
- `DAMPING = 0.85`：路线 §三.2 阻尼 0.85，`docs/路线-D14-力导向Compose.md:19`。
- `MAX_STEPS = 300`：兜底——路线未给步数口径；对齐既有 D14 模型 `app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:72` 兜底步数上限 300，防欠阻尼振荡永不收敛。
- `DEFAULT_MAX_STEP / DEFAULT_REPULSION / DEFAULT_ATTRACTION / DEFAULT_REST_LENGTH`：兜底——规格未给力学标度，取二维关系卡片常用参考量级（与 core/relation 步进器默认量级对齐）。
- 本件为纯迭代内核，不涉动效时长与曲线，未引 motion 单或规格曲线表（P3 不适用）。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/RelationLayoutState.kt app/src/main/java/io/legado/app/ui/association/RelationLayoutStepper.kt app/src/test/java/io/legado/app/ui/association/RelationLayoutStepperTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：647 个 .kt 无平台/androidx 与 ui 反向依赖`
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/RelationLayoutStepperTest.kt` → `25`。
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 退出码 1，无输出行）。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；25 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 既有件 `core/src/main/java/io/legado/app/core/relation/ForceLayoutStepper.kt`（W186；测试 `core/src/test/java/io/legado/app/core/relation/ForceLayoutStepperTest.kt`；报告 `docs/写码-relation-关系图布局迭代-20261202.md`）
     - 本件口径：`ui/association` 五态状态机 + 事件 + 代数，单步经 reducer 迁移。
     - 逐项差异：既有件是批量 N 步步进器，结果仅 `Stepped/Rejected` 两出口；边不带权重；无生命周期态、无事件、无代数概念。重叠面：纯力学步进思路与拒绝原因码清单。
     - 建议裁决人：B 段验收 / 调度层；若后续合并需先统一接口，本件未复制其实现。
  2. 既有件 `core/src/main/java/io/legado/app/core/globe/RelationForceLayout.kt`（W16；测试 `core/src/test/java/io/legado/app/core/globe/RelationForceLayoutTest.kt`；报告 `docs/写码-力导向布局-20261201.md`）
     - 逐项差异：既有件出多帧迭代序列，出口为 Converged / StepLimit / Degraded / Rejected，边走节点下标，速度带动量阻尼，超大图走环形降级；本件为准静态单步、不可变快照、无降级拓扑、无多帧序列。
     - 建议裁决人：同上。
  3. 既有件 `app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt`（D14；测试 `app/src/test/java/io/legado/app/ui/main/RelationForceModelTest.kt`）
     - 逐项差异：既有件为 Verlet 就地可变模型，含一层切片与节点展示字段；本件为不可变快照纯状态机，不挂展示字段、不做图谱切片。
     - 建议裁决人：同上。
- 派单事实核对：派单称 `ui/association` 现有 25 个 .kt / 2575 行、同包存在 `RelationForceModelTest.kt`；实测该包 42 个 .kt / 7411 行（含本单两件主件），`RelationForceModelTest.kt` 实际位于 `ui/main` 包。以派单值为准，差异在此登记，未据此停工。
- 预算（W20b）：R=7 标准件。公开入口 4（`validate` / `seedSnapshot` / `step` / `reduce`）；sealed 分支 10（`StepOutcome` 2 + 状态 5 + 事件 3）；关键私有不变量 3（重合点方向派生 / 边界钳制留痕 / 事后非有限守卫）。主件有效行 93+306=399，单测有效 279，均落在标准件区间（主件 300–520、单测 200–420 有效行）。
- 越界记录：未改同包既有文件；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号无外部接线引用（待 B 段接线层回填坐标）。

# 写码-association-视口缩放与平移状态机（WB55）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/ZoomPanState.kt`（204 物理行 / 有效 69）
  - 作用：视口模型（内容/屏幕尺寸、缩放倍率、平移 x/y、不可变帧）、五态 sealed（适配全图 / 已缩放 / 触边界 / 双指缩放中 / 拒绝）、六类事件与集中阈值 `ZoomPanLimits`；纯 Kotlin，不接 Compose、不碰 Canvas。
  - 符号行号：`ViewportSize` :18、`ViewportFrame` :33；`ZoomPanRejectReason` :50、`PanEdge` :59；`ZoomPanLimits` :79；`ZoomPanState` :100（`Fit` :107 / `Zoomed` :114 / `AtBoundary` :122 / `Pinching` :132 / `Rejected` :140）；`ZoomPanEvent` :149（`FitContent` :157 / `ZoomAt` :169 / `PanBy` :181 / `PinchStart` :187 / `PinchUpdate` :196 / `PinchEnd` :203）。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/ZoomPanPolicy.kt`（239 物理行 / 有效 149）
  - 作用：纯函数策略——倍率区间校验（越界拒绝不静默改）、焦点锚定反算保持锚点不动、平移越界钳到边界并显式标方向、内容小于屏幕居中、捏合结束吸附最近档、同输入幂等、零/负/非有限尺寸拒绝；无状态、无平台依赖。
  - 符号行号：`ZoomPanPolicy` :16（`fit` :25、`zoom` :42、`pan` :60、`pinchStart` :70、`pinchUpdate` :80、`pinchEnd` :99、`snapScale` :113）。
- 单测：`app/src/test/java/io/legado/app/ui/association/ZoomPanPolicyTest.kt`（274 物理行 / 有效 196，23 个 `@Test`）
  - 覆盖：适配全图收进屏幕、缩放增大、缩放缩小到下限、低/高/NaN 倍率拒绝、焦点锚定内容点不动、钳 LEFT / RIGHT / TOP / BOTTOM、小图居中、捏合开始与更新留态、结束吸附档、档位最近档取值、同输入幂等、零宽/负尺寸/非法屏幕拒绝、连续缩放区间内、平移后再缩放保焦点、拒绝态迁移原样保留。

### 阈值锚点（W21）

- `MIN_SCALE = 0.5` / `MAX_SCALE = 3.0`：兜底——规格未给数值区间；`docs/路线-D15-现代小说人物关系.md:145` 仅写「两指缩放（D14 行 143）」，无倍率口径。取值理由：0.5 缩到半幅节点仍可辨，3.0 放大三倍后标注仍可读，再低糊、再高溢。
- `SNAP_LEVELS = [1.0, 1.5, 2.0, 3.0]`：兜底——规格无档位表；1.0 为全图视觉基准，1.5 / 2.0 / 3.0 逐级放大，抬手按最近档落点、不跨档补间。
- `BOUND_EPS = 1e-6`：兜底浮点容差，规避钳后偏移与边界之差因抖动误判贴边方向。
- 本件为纯视口内核，不涉动效时长与曲线，未引 motion 单或规格曲线表（P3 不适用）。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/ZoomPanState.kt app/src/main/java/io/legado/app/ui/association/ZoomPanPolicy.kt app/src/test/java/io/legado/app/ui/association/ZoomPanPolicyTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：707 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/ZoomPanPolicyTest.kt` → `23`。
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 退出码 1，无输出行）。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；23 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。
- W19 撞车三查：`grep -rn "ZoomPan" app/src/main/java` 0 命中；近义名（缩放 / Zoom / 平移 / Pan / Viewport / 边界 / Bound）仅命中 WB11 `RelationLayoutState.kt`、`RelationLayoutStepper.kt` 与 WB22 `FacetSearch*.kt`，均非视口同义实现；同包目录列举无既有视口件。判定：纯新域，不落止损。
- W22 冲突矩阵（同义/邻接实现并存，未静默合并）：
  1. 既有件 `app/src/main/java/io/legado/app/ui/association/RelationLayoutState.kt` / `RelationLayoutStepper.kt`（WB11；测试 `RelationLayoutStepperTest.kt`；报告 `docs/写码-association-关系图力导布局-20261202.md`）
     - 本件口径：视口变换层（倍率 + 平移偏移 + 边界钳制），不改节点坐标。
     - 逐项差异：WB11 管力导节点坐标迭代（斥力/弹簧/阻尼/收敛），本件管视图缩放平移；重叠面仅「同属关系图交互层」，状态机出口与阈值互不引用。
     - 建议裁决人：B 段验收 / 调度层；接线时由画布层先取 WB11 节点坐标、再套本件视口帧。
  2. 既有件 `app/src/main/java/io/legado/app/ui/association/FacetSearchState.kt` / `FacetSearchReducer.kt`（WB22）：检索分面筛选，与视口缩放平移无语义重叠，仅登记不合并。
  3. 既有件 `app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt`（D14）：Verlet 就地可变模型，含一层切片与展示字段，不含视口状态机；本件为不可变纯帧，未复制其实现。建议裁决人：同上。
- 预算（W20b）：策略件 R=7 标准件（公开入口 7：fit / zoom / pan / pinchStart / pinchUpdate / pinchEnd / snapScale；私有不变量 3：锚定反算、钳制方向标记、尺寸与倍率守卫）；状态件为模型件，sealed 分支 5 + 事件 6。机检有效行：状态 69、策略 149、单测 196；单测按覆盖面判（五态 + 六事件 + 四方向 + 两拒绝原因均有对应用例），不按行。三件均 IN-BAND，无超档。
- 越界记录：未改同包既有文件（含 WB11 / WB22）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号无外部接线引用，画布/手势接入待 B 段回填。

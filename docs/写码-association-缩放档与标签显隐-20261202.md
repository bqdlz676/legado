# 写码-association-缩放档与标签显隐状态机（WB109）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/GraphZoomState.kt`（135 物理行 / 有效 41）
  - 作用：档位模型（档序号、比例下界、节点标签开关、边标签开关）、三态 sealed（已定档 / 滞后保持 / 拒绝）、观测事件与集中阈值 `GraphZoomLimits`；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`ZoomTier` :23；`ZoomRejectReason` :37；`GraphZoomLimits` :57；`GraphZoomState` :82（`Decided` :90 / `Kept` :102 / `Rejected` :113）；`GraphZoomEvent` :122（`Observe` :131）。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/GraphZoomResolver.kt`（112 物理行 / 有效 65）
  - 作用：纯函数求解——比例落区间定档、升档立即生效、降档须越过滞后带宽才换档、零 / 负 / 非有限比例拒绝、空档表与非升序档表拒绝、非法带宽拒绝；同输入幂等、结论确定、遍历按档表固定序、不依赖 hash 序。
  - 符号行号：`GraphZoomResolver` :14（`resolve` :27；私有 `tierForScale` :101）。
- 单测：`app/src/test/java/io/legado/app/ui/association/GraphZoomResolverTest.kt`（286 物理行 / 有效 193，25 个 `@Test`）
  - 覆盖：最小 / 中间 / 最大档、边界等于下界、低于首档下界、滞后带内保持、越带降档、升档立即、同档回写、零 / 负 / NaN / 无穷拒绝、空档表、倒置与相等下界拒绝、负带宽与满带宽拒绝、幂等、重复求解稳定、档表副本一致、单档表、标签显隐随档、两档抖动序列、首观察、野当前档兜底。

### 阈值锚点（W21）

- 默认档表 `DEFAULT_TIERS = [0.0 双隐, 1.0 节点名, 2.0 节点名+边标签]`：兜底——`docs/路线-D15-现代小说人物关系.md:143` 只定节点 / 边视觉色（暖金圆环 / 铜色细线 / 朱砂虚线），`:145` 只写「两指缩放」交互；规格切片（`docs/落文-规格切片/` 01–27）无关系图标签显隐档位条目。下界量级对齐既有视口吸附档 `ZoomPanLimits.SNAP_LEVELS` 的 1.0 / 2.0 参考刻度，按「远观结构 → 节点名 → 关系边标签」逐级放开。
- 滞后带宽 `HYSTERESIS_BAND = 0.15`：兜底——规格未给防抖滞后口径；取 15% 落在防抖常用 10%–20% 量级，压住档界抖动又不让降档迟钝；降档阈值 = 当前档下界 × (1 − 带宽)。
- 本件为纯档位内核，不涉动效时长与曲线，未引 motion 单或规格曲线表（P3 不适用）。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/GraphZoomState.kt app/src/main/java/io/legado/app/ui/association/GraphZoomResolver.kt app/src/test/java/io/legado/app/ui/association/GraphZoomResolverTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：776 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/GraphZoomResolverTest.kt` → `25`。
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 退出码 1，无输出行）；同包类型引用未走 import。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；25 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。
- W19 撞车三查：① `grep -rn "Zoom\|缩放\|Scale" app/src/main/java/io/legado/app/ui/association core/src/main/java` 命中既有 `ZoomPanPolicy.kt` / `ZoomPanState.kt`（视口变换）与 `core/globe/RelationGraphProjection.kt`（投影吸附）；② 近义名（档位 / Level / 标签 / Label / 显隐 / Visibility / 滞后）另命中 `core/zoom/PinchZoomResolver.kt`（捏合系数跳档）与本包 `NodeLabelPlacer.kt` / `NodeColorAssigner.kt`；③ `ls app/src/main/java/io/legado/app/ui/association/` 无既有「缩放档位 → 标签显隐 + 滞后带」状态机。判定：非等价，纯新域落码，不止损。
- W22 冲突矩阵（同义 / 邻接实现并存，未静默合并）：
  1. 既有件 `app/src/main/java/io/legado/app/ui/association/ZoomPanPolicy.kt` / `ZoomPanState.kt`（WB55；报告 `docs/写码-association-缩放与平移-20261202.md`）
     - 本件口径：连续视口比例 → 离散显隐档位 + 标签开关 + 滞后保持态。
     - 逐项差异：WB55 管视图变换层（倍率 / 平移偏移 / 边界钳制 / 抬手吸附最近物理档），不产出标签显隐布尔、无跨档滞后带；本件不碰平移与锚点反算。重叠面仅「同属关系图交互层」，阈值互不引用。
     - 建议裁决人：B 段验收 / 调度层；接线时画布层先取 WB55 视口倍率，再喂本件求解显隐档位。
  2. 既有件 `core/src/main/java/io/legado/app/core/globe/RelationGraphProjection.kt`（D14 投影内核）
     - 本件口径：档位是持久状态（带当前档参照与滞后保持），标签显隐随档两级布尔。
     - 逐项差异：投影件按帧做几何适配 / 聚簇 / 标签避让 / 超密降级，其缩放按 `zoomStep` 吸附取整，标签隐藏由密度与矩形相交驱动，无持久档位态、无滞后带；本件不做坐标投影与避让。
     - 建议裁决人：同上；若 B 段发现两套档位表需并表，由调度层定单一数据源。
  3. 既有件 `core/src/main/java/io/legado/app/core/zoom/PinchZoomResolver.kt`（W192；报告 `docs/写码-zoom-双指缩放档位-20261202.md`）
     - 本件口径：关系图内的显隐档位裁决；该件为捏合手势系数吸附 / 速度跳档 / 焦点偏移，手势级数值求解，不含标签显隐与滞后状态。仅登记，不合并。
  4. 既有件 `app/src/main/java/io/legado/app/ui/association/NodeLabelPlacer.kt`（WB82）：吃本件给出的节点 / 边标签显隐布尔后做六方位避让排布；本件不做框位相交判定，二者上下游关系，无口径冲突。
  5. 既有件 `app/src/main/java/io/legado/app/ui/association/NodeColorAssigner.kt`（WB94）：分组着色档，与缩放档位正交，仅登记。
- 预算（W20b）：主件 R=5 标准件（公开入口：`resolve`、`GraphZoomLimits`、`ZoomTier`、状态 sealed、事件 sealed；sealed 分支 3；私有不变量 `tierForScale` 1）。机检有效行：状态件 41、求解件 65、单测 193；单测按覆盖面判（三态 + 四拒绝原因 + 升降档 + 滞后带 + 单档表均有对应用例），不按行。三件均 IN-BAND，无超档，无需拆件说明。
- 越界记录：未改同包既有文件（含 WB82 / WB94 / WB55）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号无外部接线引用，画布 / 手势接入待 B 段回填。

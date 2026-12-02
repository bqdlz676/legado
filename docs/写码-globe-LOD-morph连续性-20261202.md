# 写码-globe-LOD-morph连续性-20261202

> A 段写码单：地球引擎柱第三件 —— LOD morph 连续性与跨档不中断裁决（纯 JVM）。
> 分支 `wip/q549-q553-20261129`。本单只新增下列两文件 + 本报告，未改任何既有文件，
> 未跑编译 / 单测 / git 写。

## 交付

1. `core/src/main/java/io/legado/app/core/globe/LodMorphContinuityResolver.kt`
   - 意图：core 纯 JVM 过渡连续性裁决内核。吃上下两档 LOD、过渡进度（0..1）或帧序号 +
     总帧数（2–3）、相机距离比、视线纬度（含 |lat| ≥ 85° 极区）、目标档 / 父级网格就绪
     标记、两套网格本帧 draw call、可选预算上限、可见层集留痕与取消信号，出密封结论：
     可否安全开始过渡（前置不满足延后一帧并给原因）、混合权重曲线（单调、首尾精确 0/1）、
     极区 / 日界线补位策略、缺瓦降级路径（父级顶替 / 保持上一档）、双套网格预算是否仍在
     当前档上限内。不画像素、不建网格、不持画布、不读时钟 / 网络 / 文件 / 随机；帧推进由
     上层喂入快照。
   - 104 行：`resolve(request)` 主入口；闸序：硬口径校验 → call / 预算负值闸 → 同档稳态 →
     取消回落 → 可用性闸 → 预算闸 → 正常过渡。
   - 186 行：`blendWeight(progress)` smoothstep 精档权重；192 行：`defaultBudget(level)`
     档位默认上限；202 行：`polarStrategy(lat, lng)` 极区 / 日界线策略；212 行：
     `progressOfFrame(frameIndex, totalFrames)` 帧序 → 进度换算。
   - 常量：49 行 `MORPH_FRAMES_MIN=2`、52 行 `MORPH_FRAMES_MAX=3`、55 行 `BUDGET_LOD0=10`、
     58 行 `BUDGET_LOD2_BATTLE=18`、65 行 `BUDGET_LOD1_FALLBACK=12`、72 行 `POLAR_LAT_DEG=85.0`、
     79 行 `DATELINE_NEAR_DEG=179.0`、86 行 `CANCEL_DIRECT_THRESHOLD=0.35`、
     93 行 `POLAR_SEAM_TOL_DEG=0.05`、282 行 `FRAME_INDEX_UNUSED=-1`。
   - 数据与密封族：304 行 `MorphRequest`（不可变快照）；323 行 `BlendCurveStage`
     （SOLID_COARSE / EARLY / LATE / SETTLED）；338 行 `PolarSeamStrategy`
     （EQUATORIAL_BELT / POLAR_FAN_LOCKED / CROSS_DATELINE）；356 行 `TileFallbackPath`
     （TARGET_SERVED / PARENT_STANDIN / HOLD_PREVIOUS_TIER）；368 行 `DeferReason`；
     377 行 `CancelReason`；386 行 `MorphInsufficientReason` 六条拒入原因；414 行
     `BudgetVerdict`；424 行 `MorphVerdict` 七态密封——`Stable` / `TransitionSafe` /
     `DegradedParent` / `Deferred` / `CancelledFallback` / `InsufficientData` /
     `Unacceptable`，禁 null 兜底、禁裸抛、禁空白态。
   - 不变量可判定：`TransitionSafe.stableLevel` 单点承载档（未收敛记上一档，收敛记目标档）；
     `CancelledFallback` 必回落稳定态；双套同绘合计 call 超上限走 `Deferred` 保持上一档，
     不在本帧硬画双套导致预算翻倍。
   - 行数（W20b 量尺）：物理 500 / 有效 233，R=12（公开入口 5 + sealed 子类 7），heavy 档，
     溢出 0.33×，IN-BAND。

2. `core/src/test/java/io/legado/app/core/globe/LodMorphContinuityResolverTest.kt`
   - 意图：纯 JVM 单测，只用 org.junit；29 个 `@Test`，无 `@Ignore`、无反射、无读源文件
     断言、无空断言。
   - 覆盖：正常过渡两方向 + 收敛落稳 3 测；首尾权重精确 0 / 1 两测 + 单调抽样 + 权重和为一；
     北极 / 南极锁锚、日界线正负侧短弧、赤道常规带 5 测；取消低进度直接落稳 / 高进度反向
     落稳 2 测；父级顶替 / 双缺保持上一档两条降级路径各 1 测；超预算延后 / 预算内双套标记
     2 测；进度 >1 / <0、帧序号越界、帧总数非法、距离比非正、纬度越界、call 为负 6 测；
     同档稳态、确定性逐位相同、档位默认预算三档、帧序换算 4 测。
   - 行数（W20b 量尺）：物理 374 / 有效 283，IN-BAND。

3. `docs/写码-globe-LOD-morph连续性-20261202.md`（本文件，三节）。

### 自检末行原文

- `python3 data_scripts/kotlin-syntax-lint.py <两个 kt>`：
  `KOTLIN-LINT: PASS（2 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）：
  `✓ core 纯净：618 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-zero-residue.py`：
  `ZERO-RESIDUE: PASS（内核 317 / 候选 5 / 缺退出 0）`
- `python3 data_scripts/check-test-source.py <测试>`：`ERROR=0 WARN=0`
- `python3 data_scripts/check-test-assert-truth.py <测试>`：
  `TEST-ASSERT-TRUTH: PASS（扫描 1 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）`

## 锚点

规格切片：`docs/落文-规格切片/切片-20-3D沙盘与地球仪合并.md`（119 行，已逐字通读）。

- 切片-20:3「不再是方形平面 `SIZE=300`。换成球面 `SphereGeometry`。地球仪和沙盘是同一个球，
  缩大缩小的区别，不是两个页面。」→ 本件全部裁决基于单一球面，无平面边界分支。
- 切片-20:29「LOD 切换时在 GPU 上做 morph（顶点从低精位置平滑过渡到高精），2-3 帧内完成，
  不掉帧。」→ 49 / 52 行 `MORPH_FRAMES_MIN=2`、`MORPH_FRAMES_MAX=3`；帧序号与总帧数闸
  （234 / 237 行）只允许 [2,3]。
- 切片-20:110「球面 LOD 0（全球）128×128 段，2K 纹理，≤ 10 draw call」→ 55 行
  `BUDGET_LOD0=10`，192 行 `defaultBudget(LOD0)`。
- 切片-20:111「球面 LOD 3（战场）512×512 段，8K 纹理，≤ 18 draw call」→ 58 行
  `BUDGET_LOD2_BATTLE=18`，195 行 `defaultBudget(LOD2)`。
- 切片-20:117「LOD 切换 | GPU morph，2-3 帧完成」→ 同 :29 帧口径，无第二套帧数常量。
- 切片-20:119「`PlaneGeometry(SIZE, SIZE)` → `SphereGeometry(100, 128, 128)`。
  `lonU/latV` → 球面坐标。LOD 自动切精度。无边界。从长平滑到北极不中断。」→ 338 行
  `PolarSeamStrategy` 极区锁锚 / 跨日界线短弧两补位策略，对应「无边界、到北极不中断」。

既有件回源（只读消费，未改一行）：

- `core/globe/GlobeLodPolicy.kt:21` `GlobeLodLevel` 档位枚举；:63 `MORPH_FRAMES=3`；
  :111 `morphProgress`。本件档位沿用该枚举，不新造 LOD 档。
- `core/globe/GlobeSandboxScaleBridge.kt:75` `MORPH_BAND_ZOOM=0.5` 空间交接带；:242
  `morphWeight(zoom)` 空间口径权重。本件 `blendWeight` 是时间（帧进度）口径，二者不互替。
- `core/globe/TileLodContract.kt:216` `WEIGHT_EPS=1e-6`；:153 极区退化带口径。本件权重和
  容差与极区纬度与之对齐。
- `core/layers/PlanetLayerStackArbiter.kt:193` `BUDGET_LOD0=10`；:196 `BUDGET_LOD3=18`；
  :199 / :202 LOD1/LOD2 内插兜底。本件预算口径与其一致。

## 兜底与交接

### 规格未给项的兜底取值与理由

1. 混合曲线形状（186 行 `blendWeight`）：取 smoothstep `3t²−2t³`。切片-20:29 / :117 只规定
   「2–3 帧内平滑过渡」，未给曲线；smoothstep 首尾导数为 0、一阶导连续，与
   `GlobeSandboxScaleBridge.morphWeight` 同口径，避免首尾权重跳变；端点代数精确 0 / 1，
   不靠浮点巧合。
2. 取消直接落稳阈值（86 行 `CANCEL_DIRECT_THRESHOLD=0.35`）：切片未给取消回退口径。进度
   低于 0.35 取消直接落回上一档、不生成反向 morph；高于阈值先收敛再反向落稳，避免来回
   抖帧。取前三分之一内掉头代价最小。
3. 极区补位经度容差（93 行 `POLAR_SEAM_TOL_DEG=0.05`）：切片未给极区缝容差。0.05° 赤道
   约合 5.5 km，投影到高纬屏上已在不可见量级；再宽会把两套极点错位混进合法态。
4. 日界线邻近阈值（79 行 `DATELINE_NEAR_DEG=179.0`）：切片未给跨日界线容差；取 179.0 留
   1° 缓冲，避免常规高经度点误判短弧。
5. LOD1 预算上限（65 行 `BUDGET_LOD1_FALLBACK=12`）：切片-20:110 / :111 只给 LOD0≤10 与
   战场≤18，中间档未给；按 10→18 线性内插取 12，口径对齐 `PlanetLayerStackArbiter` 内插
   兜底，交视觉侧复核。
6. 极区判定纬度（72 行 `POLAR_LAT_DEG=85.0`）：派单边界点名 |lat| ≥ 85°；与
   `TileLodContract` 极区退化带同口径。注意切片-20:42 的 66.5° 是极地冰盖渲染色带，不是
   几何退化带，二者不混用。

### 与既有件的边界

- 与 `GlobeSandboxScaleBridge`：它管 zoom ↔ 距离比 ↔ LOD 档位映射、交接带空间半宽
  0.5 zoom、空间口径连续权重；本件不重算档位映射，只消费上层喂入的 from / to 档位快照与
  时间进度。它的 `morphWeight(zoom)` 是空间位置口径，本件 `blendWeight(progress)` 是帧进度
  口径，两条曲线各管一段，不互相覆盖。
- 与 `PlanetLayerStackArbiter`：它管十二层层序、叠层不透明度、遮挡与整帧 draw call 降级
  阶梯；本件只核对 morph 双套网格自身的 call 合计不翻倍。`MorphRequest.visibleLayers` 仅
  作留痕快照传入，层序裁决、叠层预算与砍层阶梯一律归 Arbiter；本件不读层单价、不砍层。
- 与 `GlobeLodPolicy`：距离比 → 档位迟滞换档、`framesLeft` 帧推进归它；本件不做迟滞、不
  递减帧计数，只在给定档位与进度上裁决过渡连续性。
- 与 `TileLodContract`：瓦片编号集合、加载优先级、缺瓦父级坐标顶替细节归它；本件只在过渡
  期裁决「父级顶替（PARENT_STANDIN）还是保持上一档（HOLD_PREVIOUS_TIER）」两条路径，不产
  瓦片坐标。

### 未验证项与交接

- 编译 / 单测留 B 段：本单遵守禁本地编译红线，未跑 gradlew / gradle / javac / kotlinc，
  也未在本地执行 JUnit；类型闭环、引用解析与断言绿红留 B 段云端 CI 编译 + 单测验收。
- 渲染接线另单：权重到 GPU 顶点 morph 的实际施加、双套网格绘制份额、极区三角扇几何生成、
  跨日界线纹理回绕采样，归视觉 / 渲染层后续单；本件只出裁决结论与纯数据。
- 预算口径假设：`coarseGridDrawCalls` / `fineGridDrawCalls` 由上层按本帧实际上报；本件不
  估算网格单价。延后一帧（Deferred）保持上一档时，粗套预算上限应按 from 档复核，接线时
  注意默认预算当前按 to 档取值。
- 帧序状态：本件纯函数不持有上一帧快照，帧序号倒退（同档内回跳）由上层状态机拦截；本件
  只校验单帧序号落在 [0, totalFrames) 内。

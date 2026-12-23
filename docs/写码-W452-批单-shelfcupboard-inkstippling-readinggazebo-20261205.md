# 写码回执 · W452 批单三包（书架柜 / 墨点皴 / 阅读凉亭）

> 写码方自报，待独立验收复核；编译与单测面未验证，以云端 CI 为准。
> 分支 `wip/q549-q553-20261129`；工作区未跟踪新增，未做任何 git 写操作。

## 1. 范围

- 新建 12 个纯 JVM Kotlin 文件：三包 ×（Model / Host / Stats / Test）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfcupboard/`（书架柜）。
- 包 B `core/src/main/java/io/legado/app/core/host/inkstippling/`（墨点皴）。
- 包 C `core/src/main/java/io/legado/app/core/host/readinggazebo/`（阅读凉亭）。
- 测试落在对称 `core/src/test/java/io/legado/app/core/host/<包>/`。
- 三包互不 import；main 仅同包 FQN，test 仅同包 FQN + `org.junit`；未用 `kotlin.math`、未用 `java.io`/`java.nio`/系统时钟。
- 避让：core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs/* 均未改动。

### 1.1 文件清单与基数（`wc -l` 自算）

| 文件 | 物理行 | @Test |
|---|---|---|
| shelfcupboard/ShelfcupboardModel.kt | 72 | — |
| shelfcupboard/ShelfcupboardHost.kt | 241 | — |
| shelfcupboard/ShelfcupboardStats.kt | 35 | — |
| shelfcupboard/ShelfcupboardHostTest.kt | 163 | 15 |
| inkstippling/InkstipplingModel.kt | 72 | — |
| inkstippling/InkstipplingHost.kt | 245 | — |
| inkstippling/InkstipplingStats.kt | 35 | — |
| inkstippling/InkstipplingHostTest.kt | 165 | 15 |
| readinggazebo/ReadinggazeboModel.kt | 72 | — |
| readinggazebo/ReadinggazeboHost.kt | 239 | — |
| readinggazebo/ReadinggazeboStats.kt | 35 | — |
| readinggazebo/ReadinggazeboHostTest.kt | 159 | 14 |
| **合计** | **1533** | **44**（15/15/14） |

补充自算：12 文件内 `@Ignore` 命中 0；`assertNotNull` 命中 0；无手写 `copy/equals/hashCode/toString`；Stats 均为 `data class`。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A · 书架柜（ShelfcupboardHost.kt）

| 编号 | 判据原句（逐字） | 落点 文件:行 |
|---|---|---|
| A① | widthMm 钳到 [300, 2400] 计 clamped | Host.kt:26 `WIDTH_MIN`、29 `WIDTH_MAX`；121 `widthMm = w.coerceIn(...)`；入口 102 `onSetWidth` |
| A② | shelfCount 钳到 [1, 10] 计 clamped | Host.kt:32 `SHELF_MIN`、35 `SHELF_MAX`；162 `shelfCount = n.coerceIn(...)`；入口 144 `onDataReady` |
| A③ | doorLeaves：widthMm ≤600 取 1，≤1200 取 2，否则 4 | Host.kt:38 `SINGLE_MAX`、41 `TWO_LEAF_MAX`；200-205 `recomputeDoor` `when` 三档 |
| A④ | doorLeaves > 2 时 doubleDoor=true 计 doubleDoor | Host.kt:206 `doubleDoor = doorLeaves > 2`；双开计数分支 128-137、168-177 |
| A⑤ | 同 width+shelf 幂等计 idempotent | Host.kt:113（SetWidth 比对）、154（DataReady 比对）；计数分支 116-119、161-164 |
| A⑥ | Ready/Degraded(有 clamped/doubleDoor)/Empty(未设柜宽)/Failed | Host.kt:209-217 `refreshStage`；214 `!widthKnown -> Empty`；226-231 `fail` 落 Failed；Model.kt:67-72 `ShelfcupboardStage` |

### 2.2 包 B · 墨点皴（InkstipplingHost.kt）

| 编号 | 判据原句（逐字） | 落点 文件:行 |
|---|---|---|
| B① | dotCount 钳到 [0, 5000] 计 clamped | Host.kt:26 `DOT_MIN`、29 `DOT_MAX`；123 `dotCount = n.coerceIn(...)`；入口 108 `onDataReady` |
| B② | density 钳到 [0, 1] 计 clamped | Host.kt:32 `DENSITY_MIN`、35 `DENSITY_MAX`；168 `density = v.coerceIn(...)`；入口 146 `onSetDensity` |
| B③ | coverage = min(1, dotCount/3000 × (0.4 + density×0.6))，钳到 [0,1] | Host.kt:38 `DOT_DIVISOR`、41 `DENSITY_BASE`、44 `DENSITY_GAIN`；206-209 `recomputeCoverage` |
| B④ | coverage > 0.9 时 overDense=true 计 overDense | Host.kt:47 `OVER_DENSE_THRESHOLD`；210 `overDense = coverage > ...`；过密计数分支 130-139、174-183 |
| B⑤ | 同 dot+density 幂等计 idempotent | Host.kt:115（DataReady 比对）、160（SetDensity 比对）；计数分支 117-120、162-165 |
| B⑥ | Ready/Degraded(有 clamped/overDense)/Empty(未设点数)/Failed | Host.kt:213-221 `refreshStage`；218 `!dotsKnown -> Empty`；230-235 `fail` 落 Failed；Model.kt:67-72 `InkstipplingStage` |

### 2.3 包 C · 阅读凉亭（ReadinggazeboHost.kt）

| 编号 | 判据原句（逐字） | 落点 文件:行 |
|---|---|---|
| C① | pavilionDp 钳到 [300, 1200] 计 clamped | Host.kt:26 `PAVILION_MIN`、29 `PAVILION_MAX`；118 `pavilionDp = w.coerceIn(...)`；入口 99 `onSetPavilion` |
| C② | postSpacingDp 钳到 [120, 600] 计 clamped | Host.kt:32 `POST_MIN`、35 `POST_MAX`；163 `postSpacingDp = d.coerceIn(...)`；入口 141 `onSetPost` |
| C③ | openness = (pavilionDp − postSpacingDp)/pavilionDp，钳到 [0,1]（负数钳 0） | Host.kt:201-203 `recomputeOpenness`；亭宽钳后 ≥300，不除零 |
| C④ | openness > 0.6 时 drafty=true 计 drafty | Host.kt:38 `DRAFTY_THRESHOLD`；204 `drafty = openness > ...`；穿风计数分支 125-134、169-178 |
| C⑤ | 同 pavilion+post 幂等计 idempotent | Host.kt:110（SetPavilion 比对）、155（SetPost 比对）；计数分支 112-115、157-160 |
| C⑥ | Ready/Degraded(有 clamped/drafty)/Empty(未设亭宽)/Failed | Host.kt:207-215 `refreshStage`；212 `!pavilionKnown -> Empty`；224-229 `fail` 落 Failed；Model.kt:67-72 `ReadinggazeboStage` |

### 2.4 统计件口径

每包 `XxxStats` 为 `data class`，字段：eventTotal / rejectedCount / clampedCount / 本包降级维计数（doubleDoorCount / overDenseCount / draftyCount）/ idempotentCount / successCount；`snapshot(): Map<String,Int>`；`companion object { val Empty = XxxStats() }`，companion 内无嵌套 Builder。

## 3. 查重五层

1. 目录层 `find core app -type d | grep -iE 'shelfcupboard|inkstippling|readinggazebo'` → 仅命中本单 3 main + 3 test 新目录：
   - `core/src/main/java/io/legado/app/core/host/inkstippling`
   - `core/src/main/java/io/legado/app/core/host/readinggazebo`
   - `core/src/main/java/io/legado/app/core/host/shelfcupboard`
   - `core/src/test/java/io/legado/app/core/host/inkstippling`
   - `core/src/test/java/io/legado/app/core/host/readinggazebo`
   - `core/src/test/java/io/legado/app/core/host/shelfcupboard`
2. 类名层 `grep -rnE 'class (ShelfcupboardHost|InkstipplingHost|ReadinggazeboHost)|class CupboardSpec|class StippleSpec|class GazeboSpec' core/src app/src` → 仅本单 3 个 main Host 定义、3 个 Spec 定义、3 个测试类，无既有同名件。
3. 符号层 `grep -rnE 'core\.host\.(shelfcupboard|inkstippling|readinggazebo)' core/src app/src | grep -vE 'core/host/(shelfcupboard|inkstippling|readinggazebo)/'` → `EXTERNAL-FQN-IMPORT: 0`（新包 FQN 外部引用 0）。
4. 已入库层 `git ls-tree -r --name-only HEAD | grep -iE 'shelfcupboard|inkstippling|readinggazebo'` → `HEAD: 0`（grep 退出码 1）。
5. 远支层 `git ls-tree -r --name-only origin/green | grep -iE 'shelfcupboard|inkstippling|readinggazebo'` → `origin/green: 0`（grep 退出码 1，分支存在）。

## 4. 四闸末行原文

闸 1 `kotlin-syntax-lint.py`（12 文件，同进程一次驱动）末行：

```
KOTLIN-LINT: PASS（12 个文件）
```

闸 2 `check-core-purity.py` 末行：

```
✓ core 纯净：2989 个 .kt 无平台/androidx 与 ui 反向依赖
```

闸 3 `check-orphan-entries.py --roots <三个 main 目录> --globs '*.kt'` 末行（汇总行）：

```
ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）
```

空判说明：本批为尚未接线的新层，18 个公开符号在 `app/src/main` 暂无生产调用方，属预期内的「写完没人调」，非实现缺陷；接线单补调用方后复扫。`--list` 同口径：`扫描声明 18 个；无外部引用 18 个：`。

闸 4 `check-line-budget.py`（12 文件）末行：

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

分行明细（脚本真实输出摘录）：

```
InkstipplingHost.kt     light R=1  有效=169 物理=245 注释密度=22% 溢出=0.53× IN-BAND
InkstipplingModel.kt    light R=3  有效=29  物理=72  注释密度=100% 溢出=0.09× IN-BAND
InkstipplingStats.kt    light R=1  有效=21  物理=35  注释密度=52% 溢出=0.07× IN-BAND
ReadinggazeboHost.kt    light R=1  有效=169 物理=239 注释密度=21% 溢出=0.53× IN-BAND
ReadinggazeboModel.kt   light R=3  有效=29  物理=72  注释密度=100% 溢出=0.09× IN-BAND
ReadinggazeboStats.kt    light R=1  有效=21  物理=35  注释密度=52% 溢出=0.07× IN-BAND
ShelfcupboardHost.kt     light R=1  有效=169 物理=241 注释密度=21% 溢出=0.53× IN-BAND
ShelfcupboardModel.kt    light R=3  有效=29  物理=72  注释密度=100% 溢出=0.09× IN-BAND
ShelfcupboardStats.kt    light R=1  有效=21  物理=35  注释密度=52% 溢出=0.07× IN-BAND
InkstipplingHostTest.kt  test R=1  有效=144 物理=165 注释密度=3% 溢出=0.34× IN-BAND
ReadinggazeboHostTest.kt test R=1  有效=138 物理=159 注释密度=4% 溢出=0.33× IN-BAND
ShelfcupboardHostTest.kt  test R=1  有效=143 物理=163 注释密度=2% 溢出=0.34× IN-BAND
```

## 5. 二阶三阶影响、反例边界、认知成本

### 5.1 二阶 / 三阶推演

- 二阶（对本包内）：Stats 只读、不参与 Ready/Degraded 判定；`degraded` 一旦置位保持到 `Reset`，接线上报 Degraded 不会因后续一次普通事件回跳 Ready。钳制计数只在成功路径记一次，幂等早退路径不重复累加降级 / 钳制计数。
- 二阶（对契约面）：State 为不可变 data class 快照，Host 只通过 `publish()` 回写 `state`；后续若加持久化，字段可直接按名序列化，无需另开 DTO。
- 三阶（对壳层）：三包 Host/State/Stats 目前 0 外部调用方；接线时由壳层构造 Host、转发事件、回读 `state/stage/lastMark/stats`。事件为 sealed interface，未来新增子类时 `dispatch` 的 `when` 需同步补支，编译器穷尽检查会拦住漏支。
- 三阶（对仓库）：三包与既有 host 子包无共享符号、无相互 import，新增不改变既有件的解析集；后续接线只需在壳层单点引用对应包 FQN，不会反向污染 core 纯净闸。

### 5.2 反例与边界（≥3）

1. 阈值严格不等：门扇 600→1、1200→2（含等号归入低档）；overDense 在 coverage 恰为 0.9 时不判；drafty 在 openness 恰为 0.6 时不判。测试分别锁边界值（A `600f/1200f`、B `2700` 得 0.9、C `600/240` 得 0.6）与越界一例。
2. 除零与负数钳制：C 亭宽钳后 ≥300，分母恒正；柱距大于亭宽时 openness 为负，钳到 0 且不判穿风。B coverage 下限钳 0；dotCount=0 时覆盖为 0。
3. 空态前置拒入：A 未设柜宽时 `DataReady` 拒；B 未设点数时 `SetDensity` 拒；C 未设亭宽时 `SetPost` 拒；拒入不崩、保持 Empty、计 rejectedCount 与 REJECTED。
4. 非有限输入：Float `NaN`/`Infinite` 进 Failed，携带 reason；Failed 后任何事件走 REJECTED，不再改写状态。
5. 幂等比对原始输入：重复投递同一原始值早退为 IDEMPOTENT，不改快照、不累加成功 / 降级计数；先钳制后重复同值的场景由原始值比对覆盖。

### 5.3 认知成本

- 每包四件，命名前缀一致（Model 内业务 Spec/State，Host/Stats/Test 同前缀）；判据编号写进 KDoc 与常量注释，读单包即可闭环。
- 跨包零依赖，新工程师无需先理解其他 host 子包；统计件字段名三包对齐（eventTotal/rejectedCount/clampedCount/…Count/idempotentCount/successCount），可批量对照。
- 残留认知负担：降级维计数三件分别叫 doubleDoorCount/overDenseCount/draftyCount，命名随语义不统一，读 Stats 时需对照本包 Mark 枚举。

## 6. 未验证项

- **编译**：未验证，待云端 CI clean build；本单 12 件全部新增，本地禁跑 gradlew/gradle/javac/kotlinc。
- **单测执行**：44 条 `@Test` 未在本地运行通过，待云端 `testAppDebugUnitTest` 全量绿。
- **类型推断 / 重载解析 / 泛型约束 / sealed 穷尽性**：静态启发式覆盖不到，只有编译器能判。
- **壳层接线可达性**：三包公开符号无生产调用方，事件链路尚未顺真机验证。
- **真机观感 / 性能**：本单为纯 JVM 状态机，无 UI 类，不在本单范围。

## 7. 交接

- 书架柜：待书柜 / 书架配置面板接线，`SetWidth` 收柜宽、`DataReady` 收层数，回读门扇数与双开标记。
- 墨点皴：待山水画点法预览接线，`DataReady` 收点数、`SetDensity` 收疏密，回读覆盖度与过密标记。
- 阅读凉亭：待读书位环境设置接线，`SetPavilion` 收亭宽、`SetPost` 收柱距，回读通透度与穿风标记。
- 接线单需给孤儿闸补 `--roots core/src/main/java/io/legado/app/core/host/{shelfcupboard,inkstippling,readinggazebo}` 复扫，消除 18 条预期孤儿。

## 8. 新发现问题

- 孤儿闸 `check-orphan-entries.py` 默认扫描根不含 `core/host/<新子包>`，本单三包 18 个公开符号静态判为孤儿；属新层未接线的预期状态，非实现缺陷。｜处置：待裁（接线单补 roots 与调用方后复扫）。
- `kotlin-syntax-lint.py` 在本 overlay 文件系统上需全仓扫描 5317 个 .kt（符号表 + 可见性表两遍），单件进程约 4–5 分钟，12 件必须合并到同一进程驱动才不超时；逐文件分会重复付全仓扫描成本。｜处置：已入队（后续可评估缓存扫描根或符号表落盘）。
- 孤儿闸 `DECL_RE` 未收集 `sealed interface` 前缀的事件类型，三包 Event 封闭集合及其子类不计入 18 个声明；经人工核对 `dispatch` 三分支（SetWidth/DataReady/Reset 等）均已穷尽。｜处置：已处置（清单人工补核，无漏支）。
- 本批未发现跨模块污染、命名冲突或既有件被改动；避让清单内目录与文件均未触碰。｜处置：已修（自检 grep 确认 12 文件 import 仅同包 + junit）。

---

域: core/host/{shelfcupboard,inkstippling,readinggazebo}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W452 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0

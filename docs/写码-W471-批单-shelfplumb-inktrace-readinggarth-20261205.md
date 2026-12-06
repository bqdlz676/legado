# 写码报告 W-471 · 批单一单三包（书架铅垂 / 墨痕 / 阅读庭院）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfplumb,inktrace,readinggarth}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1578：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfplumb/`：`ShelfplumbModel.kt`（72）、`ShelfplumbHost.kt`（253）、`ShelfplumbStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/shelfplumb/ShelfplumbHostTest.kt`（164，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inktrace/`：`InktraceModel.kt`（72）、`InktraceHost.kt`（253）、`InktraceStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/inktrace/InktraceHostTest.kt`（164，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readinggarth/`：`ReadinggarthModel.kt`（72）、`ReadinggarthHost.kt`（250）、`ReadinggarthStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/readinggarth/ReadinggarthHostTest.kt`（173，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包时间量均由外部事件注入，Host 不取系统时钟；本单未使用 `kotlin.math`，钳制一律走 `coerceIn`）。
- 单文件物理行 ≤253（硬顶 600）；每包 `@Test` ≥11，合计 43 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2`、`app/src/main/java/io/legado/app/help/{artifact,bubble}`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书架铅垂状态机（shelfplumb）

公开签名：
- `data class PlumbSpec(deviationMm: Float, columnHeightMm: Float)`（Model.kt:14）
- `data class PlumbState(spec: PlumbSpec, verticality: Float, needsCorrection: Boolean)`（Model.kt:26）
- `sealed interface ShelfplumbEvent`：`SetDeviation(d)` / `SetHeight(h)` / `Reset`（Model.kt:33、36、39）
- `enum class ShelfplumbMark { PLAIN, CLAMPED, NEEDS_CORRECTION, IDEMPOTENT, REJECTED, INVALID }`（Model.kt:46）
- `enum class ShelfplumbStage { Ready, Degraded, Empty, Failed }`（Model.kt:67）
- `class ShelfplumbHost`：`dispatch(event): PlumbState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:105、57、65、69、73、77）
- `data class ShelfplumbStats(eventTotal, rejectedCount, clampedCount, needsCorrectionCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、22、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（deviationMm 钳到 [0, 30]，越界计 clamped）：Host.kt:133 `deviationMm = d.coerceIn(DEVIATION_MIN, DEVIATION_MAX)`；Host.kt:132 `clamped` 判定；Host.kt:141-144 记 `clampedCount` + `CLAMPED`。
- 判据②（columnHeightMm 钳到 [600, 2400]，越界计 clamped）：Host.kt:175 `columnHeightMm = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)`；Host.kt:174 `clamped` 判定；Host.kt:182-185 记 `clampedCount`。
- 判据③（verticality = min(1, (1 - deviationMm/30)×0.7 + columnHeightMm/2400×0.3)，钳到 [0,1]）：Host.kt:214 `recomputeVerticality()`；Host.kt:215-217 两段加权；Host.kt:218 `coerceIn(VERTICALITY_MIN, VERTICALITY_MAX)`。
- 判据④（verticality < 0.5 时 needsCorrection=true，计 needsCorrection）：Host.kt:138、179 `needsCorrection = verticality < CORRECTION_THRESHOLD`；Host.kt:146-150、187-191 记 `needsCorrectionCount` + `NEEDS_CORRECTION`。
- 判据⑤（同 deviation+height 幂等，计 idempotent）：Host.kt:125 偏差入口幂等比对；Host.kt:167 柱高入口幂等比对；Host.kt:127-131、169-173 记 `idempotentCount` + `IDEMPOTENT`，早退不改状态。
- 判据⑥（Ready / Degraded(有 clamped/needsCorrection) / Empty(未设偏差) / Failed）：Host.kt:221 `refreshStage()`；Host.kt:225-229 三态分流；Host.kt:238 `fail()` 置 Failed；Host.kt:162 未设偏差时柱高上报被拒。

### 2.2 包 B · 墨痕状态机（inktrace）

公开签名：
- `data class TraceSpec(traceLengthMm: Float, inkPale: Float)`（Model.kt:14）
- `data class TraceState(spec: TraceSpec, afterglow: Float, broken: Boolean)`（Model.kt:26）
- `sealed interface InktraceEvent`：`SetLength(l)` / `SetPale(p)` / `Reset`（Model.kt:33、36、39）
- `enum class InktraceMark { PLAIN, CLAMPED, BROKEN, IDEMPOTENT, REJECTED, INVALID }`（Model.kt:46）
- `enum class InktraceStage { Ready, Degraded, Empty, Failed }`（Model.kt:67）
- `class InktraceHost`：`dispatch(event): TraceState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:105、57、65、69、73、77）
- `data class InktraceStats(eventTotal, rejectedCount, clampedCount, brokenCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、22、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（traceLengthMm 钳到 [5, 200]，越界计 clamped）：Host.kt:133 `traceLengthMm = l.coerceIn(LENGTH_MIN, LENGTH_MAX)`；Host.kt:132 `clamped` 判定；Host.kt:141-144 记 `clampedCount`。
- 判据②（inkPale 钳到 [0, 1]，越界计 clamped）：Host.kt:175 `inkPale = p.coerceIn(PALE_MIN, PALE_MAX)`；Host.kt:174 `clamped` 判定；Host.kt:182-185 记 `clampedCount`。
- 判据③（afterglow = min(1, traceLengthMm/200×0.5 + (1 - inkPale)×0.5)，钳到 [0,1]）：Host.kt:214 `recomputeAfterglow()`；Host.kt:215-216 两段加权；Host.kt:218 `coerceIn(AFTERGLOW_MIN, AFTERGLOW_MAX)`。
- 判据④（afterglow < 0.2 时 broken=true，计 broken）：Host.kt:138、179 `broken = afterglow < BROKEN_THRESHOLD`；Host.kt:146-150、187-191 记 `brokenCount` + `BROKEN`。
- 判据⑤（同 length+pale 幂等，计 idempotent）：Host.kt:125 痕长入口幂等比对；Host.kt:167 墨淡入口幂等比对；Host.kt:127-131、169-173 记 `idempotentCount` + `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/broken) / Empty(未设痕长) / Failed）：Host.kt:221 `refreshStage()`；Host.kt:225-229 三态分流；Host.kt:238 `fail()` 置 Failed；Host.kt:162 未设痕长时墨淡上报被拒。

### 2.3 包 C · 阅读庭院状态机（readinggarth）

公开签名：
- `data class GarthSpec(enclosureRatio: Float, canopyCover: Float)`（Model.kt:14）
- `data class GarthState(spec: GarthSpec, calm: Float, exposed: Boolean)`（Model.kt:26）
- `sealed interface ReadinggarthEvent`：`SetEnclosure(e)` / `SetCanopy(c)` / `Reset`（Model.kt:33、36、39）
- `enum class ReadinggarthMark { PLAIN, CLAMPED, EXPOSED, IDEMPOTENT, REJECTED, INVALID }`（Model.kt:46）
- `enum class ReadinggarthStage { Ready, Degraded, Empty, Failed }`（Model.kt:67）
- `class ReadinggarthHost`：`dispatch(event): GarthState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:102、54、62、66、70、74）
- `data class ReadinggarthStats(eventTotal, rejectedCount, clampedCount, exposedCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、22、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（enclosureRatio 钳到 [0, 1]，越界计 clamped）：Host.kt:130 `enclosureRatio = e.coerceIn(RATIO_MIN, RATIO_MAX)`；Host.kt:129 `clamped` 判定；Host.kt:138-141 记 `clampedCount`。
- 判据②（canopyCover 钳到 [0, 1]，越界计 clamped）：Host.kt:172 `canopyCover = c.coerceIn(CANOPY_MIN, CANOPY_MAX)`；Host.kt:171 `clamped` 判定；Host.kt:179-182 记 `clampedCount`。
- 判据③（calm = min(1, enclosureRatio×0.6 + canopyCover×0.4)，钳到 [0,1]）：Host.kt:211 `recomputeCalm()`；Host.kt:212-213 两段加权；Host.kt:215 `coerceIn(CALM_MIN, CALM_MAX)`。
- 判据④（calm < 0.3 时 exposed=true，计 exposed）：Host.kt:135、176 `exposed = calm < EXPOSED_THRESHOLD`；Host.kt:143-147、184-188 记 `exposedCount` + `EXPOSED`。
- 判据⑤（同 enclosure+canopy 幂等，计 idempotent）：Host.kt:122 围合入口幂等比对；Host.kt:164 盖度入口幂等比对；Host.kt:124-128、166-170 记 `idempotentCount` + `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/exposed) / Empty(未设围合比) / Failed）：Host.kt:218 `refreshStage()`；Host.kt:222-226 三态分流；Host.kt:235 `fail()` 置 Failed；Host.kt:159 未设围合比时盖度上报被拒。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfplumb|inktrace|readinggarth'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/inktrace
core/src/main/java/io/legado/app/core/host/readinggarth
core/src/main/java/io/legado/app/core/host/shelfplumb
core/src/test/java/io/legado/app/core/host/inktrace
core/src/test/java/io/legado/app/core/host/readinggarth
core/src/test/java/io/legado/app/core/host/shelfplumb
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(PlumbSpec|PlumbState|ShelfplumbEvent|ShelfplumbMark|ShelfplumbStage|ShelfplumbHost|ShelfplumbStats|TraceSpec|TraceState|InktraceEvent|InktraceMark|InktraceStage|InktraceHost|InktraceStats|GarthSpec|GarthState|ReadinggarthEvent|ReadinggarthMark|ReadinggarthStage|ReadinggarthHost|ReadinggarthStats)\b" core/src app/src | grep -vE '/host/(shelfplumb|inktrace|readinggarth)/'
```
输出：0 行（exit 1）。三包新类型在仓内无同名声明。

### 3.3 符号层

命令：
```
grep -rnE "\b(PlumbSpec|PlumbState|ShelfplumbEvent|ShelfplumbMark|ShelfplumbStage|ShelfplumbHost|ShelfplumbStats|TraceSpec|TraceState|InktraceEvent|InktraceMark|InktraceStage|InktraceHost|InktraceStats|GarthSpec|GarthState|ReadinggarthEvent|ReadinggarthMark|ReadinggarthStage|ReadinggarthHost|ReadinggarthStats)\b" core/src app/src | grep -vE '/host/(shelfplumb|inktrace|readinggarth)/'
```
输出：0 行（exit 1）。新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
GIT_OPTIONAL_LOCKS=0 git ls-tree -r --name-only HEAD | grep -E 'core/host/(shelfplumb|inktrace|readinggarth)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
GIT_OPTIONAL_LOCKS=0 git ls-tree -r --name-only origin/green | grep -E 'core/host/(shelfplumb|inktrace|readinggarth)'
```
输出：0 行（exit 1）。本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
过程备注：全量脚本（含 S5 符号出处 / pack map 等全仓 glob）在本环境逐文件调用仍 `rc=124` 超时，与派单预案一致；未谎报 PASS。改道直接调用脚本内 S1 括号配平、S2 条件尾逗号、模板粘连 CJK 三个纯本地函数复核 12 个文件，驱动脚本 `/tmp/w471_lint_s1s2.py`。
末行原文：
```
KOTLIN-LINT-S1S2: PASS（12 个文件；仅 S1 配平 + S2 条件尾逗号 + 模板粘连 CJK，全量脚本 rc=124 超时改道直调）
```
说明：此 PASS 仅覆盖 S1/S2/模板粘连三项；S3-S5 等依赖全仓索引的检查未在本地跑成，留待云端 CI 编译面兜底。

2. core 纯净度（分包 main + test 各一遍，共 6 次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/<pkg>
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/<pkg>
```
末行原文（按包顺序）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单（默认根摸底）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、三包前缀 glob 复扫：
```
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/shelfplumb core/src/main/java/io/legado/app/core/host/inktrace core/src/main/java/io/legado/app/core/host/readinggarth --globs Shelfplumb*.kt Inktrace*.kt Readinggarth*.kt --list
```
末行原文：
```
扫描声明 18 个；无外部引用 18 个：
```
18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；包内跨文件互引（State 快照被 Host 构造、Stats 被 Host 持有）不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 172-173、Test 有效行 141-149。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PlumbState` / `TraceState` / `GarthState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书架铅垂面板接包 A，墨痕 / 笔触余韵展示接包 B，阅读庭院围合氛围接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类。三包公开类型前缀各自独立（Shelfplumb* / Inktrace* / Readinggarth*），简单名 `Plumb* / Trace* / Garth*` 不与仓内既有类型撞名（L2/L3 零命中），接线单无需全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 未设主参：三包首事件未上报主参（偏差 / 痕长 / 围合比）前一律落 Empty；次参事件（柱高 / 墨淡 / 盖度）在主参未设时被拒计 rejected，快照保持 Empty，不抛异常、不留空白态。
2. 越界与非法输入：两端越界值一律钳到区间端点并计 clamped；`NaN` / 正负无穷进入 Failed，Failed 后所有后续事件被拒计 rejected，不再迁移快照；钳制计数只在成功路径记一次，幂等早退路径不重复累加。
3. 阈值边界：判据④均为严格小于——包 A 垂直度恰为 0.5、包 B 余韵恰为 0.2、包 C 围静度恰为 0.3 时不判校正 / 断续 / 暴露；测试各用边界值与略低值两条用例夹住严格不等号。
4. 时序与幂等：同参重复事件幂等早退，状态不迁移、不重复累加降级计数；`Reset` 回到 Empty 快照，但累计统计（eventTotal 等）不清零，避免复位后观测打点丢失。
5. 时钟边界：三包状态迁移不依赖任何墙钟；Host 内部不读取系统时间，回放测试可构造任意事件序列。
6. 浮点尾差：折算结果统一 `coerceIn(0,1)` 收口，避免理论上界 1.0 因浮点尾差溢出；测试断言用 1e-4 容差，不要求位级相等。
7. 降级粘滞：发生过 clamped / 校正（断续 / 暴露）后置位 degraded 并保持 Degraded，直到 `Reset` 才清；不会出现「先降级后输入一组好参又悄悄回到 Ready」的状态抖动。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 needsCorrection，包 B 记 broken，包 C 记 exposed；`rejectedCount` 在三包口径下覆盖「空态拒入 + Failed 拒入」两类，接线读 Stats 时勿误读为单一含义。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。
- 预留分支说明：三包 `Failed` 态由非有限浮点输入触发，事件集合内无离线 / 数据缺失入口；接线单若引入新失败源，再在对应 Host 接入 Failed 迁移。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 语法闸覆盖：本地仅跑成 S1/S2/模板粘连三项，S3-S5 依赖全仓索引的检查随全量脚本超时未跑成，以云端 CI 编译面为准。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfplumbHost` / `InktraceHost` / `ReadinggarthHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书架铅垂域、墨痕域、阅读庭院域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认 glob 只收 `Sky*.kt / Field*.kt`、默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录与三包前缀 glob。
- 观察项（非本单缺陷）：`kotlin-syntax-lint.py` 全量模式在满槽并发 / 全仓 glob 下易 `rc=124`，本单已按预案改道直调 S1/S2；建议后续给脚本加 `--skip-slow-checks` 或缓存全仓符号索引。

## 8. 新发现问题

- `- kotlin-syntax-lint 全量脚本逐文件调用仍 rc=124 超时（S5 符号出处 / pack map 全仓 glob 慢）；已处置：本单改道直调 S1/S2/模板粘连复核，未谎报 PASS；已入队：建议主控评估给 lint 脚本加慢检查开关或符号索引缓存。`
- `- 三包 18 个新公开符号暂无生产调用方（孤儿闸 18/18）；已入队：待壳层接线单收口，接线单须复扫孤儿闸。`
- `- check-orphan-entries.py 默认 glob 与默认根未覆盖 core/host 新子目录，新层写码期间孤儿闸天然失明；已入队：建议闸配置补 host 根目录与新前缀 glob。`

## 9. 回执

域: core/host/{shelfplumb,inktrace,readinggarth}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W471 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0

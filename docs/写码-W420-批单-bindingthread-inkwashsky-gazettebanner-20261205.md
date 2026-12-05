# 写码报告 W-420 · 批单一单三包（线装书脊 / 水墨天幕 / 邸报横标）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{bindingthread,inkwashsky,gazettebanner}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1380：
  - 包 A `core/src/main/java/io/legado/app/core/host/bindingthread/`：`BindingThreadModel.kt`（65）、`BindingThreadHost.kt`（199）、`BindingThreadStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/bindingthread/BindingThreadHostTest.kt`（169，16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkwashsky/`：`InkwashedSkyModel.kt`（66）、`InkwashedSkyHost.kt`（222）、`InkwashedSkyStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/inkwashsky/InkwashedSkyHostTest.kt`（165，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/gazettebanner/`：`GazetteBannerModel.kt`（62）、`GazetteBannerHost.kt`（172）、`GazetteBannerStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/gazettebanner/GazetteBannerHostTest.kt`（154，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`（本三包未实际引用 `kotlin.math`）；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带墙钟，Host 内部不读取系统时间）。
- 单文件物理行 ≤222（硬顶 600）；每包 `@Test` ≥11，合计 45 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（silktexture / inkparticle / mapparchment 等）与 `core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 线装书脊状态机（bindingthread）

公开签名：
- `data class Hole(index: Int, y: Float)`（Model.kt:16）
- `data class ThreadState(holes: List<Hole>, tension: Float, stitched: Int)`（Model.kt:28）
- `sealed interface BindingThreadEvent`：`DataReady(holes)` / `Pull(delta)` / `Stitch` / `Reset`（Model.kt:35、37、40、43）
- `enum class BindingThreadMark { PLAIN, DROPPED, CLAMPED, TOO_FEW, REJECTED, NOOP }`（Model.kt:50）
- `enum class BindingThreadStage { Ready, Degraded, Empty, Failed }`（Model.kt:60）
- `class BindingThreadHost`：`dispatch(event): ThreadState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:50、58、62、66、70）
- `data class BindingThreadStats(eventTotal, rejectedCount, droppedCount, clampedCount, tooFewCount, noopCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、22、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（holes 按 y 升序稳定排序，y 不在 [0,1] 的孔丢弃计 dropped）：Host.kt:92 `filter { it.y in RANGE_MIN..RANGE_MAX }`；Host.kt:93 `dropped = raw.size - kept.size`；Host.kt:94 `sortedBy { it.y }`（stdlib 稳定排序）；Host.kt:100-102 `droppedCount += dropped`。
- 判据②（少于 3 个孔视为无法缝制，stitched 恒 0 计 tooFew）：Host.kt:97 `tooFew = sorted.size < MIN_HOLES`；Host.kt:98 `stitched = 0`；Host.kt:104-106 `tooFewCount + 1`。
- 判据③（tension 钳到 [0,1]，越界计 clamped）：Host.kt:129-130 先算 `rawTension` 与越界标记；Host.kt:131 `coerceIn(RANGE_MIN, RANGE_MAX)`；Host.kt:133-136 `clampedCount + 1`、`CLAMPED`。
- 判据④（Pull 在无孔或 tooFew 时被拒计 rejected）：Host.kt:121-123 `holes.isEmpty() || tooFew` 命中即 `reject()`，张力不变、`rejectedCount + 1`。
- 判据⑤（Stitch 每调用一次 stitched+1，不超过 holes.size，超限计 noop）：Host.kt:149 空态 / tooFew / 封顶三条件合并判空转；Host.kt:150-151 `noopCount + 1`、`NOOP`；Host.kt:154 `stitched += 1`。
- 判据⑥（四态 Ready / Degraded(有 dropped/clamped/tooFew) / Empty(无孔) / Failed）：Host.kt:173-181 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:60 `BindingThreadStage`。本包事件集合内无独立失败入口，Failed 由非有限浮点输入兜底触发，契约对称预留。

### 2.2 包 B · 水墨天幕状态机（inkwashsky）

公开签名：
- `data class SkyLayer(depth: Int, ink: Float, speed: Float)`（Model.kt:17）
- `data class SkyState(layers: List<SkyLayer>, phaseMs: Long, tint: Float)`（Model.kt:30）
- `sealed interface InkwashedSkyEvent`：`DataReady(layers)` / `Advance(deltaMs)` / `SetTint(t)` / `Reset`（Model.kt:37、39、42、45）
- `enum class InkwashedSkyMark { PLAIN, DEDUPED, CLAMPED, REJECTED, ADVANCING }`（Model.kt:52）
- `enum class InkwashedSkyStage { Ready, Degraded, Empty, Failed }`（Model.kt:61）
- `class InkwashedSkyHost`：`dispatch(event): SkyState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:49、57、61、65、69）
- `data class InkwashedSkyStats(eventTotal, rejectedCount, dedupedCount, clampedCount, advancingCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、21、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（depth 重复的层保留最先出现者计 deduped）：Host.kt:103-107 `LinkedHashMap` 按 depth 去重，已存在则不覆盖；Host.kt:109 `deduped = raw.size - firstByDepth.size`；Host.kt:125-127 `dedupedCount += deduped`。
- 判据②（ink 钳到 [0,1]、speed 钳到 [0,2]，越界各计 clamped）：Host.kt:113-114 ink `coerceIn(INK_MIN, INK_MAX)`；Host.kt:117-118 speed `coerceIn(SPEED_MIN, SPEED_MAX)`；Host.kt:115、119 逐字段累计 `clampedFields`；Host.kt:129-131 `clampedCount += clampedFields`。
- 判据③（Advance 按 phaseMs 累加并回绕到 [0, 60_000)，deltaMs ≤0 被拒计 rejected）：Host.kt:147 `deltaMs <= 0L` 命中即 `reject()`；Host.kt:150 `(phaseMs + deltaMs) % PHASE_WRAP`（Long 运算，回绕周期 `60_000L`）。
- 判据④（layers 为空时 Advance 仍可推进 phaseMs，空态不阻断动画计 advancing）：Host.kt:151-154 空层分支 `advancingCount + 1`、`ADVANCING`；相位推进在 Host.kt:150 先于空态分支执行。
- 判据⑤（tint 钳到 [0,1] 计 clamped）：Host.kt:170 越界标记；Host.kt:171 `coerceIn(TINT_MIN, TINT_MAX)`；Host.kt:172-176 `clampedCount + 1`、`CLAMPED`。
- 判据⑥（四态 Ready / Degraded(有 deduped/clamped/rejected) / Empty(无层) / Failed）：Host.kt:195-202 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:61 `InkwashedSkyStage`。本包 Failed 由非有限浮点输入兜底触发，契约对称预留。

### 2.3 包 C · 邸报横标状态机（gazettebanner）

公开签名：
- `data class GazetteIssue(number: Int, seal: String, headline: String)`（Model.kt:17）
- `data class GazetteState(issue: GazetteIssue?, marqueeOffset: Float)`（Model.kt:29）
- `sealed interface GazetteBannerEvent`：`Load(issue)` / `AdvanceMarquee(delta)` / `Reset`（Model.kt:35、37、40）
- `enum class GazetteBannerMark { PLAIN, INVALID, TRUNCATED, FILLED, REJECTED, NOOP }`（Model.kt:47）
- `enum class GazetteBannerStage { Ready, Degraded, Empty, Failed }`（Model.kt:57）
- `class GazetteBannerHost`：`dispatch(event): GazetteState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:50、58、62、66、70）
- `data class GazetteBannerStats(eventTotal, rejectedCount, invalidCount, truncatedCount, filledCount, noopCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、22、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（number < 1 回落 1 计 invalid）：Host.kt:77 `invalidNumber = raw.number < 1`；Host.kt:78 非法回落 `1`；Host.kt:92-95 `invalidCount + 1`、`INVALID`。
- 判据②（headline 超 28 字截断并补「…」计 truncated）：Host.kt:80 `truncated = raw.headline.length > HEADLINE_LIMIT`；Host.kt:81-84 `take(HEADLINE_LIMIT) + "…"`；Host.kt:96-99 `truncatedCount + 1`、`TRUNCATED`。
- 判据③（seal 空白用「未钤」兜底计 filled）：Host.kt:87 `blankSeal = raw.seal.isBlank()`；Host.kt:88 兜底 `FALLBACK_SEAL`；Host.kt:100-103 `filledCount + 1`、`FILLED`。
- 判据④（marqueeOffset 在 [0,1) 回绕，delta 非有限值被拒计 rejected）：Host.kt:124 `delta.isNaN() || delta.isInfinite()` 命中即 `reject()`；Host.kt:131 `rawOffset % 1f`；Host.kt:132-133 负余数补 1f 回到 [0,1)。
- 判据⑤（AdvanceMarquee 在 issue 为 null 时 noop 计 noop）：Host.kt:119-122 `issue == null` 分支 `noopCount + 1`、`NOOP`，偏移不变。
- 判据⑥（四态 Ready / Degraded(有 invalid/truncated/filled) / Empty(无期号) / Failed）：Host.kt:152-159 `refreshStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:57 `GazetteBannerStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'bindingthread|inkwashsky|gazettebanner'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bindingthread
core/src/main/java/io/legado/app/core/host/gazettebanner
core/src/main/java/io/legado/app/core/host/inkwashsky
core/src/test/java/io/legado/app/core/host/bindingthread
core/src/test/java/io/legado/app/core/host/gazettebanner
core/src/test/java/io/legado/app/core/host/inkwashsky
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(Hole|ThreadState|BindingThreadEvent|BindingThreadMark|BindingThreadStage|BindingThreadHost|BindingThreadStats|SkyLayer|SkyState|InkwashedSkyEvent|InkwashedSkyMark|InkwashedSkyStage|InkwashedSkyHost|InkwashedSkyStats|GazetteIssue|GazetteState|GazetteBannerEvent|GazetteBannerMark|GazetteBannerStage|GazetteBannerHost|GazetteBannerStats)\b' core/src app/src | grep -vE '/host/(bindingthread|inkwashsky|gazettebanner)/'
```
输出一处简单名撞车：
- `core/src/main/java/io/legado/app/core/text/layout/tatter/HoleField.kt:14`：`data class Hole(val cx: Double, val cy: Double, val radiusPx: Double)`（包 `core.text.layout.tatter`，排版破洞坐标，与本包 `host.bindingthread.Hole(index: Int, y: Float)` 字段集合与语义均不同）。两包互不 import，接线侧须按全限定名区分。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(Hole|ThreadState|BindingThreadEvent|BindingThreadMark|BindingThreadStage|BindingThreadHost|BindingThreadStats|SkyLayer|SkyState|InkwashedSkyEvent|InkwashedSkyMark|InkwashedSkyStage|InkwashedSkyHost|InkwashedSkyStats|GazetteIssue|GazetteState|GazetteBannerEvent|GazetteBannerMark|GazetteBannerStage|GazetteBannerHost|GazetteBannerStats)\b' core/src app/src | grep -vE '/host/(bindingthread|inkwashsky|gazettebanner)/'
```
输出结论：
- `Hole` 外部命中全部归 `core.text.layout.tatter` 既有排版破洞（`HoleField.kt`、`SafeBox.kt` 及其测试），与本包字段语义无交集。
- 资产目录（`app/src/main/assets/**/*.tsv`、`en_dict.bin`）命中的是地名词条原文（Coxen Hole / Rock Hole 等），非代码符号，不构成引用。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / State / 数据类等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(bindingthread|inkwashsky|gazettebanner)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(bindingthread|inkwashsky|gazettebanner)'
```
输出：0 行（exit 1）。本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行，规避 lint 对行内逗号条目捕获漏判。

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

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文（默认根摸底）：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs BindingThread InkwashedSky GazetteBanner` 复扫，扫描声明 18 个、无外部引用 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29–30、Host 有效行 123–162、Stats 有效行 21–23、Test 有效行 133–146。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ThreadState` / `SkyState` / `GazetteState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：装订肌理视图接包 A，阅读页顶部晕染天光接包 B，卷首邸报横幅接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名 `Hole` 与 `core.text.layout.tatter.Hole` 重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未上孔位图时落 Empty，Pull / Stitch 在空态不抛异常（Pull 拒、Stitch 空转）；包 B 无层时落 Empty，Advance 仍推进相位、不阻断动画；包 C 无期号时落 Empty，AdvanceMarquee 空转。全程不留空白态。
2. 越界与非法输入：包 A 孔位 y 越界即丢弃、张力双向钳制；包 B ink / speed / tint 越界各自钳制，deltaMs ≤0 驳回；包 C 期号 <1 回落 1，标题超 28 字截断补省略号，印鉴空白兜底，跑马灯 delta 为 NaN / 无穷大时驳回。
3. 时序与幂等：包 A 重复 DataReady 会把 stitched 归零重缝；包 B 重复 DataReady 按 depth 保留首层；包 C 重复 Load 整体覆盖上一期号，跑马灯偏移沿续不归零。
4. 浮点边界：包 A 孔位 y 与拉线 delta 为 NaN / 无穷大进 Failed；包 B 层参数非有限进 Failed；包 C 只对跑马灯 delta 做有限判别，期号 / 标题 / 印鉴为字符串与整数不涉浮点。有限判别一律用成员 `isNaN()` / `isInfinite()`，未引用不存在的顶层 `isFinite`。
5. 时钟边界：三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 回绕边界：包 B 相位按 `60_000L` 取模，包 C 偏移按 1f 取模并对负余数补 1f，两种回绕都不会输出负区间值。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（BindingThread* / InkwashedSky* / GazetteBanner*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 dropped / clamped / tooFew / noop / rejected，包 B 记 deduped / clamped / advancing / rejected，包 C 记 invalid / truncated / filled / noop / rejected；对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；三包均无事件封闭集合之外的辅助公开入口。
- 判定口径差异：包 B 的 rejected 计入 Degraded（派单判据⑥明示），包 A / 包 C 的 rejected 不置降级位；这是按各包判据逐条落地，不是口径漂移，接线侧勿跨包套用。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：无。派单列名的 Model 字段、事件名、统计口径均按原文落地；包 A `Reset` 与包 B `Reset`、包 C `Reset` 语义一致（清状态、留累计统计）。

## 7. 交接

- 待壳层接线：`BindingThreadHost` / `InkwashedSkyHost` / `GazetteBannerHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为线装装订肌理、阅读页顶部天光、卷首邸报横幅域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.text.layout.tatter.Hole`（字段 cx / cy / radiusPx，排版破洞）与本包 `host.bindingthread.Hole`（字段 index / y，书脊孔位）重名，后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{bindingthread,inkwashsky,gazettebanner}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W420 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

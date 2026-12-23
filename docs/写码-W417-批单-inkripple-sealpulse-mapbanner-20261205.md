# 写码报告 W-417 · 批单一单三包（墨滴涟漪 / 印章脉冲 / 地图旗标）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inkripple,sealpulse,mapbanner}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1484：
  - 包 A `core/src/main/java/io/legado/app/core/host/inkripple/`：`InkRippleModel.kt`（84）、`InkRippleHost.kt`（217）、`InkRippleStats.kt`（39）；测试 `core/src/test/java/io/legado/app/core/host/inkripple/InkRippleHostTest.kt`（146，13 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/sealpulse/`：`SealPulseModel.kt`（97）、`SealPulseHost.kt`（228）、`SealPulseStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/sealpulse/SealPulseHostTest.kt`（137，13 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/mapbanner/`：`MapBannerModel.kt`（80）、`MapBannerHost.kt`（238）、`MapBannerStats.kt`（34）；测试 `core/src/test/java/io/legado/app/core/host/mapbanner/MapBannerHostTest.kt`（147，13 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 口径与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（Host 不取 `currentTimeMillis` / `nanoTime`，帧时间由事件携带）。
- 单文件物理行 ≤238（硬顶 600）；每包 `@Test` ≥11，合计 39 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录、`core/text/layout`、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 墨滴涟漪状态机

公开签名：
- `data class Ripple(id: Int, x: Float, y: Float, bornMs: Long)`（Model.kt:21）
- `data class RippleState(active: List<Ripple>, maxActive: Int, lifeMs: Long)`（Model.kt:35）
- `sealed interface RippleEvent`：`Drop(x, y, atMs)` / `Tick(nowMs)` / `SetMax(n)` / `Reset`（Model.kt:45）
- `enum RippleMark { PLAIN, CLAMPED, DISPLACED, EXPIRED, DEBOUNCED, INVALID, REJECTED }`（Model.kt:58）
- `enum RippleStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）
- `class InkRippleHost`：`dispatch(event): RippleState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:45）
- `data class InkRippleStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:13）

判据编号 ↔ 落点 `文件:行`：
- 判据①（同时存活不超 maxActive，默认 4；超限最早出生者下岗让位计 displaced）：Host.kt:110-115 `while (active.size >= maxActive)`；容量常量 Host.kt:29。
- 判据②（存活超 lifeMs，默认 900ms，在 Tick 移除计 expired）：Host.kt:127-153 `onTick`（到寿过滤 Host.kt:140-146；回收计数 Host.kt:143）。
- 判据③（x/y 钳到 [0,1]，越界计 clamped）：Host.kt:93-101（逐分量比对 Host.kt:94-100；计数 Host.kt:101-104）。
- 判据④（同一毫秒多次 Drop 只留最后一个，顶替计 debounced）：Host.kt:103-108（同 bornMs 定位 Host.kt:104；顶替 Host.kt:105-107）。
- 判据⑤（Tick 时间回退 nowMs < bornMs 不移除任何涟漪计 invalid）：Host.kt:133-138（回退判定 Host.kt:134；不移除、记 invalid Host.kt:135-137）。
- 判据⑥（Ready / Degraded(displaced/expired/clamped) / Empty(无活跃) / Failed）：Host.kt:188-194 `refreshStage`；Failed 支路 Host.kt:210-215。

### 2.2 包 B · 印章脉冲状态机

公开签名：
- `data class SealSpec(sizeDp: Float, pressure: Float, inkDensity: Float)`（Model.kt:21）
- `data class SealState(spec, phase: String, pulseCount: Int)`（Model.kt:36）
- `sealed interface SealPulseEvent`：`Press(pressure)` / `Release` / `SetSpec(spec)` / `Reset`（Model.kt:45）
- `enum SealMark { PLAIN, SATURATED, CLAMPED, INVALID, REJECTED, STAMPED }`（Model.kt:61）
- `enum SealStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）
- `enum SealPhase { IDLE, PRESSED, STAMPED }` + `fromName(raw: String?): SealPhase`（Model.kt:87-96）
- `class SealPulseHost`：`dispatch(event): SealState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:56）
- `data class SealPulseStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:13）

判据编号 ↔ 落点 `文件:行`：
- 判据①（压力越大浓度越高，线性映射 0.2..1.0；压力超 1 封顶 1.0 计 saturated）：Host.kt:119-127（饱和判定 Host.kt:119；线性映射 Host.kt:120-122；封顶 Host.kt:123-127）。
- 判据②（sizeDp 钳到 [24,96]，越界计 clamped）：Host.kt:155-183 `onSetSpec`（尺寸钳 Host.kt:165-168；浓度一并钳回映射带 Host.kt:169-172；计数 Host.kt:176-179）。
- 判据③（phase 仅 IDLE / PRESSED / STAMPED，未知名回落 IDLE）：Model.kt:92-95 `SealPhase.fromName`（白名单 `entries.firstOrNull`，缺省回落 IDLE）。
- 判据④（非 IDLE 态再次 Press 被拒，防连续盖印计 rejected）：Host.kt:113-116。
- 判据⑤（Release 后 pulseCount +1 计 stamped，直接回 IDLE，不依赖 Tick / 时间）：Host.kt:138-153 `onRelease`（计数 Host.kt:143；回 IDLE Host.kt:144；stamped Host.kt:145-147）。
- 判据⑥（Ready / Degraded(saturated/clamped/invalid) / Empty(未盖印) / Failed）：Host.kt:199-205 `refreshStage`；Failed 支路 Host.kt:216-221。

### 2.3 包 C · 地图旗标状态机

公开签名：
- `data class Banner(id: String, title: String, x: Float, y: Float, priority: Int)`（Model.kt:21）
- `data class BannerState(banners: List<Banner>, zoom: Float, visible: List<String>)`（Model.kt:38）
- `sealed interface MapBannerEvent`：`DataReady(list)` / `SetZoom(z)` / `Focus(id)` / `Reset`（Model.kt:48）
- `enum BannerMark { PLAIN, FILTERED, CLAMPED, OVERWRITE, REJECTED }`（Model.kt:61）
- `enum BannerStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）
- `class MapBannerHost`：`dispatch(event): BannerState`；可读字段 `state / stage / reason / lastMark / stats / focusId`（Host.kt:48）
- `data class MapBannerStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:13）

判据编号 ↔ 落点 `文件:行`：
- 判据①（zoom < 0.8 只显示 priority ≥2 旗标，防糊屏计 filtered）：Host.kt:196-207 `recomputeVisible`（阈值过滤 Host.kt:198-202；被挡数 Host.kt:203-206）。
- 判据②（zoom 钳到 [0.3, 4.0]，越界计 clamped）：Host.kt:140-158 `onSetZoom`（钳制 Host.kt:149-154）。
- 判据③（旗标 x/y 钳到 [0,1]，越界计 clamped）：Host.kt:102-113（逐分量比对 Host.kt:103-112；计数 Host.kt:114-117）。
- 判据④（Focus 不存在 id 被拒；成功仅保留该旗标在 visible 并记 focusId）：Host.kt:163-180 `onFocus`（拒入 Host.kt:170-174；聚焦成功 Host.kt:175-178）。
- 判据⑤（同 id 重复 DataReady 写覆盖计 overwrite）：Host.kt:115-123（既有 id 集 Host.kt:116；顶替计数 Host.kt:117-122）。
- 判据⑥（Ready / Degraded(filtered/clamped/overwrite) / Empty(无旗标) / Failed）：Host.kt:210-216 `refreshStage`；Failed 支路 Host.kt:228-232。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name inkripple -o -name sealpulse -o -name mapbanner \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkripple
core/src/main/java/io/legado/app/core/host/mapbanner
core/src/main/java/io/legado/app/core/host/sealpulse
core/src/main/java/io/legado/app/core/text/layout/inkripple
core/src/test/java/io/legado/app/core/host/inkripple
core/src/test/java/io/legado/app/core/host/mapbanner
core/src/test/java/io/legado/app/core/host/sealpulse
core/src/test/java/io/legado/app/core/text/layout/inkripple
```
仅本单新建的三个 host main 目录 + 三个 host test 目录为新增；`text/layout/inkripple` 为既有排版内核目录，包名不同，不在本单范围。开工前 host 下三目录实测不存在。

### 3.2 类名层

命令：
```
grep -rnE "(class|object|interface|enum class) (Ripple|RippleState|RippleEvent|RippleMark|RippleStage|InkRippleHost|InkRippleStats|SealSpec|SealState|SealPulseEvent|SealMark|SealStage|SealPhase|SealPulseHost|SealPulseStats|Banner|BannerState|MapBannerEvent|BannerMark|BannerStage|MapBannerHost|MapBannerStats)\b" core/src app/src | grep -vE '/host/(inkripple|sealpulse|mapbanner)/'
```
输出：一处既有同名简单类型 `core/src/main/java/io/legado/app/core/text/layout/seal/SealSpec.kt:23`；无既有同名 Host / Stats / Banner 类，无 main/test 同名冲突。

### 3.3 符号层

命令：
```
grep -rnE "\b(Ripple|RippleState|RippleEvent|RippleMark|RippleStage|InkRippleHost|InkRippleStats|SealSpec|SealState|SealPulseEvent|SealMark|SealStage|SealPhase|SealPulseHost|SealPulseStats|Banner|BannerState|MapBannerEvent|BannerMark|BannerStage|MapBannerHost|MapBannerStats)\b" core/src app/src | grep -vE '/host/(inkripple|sealpulse|mapbanner)/'
```
输出：`InkRipple*` / `SealPulse*` / `MapBanner*` / `RippleState` / `RippleEvent` / `RippleMark` / `RippleStage` / `BannerState` / `BannerMark` / `BannerStage` 全仓无外部命中；两处既有同名简单类型为不同包 FQN，本单未 import、未触碰：
- `core/src/main/java/io/legado/app/core/text/layout/inkripple/Ripple.kt:20`：`data class Ripple(cx, cy, bornMs, lifeMs, maxRadiusPx, seed, clamped)`，包 `...core.text.layout.inkripple`；本单 `Ripple(id, x, y, bornMs)` 在 `...core.host.inkripple`，字段与语义均不同。
- `core/src/main/java/io/legado/app/core/text/layout/seal/SealSpec.kt:23`：`data class SealSpec(sizePx, borderPx, style, innerPx, clamped, invalid)`，包 `...core.text.layout.seal`；本单 `SealSpec(sizeDp, pressure, inkDensity)` 在 `...core.host.sealpulse`，字段与语义均不同。
- `Banner` 在 `app/src/main/assets/_unresolved/_retired/*.tsv` 与二进制词典中为地名词条文字，非代码类型，不构成符号碰撞。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'inkripple|sealpulse|mapbanner'
```
输出：仅既有 `text/layout/inkripple/` 六件；`host/inkripple`、`host/sealpulse`、`host/mapbanner` 三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'inkripple|sealpulse|mapbanner'
```
输出：与 HEAD 同，仅既有 `text/layout/inkripple/` 六件；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；`Int×Long` 与 `Int×Float` 混算处已显式收窄（A 包寿命比较全程 Long，B 包浓度映射全程 Float）；命名参数与 data class 字段逐字对账；未使用 `IntRange.end` / `split` 谓词重载 / `Char.isHexDigit()` 等不存在 API。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkripple
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkripple
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/sealpulse
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/sealpulse
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/mapbanner
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/mapbanner
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs InkRipple SealPulse MapBanner`，list 模式只列不拦）：
```
扫描声明 19 个；无外部引用 19 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；19 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 32-40、Host 有效行 161-179、Test 有效行 119-128。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`RippleState` / `SealState` / `BannerState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：翻页点按反馈接包 A（落点 `Drop`、帧循环 `Tick`、容量 `SetMax`），印章 / 钤印动效接包 B（按压 `Press`、抬起 `Release`、规格 `SetSpec`），军图旗标层接包 C（数据 `DataReady`、缩放 `SetZoom`、点名 `Focus`）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark` / `Stats` 两件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；本单 `Ripple` 与 `text/layout/inkripple.Ripple`、`SealSpec` 与 `text/layout/seal.SealSpec` 简单同名，接线单须按全限定名区分。
- 回收面：三包条目 / 计数都是 Host 内内存状态，不落盘；后续若要跨会话保留旗标收藏 / 盖印次数，应另起持久化件，不要在本 Host 内引入 IO。包 A 默认容量 4、寿命 900ms，包 B 浓度带 0.2..1.0、尺寸带 24..96dp，包 C 缩放带 0.3..4.0、过滤阈值 0.8 都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 未 `Drop` 时 `Tick` 被拒不崩；包 B 未按压时 `Release` 被拒，不产生负计数；包 C 未 `DataReady` 时 `Focus` 命中空清单被拒。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 坐标双向钳制、容量下限 1 挡回；包 B 尺寸 / 浓度双向钳制、压力归一 [0,1]、超压封顶；包 C 缩放 / 坐标双向钳制、空白 id 聚焦拒入。非有限浮点（NaN / Inf）一律进 Failed，不产生 NaN 快照。
3. 重复与一次性：包 A 同毫秒重复落点只留最后一个，重复 `DataReady` 式覆盖不发生在涟漪墙；包 B 非 IDLE 重复按压幂等拒入，`Release` 只在 PRESSED 生效；包 C 同 id 二次下发逐 id 计 overwrite，聚焦目标被清出清单后 focusId 自动回落 null。
4. 模式迁移死路：三包 Failed 后除 `Reset` 外动作一律拒入；包 B `Press` 非 IDLE 拒入但规格 `SetSpec` 仍可下发；包 C 聚焦态下再次 `DataReady`，若聚焦旗标保留则焦点不动，消失则自动退回到清单可见态。
5. 能力回落：包 A 到寿清空后 `Tick` 按空态拒入；包 B 压力 0 收在浓度下限 0.2，不出现负浓度；包 C 低倍过滤只挡低优先级，聚焦清单不受过滤规则二次裁剪；这些防御支路在公开口径下不易命中，保留给未来异常回调。

### 5.3 认知成本

- 本单延续既有 Host/Mark/Stats 口径，每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；枚举各自独立声明，前缀区分（`Ripple*` / `Seal*` / `Banner*` / `MapBanner*`）。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 saturated/filtered/overwrite 键位，包 B 无 displaced/expired/debounced 键位，包 C 无 rejected 之外的计时类键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包上手只需理解「事件进、快照出」一条主线；`degraded` 是一次性置位的降级标记，复位只走 `Reset`，不在常规事件里清零。
- 保留位与契约偏差说明：三包 `Stage.Failed` 为携带 reason 的兜底态，本单事件集内只有「非有限浮点」一条内部触发路径；包 B 判据③的阶段白名单由 `SealPhase.fromName` 守卫，事件集内无携带原始 phase 串的入口，`invalidCount` 当前无内部触发路径（与 W414 Failed 保留位同口径），验收勿把「支路窄」误读为缺迁移分支。包 A `lifeMs` 恒为默认 900ms，事件集未设改寿命入口。两处同名类型（layout.inkripple.`Ripple`、layout.seal.`SealSpec`）接线时务必按全限定名引用。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：39 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`InkRippleHost` / `SealPulseHost` / `MapBannerHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为墨滴涟漪域、印章脉冲域、地图旗标域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`text/layout/inkripple.Ripple` 与本单 `host/inkripple.Ripple`、`text/layout/seal.SealSpec` 与本单 `host/sealpulse.SealSpec` 简单名相同、FQN 不同；后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的容量与寿命在 Host 内收口，壳层不要再另立一套涟漪预算表；包 B 的压力-浓度线性映射（0.2..1.0）在 Host 内收口，动效侧不要按另一曲线补浓度；包 C 的优先级阈值 2 与低倍阈值 0.8 一一对应，旗标铺设侧不得自行改过滤口径。

## 8. 回执

域: core/host/{inkripple,sealpulse,mapbanner}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W417 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0

# 写码报告 W-412 · 批单一单三包（墨爆粒子 / 绢帛纹理 / 暖金辉光）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inkparticle,silktexture,gildedglow}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1648：
  - 包 A `core/src/main/java/io/legado/app/core/host/inkparticle/`：`InkParticleModel.kt`（105）、`InkParticleHost.kt`（273）、`InkParticleStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/inkparticle/InkParticleHostTest.kt`（169，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/silktexture/`：`SilkTextureModel.kt`（74）、`SilkTextureHost.kt`（225）、`SilkTextureStats.kt`（39）；测试 `core/src/test/java/io/legado/app/core/host/silktexture/SilkTextureHostTest.kt`（157，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/gildedglow/`：`GildedGlowModel.kt`（97）、`GildedGlowHost.kt`（268）、`GildedGlowStats.kt`（42）；测试 `core/src/test/java/io/legado/app/core/host/gildedglow/GildedGlowHostTest.kt`（162，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（Host 不取 `currentTimeMillis` / `nanoTime`，帧时间由事件携带）。
- 单文件物理行 ≤273（硬顶 600）；每包 `@Test` ≥11，合计 44 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 墨爆粒子状态机

公开签名：
- `enum InkQuality { LOW, MID, HIGH }`（Model.kt:12）
- `enum InkFpsTier { HIGH_FPS, MID_FPS, LOW_FPS }`（Model.kt:24）
- `data class ParticleBudget(target: Int, current: Int, quality: String)`（Model.kt:42）
- `data class InkState(budget, emitted: Int, dropped: Int, fps: Float)`（Model.kt:56）
- `sealed interface InkParticleEvent`：`Frame(fps)` / `Burst(count)` / `SetQuality(q)` / `Reset`（Model.kt:64）
- `enum InkMark { PLAIN, INVALID, DROPPED, AUTO_DOWN, TIER_SWITCH, REJECTED }`（Model.kt:79）
- `enum InkStage { Ready, Degraded, Empty, Failed }`（Model.kt:100）
- `class InkParticleHost`：`dispatch(event): InkState`；可读字段 `state / stage / reason / lastMark / stats / budgetCapacity`（Host.kt:26）
- `data class InkParticleStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（fps ≥55 用 target、30–55 用 70%、<30 用 40%，档位变化计 degraded）：Host.kt:110-134 `onFrame`（档位判定 Host.kt:234-237 `tierOf`；跨档 Host.kt:117-122 置 `degraded`、`tierSwitchCount+1`；系数表 Host.kt:28-40；容量 Host.kt:219-232 `effectiveBudget`）。
- 判据②（`Burst` 超剩余预算部分丢弃累加 dropped，不申请新内存、不超发）：Host.kt:136-159 `onBurst`（剩余 Host.kt:141-142；接受 Host.kt:143；溢出 Host.kt:144-150；`current+accepted ≤ budget`，无超发）。
- 判据③（LOW/MID/HIGH 系数 0.5/0.75/1.0，非法值回落 MID 计 invalid）：Host.kt:161-178 `onSetQuality`（解析 Host.kt:241-242；回落 Host.kt:166-171；系数 Host.kt:227-231）。
- 判据④（帧界 current 归 0，emitted 累计不清）：Host.kt:125-127（`current = 0`）；`emitted` 仅在 Host.kt:148 累加、Reset 才清（Host.kt:180-193）。
- 判据⑤（dropped/(emitted+dropped) > 0.3 自动降一档计 autoDown）：Host.kt:196-217 `maybeAutoDown`（比值 Host.kt:202-205；降档 Host.kt:207-214；已在 LOW 不再下探 Host.kt:206-208）。
- 判据⑥（Ready/Degraded(降档或丢弃)/Empty(未开始帧)/Failed）：Host.kt:243-250 `refreshStage`；Failed 支路 Host.kt:262-266。

### 2.2 包 B · 绢帛纹理状态机

公开签名：
- `data class SilkSpec(grainScale: Float, weaveAngleDeg: Float, opacity: Float, seed: Int)`（Model.kt:18）
- `data class SilkState(spec, dpiBucket: Int, tileCount: Int)`（Model.kt:32）
- `sealed interface SilkTextureEvent`：`SetSpec(spec)` / `SetDpi(dpi)` / `Reset`（Model.kt:39）
- `enum SilkMark { PLAIN, CLAMPED, NORMALIZED, INVALID, REJECTED }`（Model.kt:51）
- `enum SilkStage { Ready, Degraded, Empty, Failed }`（Model.kt:69）
- `class SilkTextureHost`：`dispatch(event): SilkState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:27）
- `data class SilkTextureStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（grainScale 钳 [0.5,4.0]、opacity 钳 [0.02,0.35]，越界计 clamped）：Host.kt:95-143 `onSetSpec`（颗粒钳 Host.kt:104-108；不透明钳 Host.kt:109-113；计数 Host.kt:128-131）。
- 判据②（weaveAngleDeg 归一 (-180,180]，越界取模归一计 normalized）：Host.kt:186-194 `normalizeAngle`（取模 Host.kt:188；半圈平移 Host.kt:189-193；计数 Host.kt:132-135）。
- 判据③（dpi 分档 <240→1、240–480→2、>480→3；≤0 按 2 计 invalid）：Host.kt:145-169 `onSetDpi`（非法 Host.kt:148-154；分档 Host.kt:156-160）。
- 判据④（tileCount 1→1、2→2、3→3，无缝平铺计 tiled）：Host.kt:183 `tileCountOf`；映射应用 Host.kt:121-123、161-163，`tiledCount+1`。
- 判据⑤（seed 变更后同一 spec 的 tileCount 不变，可复现计 reproducible）：Host.kt:115-118（种子不同且块数不变即 `reproducibleCount+1`）。
- 判据⑥（Ready/Degraded(clamped/normalized/invalid)/Empty(未设规格)/Failed）：Host.kt:197-204 `refreshStage`；Failed 支路 Host.kt:216-220。

### 2.3 包 C · 暖金辉光状态机

公开签名：
- `enum GlowMode { OUTER, INNER, NONE }`（Model.kt:12）
- `data class GlowSpec(intensity: Float, radiusDp: Float, hueShift: Float)`（Model.kt:30）
- `data class GlowState(spec, mode: String, activeMs: Long)`（Model.kt:43）
- `sealed interface GildedGlowEvent`：`SetSpec(spec)` / `Trigger(atMs)` / `Decay(nowMs)` / `SetMode(m)` / `Reset`（Model.kt:50）
- `enum GlowMark { PLAIN, CLAMPED, IGNORED, DEBOUNCED, FADED, REJECTED, INVALID }`（Model.kt:68）
- `enum GlowStage { Ready, Degraded(clamped/ignored), Empty(未触发), Failed }`（Model.kt:92）
- `class GildedGlowHost`：`dispatch(event): GlowState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:30）
- `data class GildedGlowStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（intensity 钳 [0,1]、radiusDp 钳 [0,48]、hueShift 钳 [-30,30]，越界计 clamped）：Host.kt:111-143 `onSetSpec`（三分量钳 Host.kt:119-129；按越界分量数 Host.kt:130-135）。
- 判据②（`Trigger` 记 atMs 置 activeMs=0；`Decay` 线性衰减到 0，完清 atMs 计 faded）：Host.kt:145-175 `onTrigger`（置位 Host.kt:160-166）；Host.kt:177-207 `onDecay`（经过时间 Host.kt:184；到点 Host.kt:195-200 清 `activeAtMs`、`fadedCount+1`）。
- 判据③（OUTER/INNER/NONE；NONE 下 `Trigger` 不生效计 ignored）：Host.kt:150-156（`NONE` 直接 `ignoredCount+1`、状态不动）。
- 判据④（同一时刻重复 `Trigger` 取更晚者，防抖计 debounced）：Host.kt:157-169（更晚替换 Host.kt:158-161；同时刻/更早 Host.kt:163-166 保留既有时间戳、`debouncedCount+1`）。
- 判据⑤（衰减曲线单调，强度不得回升计 monotonic）：Host.kt:185-193（回拨 Host.kt:185-188；`elapsed < activeMs` Host.kt:189-191；守护 Host.kt:192 `max(activeMs, elapsed)`）。
- 判据⑥（Ready/Degraded(clamped/ignored)/Empty(未触发)/Failed）：Host.kt:239-246 `refreshStage`；Failed 支路 Host.kt:256-260。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name inkparticle -o -name silktexture -o -name gildedglow \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/gildedglow
core/src/main/java/io/legado/app/core/host/inkparticle
core/src/main/java/io/legado/app/core/host/silktexture
core/src/test/java/io/legado/app/core/host/gildedglow
core/src/test/java/io/legado/app/core/host/inkparticle
core/src/test/java/io/legado/app/core/host/silktexture
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前 `find` 实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE '(class|object|interface|enum class) (InkQuality|InkFpsTier|ParticleBudget|InkState|InkParticleEvent|InkMark|InkStage|InkParticleHost|InkParticleStats|SilkSpec|SilkState|SilkTextureEvent|SilkMark|SilkStage|SilkTextureHost|SilkTextureStats|GlowMode|GlowSpec|GlowState|GildedGlowEvent|GlowMark|GlowStage|GildedGlowHost|GildedGlowStats)\b' core/src app/src | grep -vE '/(inkparticle|silktexture|gildedglow)/'
```
输出：本单 12 文件之外，仅一处既有同名简单类型 `GlowSpec`（详见 §3.3），无既有同名 Host / Stats 类，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(InkQuality|InkFpsTier|ParticleBudget|InkState|InkParticleEvent|InkMark|InkStage|InkParticleHost|InkParticleStats|SilkSpec|SilkState|SilkTextureEvent|SilkMark|SilkStage|SilkTextureHost|SilkTextureStats|GlowMode|GlowSpec|GlowState|GildedGlowEvent|GlowMark|GlowStage|GildedGlowHost|GildedGlowStats)\b' core/src app/src | grep -vE '/(inkparticle|silktexture|gildedglow)/'
```
输出：`Ink*` / `Silk*` / `GildedGlow*` / `GlowMode` / `GlowState` / `GlowMark` / `GlowStage` 全仓无外部命中；唯一既有同名简单类型为不同包 FQN，本单未 import、未触碰：
- `core/src/main/java/io/legado/app/core/text/layout/glow/GlowSpec.kt:18`：`data class GlowSpec(thresholdLum: Double, baseRadiusPx: Int, levels: Int, densityScale: Float, ...)`，包 `...core.text.layout.glow`；本单 `GlowSpec(intensity: Float, radiusDp: Float, hueShift: Float)` 在 `...core.host.gildedglow`，字段与语义均不同。
- 既有同目录 `GlowStats` / `GlowTower` 与本单 `GildedGlowStats` 名字不同，无碰撞。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'inkparticle|silktexture|gildedglow'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'inkparticle|silktexture|gildedglow'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；`Int×Long` 与 `Int×Float` 混算处已显式转换（A 包预算 `toFloat()` 后相乘再 `roundToInt()`）；命名参数与 data class 字段逐字对账；未使用 `IntRange.end` / `split` 谓词重载 / `Char.isHexDigit()` 等不存在 API。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkparticle
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkparticle
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/silktexture
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/silktexture
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/gildedglow
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/gildedglow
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
补充复扫（`--roots` 指向本单三个 main 目录、`--globs InkParticle SilkTexture GildedGlow`，list 模式只列不拦）：
```
扫描声明 21 个；无外部引用 21 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；21 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 23-42、Host 有效行 160-202、Test 有效行 134-146。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`InkState` / `SilkState` / `GlowState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：渲染帧循环接包 A（每帧 `Frame`、粒子 `Burst`、画质切换），绢帛底纹铺设接包 B（规格下发、DPI 分档、平铺块数），暖金辉光叠加接包 C（触发、衰减回写、模式切换）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark` / `Stats` 两件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；本单 `GlowSpec` 与 `core.text.layout.glow.GlowSpec` 简单同名，接线单须按全限定名区分。
- 回收面：三包条目 / 计数都是 Host 内内存状态，不落盘；后续若要跨会话保留画质偏好 / 纹理缓存，应另起持久化件，不要在本 Host 内引入 IO。包 A 目标粒子 600、包 C 衰减时长 600ms、包 B 不透明度上限 0.35 都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 未 `Frame` 时 `Burst` 被拒不崩；包 B 未 `SetSpec` 时 `SetDpi` 只更新分档、状态仍留 Empty；包 C 未触发时 `Decay` 被拒，不产生负 activeMs。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 负 `Burst` 计数按拒入；包 B 颗粒 / 不透明度双向钳制、角度取模归一、DPI ≤0 兜底 2 档；包 C 三分量双向钳制、未知模式名拒入保持原模式。非有限浮点（NaN / Inf）一律进 Failed，不产生 NaN 快照。
3. 重复与一次性：包 A 同帧重复 `Burst` 幂等累加，超支只丢溢出部分；包 B 同种子 / 同规格重复下发不改变可复现口径；包 C 同时刻 / 更早重复 `Trigger` 保留更晚时间戳，`Decay` 回拨时间戳被单调守护拦下、强度不回升。
4. 模式迁移死路：包 A Failed 后除 `Reset` 外动作一律拒入；包 B Failed 后 `SetSpec` / `SetDpi` 拒入；包 C NONE 模式下触发被忽略，但规格钳制与模式切换仍生效。
5. 能力回落：包 A 丢包率超阈值时若已在 LOW，不再下探，只保留置位；包 B `tileCountOf` 对越界分档取 `min(bucket, 3)` 防御；包 C 衰减到 0 后清 `atMs`，再 `Decay` 按未触发拒入；这些防御支路在公开口径下不易命中，保留给未来异常回调。

### 5.3 认知成本

- 本单延续既有 Host/Mark/Stats 口径，每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；枚举各自独立声明，前缀区分（`Ink*` / `Silk*` / `Glow*`）。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 clamped/normalized/ignored 键位，包 B 无 dropped/autoDown/debounced 键位，包 C 无 tiled/reproducible 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包上手只需理解「事件进、快照出」一条主线；`degraded` 是一次性置位的降级标记，复位只走 `Reset`，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 为携带 reason 的兜底态，本单事件集内只有「非有限浮点」一条内部触发路径；验收勿把「Failed 触发面窄」误读为缺迁移分支。包 C `GlowSpec` 与 layout.glow 包既有同名类型，接线时务必按全限定名引用。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`InkParticleHost` / `SilkTextureHost` / `GildedGlowHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为墨爆粒子域、绢帛纹理域、暖金辉光域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`core.text.layout.glow.GlowSpec` 与本单 `gildedglow.GlowSpec` 简单名相同、FQN 不同；后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的帧率档位与画质系数在 Host 内收口，壳层不要再另立一套预算表；包 B 的 DPI 分档边界（240 / 480 含端点）与平铺映射一一对应，底纹铺设侧不得自行改块数；包 C 的衰减时长 600ms 为内部常量，辉光叠加侧不要在外部按另一时长补衰减。

## 8. 回执

域: core/host/{inkparticle,silktexture,gildedglow}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W412 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0

# 写码-W451-批单-shelfcarrel-inkwashpan-readingstele-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfcarrel`（书架阅览格可用度与过窄判定）、`inkwashpan`（墨洗盆浑浊度与换水判定）、`readingstele`（阅读碑座稳定性与托架判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包 Host 各用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfcarrel/ShelfcarrelModel.kt`（72 行）：`CarrelSpec(cellWidthDp, deskDepthDp)`、`CarrelState(spec, usable, tooNarrow)`、`ShelfcarrelEvent`（SetCell / SetDesk / Reset）、`ShelfcarrelMark`、`ShelfcarrelStage`。
2. `shelfcarrel/ShelfcarrelHost.kt`（238 行）：`dispatch(event): CarrelState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfcarrel/ShelfcarrelStats.kt`（35 行）：事件总数、拒数、clamped / tooNarrow / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkwashpan/InkwashpanModel.kt`（72 行）：`WashSpec(waterMl, brushCount)`、`WashState(spec, murkiness, changeWater)`、`InkwashpanEvent`（SetWater / DataReady / Reset）、`InkwashpanMark`、`InkwashpanStage`。
5. `inkwashpan/InkwashpanHost.kt`（229 行）：`dispatch(event): WashState`；可读字段同上。
6. `inkwashpan/InkwashpanStats.kt`（35 行）：事件总数、拒数、clamped / changeWater / idempotent、成功数；快照 + Empty。
7. `readingstele/ReadingsteleModel.kt`（72 行）：`SteleSpec(steleHeightMm, tiltDeg)`、`SteleState(spec, stability, needCradle)`、`ReadingsteleEvent`（SetHeight / SetTilt / Reset）、`ReadingsteleMark`、`ReadingsteleStage`。
8. `readingstele/ReadingsteleHost.kt`（232 行）：`dispatch(event): SteleState`；可读字段同上。
9. `readingstele/ReadingsteleStats.kt`（35 行）：事件总数、拒数、clamped / needCradle / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfcarrel/ShelfcarrelHostTest.kt`（156 行，14 条 `@Test`）。
11. `inkwashpan/InkwashpanHostTest.kt`（168 行，15 条 `@Test`）。
12. `readingstele/ReadingsteleHostTest.kt`（177 行，16 条 `@Test`）。

物理行合计 1521；测试合计 45 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfcarrel（书架阅览格）

- 判据①（cellWidthDp 钳到 [600, 1600]，越界计 clamped）：`ShelfcarrelHost.kt:118-119`（越界判定 → `coerceIn(CELL_MIN, CELL_MAX)`）；常量 `CELL_MIN = 600f` / `CELL_MAX = 1600f` 见 `27/30`。
- 判据②（deskDepthDp 钳到 [350, 900]，越界计 clamped）：`ShelfcarrelHost.kt:157-158`（越界判定 → `coerceIn(DESK_MIN, DESK_MAX)`）；常量 `DESK_MIN = 350f` / `DESK_MAX = 900f` 见 `33/36`。
- 判据③（usable = min(1, cellWidthDp/900 × 0.6 + deskDepthDp/700 × 0.4)，钳到 [0, 1]）：`recomputeUsable` 即 `computeUsable` `234-236`（折算 raw `235`，`min(USABLE_MAX, raw.coerceIn(0, USABLE_MAX))` `236`）；`CELL_BASE = 900f`、`DESK_BASE = 700f`、`CELL_WEIGHT = 0.6f`、`DESK_WEIGHT = 0.4f`、`USABLE_MAX = 1f` 见 `39/42/45/48/51`。
- 判据④（usable < 0.45 时 tooNarrow=true，计 tooNarrow）：过窄置位分支 `132/170`（`computeUsable() < NARROW_THRESHOLD`）；快照布尔落位 `228`；计数与标记 `133-138/171-176`；阈值 `NARROW_THRESHOLD = 0.45f` 见 `54`。
- 判据⑤（同 cell+desk 幂等计 idempotent）：SetCell `121-123`，SetDesk `159-161`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加过窄 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/tooNarrow) / Empty(未设格宽) / Failed）：`refreshStage` `199-206`；Empty 分支 `204`；Degraded 分支 `205`；降级置位 `133/172`。

### 2.2 包 B inkwashpan（墨洗盆）

- 判据①（waterMl 钳到 [50, 1500]，越界计 clamped）：`InkwashpanHost.kt:109-110`（越界判定 → `coerceIn(WATER_MIN, WATER_MAX)`）；常量 `WATER_MIN = 50f` / `WATER_MAX = 1500f` 见 `27/30`。
- 判据②（brushCount 钳到 [0, 30]，越界计 clamped）：`InkwashpanHost.kt:148-149`（越界判定 → `n.coerceIn(BRUSH_MIN, BRUSH_MAX)`）；常量 `BRUSH_MIN = 0` / `BRUSH_MAX = 30` 见 `33/36`。
- 判据③（murkiness = min(1, brushCount × 60 / waterMl)，钳到 [0, 1]）：`computeMurkiness` `225-227`（折算 raw `226`，`min(MURK_MAX, raw.coerceIn(0, MURK_MAX))` `227`）；`MURK_BASE = 60f`、`MURK_MAX = 1f` 见 `39/42`。
- 判据④（murkiness > 0.7 时 changeWater=true，计 changeWater）：换水置位分支 `123/161`（`computeMurkiness() > CHANGE_THRESHOLD`）；快照布尔落位 `219`；计数与标记 `124-129/162-167`；阈值 `CHANGE_THRESHOLD = 0.7f` 见 `45`。
- 判据⑤（同 water+brush 幂等计 idempotent）：SetWater `112-114`，DataReady `150-152`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/changeWater) / Empty(未设水量) / Failed）：`refreshStage` `190-197`；Empty 分支 `195`；Degraded 分支 `196`；降级置位 `124/163`。

### 2.3 包 C readingstele（阅读碑座）

- 判据①（steleHeightMm 钳到 [300, 2000]，越界计 clamped）：`ReadingsteleHost.kt:112-113`（越界判定 → `coerceIn(HEIGHT_MIN, HEIGHT_MAX)`）；常量 `HEIGHT_MIN = 300f` / `HEIGHT_MAX = 2000f` 见 `27/30`。
- 判据②（tiltDeg 钳到 [0, 45]，越界计 clamped）：`ReadingsteleHost.kt:151-152`（越界判定 → `coerceIn(TILT_MIN, TILT_MAX)`）；常量 `TILT_MIN = 0f` / `TILT_MAX = 45f` 见 `33/36`。
- 判据③（stability = min(1, 1 - (steleHeightMm/2000 × tiltDeg/45))，钳到 [0, 1]）：`computeStability` `228-230`（折算 raw `229`，`min(STABILITY_MAX, raw.coerceIn(0, STABILITY_MAX))` `230`）；`HEIGHT_BASE = 2000f`、`TILT_BASE = 45f`、`STABILITY_MAX = 1f` 见 `39/42/45`。
- 判据④（stability < 0.4 时 needCradle=true，计 needCradle）：托架置位分支 `126/164`（`computeStability() < CRADLE_THRESHOLD`）；快照布尔落位 `222`；计数与标记 `127-132/165-170`；阈值 `CRADLE_THRESHOLD = 0.4f` 见 `48`。
- 判据⑤（同 height+tilt 幂等计 idempotent）：SetHeight `115-117`，SetTilt `153-155`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/needCradle) / Empty(未设碑高) / Failed）：`refreshStage` `193-200`；Empty 分支 `198`；Degraded 分支 `199`；降级置位 `127/166`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfcarrel -o -name inkwashpan -o -name readingstele \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkwashpan
core/src/main/java/io/legado/app/core/host/readingstele
core/src/main/java/io/legado/app/core/host/shelfcarrel
core/src/test/java/io/legado/app/core/host/inkwashpan
core/src/test/java/io/legado/app/core/host/readingstele
core/src/test/java/io/legado/app/core/host/shelfcarrel
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfcarrelHost|ShelfcarrelStats|InkwashpanHost|InkwashpanStats|ReadingsteleHost|ReadingsteleStats)\b|(data )?class (CarrelSpec|CarrelState|WashSpec|WashState|SteleSpec|SteleState)\b|enum class (ShelfcarrelMark|ShelfcarrelStage|InkwashpanMark|InkwashpanStage|ReadingsteleMark|ReadingsteleStage)\b' core/src app/src | grep -vE '/(shelfcarrel|inkwashpan|readingstele)/'
```
输出：空（grep 退出码 1）；本单三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(CarrelSpec|CarrelState|WashSpec|WashState|SteleSpec|SteleState|ShelfcarrelEvent|ShelfcarrelMark|ShelfcarrelStage|ShelfcarrelHost|ShelfcarrelStats|InkwashpanEvent|InkwashpanMark|InkwashpanStage|InkwashpanHost|InkwashpanStats|ReadingsteleEvent|ReadingsteleMark|ReadingsteleStage|ReadingsteleHost|ReadingsteleStats)\b' core/src app/src | grep -vE '/(shelfcarrel|inkwashpan|readingstele)/'
```
输出：空（grep 退出码 1）；三包 `*Event / *Mark / *Stage / *Host / *Stats` 与 `Carrel / Wash / Stele` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfcarrel|inkwashpan|readingstele'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfcarrel|inkwashpan|readingstele'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

### 4.1 语法级预检

命令：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：整批一次驱动 rc=0，未超时、未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 B 折算处笔数先 `toFloat()` 再乘除 Float 常量）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfcarrel
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkwashpan
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingstele
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfcarrel
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkwashpan
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingstele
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

### 4.3 孤儿入口

默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs *.kt`，list 模式只列不拦）：
```
扫描声明 18 个；无外部引用 18 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；18 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

### 4.4 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 163-166、Test 有效行 137-156；物理行均远低于 600 行单文件上限（最大 238 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`CarrelState` / `WashState` / `SteleState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架阅览格排版接包 A（格宽桌深可用度与过窄提示），洗笔水盆交互接包 B（浑浊度与换水提示），碑帖阅读布局接包 C（稳定性与托架提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包格宽 / 桌深、水量 / 笔数、碑高 / 倾角参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [600,1600] 格宽、[350,900] 桌深、900/700 折算基准、0.6/0.4 权重、0.45 过窄阈值，包 B 的 [50,1500] 水量、[0,30] 笔数、60 浑浊基准、0.7 换水阈值，包 C 的 [300,2000] 碑高、[0,45] 倾角、2000/45 折算基准、0.4 托架阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设格宽落 Empty，先到的 `SetDesk` 被拒不崩；包 B 未设水量落 Empty，先到的 `DataReady` 被拒；包 C 未设碑高落 Empty，先到的 `SetTilt` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 格宽双向钳到 [600,1600]、桌深双向钳到 [350,900]；包 B 水量双向钳到 [50,1500]、笔数双向钳到 [0,30]；包 C 碑高双向钳到 [300,2000]、倾角双向钳到 [0,45]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 换水 / 托架类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 B 浑浊度恰为 0.7 不换水（严格大于；用例 water=600、brush=7 得 0.7）；包 C 稳定性恰为 0.4 不加托架（严格小于；用例 h=2000、t=27 得 0.4）；包 A 过窄阈值为严格小于，当前钳制区间内不可达，详见 §8。
5. 除零与负余量迂回：包 B 水量钳后 ≥50，浑浊度分母不可能为 0；包 C 稳定性公式结果可能为负，由 `coerceIn(0, 1)` 钳 0，不会产出负稳定性；包 A 折算分母均为 companion 常量，无除零面。
6. 能力回落：包 A 可用度按格宽与桌深一维线性折算，不承担座椅间距、隔板高度与通行宽度；包 B 浑浊度按笔数与水量一维线性折算，不承担颜料色相、水温和涮洗次数；包 C 稳定性按碑高与倾角一维折算，不承担底座面积、地面平整度与侧受风。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 changeWater / needCradle 键位，包 B 无 tooNarrow / needCradle 键位，包 C 无 tooNarrow / changeWater 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `CarrelSpec / WashSpec / SteleSpec` 短名已核仓内无跨包同名（§3.3）；后续新增成员时不要在三包之间复制粘贴符号名，跨包引用务必核对全限定名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfcarrelHost` / `InkwashpanHost` / `ReadingsteleHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架阅览格可用度域、墨洗盆浑浊度域、碑座稳定性域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的格宽与桌深、包 B 的水量与笔数、包 C 的碑高与倾角均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套可用度 / 浑浊度 / 稳定性算法。
- 同名提示：本批短名已核三包之外无代码符号命中；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 A `tooNarrow` 分支在给定钳制区间内当前不可达（待裁）：格宽 ∈ [600,1600]、桌深 ∈ [350,900]，可用度最小值为 600/900×0.6 + 350/700×0.4 = 0.40 + 0.20 = 0.60，恒 ≥ 过窄阈值 0.45，公开事件无法使 `usable < 0.45`；判据④的置位、计数、标记与 Degraded 分支已按规格完整保留，测试以「最差工况可用度 0.60 不判过窄」锁下界。是否下调阈值或放宽格宽 / 桌深下限，待主控裁。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 三包 Stats 键位互不相同（已处置）：tooNarrowCount / changeWaterCount / needCradleCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。

## 9. 回执

域: core/host/{shelfcarrel,inkwashpan,readingstele}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W451 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

# 写码-W549-批单-shelfcorbel-inknutgall-readingmisericord-20261206

## 1. 范围

重派背景：首派包 B 原名 `inkgallnut` 命中 W488 已提交旧契约（阻断记录见
`docs/写码-W549-批单-shelfcorbel-inkgallnut-readingmisericord-20261206.md`）；
处置走方案①：包 B 换空闲新名 `inknutgall`，其余契约一字不动，不覆盖任何已提交文件。

本单新建三包纯 JVM 状态机，共 12 件（每包 Model / Host / Stats 三件生产件 + 一件 Test）：

- 包 A `shelfcorbel`（挑檐石：按出挑深度与承重估算托举力与是否开裂）。
- 包 B `inknutgall`（五倍子：按单宁比例与铁盐比例算乌黑坚度与是否沉淀）。
- 包 C `readingmisericord`（怜座：按翻座宽度与倚靠角算久坐耐受与是否麻木）。

- 依赖面：仅 Kotlin 标准库 + `kotlin.math.min` + org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟；三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、assets、.gitignore、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfcorbel/ShelfcorbelModel.kt`（72 行）：`CorbelSpec(projectionMm, loadKg)`、`CorbelState(spec, bearing, cracked)`、`ShelfcorbelEvent`（SetProjection / SetLoad / Reset）、`ShelfcorbelMark`、`ShelfcorbelStage`。
2. `shelfcorbel/ShelfcorbelHost.kt`（259 行）：`dispatch(event): CorbelState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfcorbel/ShelfcorbelStats.kt`（38 行）：事件总数、拒数、非法数、clamped / cracked / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inknutgall/InknutgallModel.kt`（76 行）：`GallnutSpec(tanninRatio, ironSaltRatio)`、`GallnutState(spec, inkBlack, sediment)`、`InknutgallEvent`（SetTannin / SetIron / Reset）、`InknutgallMark`、`InknutgallStage`。
5. `inknutgall/InknutgallHost.kt`（254 行）：`dispatch(event): GallnutState`；可读字段同上。
6. `inknutgall/InknutgallStats.kt`（38 行）：事件总数、拒数、非法数、clamped / sediment / idempotent、成功数；快照 + Empty。
7. `readingmisericord/ReadingmisericordModel.kt`（72 行）：`MisericordSpec(seatWidthMm, reclineDeg)`、`MisericordState(spec, endurance, numbed)`、`ReadingmisericordEvent`（SetWidth / SetRecline / Reset）、`ReadingmisericordMark`、`ReadingmisericordStage`。
8. `readingmisericord/ReadingmisericordHost.kt`（256 行）：`dispatch(event): MisericordState`；可读字段同上。
9. `readingmisericord/ReadingmisericordStats.kt`（38 行）：事件总数、拒数、非法数、clamped / numbed / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfcorbel/ShelfcorbelHostTest.kt`（158 行，14 条 `@Test`）。
11. `inknutgall/InknutgallHostTest.kt`（158 行，14 条 `@Test`）。
12. `readingmisericord/ReadingmisericordHostTest.kt`（160 行，14 条 `@Test`）。

物理行合计 1579；`@Test` 共 42 条；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfcorbel（挑檐石）

- 判据①（projectionMm 钳到 [20, 600]，越界计 clamped）：`ShelfcorbelHost.kt:138`（clamped 判定）、`:139`（`coerceIn(PROJ_MIN, PROJ_MAX)`）；常量 `PROJ_MIN = 20f` / `PROJ_MAX = 600f` 见 `:26` / `:29`。
- 判据②（loadKg 钳到 [0, 800]，越界计 clamped）：`ShelfcorbelHost.kt:179`、`:180`；常量 `LOAD_MIN = 0f` / `LOAD_MAX = 800f` 见 `:32` / `:35`。
- 判据③（bearing = (1 - 出挑/600×0.4 - 承重/800×0.6)，钳到 [0,1]，不额外乘权重）：`recomputeBearing` `:204-207`（`projPart` `:205`、`loadPart` `:206`、`coerceIn(BEARING_MIN, BEARING_MAX)` `:207`）；满档/权重常量 `:38` / `:41` / `:44` / `:47`。
- 判据④（loadKg > 600kg 时 cracked=true，计 cracked）：出挑事件回读 `:144`；承重事件计数路径 `:184`，闸门 `CRACKED_LOAD_GATE = 600f` `:56`，`publish()` 状态落盘 `:255`。
- 判据⑤（同出挑同承重幂等，计 idempotent）：SetProjection `:131`，SetLoad `:172`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加开裂 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/cracked) / Empty(未设出挑) / Failed）：`refreshStage` `:229-233`；Empty 分支 `:231`；Degraded 分支 `:232`；降级置位 `:146` / `:187` / `:192`。

### 2.2 包 B inknutgall（五倍子）

- 判据①（tanninRatio 钳到 [0, 1]，越界计 clamped）：`InknutgallHost.kt:133`、`:134`；常量 `TANNIN_MIN = 0f` / `TANNIN_MAX = 1f` 见 `:27` / `:30`。
- 判据②（ironSaltRatio 钳到 [0, 1]，越界计 clamped）：`InknutgallHost.kt:174`、`:175`；常量 `IRON_MIN = 0f` / `IRON_MAX = 1f` 见 `:33` / `:36`。
- 判据③（inkBlack = min(1, 单宁×0.6 + 铁盐×0.4)，钳到 [0,1]）：`recomputeInkBlack` `:199-202`（`tanninPart` `:200`、`ironPart` `:201`、`min(BLACK_MAX, …coerceIn(BLACK_MIN, BLACK_MAX))` `:202`）；权重常量 `:39` / `:42`。
- 判据④（ironSaltRatio > 0.75 时 sediment=true，计 sediment）：单宁事件回读 `:139`；铁盐事件计数路径 `:179`，闸门 `SEDIMENT_IRON_GATE = 0.75f` `:51`，`publish()` 状态落盘 `:250`。
- 判据⑤（同单宁同铁盐幂等，计 idempotent）：SetTannin `:126`，SetIron `:167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(clamped/sediment) / Empty(未设单宁) / Failed）：`refreshStage` `:225-227`；Empty 分支 `:226`；Degraded 分支 `:227`；降级置位 `:141` / `:182` / `:187`。

### 2.3 包 C readingmisericord（怜座）

- 判据①（seatWidthMm 钳到 [120, 520]，越界计 clamped）：`ReadingmisericordHost.kt:139`、`:140`；常量 `WIDTH_MIN = 120f` / `WIDTH_MAX = 520f` 见 `:27` / `:30`。
- 判据②（reclineDeg 钳到 [0, 45]，越界计 clamped）：`ReadingmisericordHost.kt:176`、`:177`；常量 `RECLINE_MIN = 0` / `RECLINE_MAX = 45` 见 `:33` / `:36`。
- 判据③（endurance = min(1, 座宽/520×0.55 + 倚靠/45×0.45)，钳到 [0,1]）：`recomputeEndurance` `:201-204`（`widthPart` `:202`、`reclinePart` `:203`（`recline.toFloat() / RECLINE_FULL` 显式转 Float，避免 Int 整除截断）、`min(ENDURANCE_MAX, …coerceIn(ENDURANCE_MIN, ENDURANCE_MAX))` `:204`）；权重常量 `:45` / `:48`。
- 判据④（seatWidthMm < 200mm 时 numbed=true，计 numbed）：宽度事件回读 `:145`；倚靠事件计数路径 `:181`，闸门 `NUMBED_WIDTH_GATE = 200f` `:57`，`publish()` 状态落盘 `:252`。
- 判据⑤（同座宽同倚靠幂等，计 idempotent）：SetWidth `:132`，SetRecline `:169`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(clamped/numbed) / Empty(未设座宽) / Failed）：`refreshStage` `:227-229`；Empty 分支 `:228`；Degraded 分支 `:229`；降级置位 `:147` / `:184` / `:189`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfcorbel -o -name inknutgall -o -name readingmisericord \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inknutgall
core/src/main/java/io/legado/app/core/host/readingmisericord
core/src/main/java/io/legado/app/core/host/shelfcorbel
core/src/test/java/io/legado/app/core/host/inknutgall
core/src/test/java/io/legado/app/core/host/readingmisericord
core/src/test/java/io/legado/app/core/host/shelfcorbel
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在（`git ls-files` 与目录扫描均空）。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfcorbelHost|ShelfcorbelStats|InknutgallHost|InknutgallStats|ReadingmisericordHost|ReadingmisericordStats)\b|(data )?class (CorbelSpec|CorbelState|GallnutSpec|GallnutState|MisericordSpec|MisericordState)\b|enum class (ShelfcorbelMark|ShelfcorbelStage|InknutgallMark|InknutgallStage|ReadingmisericordMark|ReadingmisericordStage)\b' core/src app/src | grep -vE '/(shelfcorbel|inknutgall|readingmisericord)/'
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkgallnut/InkgallnutModel.kt:14:data class GallnutSpec(
core/src/main/java/io/legado/app/core/host/inkgallnut/InkgallnutModel.kt:26:data class GallnutState(
```
说明：`GallnutSpec` / `GallnutState` 短名被 W488 旧 `inkgallnut` 包占用（其字段为 gallNutG / blackness / reddish，与本包 tanninRatio / inkBlack / sediment 不同）；本包契约点名要求这两个短名，三包各自同包引用、互不 import，编译期不冲突；若未来在同一文件同时引用两包类型，必须全限定名或显式 import 消歧。其余 Host / Stats / Mark / Stage 与 Corbel / Misericord 短名在三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(CorbelSpec|CorbelState|GallnutSpec|GallnutState|MisericordSpec|MisericordState|ShelfcorbelEvent|ShelfcorbelMark|ShelfcorbelStage|ShelfcorbelHost|ShelfcorbelStats|InknutgallEvent|InknutgallMark|InknutgallStage|InknutgallHost|InknutgallStats|ReadingmisericordEvent|ReadingmisericordMark|ReadingmisericordStage|ReadingmisericordHost|ReadingmisericordStats)\b' core/src app/src | grep -vE '/(shelfcorbel|inknutgall|readingmisericord)/'
```
输出：`GallnutSpec` / `GallnutState` 命中全部限于旧 `inkgallnut` 包内自引用（`InkgallnutHost.kt:3,4,61,62,112,121,158,212,239,252,253,254`、`InkgallnutModel.kt:14,26,27`）；本包 `Shelfcorbel* / Inknutgall* / Readingmisericord*` 与 `Corbel / Misericord` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfcorbel|inknutgall|readingmisericord'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green、origin/green-next）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfcorbel|inknutgall|readingmisericord'
git ls-tree -r --name-only origin/green-next | grep -E 'shelfcorbel|inknutgall|readingmisericord'
```
输出：两支均空（0 行，grep 退出码 1）；本单三包路径在 `origin/green`（a9e6ef930c57a001b617018aa03ba7d9f11caf20）与 `origin/green-next`（e181e2c0cf57587d036485167a4875ee19c4482c）均不存在。

## 4. 闸末行原文

### 4.1 语法级预检

命令：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：整批驱动 rc=0，未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体为块 `{ }` 或单表达式箭头形式；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 C 倚靠折算处显式 `toFloat()`，常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套 Builder。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfcorbel
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inknutgall
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingmisericord
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfcorbel
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inknutgall
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingmisericord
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
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/shelfcorbel core/src/main/java/io/legado/app/core/host/inknutgall core/src/main/java/io/legado/app/core/host/readingmisericord --globs '*.kt' --list
```
末行原文：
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 23、Host 有效行 170-173、Test 有效行 139-141；物理行均远低于 600 行单文件上限（最大 259 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`CorbelState` / `GallnutState` / `MisericordState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架挑檐排版接包 A（托举力与开裂提示），墨色画境渲染接包 B（墨黑坚度与沉淀提示），读书怜座布局接包 C（久坐耐受与麻木提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名除 `GallnutSpec/GallnutState` 与 W488 `inkgallnut` 短名重名外（见 §3.2），与仓内其他宿主包无同包同名冲突，接线时仍应按全限定名引用。
- 回收面：三包出挑 / 承重、单宁 / 铁盐、座宽 / 倚靠参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [20,600] 出挑、[0,800] 承重、600/800 满档基准、0.4/0.6 权重、600kg 开裂闸门，包 B 的 [0,1] 单宁、[0,1] 铁盐、0.6/0.4 权重、0.75 沉淀闸门，包 C 的 [120,520] 座宽、[0,45] 倚靠、520/45 满档基准、0.55/0.45 权重、200mm 麻木闸门，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设出挑落 Empty，先到的 `SetLoad` 进入空态被拒不崩；包 B 未设单宁落 Empty，先到的 `SetIron` 被拒；包 C 未设座宽落 Empty，先到的 `SetRecline` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 出挑双向钳到 [20,600]、承重双向钳到 [0,800]；包 B 单宁双向钳到 [0,1]、铁盐双向钳到 [0,1]；包 C 座宽双向钳到 [120,520]、倚靠双向钳到 [0,45]；NaN / Infinite 浮点输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 开裂 / 沉淀 / 麻木类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 承重恰为 600kg 不开裂（严格大于）；包 B 铁盐恰为 0.75 不沉淀（严格大于）；包 C 座宽恰为 200mm 不麻木（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：三包折算分母均为 companion 常量且满档 > 0，无除零面；公式结果为负时由 `coerceIn(0, 1)` 钳 0，即便未来放开输入域也不会产出负值。
6. 能力回落：包 A 托举力按出挑与承重一维线性折算，不承担石材强度、支座砂浆与抗震工况；包 B 墨黑坚度按单宁与铁盐一维线性折算，不承担绢料厚薄、火候与存放年限；包 C 耐受按座宽与倚靠一维线性折算，不承担坐垫软硬度、腰背支撑与阅读时长；开裂 / 沉淀 / 麻木判定均只看单一闸门条件，不做复合条件推断。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 sediment / numbed 键位，包 B 无 cracked / numbed 键位，包 C 无 cracked / sediment 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `GallnutSpec / GallnutState` 与 W488 `inkgallnut` 包短名重名（§3.2），后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧；新增成员时不要在三包之间复制粘贴符号名。包 B 包头 KDoc 已写明「本包为 W549 新写，与 W488 旧契约不兼容、互不 import，同名冲突以独立命名规避」。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfcorbelHost` / `InknutgallHost` / `ReadingmisericordHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为挑檐石托举域、五倍子墨色域、怜座久坐域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 对照组：W488 旧 `inkgallnut` 包（gallNutG / blackness / reddish 契约）原样保留，未覆盖、未 import、未改一行；两包短名重名仅靠包名隔离，接线时注意消歧。

## 8. 新发现问题

- host 包已 490+，主题词复用撞名风险真实存在；本次首派即撞 W488 旧包。建议派单流程前置自动撞名预检（`git ls-files` + 目录近名 + 跨包引用三层），把拦截从执行层前移到派单层，避免子代理开工后才停手返工。

判废 0；对照组 1（W488 inkgallnut 旧契约保留）。
测试合计 42 条 @Test，三包各 14 条；无 @Ignore，无占位断言。
RECEIPT: W549 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 1（W488 inkgallnut 旧契约保留）

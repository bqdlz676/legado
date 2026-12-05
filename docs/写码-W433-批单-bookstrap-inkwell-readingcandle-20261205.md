# 写码-W433-批单-bookstrap-inkwell-readingcandle-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`bookstrap`（书脊起脊带）、`inkwell`（墨池）、`readingcandle`（读数烛）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库（`kotlin.math` 本单未直接用到，未 import）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `bookstrap/BookstrapModel.kt`（69 行）：`BandSpec(index, position, widthMm)`、`StrapState(bands, thicknessMm)`、`BookstrapEvent`（SetThickness / DataReady / Reset）、`BookstrapMark`、`BookstrapStage`。
2. `bookstrap/BookstrapHost.kt`（222 行）：`dispatch(event): StrapState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `bookstrap/BookstrapStats.kt`（33 行）：事件总数、拒数、clamped / deduped、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkwell/InkwellModel.kt`（73 行）：`WellSpec(level, capacityMl)`、`InkwellState(spec, dryWarn)`、`InkwellEvent`（DataReady / Consume / Refill / Reset）、`InkwellMark`、`InkwellStage`。
5. `inkwell/InkwellHost.kt`（214 行）：`dispatch(event): InkwellState`；可读字段同上。
6. `inkwell/InkwellStats.kt`（37 行）：事件总数、拒数、clamped / starved / overflow / warned、成功数；快照 + Empty。
7. `readingcandle/ReadingcandleModel.kt`（69 行）：`CandleSpec(totalMinutes, burnedMinutes)`、`CandleState(spec, remainingRatio, nearlyOut)`、`ReadingcandleEvent`（SetTotal / Burn / Reset）、`ReadingcandleMark`、`ReadingcandleStage`。
8. `readingcandle/ReadingcandleHost.kt`（178 行）：`dispatch(event): CandleState`；可读字段同上。
9. `readingcandle/ReadingcandleStats.kt`（33 行）：事件总数、拒数、clamped / nearly、成功数；快照 + Empty。

测试件：

10. `bookstrap/BookstrapHostTest.kt`（159 行，14 条 `@Test`）。
11. `inkwell/InkwellHostTest.kt`（164 行，15 条 `@Test`）。
12. `readingcandle/ReadingcandleHostTest.kt`（150 行，13 条 `@Test`）。

物理行合计 1401；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A bookstrap

- 判据①（thicknessMm 钳到 [8, 80] mm，越界计 clamped）：`BookstrapHost.kt:104-105`（`rawMm.coerceIn(THICKNESS_MIN, THICKNESS_MAX)`）；常量 `26-29`。
- 判据②（position 钳到 [0, 1]，越界计 clamped）：`BookstrapHost.kt:134-135`；常量 `32-35`。
- 判据③（widthMm 缩放后钳到 [2, 12] mm，越界计 clamped）：`BookstrapHost.kt:139-140`（`rawScaled` 越界判定）、`216`（publish 重算钳制）；常量 `38-41`。
- 判据④（带宽 = base × (thickness / 80 + 0.5)，书越厚带越宽，结果再钳 [2, 12]）：系数 `factor()` `183-186`；套用 `216`；参照值 `THICKNESS_REF = 80f` 见 `44`。
- 判据⑤（同 index 重复保留先到者，计 deduped）：`BookstrapHost.kt:146-149`（命中既有条目只计数不覆盖）；计数 `158-160`。
- 判据⑥（Ready / Degraded(有 clamped/deduped) / Empty(未设厚度) / Failed）：`refreshStage` `188-195`；降级置位字段 `76`；Empty 判定 `193`。

### 2.2 包 B inkwell

- 判据①（capacityMl 钳到 [0.5, 50] ml，越界计 clamped）：`InkwellHost.kt:83-84`；常量 `26-29`。
- 判据②（Consume 的 ml ≤ 0 被拒，计 rejected）：`InkwellHost.kt:109-110`；统一拒入 `195-198`。
- 判据③（消耗后 level 钳到 [0, capacity]，余量不足按剩余扣减，计 starved）：饥饿判定 `118`；扣减 `119-120`；计数 `121-124`。
- 判据④（level < capacity × 0.15 时 dryWarn=true，计 warned）：`currentDryWarn` `179-182`；阈值常量 `DRY_RATIO = 0.15f` 见 `32`；预警计数 `95-97`、`128-130`、`160-162`。
- 判据⑤（Refill 超过容量部分不累加，计 overflow）：`InkwellHost.kt:151-152`；计数 `153-156`。
- 判据⑥（Ready / Degraded(有 clamped/starved/overflow) / Empty(未设容量) / Failed）：`refreshStage` `186-192`；Empty 判定 `189`。

### 2.3 包 C readingcandle

- 判据①（totalMinutes ≤ 0 蜡烛不可用，Burn 被拒，计 rejected）：`SetTotal(n ≤ 0)` 拒入 `ReadingcandleHost.kt:73-74`；`Burn` 在总时长缺位时拒入 `98-100`。
- 判据②（burnedMinutes 钳到 [0, totalMinutes]，越界计 clamped）：`ReadingcandleHost.kt:109`（`coerceIn(0, t)`）；缩总时长路径钳制 `76-79`。
- 判据③（remainingRatio = (total − burned) / total，恒在 [0, 1]）：`remainingRatio()` `139-142`。
- 判据④（remainingRatio < 0.1 时 nearlyOut=true，计 nearly）：`currentNearly` `145-149`；阈值常量 `NEARLY_RATIO = 0.1f` 见 `26`；计数 `82-84`、`114-116`。
- 判据⑤（Burn 传入 ≤ 0 被拒，计 rejected）：`ReadingcandleHost.kt:102-103`。
- 判据⑥（Ready / Degraded(有 clamped/nearly) / Empty(未设总时长) / Failed）：`refreshStage` `154-160`；Empty 判定 `157`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name bookstrap -o -name inkwell -o -name readingcandle \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookstrap
core/src/main/java/io/legado/app/core/host/inkwell
core/src/main/java/io/legado/app/core/host/readingcandle
core/src/test/java/io/legado/app/core/host/bookstrap
core/src/test/java/io/legado/app/core/host/inkwell
core/src/test/java/io/legado/app/core/host/readingcandle
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE '(data )?class (BandSpec|StrapState|WellSpec|InkwellState|CandleSpec|CandleState)\b|enum class (BookstrapMark|BookstrapStage|InkwellMark|InkwellStage|ReadingcandleMark|ReadingcandleStage)\b|class (BookstrapHost|BookstrapStats|InkwellHost|InkwellStats|ReadingcandleHost|ReadingcandleStats)\b' core/src app/src --include='*.kt' | grep -vE '/(bookstrap|inkwell|readingcandle)/'
```
输出：空（grep 退出码 1）。仓内既有 Kotlin 源无同名 Host / Stats / Model / Mark / Stage 类，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(BandSpec|StrapState|BookstrapEvent|BookstrapMark|BookstrapStage|BookstrapHost|BookstrapStats|WellSpec|InkwellState|InkwellEvent|InkwellMark|InkwellStage|InkwellHost|InkwellStats|CandleSpec|CandleState|ReadingcandleEvent|ReadingcandleMark|ReadingcandleStage|ReadingcandleHost|ReadingcandleStats)\b' core/src app/src --include='*.kt' | grep -vE '/(bookstrap|inkwell|readingcandle)/'
```
输出：空（grep 退出码 1）；`Bookstrap*` / `Inkwell*` / `Readingcandle*` / `WellSpec` / `CandleSpec` / `BandSpec` 全仓 Kotlin 源无外部代码命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'bookstrap|inkwell|readingcandle'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green、origin/green-next）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'bookstrap|inkwell|readingcandle'
git ls-tree -r --name-only origin/green-next | grep -E 'bookstrap|inkwell|readingcandle'
```
输出：两支均为空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 与 `origin/green-next` 不存在。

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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；有限值判定用 `x.isFinite()`（Kotlin 标准库扩展）；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 `System.currentTimeMillis`。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/bookstrap
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkwell
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingcandle
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/bookstrap
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkwell
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingcandle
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
12 件全部 IN-BAND：Model 有效行 28-29、Stats 有效行 19-23、Host 有效行 134-166、Test 有效行 131-143；物理行均远低于 600 行单文件上限。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`StrapState` / `InkwellState` / `CandleState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：精装书脊排版接包 A（起脊带位与带宽随书厚联动），批注墨量指示接包 B（干涩预警驱动笔锋 / 墨色提示），阅读时长可视化接包 C（蜡烛燃点高度与将尽提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包简单名（`BandSpec` / `WellSpec` / `CandleSpec`）与仓内其他域类型无冲突，接线时仍按全限定名引用。
- 回收面：三包条目 / 墨量 / 燃烧时长都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [8,80] mm 书厚、[0,1] 带位、[2,12] mm 带宽，包 B 的 [0.5,50] ml 容量、15% 干涩线，包 C 的 10% 将尽线都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设厚度落 Empty，先载入的带位在设厚后按新厚度重算带宽；包 B 未设容量落 Empty，未设容量时 Consume / Refill 均计 rejected 不抛；包 C 未设总时长落 Empty，未设总时长时 Burn 计 rejected。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 书厚 / 带位 / 带宽双向越界钳回，非有限浮点（NaN / Infinite）直接落 Failed；包 B 容量 / 余量越界钳回，消耗余量不足按剩余扣减，补水溢出不累加，非有限浮点落 Failed；包 C 总时长 ≤ 0 拒入，已燃超总时长钳到总时长，Burn ≤ 0 拒入。钳制只收口在本包，接线侧不要把钳后值误读成原始输入。
3. 重复与一次性：包 A 同 index 先到者保留，重复 `DataReady` 整体替换带序列；包 B 重复 Consume / Refill 按事件顺序累加扣减，补水只补到容量为止；包 C 重复 Burn 逐次累加到总时长为止，缩总时长时已燃被钳回。
4. 模式迁移死路：三包 Failed 态不响应各自常规事件；`Reset` 只清状态与降级标记，累计统计（事件总数 / 拒数 / 各类计数）保留。
5. 能力回落：包 A 带宽缩放系数在未设厚度时回退 1（不按满厚算），接线侧不应期待设厚前的带宽与设厚后一致；包 B 干涩线按容量 15% 固定，不随墨量消耗曲线动态漂移；包 C 剩余比例按分钟整数口径计算，秒级精度归后续时长统计件复核，本包不取系统时钟。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（`Bookstrap*` / `Inkwell*` / `Readingcandle*`）。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 starved / overflow / warned / nearly 键位，包 B 无 deduped / nearly 键位，包 C 无 clamped 之外的墨量键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 与 `Mark.INVALID` 当前由非有限浮点 / 非法输入触发路径进入；包 C 入参为 Int，无 NaN 路径，枚举保留供后续扩展，验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`BookstrapHost` / `InkwellHost` / `ReadingcandleHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书脊起脊排版域、批注墨量指示域、阅读时长蜡烛可视化域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的带位顺序由壳层载入行为注入，Host 不自取书厚来源；包 B 的墨量口径（容量 / 余量 / 干涩线）与包 C 的燃烧口径（总时长 / 已燃 / 将尽线）都在本包内收口，壳层不要再另立一套扣减或燃烧算法。
- 数据契约补充：包 B 容量经 `DataReady(spec: WellSpec)` 载入（与包 A 的 `DataReady(bands)` 同型）；Consume / Refill 只改墨量，不改容量。

## 8. 回执

域: core/host/{bookstrap,inkwell,readingcandle}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W433 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0

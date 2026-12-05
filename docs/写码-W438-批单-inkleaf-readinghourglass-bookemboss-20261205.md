# 写码-W438-批单-inkleaf-readinghourglass-bookemboss-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`inkleaf`（墨叶）、`readinghourglass`（阅读沙漏）、`bookemboss`（封面压印）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（inkleaf 用 `min`，bookemboss 用 `cos` / `PI`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、app/src/main/java/io/legado/app/help/artifact、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `inkleaf/InkleafModel.kt`（64 行）：`Leaf(paraIndex, length)`、`InkleafState(leaves, veinDensity)`、`InkleafEvent`（DataReady / Reset）、`InkleafMark`、`InkleafStage`。
2. `inkleaf/InkleafHost.kt`（168 行）：`dispatch(event): InkleafState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `inkleaf/InkleafStats.kt`（35 行）：事件总数、拒数、skipped / deduped / trimmed、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `readinghourglass/ReadinghourglassModel.kt`（66 行）：`HourglassSpec(totalMin, elapsedMin)`、`HourglassState(spec, topRatio, bottomRatio)`、`ReadinghourglassEvent`（SetTotal / Drain / Reset）、`ReadinghourglassMark`、`ReadinghourglassStage`。
5. `readinghourglass/ReadinghourglassHost.kt`（183 行）：`dispatch(event): HourglassState`；可读字段同上。
6. `readinghourglass/ReadinghourglassStats.kt`（33 行）：事件总数、拒数、clamped / nearlyOut、成功数；快照 + Empty。
7. `bookemboss/BookembossModel.kt`（69 行）：`EmbossSpec(depthMm, lightDeg)`、`EmbossState(spec, highlightOffset, shadowOffset)`、`BookembossEvent`（SetDepth / SetLight / Reset）、`BookembossMark`、`BookembossStage`。
8. `bookemboss/BookembossHost.kt`（204 行）：`dispatch(event): EmbossState`；可读字段同上。
9. `bookemboss/BookembossStats.kt`（35 行）：事件总数、拒数、clamped / wrapped / flat、成功数；快照 + Empty。

测试件：

10. `inkleaf/InkleafHostTest.kt`（166 行，14 条 `@Test`）。
11. `readinghourglass/ReadinghourglassHostTest.kt`（135 行，12 条 `@Test`）。
12. `bookemboss/BookembossHostTest.kt`（151 行，15 条 `@Test`）。

物理行合计 1309；测试合计 41 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A inkleaf（墨叶）

- 判据①（段落长度 < 40 字不配墨叶，计 skipped）：`InkleafHost.kt:82-84`（`para.length < MIN_LENGTH` → `skippedNow += 1` → `continue`）；计数归集 `102-105`；阈值 `MIN_LENGTH = 40` 见 `28`。
- 判据②（叶脉密度 = min(1, 段落长度/200)，钳到 [0,1]）：逐叶折算 `133`（`min(1f, leaf.length.toFloat() / DENSITY_DIVISOR)`）；均值与整体钳制 `130-136`；除数 `DENSITY_DIVISOR = 200f` 见 `31`。状态级密度取当前墨叶逐叶密度的均值（空序列回落 0），此聚合口径为本包判断项，见 §5.2。
- 判据③（同 paraIndex 重复保留先到者，计 deduped）：`InkleafHost.kt:86-88`（`seen.add` 失败 → `dedupedNow += 1` → `continue`）；计数归集 `106-109`。
- 判据④（墨叶总数上限 12，超出只保留最长的 12 个，计 trimmed）：`InkleafHost.kt:94-98`（`kept.size > MAX_LEAVES` → `trimmedNow` → `compareByDescending` 长度降序、`thenBy` paraIndex 并列兜底 → `subList(0, MAX_LEAVES)`）；计数归集 `110-113`；上限 `MAX_LEAVES = 12` 见 `34`。
- 判据⑤（leaves 按 paraIndex 稳定排序）：`InkleafHost.kt:97`（截断后）与 `99`（未截断），均为 `sortedBy { it.paraIndex }`。
- 判据⑥（Ready / Degraded(有 skipped/deduped/trimmed) / Empty(无段落) / Failed）：`refreshStage` `147-155`；Empty 分支 `152`；Degraded 分支 `153`；降级置位 `102/106/110`。

### 2.2 包 B readinghourglass（阅读沙漏）

- 判据①（totalMin ≤ 0 沙漏不可用，Drain 被拒计 rejected）：`ReadinghourglassHost.kt:102-104`（`totalMin <= TOTAL_UNSET` → `reject()`）；`SetTotal` 传入 ≤ 0 同样拒入 `79-81`；常量 `TOTAL_UNSET = 0` 见 `27`。
- 判据②（Drain 的 min ≤ 0 被拒计 rejected）：`ReadinghourglassHost.kt:105-107`。
- 判据③（elapsedMin 钳到 [0, totalMin]，计 clamped）：`ReadinghourglassHost.kt:110-111`（`rawElapsed > totalMin` 判定 → `coerceIn(0, totalMin)`）；`SetTotal` 收缩总时长时同步钳低 `86-91`。
- 判据④（topRatio = (total-elapsed)/total、bottomRatio = elapsed/total，两者之和恒 1）：`topRatioOf` `134-139`、`bottomRatioOf` `141-146`；发布进快照 `178-179`。
- 判据⑤（topRatio < 0.15 进入末段提示，计 nearlyOut）：`ReadinghourglassHost.kt:117-119`；阈值 `NEARLY_OUT_RATIO = 0.15f` 见 `29`。
- 判据⑥（Ready / Degraded(有 clamped/nearlyOut) / Empty(未设总时长) / Failed）：`refreshStage` `158-166`；Empty 分支 `163`；降级置位 `92/113/121`。

### 2.3 包 C bookemboss（封面压印）

- 判据①（depthMm 钳到 [0.1, 1.2] mm，计 clamped）：`BookembossHost.kt:109-110`（越界判定 → `coerceIn(DEPTH_MIN, DEPTH_MAX)`）；常量 `DEPTH_MIN = 0.1f` / `DEPTH_MAX = 1.2f` 见 `29/32`。
- 判据②（lightDeg 归一化到 [0, 360)，越界按取模回绕计 wrapped）：`BookembossHost.kt:133-134`（`deg < 0 || deg >= 360` 判 wrapped → `((deg % 360f) + 360f) % 360f`）；计数归集 `137-139`；常量 `FULL_CIRCLE = 360f` 见 `35`。
- 判据③（highlightOffset = depth × cos(弧度) × 2，shadowOffset = -highlightOffset）：`BookembossHost.kt:156`（`raw = depthMm * cos(rad.toDouble()).toFloat() * 2f`）；`158`（highlight）；`159`（`shadow = -highlight`）。
- 判据④（两者均钳到 [-2.4, 2.4]，计 clamped）：`BookembossHost.kt:157-161`（`offsetClamped` 判定 → `coerceIn(OFFSET_MIN, OFFSET_MAX)`）；常量 `OFFSET_MIN = -2.4f` / `OFFSET_MAX = 2.4f` 见 `38/41`。
- 判据⑤（深度为 0（含负值）时视为无压印，计 flat）：`BookembossHost.kt:103-107`（`v <= 0f` → `depthMm = 0f` → `flatCount += 1`）；归集 `106`。
- 判据⑥（Ready / Degraded(有 clamped/wrapped/flat) / Empty(未设深度) / Failed）：`refreshStage` `179-187`；Empty 分支 `184`；降级置位 `112/122/137/160`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name inkleaf -o -name readinghourglass -o -name bookemboss \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookemboss
core/src/main/java/io/legado/app/core/host/inkleaf
core/src/main/java/io/legado/app/core/host/readinghourglass
core/src/test/java/io/legado/app/core/host/bookemboss
core/src/test/java/io/legado/app/core/host/inkleaf
core/src/test/java/io/legado/app/core/host/readinghourglass
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (InkleafHost|InkleafStats|ReadinghourglassHost|ReadinghourglassStats|BookembossHost|BookembossStats)\b|(data )?class (Leaf|InkleafState|HourglassSpec|HourglassState|EmbossSpec|EmbossState)\b|enum class (InkleafMark|InkleafStage|ReadinghourglassMark|ReadinghourglassStage|BookembossMark|BookembossStage)\b' core/src app/src | grep -vE '/(inkleaf|readinghourglass|bookemboss)/'
```
输出：空（grep 退出码 1）；无既有同名 Host / Stats / Spec / State / Mark / Stage。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(Leaf|InkleafState|InkleafEvent|InkleafMark|InkleafStage|InkleafHost|InkleafStats|HourglassSpec|HourglassState|ReadinghourglassEvent|ReadinghourglassMark|ReadinghourglassStage|ReadinghourglassHost|ReadinghourglassStats|EmbossSpec|EmbossState|BookembossEvent|BookembossMark|BookembossStage|BookembossHost|BookembossStats)\b' core/src app/src | grep -vE '/(inkleaf|readinghourglass|bookemboss)/'
```
输出：命中项两类，均非本包类型——① `core/index/TocPositionTracker.kt` 与其测试里的 `NodeState.Leaf` 枚举常量（另一枚举的条目名）；② `app/src/main/assets/` 下 tsv / 词典 / 城市数据里的英文单词 "Leaf"。本单 `Leaf` data class 在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'inkleaf|readinghourglass|bookemboss'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'inkleaf|readinghourglass|bookemboss'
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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkleaf
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readinghourglass
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/bookemboss
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkleaf
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readinghourglass
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/bookemboss
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件全部 IN-BAND：Model 有效行 19-28、Host 有效行 119-148、Test 有效行 118-147；物理行均远低于 600 行单文件上限。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`InkleafState` / `HourglassState` / `EmbossState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：页边插图排版接包 A（墨叶取舍与叶脉密度），阅读时长控件接包 B（上下沙量与末段提示），封面压纹渲染接包 C（高光 / 阴影偏置方向）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同名冲突（见 §3.2），接线时仍应按全限定名引用。
- 回收面：三包条目 / 沙量 / 压印参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 40 字下限、200 字密度除数、12 叶上限，包 B 的 0.15 末段阈值，包 C 的 [0.1,1.2] 深度、[0,360) 角度、[-2.4,2.4] 偏置，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 载入空列表或全为短段落落 Empty，不计 rejected、不留空白态；包 B 未设总时长落 Empty，`Drain` 计 rejected 不抛异常；包 C 未设深度落 Empty，先设光源角不崩、偏置保持 0。
2. 越界与非法入参：包 A 字数非负 Int，无浮点通道；包 B 总时长 / 分钟双向拒入与钳制；包 C 深度双向钳到 [0.1,1.2]，角度取模回绕，偏置钳到 [-2.4,2.4]。三包输入通道未设 NaN / Infinite 落 Failed 路径；包 C 对 NaN / Infinite 深度与角度显式拒入（计 rejected）。`Stage.Failed` 枚举保留供后续扩展，当前无内部触发路径。
3. 重复与一次性：包 A 同 paraIndex 保留先到者，重复 `DataReady` 整体替换既有墨叶序列；包 B 重复 `Drain` 累计漏沙，`SetTotal` 收缩时同步钳低 elapsed；包 C 重复 `SetDepth` / `SetLight` 覆盖当前参数。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件（当前无内部触发路径）；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 状态级叶脉密度取逐叶密度均值，规格②只给了单叶公式，均值聚合为本包判断项；若验收要求按最长叶 / 总量折算，应在接线单明确口径后调整。包 B 比例按分钟整数折算，不承担秒级精度；包 C 投影只算一维偏置，不承担二维法线贴图与材质粗糙度。
6. 浮点边界：包 B 两侧比例之和在 Float 精度内恒为 1（测试以 1e-6 容差断言）；包 C 角度 90° 时 cos 为 0，偏置归零，不产生残余偏置。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 clamped / wrapped / flat / nearlyOut 键位，包 B 无 skipped / deduped / trimmed / wrapped / flat 键位，包 C 无 skipped / deduped / trimmed / nearlyOut 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 当前内部触发路径有限，枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`InkleafHost` / `ReadinghourglassHost` / `BookembossHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为页边墨叶排版域、阅读沙漏控件域、封面压纹渲染域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的段落字数与序号由壳层文本解析层注入，Host 不自取章节；包 B 的总时长 / 已读分钟口径、包 C 的深度 / 光源角口径都是本包内收口，壳层不要再另立一套钳制或回绕算法。
- 同名提示：本批 `Leaf` 简单名与 `core/index` 的 `NodeState.Leaf` 枚举常量同形不同义（§3.3 已核），后续若新增同名类型，接线单按全限定名区分。

## 8. 回执

域: core/host/{inkleaf,readinghourglass,bookemboss}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W438 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0

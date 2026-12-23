# 写码-W446-批单-shelfrelic-inkpit-readingalcove-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfrelic`（书架遗珍：架上孤本珍本标识层）、`inkpit`（墨池坑：砚池凹坑储墨余量与溢出）、`readingalcove`（阅读壁龛：墙上读书壁龛余量与局促）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math.min（包 B 折算余量取上限）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）；新文件当前均为 untracked，暂存区为空。

### 1.1 件清单与物理行数

生产件：

1. `shelfrelic/ShelfrelicModel.kt`（69 行）：`RelicSpec(relicCount, totalCount)`、`RelicState(spec, rarity, locked)`、`ShelfrelicEvent`（SetRelic / SetTotal / Reset）、`ShelfrelicMark`、`ShelfrelicStage`。
2. `shelfrelic/ShelfrelicHost.kt`（216 行）：`dispatch(event): RelicState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfrelic/ShelfrelicStats.kt`（34 行）：事件总数、拒数、clamped / locked / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkpit/InkpitModel.kt`（69 行）：`PitSpec(depthMm, waterMl)`、`PitState(spec, reserve, overflow)`、`InkpitEvent`（SetDepth / SetWater / Reset）、`InkpitMark`、`InkpitStage`。
5. `inkpit/InkpitHost.kt`（236 行）：`dispatch(event): PitState`；可读字段同上。
6. `inkpit/InkpitStats.kt`（34 行）：事件总数、拒数、clamped / overflow / idempotent、成功数；快照 + Empty。
7. `readingalcove/ReadingalcoveModel.kt`（69 行）：`AlcoveSpec(nicheWidthDp, seatWidthDp)`、`AlcoveState(spec, slack, cramped)`、`ReadingalcoveEvent`（SetNiche / SetSeat / Reset）、`ReadingalcoveMark`、`ReadingalcoveStage`。
8. `readingalcove/ReadingalcoveHost.kt`（225 行）：`dispatch(event): AlcoveState`；可读字段同上。
9. `readingalcove/ReadingalcoveStats.kt`（34 行）：事件总数、拒数、clamped / cramped / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfrelic/ShelfrelicHostTest.kt`（146 行，13 条 `@Test`）。
11. `inkpit/InkpitHostTest.kt`（154 行，14 条 `@Test`）。
12. `readingalcove/ReadingalcoveHostTest.kt`（156 行，14 条 `@Test`）。

物理行合计 1442；测试合计 41 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfrelic（书架遗珍）

- 判据①（totalCount 钳到 [1, 9999]，越界计 clamped）：`ShelfrelicHost.kt:134-135`（越界判定 → `coerceIn(TOTAL_MIN, TOTAL_MAX)`）；常量 `TOTAL_MIN = 1` / `TOTAL_MAX = 9999` 见 `26/29`。
- 判据②（relicCount 钳到 [0, totalCount]，超出总数钳回，计 clamped）：`ShelfrelicHost.kt:99-100`（`n < RELIC_MIN || n > total` → `coerceIn(RELIC_MIN, total)`）；`onSetTotal` 内总数下调后的关系钳制 `138-141`；下限常量 `RELIC_MIN = 0` 见 `32`。
- 判据③（rarity = relicCount / totalCount，钳到 [0, 1]）：`computeRarity` `212-214`（`relic.toFloat() / total.toFloat()` → `coerceIn(0f, 1f)`）；total 钳后 ≥ 1，不除零。
- 判据④（rarity > 0.3 时 locked=true，计 locked）：快照置位 `201-202`；`onSetRelic` 分支 `113-116`、`onSetTotal` 分支 `154-157`；阈值 `LOCK_THRESHOLD = 0.3f` 见 `35`（严格大于才上锁）。
- 判据⑤（同 relic+total 幂等，计 idempotent）：`onSetRelic` `101-104`，`onSetTotal` `143-146`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/locked) / Empty(未设总数) / Failed）：`refreshStage` `183-190`；Empty 分支 `188`；Degraded 分支 `189`；降级置位 `109/114/149/155`。

### 2.2 包 B inkpit（墨池坑）

- 判据①（depthMm 钳到 [1, 12]，越界计 clamped）：`InkpitHost.kt:105-106`（越界判定 → `coerceIn(DEPTH_MIN, DEPTH_MAX)`）；常量 `DEPTH_MIN = 1f` / `DEPTH_MAX = 12f` 见 `27/30`。
- 判据②（waterMl 钳到 [0, 40]，越界计 clamped）：`InkpitHost.kt:147-148`（越界判定 → `coerceIn(WATER_MIN, WATER_MAX)`）；常量 `WATER_MIN = 0f` / `WATER_MAX = 40f` 见 `33/36`。
- 判据③（reserve = min(1, waterMl / (depthMm × 3))，钳到 [0, 1]）：`computeReserve` `225-231`（容量 `depth × DEPTH_PER_CAPACITY` `226`，raw `229`，`min(RESERVE_MAX, raw.coerceIn(0f, RESERVE_MAX))` `231`）；系数 `DEPTH_PER_CAPACITY = 3f`、上限 `RESERVE_MAX = 1f` 见 `39/42`。
- 判据④（waterMl > depthMm × 3 时 overflow=true，计 overflow）：`isOverflow` `235`；快照置位 `219`；`onSetDepth` 分支 `119-122`、`onSetWater` 分支 `160-163`。
- 判据⑤（同 depth+water 幂等，计 idempotent）：`onSetDepth` `108-110`，`onSetWater` `149-151`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/overflow) / Empty(未设坑深) / Failed）：`refreshStage` `189-195`；Empty 分支 `194`；Degraded 分支 `195`；降级置位 `113/120/154/161`。

### 2.3 包 C readingalcove（阅读壁龛）

- 判据①（nicheWidthDp 钳到 [200, 800]，越界计 clamped）：`ReadingalcoveHost.kt:101-102`（越界判定 → `coerceIn(NICHE_MIN, NICHE_MAX)`）；常量 `NICHE_MIN = 200f` / `NICHE_MAX = 800f` 见 `26/29`。
- 判据②（seatWidthDp 钳到 [160, 700]，越界计 clamped）：`ReadingalcoveHost.kt:143-144`（越界判定 → `coerceIn(SEAT_MIN, SEAT_MAX)`）；常量 `SEAT_MIN = 160f` / `SEAT_MAX = 700f` 见 `32/35`。
- 判据③（slack = (nicheWidthDp - seatWidthDp) / nicheWidthDp，钳到 [0, 1]，负数钳 0）：`computeSlack` `221-223`（差值比 `222`，`coerceIn(0f, 1f)` `223`）；niche 钳后 ≥ 200，不除零。
- 判据④（slack < 0.15 时 cramped=true，计 cramped）：快照置位 `215`；`onSetNiche` 分支 `115-118`、`onSetSeat` 分支 `156-159`；阈值 `CRAMP_SLACK = 0.15f` 见 `38`（严格小于才局促）。
- 判据⑤（同 niche+seat 幂等，计 idempotent）：`onSetNiche` `104-106`，`onSetSeat` `145-147`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/cramped) / Empty(未设龛宽) / Failed）：`refreshStage` `185-191`；Empty 分支 `190`；Degraded 分支 `191`；降级置位 `109/116/150/157`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfrelic -o -name inkpit -o -name readingalcove \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkpit
core/src/main/java/io/legado/app/core/host/readingalcove
core/src/main/java/io/legado/app/core/host/shelfrelic
core/src/test/java/io/legado/app/core/host/inkpit
core/src/test/java/io/legado/app/core/host/readingalcove
core/src/test/java/io/legado/app/core/host/shelfrelic
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfrelicHost|ShelfrelicStats|InkpitHost|InkpitStats|ReadingalcoveHost|ReadingalcoveStats)\b|(data )?class (RelicSpec|RelicState|PitSpec|PitState|AlcoveSpec|AlcoveState)\b|enum class (ShelfrelicMark|ShelfrelicStage|InkpitMark|InkpitStage|ReadingalcoveMark|ReadingalcoveStage)\b' core/src app/src
```
输出：18 条命中全部落在本单三包目录内（Host 3、Model 各 2 + Mark/Stage、Stats 3）；三包之外无同名 class / data class / enum class 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(RelicSpec|RelicState|ShelfrelicEvent|ShelfrelicMark|ShelfrelicStage|ShelfrelicHost|ShelfrelicStats|PitSpec|PitState|InkpitEvent|InkpitMark|InkpitStage|InkpitHost|InkpitStats|AlcoveSpec|AlcoveState|ReadingalcoveEvent|ReadingalcoveMark|ReadingalcoveStage|ReadingalcoveHost|ReadingalcoveStats)\b' core/src app/src | grep -vE '/(shelfrelic|inkpit|readingalcove)/'
```
输出：空（0 行，grep 退出码 1）；本单 21 个类型简单名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfrelic|inkpit|readingalcove'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green、origin/green-next）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfrelic|inkpit|readingalcove'
git ls-tree -r --name-only origin/green-next | grep -E 'shelfrelic|inkpit|readingalcove'
```
输出：两支均为空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 与 `origin/green-next` 均不存在。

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
过程备注：首轮前台驱动撞上仓库盘 I/O 瞬时拥塞、超时退出（rc=124）；改后台长超时复跑完成，进程退出码 0，末行 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发或带 `{ }` 的分支体；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象内仅放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfrelic
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkpit
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingalcove
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfrelic
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkpit
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingalcove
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
12 件全部 IN-BAND：Model 有效行 28、Host 有效行 156-170、Stats 有效行 21、Test 有效行 128-137；物理行均远低于 600 行单文件上限（最大 236 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`RelicState` / `PitState` / `AlcoveState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架排版接包 A（册数与总数折算珍稀度、是否上锁），研墨 / 书案渲染接包 B（储墨余量与溢出提示），壁龛排版接包 C（剩余余量与局促提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无新增同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [1,9999] 总数、[0,total] 册数、0.3 上锁阈值，包 B 的 [1,12] 坑深、[0,40] 水量、3ml/mm 容量系数、余量上限 1，包 C 的 [200,800] 龛宽、[160,700] 坐具宽、0.15 局促阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未收到总数落 Empty，`SetRelic` 被拒不崩；包 B 未设坑深落 Empty，先设水量被拒不崩；包 C 未设龛宽落 Empty，先设坐具宽被拒不崩。三包均不留空白态。
2. 越界与非法入参：包 A 总数双向钳到 [1,9999]、册数钳到 [0,total]；包 B 坑深双向钳到 [1,12]、水量双向钳到 [0,40]，NaN / Infinite 坑深 / 水量拒入进 Failed；包 C 龛宽双向钳到 [200,800]、坐具宽双向钳到 [160,700]，NaN / Infinite 龛宽 / 坐具宽拒入进 Failed。`Stage.Failed` 后所有业务事件被拒计 rejected。
3. 重复与一次性：包 A 同册数同总数、包 B 同坑深同水量、包 C 同龛宽同坐具宽重复提交记幂等、状态不变；越界值重复提交仍按 clamped 计（clamped 分支优先于 idempotent）。钳制 / 上锁 / 溢出 / 局促类计数只在成功路径记一次，不在每次 publish 重复累加。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 珍稀度只算册数比，不承担版本孤本 / 刻印品级；包 B 余量只算水量与坑深容量，不承担墨色浓淡与墨池形状；包 C 余量只算宽窄差比，不承担坐具进深与活动空间。
6. 浮点与临界边界：三包归一值均在 Float 精度内钳到上限，测试以 1e-4 容差断言；包 A 珍稀度恰为 0.3 不上锁，包 C 余量恰为 0.15 不局促（严格大于 / 小于才置位）。除零保护：包 B 容量、包 C 龛宽、包 A 总数在钳后均有正下限。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 overflow / cramped 键位，包 B 无 locked / cramped 键位，包 C 无 locked / overflow 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：包 B / C 的 `Stage.Failed` 由非有限浮点输入触发一次，之后进入拒入态；包 A 输入通道为 Int，域内无非有限值，Failed 枚举与拒入护栏保留供后续扩展，验收勿把「常规态不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfrelicHost` / `InkpitHost` / `ReadingalcoveHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架遗珍标识域、砚池储墨余量与溢出域、壁龛余量与局促域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的册数与总数、包 B 的坑深与水量、包 C 的龛宽与坐具宽均由壳层排版 / 交互层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套折算或上锁 / 溢出 / 局促算法。

## 8. 新发现问题

- 已处置：本单写码期间观测到仓库盘 I/O 瞬时拥塞，全仓递归遍历（lint 全仓符号表、orphan 语料）首轮前台驱动多次超时（rc=124）；改为后台长超时复跑后通过，超时件已如实标注，未谎报 PASS。
- 已入队：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明；建议后续接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫确认无死链路。
- 待裁：包 A 输入通道为 Int，当前无非有限值触发路径，`Stage.Failed` 仅保留枚举与拒入护栏；后续若接入非法域值（如越界标记位），再补 fail 分支与对应测试。

## 9. 回执

域: core/host/{shelfrelic,inkpit,readingalcove}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W446 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0

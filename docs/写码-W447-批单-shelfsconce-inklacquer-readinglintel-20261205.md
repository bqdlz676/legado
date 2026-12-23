# 写码-W447-批单-shelfsconce-inklacquer-readinglintel-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfsconce`（书架壁灯座照明覆盖）、`inklacquer`（墨漆面光与再磨判定）、`readinglintel`（阅读门楣净空与调整判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）；新文件当前均为 untracked，暂存区为空。

### 1.1 件清单与物理行数

生产件：

1. `shelfsconce/ShelfsconceModel.kt`（77 行）：`SconceSpec(lampCount, bookCount)`、`SconceState(spec, coverage, needMore)`、`ShelfsconceEvent`（SetLamp / SetBook / Reset）、`ShelfsconceMark`、`ShelfsconceStage`。
2. `shelfsconce/ShelfsconceHost.kt`（231 行）：`dispatch(event): SconceState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfsconce/ShelfsconceStats.kt`（40 行）：事件总数、拒数、非法数、clamped / needMore / fullCover / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inklacquer/InklacquerModel.kt`（74 行）：`LacquerSpec(coatCount, polishTurns)`、`LacquerState(spec, sheen, polishAgain)`、`InklacquerEvent`（SetCoat / SetPolish / Reset）、`InklacquerMark`、`InklacquerStage`。
5. `inklacquer/InklacquerHost.kt`（232 行）：`dispatch(event): LacquerState`；可读字段同上。
6. `inklacquer/InklacquerStats.kt`（38 行）：事件总数、拒数、非法数、clamped / polishAgain / idempotent、成功数；快照 + Empty。
7. `readinglintel/ReadinglintelModel.kt`（74 行）：`LintelSpec(lintelHeightDp, bookHeightDp)`、`LintelState(spec, clearance, adjust)`、`ReadinglintelEvent`（SetLintel / SetBook / Reset）、`ReadinglintelMark`、`ReadinglintelStage`。
8. `readinglintel/ReadinglintelHost.kt`（230 行）：`dispatch(event): LintelState`；可读字段同上。
9. `readinglintel/ReadinglintelStats.kt`（38 行）：事件总数、拒数、非法数、clamped / adjust / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfsconce/ShelfsconceHostTest.kt`（151 行，13 条 `@Test`）。
11. `inklacquer/InklacquerHostTest.kt`（148 行，13 条 `@Test`）。
12. `readinglintel/ReadinglintelHostTest.kt`（160 行，14 条 `@Test`）。

物理行合计 1493；测试合计 40 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfsconce（书架壁灯座）

- 判据①（lampCount 钳到 [0,12]，越界计 clamped）：`ShelfsconceHost.kt:105-106`（越界判定 → `coerceIn(LAMP_MIN, LAMP_MAX)`）；常量 `LAMP_MIN = 0` / `LAMP_MAX = 12` 见 `27/30`。
- 判据②（bookCount 钳到 [0,300]，越界计 clamped）：`ShelfsconceHost.kt:145-146`（`n < BOOK_MIN || n > BOOK_MAX` → 归限）；常量 `BOOK_MIN = 0` / `BOOK_MAX = 300` 见 `33/36`。
- 判据③（bookCount 为 0 时 coverage=1 记 fullCover；否则 coverage = min(1, 灯数×25/书数)，钳到 [0,1]）：`recompute` `176-182`（书 0 满覆盖 `177-180`，raw `181` `coerceIn(0f, COVER_MAX)`）；系数 `BOOK_PER_LAMP = 25f`、上限 `COVER_MAX = 1f` 见 `39/42`。
- 判据④（bookCount > 0 且 coverage < 0.5 时 needMore=true，计 needMore）：`needMore` `183`；归集 `onSetLamp` `123`、`onSetBook` `162`；阈值 `NEED_MORE_THRESHOLD = 0.5f` 见 `45`。
- 判据⑤（同 lamp+book 幂等，计 idempotent）：`onSetLamp` `109`，`onSetBook` `149`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/needMore) / Empty(未设灯数) / Failed）：`refreshStage` `199-206`；Empty 分支 `204`；Degraded 分支紧随其后；降级置位 `119-124/158-163`。

### 2.2 包 B inklacquer（墨漆面）

- 判据①（coatCount 钳到 [0,9]，越界计 clamped）：`InklacquerHost.kt:111-112`（越界判定 → `coerceIn(COAT_MIN, COAT_MAX)`）；常量 `COAT_MIN = 0` / `COAT_MAX = 9` 见 `27/30`。
- 判据②（polishTurns 钳到 [0,200]，越界计 clamped）：`InklacquerHost.kt:150-151`（越界判定 → `coerceIn(POLISH_MIN, POLISH_MAX)`）；常量 `POLISH_MIN = 0` / `POLISH_MAX = 200` 见 `33/36`。
- 判据③（sheen = min(1, 涂层×0.12 + 水磨/200×0.4)，钳到 [0,1]）：`recompute` `180-183`（涂层项 `181`，水磨项 `182`，`coerceIn(0f, SHEEN_MAX)` `183`）；系数 `COAT_FACTOR = 0.12f`、`POLISH_DIV = 200f`、`POLISH_WEIGHT = 0.4f`、上限 `SHEEN_MAX = 1f` 见 `39/42/45/48`。
- 判据④（coatCount > 0 且 sheen < 0.75 时 polishAgain=true，计 polishAgain）：`polishAgain` `184`；归集 `onSetCoat` `129`、`onSetPolish` `167`；阈值 `POLISH_AGAIN_THRESHOLD = 0.75f` 见 `51`。
- 判据⑤（同 coat+polish 幂等，计 idempotent）：`onSetCoat` `115`，`onSetPolish` `154`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/polishAgain) / Empty(未设涂层) / Failed）：`refreshStage` `200-207`；Empty 分支 `205`；Degraded 分支紧随其后；降级置位 `125-130/163-168`。

### 2.3 包 C readinglintel（阅读门楣）

- 判据①（lintelHeightDp 钳到 [120,400]，越界计 clamped）：`ReadinglintelHost.kt:106-107`（越界判定 → `coerceIn(LINTEL_MIN, LINTEL_MAX)`）；常量 `LINTEL_MIN = 120f` / `LINTEL_MAX = 400f` 见 `27/30`。
- 判据②（bookHeightDp 钳到 [60,320]，越界计 clamped）：`ReadinglintelHost.kt:149-150`（越界判定 → `coerceIn(BOOK_MIN, BOOK_MAX)`）；常量 `BOOK_MIN = 60f` / `BOOK_MAX = 320f` 见 `33/36`。
- 判据③（clearance = (楣高-书高)/楣高，钳到 [0,1]，负数钳 0）：`recompute` `179-181`（raw `180`，`coerceIn(0f, CLEAR_MAX)` `181`）；楣高钳后 ≥120，不除零；上限 `CLEAR_MAX = 1f` 见 `39`。
- 判据④（clearance < 0.2 时 adjust=true，计 adjust）：`adjust` `182`；归集 `onSetLintel` `124`、`onSetBook` `166`；阈值 `ADJUST_THRESHOLD = 0.2f` 见 `42`。
- 判据⑤（同 lintel+book 幂等，计 idempotent）：`onSetLintel` `110`，`onSetBook` `153`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/adjust) / Empty(未设楣高) / Failed）：`refreshStage` `198-205`；Empty 分支 `203`；Degraded 分支紧随其后；降级置位 `120-125/162-167`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfsconce -o -name inklacquer -o -name readinglintel \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inklacquer
core/src/main/java/io/legado/app/core/host/readinglintel
core/src/main/java/io/legado/app/core/host/shelfsconce
core/src/test/java/io/legado/app/core/host/inklacquer
core/src/test/java/io/legado/app/core/host/readinglintel
core/src/test/java/io/legado/app/core/host/shelfsconce
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfsconceHost|ShelfsconceStats|InklacquerHost|InklacquerStats|ReadinglintelHost|ReadinglintelStats)\b|(data )?class (SconceSpec|SconceState|LacquerSpec|LacquerState|LintelSpec|LintelState)\b|enum class (ShelfsconceMark|ShelfsconceStage|InklacquerMark|InklacquerStage|ReadinglintelMark|ReadinglintelStage)\b' core/src app/src | grep -vE '/(shelfsconce|inklacquer|readinglintel)/'
```
输出：空（grep 退出码 1）；本批 Host / Stats / Mark / Stage 及三个 Spec / State 类型在三包之外无同名声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SconceSpec|SconceState|ShelfsconceEvent|ShelfsconceMark|ShelfsconceStage|ShelfsconceHost|ShelfsconceStats|LacquerSpec|LacquerState|InklacquerEvent|InklacquerMark|InklacquerStage|InklacquerHost|InklacquerStats|LintelSpec|LintelState|ReadinglintelEvent|ReadinglintelMark|ReadinglintelStage|ReadinglintelHost|ReadinglintelStats)\b' core/src app/src | grep -vE '/(shelfsconce|inklacquer|readinglintel)/'
```
输出：空（grep 退出码 1）；本单 21 个类型简单名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfsconce|inklacquer|readinglintel'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfsconce|inklacquer|readinglintel'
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
过程备注：首跑整批与单件均因全仓 5277 个 kt 建档 + 仓库 git 子命令抖动超时（rc=124）；按预案改后台长超时复跑，复跑终行如上 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发或单语句分支；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象内仅放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfsconce
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inklacquer
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readinglintel
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfsconce
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inklacquer
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readinglintel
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
12 件全部 IN-BAND：Model 有效行 29-30、Host 有效行 159-163、Test 有效行 130-141；物理行均远低于 600 行单文件上限（最大 232 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SconceState` / `LacquerState` / `LintelState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架排版接包 A（灯数与册数折算照明覆盖、是否补灯），漆面 / 书案渲染接包 B（面光与再磨提示），读书位排版接包 C（净空与高低调整提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无新增同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [0,12] 灯数、[0,300] 册数、25 册/灯折算、0.5 补灯阈值，包 B 的 [0,9] 涂层、[0,200] 水磨、0.12 涂层系数、200 水磨分母、0.4 水磨权重、0.75 再磨阈值，包 C 的 [120,400] 楣高、[60,320] 书高、0.2 调整阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未收到灯数落 Empty，`SetBook` 被拒不崩；包 B 未设涂层落 Empty，先设水磨被拒不崩；包 C 未设楣高落 Empty，先设书高被拒不崩。三包均不留空白态。
2. 越界与非法入参：包 A 灯数双向钳到 [0,12]、册数双向钳到 [0,300]；包 B 涂层双向钳到 [0,9]、水磨双向钳到 [0,200]；包 C 楣高双向钳到 [120,400]、书高双向钳到 [60,320]。包 C 楣高 / 书高含 NaN / Infinite 拒入进 Failed，`Stage.Failed` 后所有业务事件被拒计 rejected。
3. 重复与一次性：包 A 同灯同册数、包 B 同涂同水磨、包 C 同楣同书重复提交记幂等、状态不变；越界值重复提交仍按 clamped 计（clamped 分支优先于 idempotent）。钳制 / 补灯 / 再磨 / 调整 / 满覆盖类计数只在成功路径记一次，不在每次 publish 重复累加。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 覆盖只算灯数与册数，不承担灯位角度与书架进深；包 B 面光只算涂层与水磨双线性加权，不承担漆面底色与干燥时长；包 C 净空只算楣高与书高，不承担书脊厚度与摆放倾角。
6. 浮点与临界边界：三包归一值均在 Float 精度内钳到上限，测试以 1e-4 容差断言；包 A 覆盖恰为 0.5 不补灯，包 B 涂层为 0 时即便面光偏低也不判再磨，包 C 净空恰为 0.2 不判调整（严格小于才置位）。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 polishAgain / adjust 键位，包 B 无 needMore / adjust 键位，包 C 无 needMore / polishAgain 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。包 A 另含 `fullCoverCount` 特判计数，兄弟包无同型键位。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：包 A / 包 B 入参为 Int，公开事件路径上没有 NaN / Infinite 触发点；`Stage.Failed` 枚举与 `fail()` 收口为契约对称保留，仅包 C 的 Float 入参可实际进入 Failed，验收勿把「A/B Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：40 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfsconceHost` / `InklacquerHost` / `ReadinglintelHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架壁灯座照明覆盖域、墨漆面光与再磨域、阅读门楣净空与调整域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的灯数与册数、包 B 的涂层与水磨、包 C 的楣高与书高均由壳层排版 / 交互层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套折算或补灯 / 再磨 / 调整算法。

## 8. 新发现问题

- 包 A / 包 B 入参为 Int，公开事件路径没有 NaN / Infinite 触发点，`Stage.Failed` 枚举与 `fail()` 收口为契约对称保留、暂不可达 —— 待裁：若后续壳层可能传入浮点或非法越界序列，再补对应失败分支；本单不为此臆造测试。
- 孤儿闸默认根不含 `core/host` 新子目录，本批 18 个新层符号静态扫不到生产引用，默认基线复扫为 0、补充复扫全部待接线 —— 已入队：接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫确认非死链路。
- `kotlin-syntax-lint.py` 首跑整批与单件均超时（rc=124），瓶颈为全仓 5277 个 kt 建档叠加 git 子命令抖动；后台长超时复跑后 PASS —— 已处置：本批以复跑末行为准；建议主控后续给 lint 增加增量缓存，避免每轮重复全仓建档。
- 包 A `fullCoverCount` 与 `Mark.FULL_COVER` 为判据③内特判增设，兄弟三包无同型键位，Stats KDoc 已写明口径 —— 已修：接线读表时按子集理解，缺省键位恒零不是漏实现。

## 9. 回执

域: core/host/{shelfsconce,inklacquer,readinglintel}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W447 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0

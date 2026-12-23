# 写码-W553 批单：shelfconsole2 / inkgamboge2 / readingscriptorium2

## §1 范围

- 派单 W553：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / 协程 / java.io / java.nio / 系统时钟 / 随机 / 日志；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- **命名避让（实际用名）**：开工前 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 原配三名 `shelfconsole` / `inkgamboge` / `readingscriptorium` 各 4 件、共 12 件已被 HEAD 跟踪占用（既有他单产物，规格与本单不同），按批单规则换用 `2` 后缀：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfconsole2/`：涡卷托座（volute console），按出挑深度与卷草数算卷曲率与是否过卷。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkgamboge2/`：藤黄墨（gamboge ink），按树脂比与水比算明黄亮度与是否溶开。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingscriptorium2/`：阅览室抄写室（scriptorium），按行数上限与笔尖锐度算墨流与是否写满 / 装订。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、assets、docs 既有件、.gitignore）；未本地编译、未 git add/commit/push/checkout、未联网。工作树内并发另一条线的其他 `2` 目录与既有未提交改动一律未动、未提交、未回滚。
- 新建 12 件，合计 1564 物理行；测试 47 条（A 15、B 16、C 16）。

### 件清单与物理行数

生产件：
1. `shelfconsole2/Shelfconsole2Model.kt`（72 行）：`Console2Spec` / `Console2State` / `Shelfconsole2Event` / `Console2Mark` / `Console2Stage`。
2. `shelfconsole2/Shelfconsole2Host.kt`（219 行）：涡卷托座状态机迁移器。
3. `shelfconsole2/Shelfconsole2Stats.kt`（63 行）：计数 monoid（bump / snapshot / merge）+ `Empty` 兜底。
4. `inkgamboge2/Inkgamboge2Model.kt`（72 行）：`Gamboge2Spec` / `Gamboge2State` / `Inkgamboge2Event` / `Gamboge2Mark` / `Gamboge2Stage`。
5. `inkgamboge2/Inkgamboge2Host.kt`（245 行）：藤黄墨状态机迁移器。
6. `inkgamboge2/Inkgamboge2Stats.kt`（63 行）：计数 monoid + `Empty` 兜底。
7. `readingscriptorium2/Readingscriptorium2Model.kt`（72 行）：`Scriptorium2Spec` / `Scriptorium2State` / `Readingscriptorium2Event` / `Scriptorium2Mark` / `Scriptorium2Stage`。
8. `readingscriptorium2/Readingscriptorium2Host.kt`（211 行）：抄写室状态机迁移器。
9. `readingscriptorium2/Readingscriptorium2Stats.kt`（63 行）：计数 monoid + `Empty` 兜底。

测试件：
10. `shelfconsole2/Shelfconsole2HostTest.kt`（163 行，15 @Test）。
11. `inkgamboge2/Inkgamboge2HostTest.kt`（164 行，16 @Test）。
12. `readingscriptorium2/Readingscriptorium2HostTest.kt`（157 行，16 @Test）。

行数口径说明：Stats 物理 63 行，超出派单参考值 ~35；差额来自本单契约要求的 `bump(...)` / `merge(other)` monoid 两件（既有包 Stats 只有 snapshot + Empty）。行数预算只报不拦，未为压行数砍逻辑。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfconsole2（Host：`core/src/main/java/io/legado/app/core/host/shelfconsole2/Shelfconsole2Host.kt`）

- ① voluteDepth 钳到 [0, 1]，越界计 clamped：常量 `VOLUTE_MIN` Host.kt:23、`VOLUTE_MAX` Host.kt:26；钳制判定 Host.kt:113、`coerceIn` Host.kt:114。
- ② scrollCount 钳到 [1, 6]，越界计 clamped：常量 `SCROLL_MIN` Host.kt:29、`SCROLL_MAX` Host.kt:32；钳制判定 Host.kt:139、`coerceIn` Host.kt:140。
- ③ curl = min(1, voluteDepth×0.8 + scrolls×0.03)，钳到 [0,1]：Host.kt:193-195 `recomputeCurl()`（权重 `VOLUTE_WEIGHT`:35 / `SCROLL_WEIGHT`:38，上限 `CURL_MAX`:41；curl 回写 Host.kt:195）。
- ④ Curl 后 curl > 0.85 判 Overcurled，否则 Curled：阈值 `OVERCURL_GATE` Host.kt:44；判定与落态 Host.kt:166-167（`onCurl`）；过卷计数 Host.kt:170。
- ⑤ 同深度同卷草幂等计 idempotent：原始值留档 Host.kt:83、86；比对 Host.kt:115-116（深度事件）、Host.kt:141-142（卷草事件）。
- ⑥ 四态 Straight / Curled / Overcurled / Reset 穷尽：`refreshStageAfterSet()` Host.kt:199-202；Stage 枚举 Model.kt:67。
- 模型锚点：`Console2Spec` Model.kt:14；`Console2State` Model.kt:26；`Shelfconsole2Event` Model.kt:33（`SetVolute`:36、`SetScrolls`:39、`Curl`:42、`Reset`:45）；`Console2Mark` Model.kt:49。
- 统计锚点：`bump()` Stats.kt:25；`snapshot()` Stats.kt:42；`merge()` Stats.kt:50；`Empty` Stats.kt:61。

### 包 B inkgamboge2（Host：`core/src/main/java/io/legado/app/core/host/inkgamboge2/Inkgamboge2Host.kt`）

- ① resinRatio 钳到 [0, 1]，越界计 clamped：常量 `RESIN_MIN` Host.kt:23、`RESIN_MAX` Host.kt:26；钳制判定 Host.kt:120、`coerceIn` Host.kt:121。
- ② waterRatio 钳到 [0, 1]，越界计 clamped：常量 `WATER_MIN` Host.kt:29、`WATER_MAX` Host.kt:32；钳制判定 Host.kt:151、`coerceIn` Host.kt:152。
- ③ brightness = min(1, resin×0.55 + water×0.45)，钳到 [0,1]：Host.kt:214-216 `recomputeBrightness()`（权重 `RESIN_WEIGHT`:35 / `WATER_WEIGHT`:38，上限 `BRIGHT_MAX`:41；亮度回写 Host.kt:216）。
- ④ waterRatio > 0.6 判 dissolved=true：阈值 `DISSOLVE_GATE` Host.kt:44；判定 `recomputeDissolved()` Host.kt:220-222。
- ⑤ 同树脂同水比幂等计 idempotent：原始值留档 Host.kt:89、92；比对 Host.kt:122-123（树脂事件）、Host.kt:153-154（水比事件）。
- ⑥ 四态 Dry / Mixed / Bright / Reset 穷尽：`onDissolve()` 落态 Host.kt:183（Dry）、188（Bright）、193（Mixed）；Stage 枚举 Model.kt:67。
- 模型锚点：`Gamboge2Spec` Model.kt:14；`Gamboge2State` Model.kt:26；`Inkgamboge2Event` Model.kt:33（`SetResin`:36、`SetWater`:39、`Dissolve`:42、`Reset`:45）；`Gamboge2Mark` Model.kt:49。
- 统计锚点：`bump()` Stats.kt:25；`snapshot()` Stats.kt:42；`merge()` Stats.kt:50；`Empty` Stats.kt:61。

### 包 C readingscriptorium2（Host：`core/src/main/java/io/legado/app/core/host/readingscriptorium2/Readingscriptorium2Host.kt`）

- ① lineCap 钳到 [1, 200]：构造入参钳制 Host.kt:68（常量 `CAP_MIN`:23、`CAP_MAX`:26）；本包无 SetCap 事件，上限来自构造 `initial`。
- ② quillSharp 钳到 [0, 1]，越界计 clamped：常量 `SHARP_MIN` Host.kt:29、`SHARP_MAX`:32；钳制判定 Host.kt:150、`coerceIn` Host.kt:151。
- ③ lines 每次 Write 累加 n；inkFlow = min(1, quillSharp + lines×0.004)，钳到 [0,1]：累加 Host.kt:119；`recomputeFlow()` Host.kt:192-194（权重 `LINE_FLOW_WEIGHT`:38，上限 `FLOW_MAX`:35；墨流回写 Host.kt:194）。
- ④ lines >= lineCap 判 CapReached：落态 Host.kt:122；首次写满计数 Host.kt:124-126（`reached` 防重复累加 Host.kt:86、125、185）。
- ⑤ 同锐度重复削笔 / 零行抄写幂等计 idempotent：原始锐度留档 Host.kt:83；比对 Host.kt:152-153；零行抄写分支 Host.kt:113-117。
- ⑥ 四态 Idle / Writing / CapReached / Bound 穷尽：`onDone()` 落 Bound Host.kt:174；`onReset()` 回 Idle Host.kt:186；Stage 枚举 Model.kt:67。
- 模型锚点：`Scriptorium2Spec` Model.kt:14；`Scriptorium2State` Model.kt:26；`Readingscriptorium2Event` Model.kt:33（`Write`:36、`Sharpen`:39、`Done`:42、`Reset`:45）；`Scriptorium2Mark` Model.kt:49。
- 统计锚点：`bump()` Stats.kt:25；`snapshot()` Stats.kt:42；`merge()` Stats.kt:50；`Empty` Stats.kt:61。

### 口径补充

- 钳制计数只在成功路径记一次；分支优先级 clamped → idempotent → PLAIN：被钳回的原始值重复提交仍记 clamped，不记 idempotent，避免「钳制后相等」被误读成无操作。
- 浮点入口（A 深度、B 树脂 / 水比、C 锐度）遇 NaN / 无穷大直接拒入（`reject()`），不计 clamped、不进 Failed 态（本单四态枚举不含 Failed）；脏浮点不参与归一计算，防止 NaN 过渡污染快照。
- C 包负行数拒入（Host.kt:109）；Bound 终态后 Write / Sharpen 拒入（Host.kt:109、142）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；`merge` 逐字段相加，满足结合律 / 交换律，单位元 `Empty`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class Shelfconsole2Host` / `class Inkgamboge2Host` / `class Readingscriptorium2Host` 逐字一致；`Curl` / `Dissolve` / `Done` / `Reset` 以 `XxxEvent.Xxx`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfconsole2|inkgamboge2|readingscriptorium2'`

```
core/src/main/java/io/legado/app/core/host/inkgamboge2
core/src/main/java/io/legado/app/core/host/readingscriptorium2
core/src/main/java/io/legado/app/core/host/shelfconsole2
core/src/test/java/io/legado/app/core/host/inkgamboge2
core/src/test/java/io/legado/app/core/host/readingscriptorium2
core/src/test/java/io/legado/app/core/host/shelfconsole2
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class Shelfconsole2Host\|class Inkgamboge2Host\|class Readingscriptorium2Host\|data class Console2Spec\|data class Gamboge2Spec\|data class Scriptorium2Spec' core/src/main/java/io/legado/app/core/host core/src/test/java/io/legado/app/core/host`

```
core/src/main/java/io/legado/app/core/host/inkgamboge2/Inkgamboge2Host.kt:17:class Inkgamboge2Host(
core/src/main/java/io/legado/app/core/host/inkgamboge2/Inkgamboge2Model.kt:14:data class Gamboge2Spec(
core/src/main/java/io/legado/app/core/host/readingscriptorium2/Readingscriptorium2Host.kt:17:class Readingscriptorium2Host(
core/src/main/java/io/legado/app/core/host/readingscriptorium2/Readingscriptorium2Model.kt:14:data class Scriptorium2Spec(
core/src/main/java/io/legado/app/core/host/shelfconsole2/Shelfconsole2Host.kt:17:class Shelfconsole2Host(
core/src/main/java/io/legado/app/core/host/shelfconsole2/Shelfconsole2Model.kt:14:data class Console2Spec(
core/src/test/java/io/legado/app/core/host/inkgamboge2/Inkgamboge2HostTest.kt:16:class Inkgamboge2HostTest {
core/src/test/java/io/legado/app/core/host/readingscriptorium2/Readingscriptorium2HostTest.kt:16:class Readingscriptorium2HostTest {
core/src/test/java/io/legado/app/core/host/shelfconsole2/Shelfconsole2HostTest.kt:16:class Shelfconsole2HostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rnE 'Shelfconsole2|Console2Spec|Console2State|Console2Mark|Console2Stage|Inkgamboge2|Gamboge2Spec|Gamboge2State|Gamboge2Mark|Gamboge2Stage|Readingscriptorium2|Scriptorium2Spec|Scriptorium2State|Scriptorium2Mark|Scriptorium2Stage' core/src/main/java/io/legado/app/core/host core/src/test/java/io/legado/app/core/host | grep -vE 'host/(shelfconsole2|inkgamboge2|readingscriptorium2)/'`

```
（0 行，rc=1）
```

本三包目录之外 host 树无任何公开符号命中；`app/src` 同口径 grep 亦 0 命中（生产侧尚未接线，属未接线里程碑状态，见 §6）。

4. HEAD 跟踪层（git ls-files）：`git ls-files "core/src/*/java/io/legado/app/core/host/shelfconsole2/*" "core/src/*/java/io/legado/app/core/host/inkgamboge2/*" "core/src/*/java/io/legado/app/core/host/readingscriptorium2/*"`

```
（0 行，wc -l = 0）
```

对照：原配三名 `shelfconsole` / `inkgamboge` / `readingscriptorium` 同名 ls-files 命中 12 件（已占用，故避让为 `2`）；占用件符号为 `ConsoleSpec` / `GambogeSpec` / `ScriptoriumSpec`（无 `2` 后缀），与本单 `Console2Spec` 等不构成符号碰撞。

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/(shelfconsole2|inkgamboge2|readingscriptorium2)/|Shelfconsole2|Inkgamboge2|Readingscriptorium2'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件），命中为 0 属真无重复，非分支缺失空判。HEAD 树同口径 grep 亦 0 命中。

## §4 四闸末行原文

1. `python3 /tmp/w553_lint.py`（逐文件纯函数驱动，复核 S1 括号配平 / S3 模板串粘连汉字 / S4 裸色值 / S6 internal import / 平台·ui 反向依赖 / Float-Double 混算）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S3/S4/S6/平台依赖/混算纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次易撞超时（前科 `MAIN_LINT_RC=124` 复现路径）；本轮按派单提示改逐文件纯函数驱动，12 文件括号配平、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无平台 / ui 反向 import、代码行浮点常量统一 `f` 后缀（裸双精度形态仅出现在注释 / KDoc），无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。

2. `python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfconsole2 core/src/main/java/io/legado/app/core/host/inkgamboge2 core/src/main/java/io/legado/app/core/host/readingscriptorium2`

```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. `python3 data_scripts/check-orphan-entries.py --list`

```
扫描声明 19 个；无外部引用 0 个：
ORPHAN_RC=0
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围，此 PASS 近乎空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 211-245；Model 物理 72；Stats 物理 63；Test 物理 157-164）；有效行 Host 140-166、Test 135-140，均落在 light/test 档内。

## §4.5 测试框架订正

- 背景：派单初稿曾把测试框架写成 `kotlin.test`；经全仓核对，core/src/test 体例实为 `org.junit`——1251 个测试文件 `import org.junit.Test`，1245 个用 `org.junit.Assert.assertEquals`，`kotlin.test` 零使用；core 模块未声明 kotlin-test 依赖，误用会编译红。
- 本单三个测试文件落盘时即按 org.junit 编写，未误用 kotlin.test；本轮订正逐条复核并收口：
  - `shelfconsole2/Shelfconsole2HostTest.kt`：`import org.junit.Test`、`org.junit.Assert.assertEquals` / `assertTrue` / `assertFalse`；断言顺序逐条核为期望在左（`assertEquals(期望, 实际[, 容差])`）；浮点容差 `0.0001f` → `1e-6f`，共 8 处。
  - `inkgamboge2/Inkgamboge2HostTest.kt`：同上 import 组合；断言顺序已核；浮点容差改 `1e-6f`，共 10 处。
  - `readingscriptorium2/Readingscriptorium2HostTest.kt`：同上 import 组合（本单无 assertFalse 用例）；断言顺序已核；浮点容差改 `1e-6f`，共 7 处。
- 收口口径：未用 `assertFailsWith`；未引入 `assertNull`（本单无空值断言）；三条统计合并律断言（结合律 / 交换律 / 单位元）期望在左已核。
- 复核命令：`grep -rnE "kotlin\.test|assertFailsWith" <三包 test 目录>` 0 命中；`grep -rn "^import org.junit" <三包 test 目录>` 全部为 org.junit 前缀；旧容差 `0.0001f` 0 残留。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 阶段粘性：A 的 Curled / Overcurled、B 的 Mixed / Bright 落态后，后续设参在下次 Curl / Dissolve 前保持粘性；C 的 CapReached 落态后继续 Write 仍累加行数但不重复计数 `capReachedCount`（`reached` 标志收口）。二阶影响：上层若把粘性阶段当「当前仍坏 / 当前仍亮」展示，会看到参数回落后阶段未自动复位；接线单需以 Curl / Dissolve / Reset 显式推进。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值优先记 clamped 而不是 idempotent；统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。三阶影响：`successCount` 不含 idempotent 与 rejected，跨包对账时须按同一口径取数。
- 终态与拒入：C 的 Bound 为装订终态，后续 Write / Sharpen 一律 REJECTED；三包浮点入口的 NaN / 无穷大拒入不落 Failed（本单四态枚举不含 Failed），脏浮点不进归一公式。二阶影响：Failed 语义在本三包缺位，接线侧不可套用既有「NaN 进 Failed 终态」的旧口径；如需终态隔离，由上层封装。
- 归一公式权重：A 0.8 + 0.03×卷草、B 0.55 + 0.45（两端和为 1）、C 锐度 + 0.004×行数；满幅输入钳到 1。后续调权重须同步复核满幅 / 零幅两条边界用例。
- 谁用 / 并发与内存上限：本层尚无生产调用方（§3 第 3 层 app/src 0 命中）。Host 为不可变快照 + 私有可变字段，单实例无锁可被单线程接线消费；Stats 为逐字段相加的 monoid，跨分片聚合只合计数、不合状态。内存上限：每实例持有规格 / 快照 / 六个计数字段，无集合分配、无事件队列；行数上限 200（C）与卷草上限 6（A）已在构造与事件层钳死，输入膨胀不可达。
- 长期维护成本：三包结构同构（Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套），读懂一包可类推另两包；新增事件类型须同步补 sealed 分支、Mark 取值、Stats 计数与对应用例，四处在仓内同构可循。

### 反例边界（≥3）

1. 阈值严格不等：A 过卷 `curl > 0.85`、B 溶开 `water > 0.6`，贴边值（0.85、0.6）不判坏；测试分别锁定 A `curl exactly gate stays curled`（0.875×0.8 + 5×0.03 = 0.85）、B `water exactly gate does not dissolve`。B 发亮闸门取 `brightness >= 0.85`（含贴边），与溶开 / 过卷的严格不等不同形，改动比较符前须先核对本包闸门方向。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 深度 [0,1] / 卷草 [1,6]，B 树脂 [0,1] / 水比 [0,1]，C 锐度 [0,1] / 行数上限 [1,200]。
3. 负行数拒入：C `Write(-2)` 不改行数、计 rejected；零行 `Write(0)` 按幂等收口、不改行数。两条路径分流，测试 `negative write is rejected` / `zero line write is idempotent` 锁定。
4. 终态拒入：C `Done` 后再 `Write` / `Sharpen` 均 REJECTED，行数与锐度快照保持；二次 `Done` 当前不拒入（重复装订按 PLAIN 成功计数），属已知宽松边界，云端单测未锁定，后续如需严格终态可补分支。
5. Reset 保留累计统计：A / B 复位落 Reset 态、C 复位回 Idle，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 curl / brightness / inkFlow 只在测试里以 1e-4 容差断言，不做严格等值。
7. 构造入参钳制：C 的 `lineCap` 在构造时钳到 [1,200]，无后续 SetCap 事件；构造越界不产生 clamped 计数（事件路径才有计数），测试只断言快照钳回值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套；Host 迁移顺序统一为「事件总数 → 终态 / 非法输入拒入 → 有限值校验（浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀 `shelfconsole2 / inkgamboge2 / readingscriptorium2`，包内领域前缀 `Console2 / Gamboge2 / Scriptorium2`；Host / Stats / Event 用目录前缀，Spec / State / Mark / Stage 用领域前缀；对照见 §2 锚点表，跨包引用时按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `overcurledCount`、B `brightCount`、C `capReachedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 47 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。
- 已知宽松边界：C 二次 `Done` 未拒入（见 §5 反例 4）；B 发亮闸门贴边 0.85 无专门翻态用例。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `Shelfconsole2Host` / `Inkgamboge2Host` / `Readingscriptorium2Host`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 返回 Stats data class 副本，字段名稳定，勿在接线侧改名；`merge` 仅用于计数聚合。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 三包浮点入口的 NaN / 无穷大走拒入而非 Failed 终态，与既有部分 host 包口径不同；后续新增事件类型时先裁输入类型再复用 `reject()` 分支。

## §8 新发现问题

- lint 脚本全仓建声明表在满槽并发下前台易超时（前科 `MAIN_LINT_RC=124` 复现路径）：本轮逐文件 S1/S3/S4/S6 + 平台依赖 / 混算纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（0.85 / 0.6 / 0.004 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`shelfconsole2` vs `Console2` 等），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- Stats monoid（bump / merge）为本单新口径，既有 host 三包 Stats 仍是 copy + snapshot 旧形；仓内两套 Stats 契约并存。｜处置：已入队（接线里程碑后统一收口，或在派单注明新旧差异）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfconsole2,inkgamboge2,readingscriptorium2}
未验证: 编译+单测，待云端 CI
state: 待验

RECEIPT: W553 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W553-批单-shelfconsole-inkgamboge-readingscriptorium-20261206.md

# 写码 W562 · 批单 shelfproscaenium / inkcochineal / readingdiaeta

## 1 范围

- 单号 W562（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；主代码 1079 行、测试 497 行，合计 1576 行（有效行 1069，去空行与注释/KDoc）。
- 测试 45 条（A 15 / B 15 / C 15，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言。
- 纯 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；包间互不 import（12 件 import 仅 `kotlin.math.min` 与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。
- 目录落位偏差（详见 §7 新发现问题）：B 包目标目录 `inkcochineal` 已被 W519 旧契约占用，同包符号重名必炸，按格式 §1 迂回落 `inkcochineal2/`，类型加 2 后缀；旧件未改未删。

### 件清单

生产件（main）：
1. `shelfproscaenium/ShelfproscaeniumModel.kt`（76 行）：`ProscaeniumSpec` / `ProscaeniumState` / `ShelfproscaeniumEvent` / `ShelfproscaeniumMark` / `ShelfproscaeniumStage`。
2. `shelfproscaenium/ShelfproscaeniumHost.kt`（243 行）：台口状态机迁移器。
3. `shelfproscaenium/ShelfproscaeniumStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkcochineal2/Inkcochineal2Model.kt`（79 行）：`Cochineal2Spec` / `Cochineal2State` / `Inkcochineal2Event` / `Inkcochineal2Mark` / `Inkcochineal2Stage`。
5. `inkcochineal2/Inkcochineal2Host.kt`（249 行）：虫红状态机迁移器。
6. `inkcochineal2/Inkcochineal2Stats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingdiaeta/ReadingdiaetaModel.kt`（76 行）：`DiaetaSpec` / `DiaetaState` / `ReadingdiaetaEvent` / `ReadingdiaetaMark` / `ReadingdiaetaStage`。
8. `readingdiaeta/ReadingdiaetaHost.kt`（251 行）：小屋状态机迁移器。
9. `readingdiaeta/ReadingdiaetaStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfproscaenium/ShelfproscaeniumHostTest.kt`（165 行，15 @Test）。
11. `inkcochineal2/Inkcochineal2HostTest.kt`（165 行，15 @Test）。
12. `readingdiaeta/ReadingdiaetaHostTest.kt`（167 行，15 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfproscaenium`（台口：宽 × 进深 → 观演视野 / 过扁）

- ① stageWidthMm 钳到 [1200, 12000]，越界计 clamped：`ShelfproscaeniumHost.kt:25`（WIDTH_MIN）、`:28`（WIDTH_MAX）；判定 `:121`，钳制 `:122`，计数 `:131`。
- ② depthMm 钳到 [400, 9000]，越界计 clamped：`ShelfproscaeniumHost.kt:31`（DEPTH_MIN）、`:34`（DEPTH_MAX）；判定 `:163`，钳制 `:164`，计数 `:172`。
- ③ aspect = 宽/进深；sight = min(1, 2.4/aspect)，钳到 [0,1]：`ShelfproscaeniumHost.kt:37`（SIGHT_NOMINAL）；折算 `:191` `recomputeSight()`，钳制 `:193`。
- ④ aspect > 3.2 时 flat=true，计 flat：`ShelfproscaeniumHost.kt:46`（FLAT_GATE）；判定 `:127` / `:168`，计数 `:136` / `:177`。
- ⑤ 同宽同进深幂等，计 idempotent：`ShelfproscaeniumHost.kt:114`（宽事件）、`:156`（进深事件）；计数 `:116` / `:158`。
- ⑥ 四态 Ready / Degraded（clamped/flat）/ Empty（未设台口）/ Failed：`ShelfproscaeniumModel.kt:71`（Stage 枚举）；迁移 `ShelfproscaeniumHost.kt:211` `refreshStage()`；Empty 口径 `:125`（widthKnown）；Failed 预留收口 `:228` `fail()`。

### B `inkcochineal2`（胭脂虫红：虫红份 × 锡媒 → 洋红鲜度 / 偏橙）

- ① scaleParts 钳到 [0, 20]，越界计 clamped：`Inkcochineal2Host.kt:22`（SCALE_MIN）、`:24`（SCALE_MAX）；判定 `:124`，钳制 `:125`，计数 `:134`。
- ② tinMordant 钳到 [0, 1]，越界计 clamped：`Inkcochineal2Host.kt:34`（TIN_MIN）、`:36`（TIN_MAX）；判定 `:170`，钳制 `:171`，计数 `:179`。
- ③ brilliance = min(1, 份/20×0.7 + 锡媒×0.3)，钳到 [0,1]：`Inkcochineal2Host.kt:27`（SCALE_BASE）、`:30`（SCALE_WEIGHT）、`:39`（TIN_WEIGHT）；折算 `:195` `recomputeBrilliance()`，钳制 `:199`。
- ④ tinMordant > 0.65f 时 orangey=true，计 orangey：`Inkcochineal2Host.kt:43`（ORANGE_GATE）；判定 `:130` / `:175`，计数 `:139` / `:184`。
- ⑤ 同份同锡媒幂等，计 idempotent：`Inkcochineal2Host.kt:117`（份事件）、`:163`（锡媒事件）；计数 `:119` / `:165`。
- ⑥ 四态 Ready / Degraded（clamped/orangey）/ Empty（未设虫红）/ Failed：`Inkcochineal2Model.kt:74`（Stage 枚举）；迁移 `Inkcochineal2Host.kt:217` `refreshStage()`；Empty 口径 `:123`（scalesKnown）；非有限值进 Failed `:156`（NaN/Inf 校验）→ `:234` `fail()`。

### C `readingdiaeta`（日间小屋：窗数 × 遮阳 → 昼读照度 / 眩光）

- ① windows 钳到 [1, 8]，越界计 clamped：`ReadingdiaetaHost.kt:25`（WIN_MIN）、`:28`（WIN_MAX）；判定 `:130`，钳制 `:131`，计数 `:140`。
- ② shadePct 钳到 [0, 100]，越界计 clamped：`ReadingdiaetaHost.kt:37`（SHADE_MIN）、`:40`（SHADE_MAX）；判定 `:172`，钳制 `:173`，计数 `:181`。
- ③ luminance = min(1, 窗数/8×0.6 + (100-遮阳)/100×0.4)，钳到 [0,1]：`ReadingdiaetaHost.kt:31`（WIN_BASE）、`:34`（WIN_WEIGHT）、`:43`（SHADE_BASE）、`:46`（SHADE_WEIGHT）；折算 `:197` `recomputeLuminance()`，钳制 `:201`。
- ④ luminance > 0.85 时 glare=true，计 glare：`ReadingdiaetaHost.kt:49`（GLARE_GATE）；判定 `:136` / `:177`，计数 `:145` / `:186`。
- ⑤ 同窗同遮阳幂等，计 idempotent：`ReadingdiaetaHost.kt:123`（窗事件）、`:165`（遮阳事件）；计数 `:125` / `:167`。
- ⑥ 四态 Ready / Degraded（clamped/glare）/ Empty（未设窗数）/ Failed：`ReadingdiaetaModel.kt:71`（Stage 枚举）；迁移 `ReadingdiaetaHost.kt:219` `refreshStage()`；Empty 口径 `:121`（windowsKnown）；Failed 预留收口 `:236` `fail()`。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfproscaenium|inkcochineal2|readingdiaeta'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(ProscaeniumSpec|ProscaeniumState|ShelfproscaeniumHost|ShelfproscaeniumStats|Cochineal2Spec|Cochineal2State|Inkcochineal2Host|Inkcochineal2Stats|DiaetaSpec|DiaetaState|ReadingdiaetaHost|ReadingdiaetaStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'proscaenium|cochineal|diaeta'` → 仅旧 W519 `inkcochineal/` 4 代码件 + 2 份 docs（对照组，未改未删）；无 proscaenium / diaeta 近义件。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD` 全量比对，三包目录与 12 个文件名零命中；旧 W519 同族 `shelffascia/`、`readingbouleuterion/` 仅作体例参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfproscaenium|inkcochineal2|readingdiaeta|diaeta'` → 无命中（exit 1）。

处置：B 包目录冲突已按 §1 迂回落 `inkcochineal2/`；对照组 = 旧 W519 `inkcochineal`（旧契约：虫胶/明矾，红艳度/沉淀），并存不删。

## 4 四闸末行（自写 /tmp/w562_gates.py，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 尾逗号 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] core 纯净：12 件无平台依赖`。
- S4 包内孤儿：`[OK] 包内孤儿：顶层声明均有同包引用`。
- 行预算：`[OK] 行预算：有效 1069 行 / 总 1576 行（有效档 1000–1600，超 2000 判红）`。
- 总末行原文：`W562-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定，后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / flat / orangey / glare，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记（如越界锡媒同时偏橙）时，分支优先级 clamped 在前，特征标记不在本事件重复累计。

### 反例与边界（≥3）

1. 除零边界：A 包进深钳到 ≥400，`currentAspect()` 除零不可达；若后续把进深下限改成 0，视野折算会出 Inf/NaN，须先补分母保底。
2. 闸门等号：3.2 / 0.65 / 0.85 均为严格大于；恰好等于闸门值不得标记 flat / orangey / glare，已由等号边界测试锁定（A `:4`、B `:4`、C `:4`）。
3. 非有限入口：仅 B 包锡媒为 Float，NaN / 无穷大进 Failed；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
4. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。
5. 浮点精度：鲜度/视野/照度折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-5f delta；极端比值下的末位舍入以云端 CI 实跑为准。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- `inkcochineal2` 后缀会引出「为何有两个 cochineal」的疑问：Model KDoc 与本报告 §7 已注明旧 W519 契约并存、不可盲目合并；旧包（虫胶/明矾）与新包（虫红份/锡媒）参数语义不同。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- B 包实际落 `core/src/main/java/io/legado/app/core/host/inkcochineal2/`（非单 `inkcochineal`）；后续接线 import 路径须用 `inkcochineal2`，类型为 `Cochineal2Spec` / `Cochineal2State` / `Inkcochineal2Host` / `Inkcochineal2Stats`。
- 旧 W519 `inkcochineal` 旧契约未动；主控若要替换旧包，须先析旧引用并决定两包合并或退役。

新发现问题：
- [已避让] HEAD 中 `inkcochineal/` 已被 W519 旧契约占用，`CochinealSpec` / `CochinealState` / `InkcochinealEvent` 同名，同包重名编译必炸；本单迂回落 `inkcochineal2/` 并加 2 后缀，旧件未改未删。待主控仲裁：旧包退役 / 两包契约合并 / 正式改名。
- [待核] 旧 W519 三包（`shelffascia` / `inkcochineal` / `readingbouleuterion`）在 HEAD 无外部 import，疑似自包含历史包袱；本单未清理，是否退役交主控盘点。
- [待核] 单号 W562 在 20261206 已被另一线使用（报告 `写码-W562-批单-shelftriglyph-inkverdigris-readingpinacotheca-20261206.md`，代码已跟踪）；本单按派单沿用 W562，号段撞车需主控重新编号或并档。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfproscaenium,inkcochineal2,readingdiaeta}/`，报告同份备份在 `/home/user/host-backup/`。

---
域: core/host/{shelfproscaenium,inkcochineal2,readingdiaeta}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W562 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 1

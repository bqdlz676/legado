# 写码 W581 · 批单 readingdiplois / shelfabacus3 / inkgraphite2

## 1 范围

- 单号 W581（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 1021 行、test 502 行，合计 1523 行（有效 1035，去空行与注释/KDoc）。
- 测试 48 条（A 15 / B 15 / C 18，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言（无 `assertTrue(true)` / `assertFalse(false)`）。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `readingdiplois/ReadingdiploisModel.kt`（75 行）：`DiploisSpec` / `DiploisState` / `ReadingdiploisEvent` / `ReadingdiploisMark` / `ReadingdiploisStage`。
2. `readingdiplois/ReadingdiploisHost.kt`（225 行）：双层架状态机迁移器。
3. `readingdiplois/ReadingdiploisStats.kt`（36 行）：计数只读快照 + `Empty`。
4. `shelfabacus3/Shelfabacus3Model.kt`（75 行）：`Abacus3Spec` / `Abacus3State` / `Shelfabacus3Event` / `Shelfabacus3Mark` / `Shelfabacus3Stage`。
5. `shelfabacus3/Shelfabacus3Host.kt`（225 行）：顶板状态机迁移器。
6. `shelfabacus3/Shelfabacus3Stats.kt`（36 行）：计数只读快照 + `Empty`。
7. `inkgraphite2/Inkgraphite2Model.kt`（75 行）：`Graphite2Spec` / `Graphite2State` / `Inkgraphite2Event` / `Inkgraphite2Mark` / `Inkgraphite2Stage`。
8. `inkgraphite2/Inkgraphite2Host.kt`（235 行）：石墨灰墨状态机迁移器。
9. `inkgraphite2/Inkgraphite2Stats.kt`（39 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `readingdiplois/ReadingdiploisHostTest.kt`（158 行，15 @Test）。
11. `shelfabacus3/Shelfabacus3HostTest.kt`（156 行，15 @Test）。
12. `inkgraphite2/Inkgraphite2HostTest.kt`（188 行，18 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `readingdiplois`（双层架 diplois：层数 × 架宽 → 取阅可达度 / 局促）

- ① tiers 钳到 [1, 8]，越界计 clamped：`ReadingdiploisHost.kt:28`（TIERS_MIN）、`:31`（TIERS_MAX）；判定 `:111`，钳制 `:112`，计数 `:125`。
- ② railMm 钳到 [400, 2000]，越界计 clamped：`ReadingdiploisHost.kt:34`（RAIL_MIN）、`:37`（RAIL_MAX）；判定 `:150`，钳制 `:151`，计数 `:163`。
- ③ access = min(1, 架宽/2000×0.65 + (8−层数)/7×0.35)，再钳到 [0,1]：`ReadingdiploisHost.kt:43`（WEIGHT_RAIL）、`:46`（WEIGHT_TIER）；满额 `:49`（RAIL_FULL）、`:52`（TIER_FULL）；折算 `:180` `recompute()`，架宽项 `:181`，层数项 `:182`，钳制 `:183`。
- ④ railMm < 600 时 cramped=true，计 cramped（600 不判）：`ReadingdiploisHost.kt:40`（CRAMPED_BELOW）；判定 `:184`，计数 `:129` 与 `:167`；标记优先级 CRAMPED > CLAMPED > PLAIN（onSetTiers `:131`、onSetRail `:169`）。
- ⑤ 同层数 / 架宽重复下发幂等，计 idempotent：`ReadingdiploisHost.kt:107`（层数事件）、`:141`（架宽事件）。
- ⑥ 四态 Ready / Degraded（clamped/cramped）/ Empty（未设层数）/ Failed：`ReadingdiploisModel.kt:67`（Stage 枚举）；迁移 `ReadingdiploisHost.kt:200` `refreshStage()`；Empty 口径 `:205`（tiersSet）；本包入参全 Int，`fail()`/`INVALID`/`Failed` 当前不可达（见 §5）。
- ⑦ 未设层数时架宽动作被拒，计 rejected：`ReadingdiploisHost.kt:146` 空态守卫。

### B `shelfabacus3`（顶板 abacus3：柱宽 × 线脚 → 轮廓利落度 / 崩边）

- ① pillarMm 钳到 [8, 60]，越界计 clamped：`Shelfabacus3Host.kt:28`（PILLAR_MIN）、`:31`（PILLAR_MAX）；判定 `:111`，钳制 `:112`，计数 `:125`。
- ② mouldings 钳到 [0, 4]，越界计 clamped：`Shelfabacus3Host.kt:34`（MOULD_MIN）、`:37`（MOULD_MAX）；判定 `:150`，钳制 `:151`，计数 `:163`。
- ③ crisp = min(1, 线脚/4×0.6 + 柱宽/60×0.4)，再钳到 [0,1]：`Shelfabacus3Host.kt:43`（WEIGHT_MOULD）、`:46`（WEIGHT_PILLAR）；满额 `:49`（MOULD_FULL）、`:52`（PILLAR_FULL）；折算 `:180` `recompute()`，线脚项 `:181`，柱宽项 `:182`，钳制 `:183`。
- ④ pillarMm < 14 时 chipped=true，计 chipped（14 不判）：`Shelfabacus3Host.kt:40`（CHIPPED_BELOW）；判定 `:184`，计数 `:129` 与 `:167`；标记优先级 CHIPPED > CLAMPED > PLAIN（onSetPillar `:131`、onSetMouldings `:169`）。
- ⑤ 同柱宽 / 线脚重复下发幂等，计 idempotent：`Shelfabacus3Host.kt:107`（柱宽事件）、`:141`（线脚事件）。
- ⑥ 四态 Ready / Degraded（clamped/chipped）/ Empty（未设柱宽）/ Failed：`Shelfabacus3Model.kt:67`（Stage 枚举）；迁移 `Shelfabacus3Host.kt:200` `refreshStage()`；Empty 口径 `:205`（pillarSet）；本包入参全 Int，`fail()`/`INVALID`/`Failed` 当前不可达（见 §5）。
- ⑦ 未设柱宽时线脚动作被拒，计 rejected：`Shelfabacus3Host.kt:146` 空态守卫。

### C `inkgraphite2`（石墨灰 graphite2：粉份 × 黏土比 → 墨面光泽 / 粗糙）

- ① powderParts 钳到 [0, 18]，越界计 clamped：`Inkgraphite2Host.kt:29`（POWDER_MIN）、`:32`（POWDER_MAX）；判定 `:109`，钳制 `:110`，计数 `:123`。
- ② clayRatio 钳到 [0, 1]；NaN / 无穷大校验 `:148` 落 Failed 计 INVALID；空态守卫 `:144` 先于有限值校验；判定 `:153`，钳制 `:154`，计数 `:166`。
- ③ sheen = min(1, 粉份/18×0.7 + (1−黏土)×0.3)，再钳到 [0,1]：`Inkgraphite2Host.kt:44`（WEIGHT_POWDER）、`:47`（WEIGHT_CLAY）；满额 `:50`（POWDER_FULL）；折算 `:183` `recompute()`，粉份项 `:184`，黏土项 `:185`，钳制 `:186`。
- ④ powderParts < 2 时 gritty=true，计 gritty（2 不判）：`Inkgraphite2Host.kt:41`（GRITTY_BELOW）；判定 `:187`，计数 `:127` 与 `:170`；标记优先级 GRITTY > CLAMPED > PLAIN（onSetPowder `:129`、onSetClay `:172`）。
- ⑤ 同粉份 / 黏土重复下发幂等，计 idempotent：`Inkgraphite2Host.kt:105`（粉份事件）、`:139`（黏土事件）。
- ⑥ 四态 Ready / Degraded（clamped/gritty）/ Empty（未设粉份）/ Failed：`Inkgraphite2Model.kt:67`（Stage 枚举）；迁移 `Inkgraphite2Host.kt:203` `refreshStage()`；Empty 口径 `:208`（powderSet）；非有限值 `:148` → `fail()` `:220`。
- ⑦ 未设粉份时黏土动作被拒，计 rejected：`Inkgraphite2Host.kt:144` 空态守卫。

### 断言基准值（测试锁定，均已用公式复算一致）

- A：2000/1 → access 1.0（0.65+0.35=1.0）；400/8 → 0.13（±1e-3）；1200/4 → 0.59（0.39+0.20）；rail 500 局促、600 不局促。
- B：60/4 → crisp 1.0（0.6+0.4=1.0）；8/0 → 0.0533（±1e-3，8/60×0.4=0.053333）；30/2 → 0.5（0.3+0.2）；pillar 10 崩边、14 不崩。
- C：18/0 → sheen 1.0；0/1 → 0.0；9/0.5 → 0.5（0.35+0.15）；powder 1 粗糙、2 不粗糙。

## 3 查重五层（目录级口径，全仓口径留 CI）

本机曾因高频 git 操作 + 整仓枚举触发负载熔断，本单查重只扫本单三包目录；全仓 / HEAD / 远端树口径留云端 CI。

1. 目录名层：落盘前由调度器 `git ls-tree HEAD` 核 readingdiplois / shelfabacus3 / inkgraphite2 三包零命中；本单目录与既有 800 余 host 子目录无重名。
2. 类名层：12 件顶层声明（Spec / State / Event / Mark / Stage / Host / Stats）包内 `uniq -d` 为空，跨包 `uniq -d` 为空（脚本 `/tmp/w581_check2.sh` 闸4 + L2）。
3. 符号近义层：`core/host` 下既有 `shelfabacus/`、`shelfabacus2/`、`inkgraphite/` 旧包；本包类型名分别带 `3` / `2` 后缀避让，未 import 任何近义旧包。
4. HEAD 全量树层：本机禁高频 git 枚举，留 CI 执行 `git ls-tree -r --name-only HEAD | grep -iE 'readingdiplois|shelfabacus3|inkgraphite2'` 复核零命中。
5. 远端树层：同上留 CI 对 `origin/wip/q549-q553-20261129` 树复核；本单未推送、未产生远端引用。

处置：无目录冲突；后缀避让既有 `shelfabacus` / `shelfabacus2` / `inkgraphite`；对照组 0。

## 4 四闸末行（自写目录级脚本 `/tmp/w581_check2.sh`，只扫本单 12 件；目录级口径）

- 闸1 依赖闸（禁 android/androidx/java.io/java.nio/系统时钟/跨包 import）：`GATE1-OK 无禁用依赖与跨包 import`。
- 闸2 测试闸（每包 @Test ≥11、无 @Ignore、无占位断言）：`GATE2-OK 测试条数达标且无忽略/占位`（A 15 / B 15 / C 18）。
- 闸3 契约闸（Stats `snapshot()`+`Empty`；Host 持 state/stage/reason/lastMark/stats；Reset 为 `data object`）：`GATE3-OK 契约字段齐备`。
- 闸4 混算/重名闸（无 Double 字面量、无 minByOrNull、包内顶层声明不重名）：`GATE4-OK 混算与重名检查完成`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class（禁手写 copy/equals/hashCode/toString），Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount，C 包另含 invalidCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / cramped / chipped / gritty，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是归一（钳制后）规格；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。
- 拒绝优先序：第二字段事件先过 Failed 挡回、再过空态守卫（第一字段未设即 REJECTED），最后才做值校验；空态守卫先于浮点有限值校验，故 C 包粉份未设时下发 NaN 黏土记 rejected 而非 invalid。

### 反例与边界（≥3）

1. 闸门等号：cramped 600 / chipped 14 / gritty 2 均为严格不等号（<）；恰好等于闸门值不得标记，已由等号边界测试锁定（A `rail six hundred stays not cramped`、B `pillar fourteen stays not chipped`、C `powder two stays not gritty`）。
2. 非有限入口：仅 C 包黏土比为 Float，NaN / 正无穷进 Failed 并置 INVALID、invalidCount+1，各有一条测试（`nan clay enters failed and counts invalid`、`infinite clay enters failed and counts invalid`）；A、B 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约对齐预留收口，公共事件当前不可达；后续若给 A/B 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 架宽待层数、B 线脚待柱宽、C 黏土待粉份。
4. 浮点精度：可达度 / 利落度 / 光泽折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-6 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 层数 ≥1、B 柱宽 ≥8、C 粉份 ≥0，本包折算不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号落盘前已在调度器侧 git ls-tree 核过零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包（尤其既有 `shelfabacus` / `shelfabacus2` / `inkgraphite`）。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/readingdiplois/`、`.../shelfabacus3/`、`.../inkgraphite2/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `DiploisSpec`/`DiploisState`/`ReadingdiploisHost`/`ReadingdiploisStats`、`Abacus3Spec`/`Abacus3State`/`Shelfabacus3Host`/`Shelfabacus3Stats`、`Graphite2Spec`/`Graphite2State`/`Inkgraphite2Host`/`Inkgraphite2Stats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 架宽待层数、B 线脚待柱宽、C 黏土待粉份）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。
- 基准复核：9 条锁定基准值已逐条代入锁定公式复算，全部一致。
- 逐包备份：12 件已 `cp -r` 到 `/home/user/host-backup/{readingdiplois,shelfabacus3,inkgraphite2}/`（main）与 `.../<包名>-test/`（test）；本报告同份备份在 `/home/user/host-backup/docs/`。

新发现问题：
- [观察] A/B 入参全 Int，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [观察] 特征标记计数在两条成功路径都累计（对齐 inkantimony 体例），即标记持有时每条成功事件都 +1；若主控要求「仅首次命中计数」，需改口径并补测试。
- [待核] C 包空态守卫先于 NaN/Inf 校验：粉份未设时非法黏土记 REJECTED 不记 INVALID；若主控要求「非法值优先落 Failed」，需调换 `:144` 守卫与 `:148` 有限值校验的先后并补测试。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单三包已逐包备份到 host-backup，main 与 test 件分目录并存。

---
域: core/host/{readingdiplois,shelfabacus3,inkgraphite2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W581 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

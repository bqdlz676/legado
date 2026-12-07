# 写码 W582 · 批单 readingperipteros / shelfspicatum / inkbice2

## 1 范围

- 单号 W582（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 1021 行、test 504 行，合计 1525 行。
- 测试 48 条（A 15 / B 15 / C 18，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言（无 `assertTrue(true)` / `assertFalse(false)`）。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `readingperipteros/ReadingperipterosModel.kt`（75 行）：`PeripterosSpec` / `PeripterosState` / `ReadingperipterosEvent` / `ReadingperipterosMark` / `ReadingperipterosStage`。
2. `readingperipteros/ReadingperipterosHost.kt`（225 行）：周柱廊状态机迁移器。
3. `readingperipteros/ReadingperipterosStats.kt`（36 行）：计数只读快照 + `Empty`。
4. `shelfspicatum/ShelfspicatumModel.kt`（75 行）：`SpicatumSpec` / `SpicatumState` / `ShelfspicatumEvent` / `ShelfspicatumMark` / `ShelfspicatumStage`。
5. `shelfspicatum/ShelfspicatumHost.kt`（225 行）：麦穗饰状态机迁移器。
6. `shelfspicatum/ShelfspicatumStats.kt`（36 行）：计数只读快照 + `Empty`。
7. `inkbice2/Inkbice2Model.kt`（75 行）：`Bice2Spec` / `Bice2State` / `Inkbice2Event` / `Inkbice2Mark` / `Inkbice2Stage`。
8. `inkbice2/Inkbice2Host.kt`（235 行）：石绿状态机迁移器。
9. `inkbice2/Inkbice2Stats.kt`（39 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `readingperipteros/ReadingperipterosHostTest.kt`（158 行，15 @Test）。
11. `shelfspicatum/ShelfspicatumHostTest.kt`（156 行，15 @Test）。
12. `inkbice2/Inkbice2HostTest.kt`（190 行，18 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `readingperipteros`（周柱廊 peripteros：柱数 × 廊宽 → 通透度 / 穿风）

- ① columns 钳到 [4, 24]，越界计 clamped：`ReadingperipterosHost.kt:28`（COL_MIN）、`:31`（COL_MAX）；判定 `:111`，钳制 `:112`，计数 `:125`。
- ② walkwayMm 钳到 [800, 3000]，越界计 clamped：`ReadingperipterosHost.kt:34`（WALK_MIN）、`:37`（WALK_MAX）；判定 `:150`，钳制 `:151`，计数 `:163`。
- ③ airy = min(1, 柱数/24×0.5 + 廊宽/3000×0.5)，再钳到 [0,1]：`ReadingperipterosHost.kt:43`（WEIGHT_COL）、`:46`（WEIGHT_WALK）；满量程 `:49`（COL_FULL）、`:52`（WALK_FULL）；折算 `:180` `recompute()`，柱数项 `:181`，廊宽项 `:182`，钳制 `:183`。
- ④ walkwayMm > 2400 时 draughty=true，计 draughty（2400 不判）：`ReadingperipterosHost.kt:40`（DRAUGHTY_ABOVE）；判定 `:184`，计数 `:129` 与 `:167`；标记优先级 DRAUGHTY > CLAMPED > PLAIN（onSetColumns `:131`、onSetWalkway `:169`）。
- ⑤ 同柱数 / 廊宽重复下发幂等，计 idempotent：`ReadingperipterosHost.kt:115`（柱数事件）、`:154`（廊宽事件）。
- ⑥ 四态 Ready / Degraded（clamped/draughty）/ Empty（未设柱数）/ Failed：`ReadingperipterosModel.kt:70`（Stage 枚举）；迁移 `ReadingperipterosHost.kt:200` `refreshStage()`；Empty 口径 `:205`（columnsSet）；本包入参全 Int，`fail()`/`INVALID`/`Failed` 当前不可达（见 §5）。
- ⑦ 未设柱数时廊宽动作被拒，计 rejected：`ReadingperipterosHost.kt:146` 空态守卫。

### B `shelfspicatum`（麦穗饰 spicatum：穗数 × 秆长 → 丰茂度 / 稀疏）

- ① ears 钳到 [1, 16]，越界计 clamped：`ShelfspicatumHost.kt:28`（EARS_MIN）、`:31`（EARS_MAX）；判定 `:111`，钳制 `:112`，计数 `:125`。
- ② stalkMm 钳到 [100, 800]，越界计 clamped：`ShelfspicatumHost.kt:34`（STALK_MIN）、`:37`（STALK_MAX）；判定 `:150`，钳制 `:151`，计数 `:163`。
- ③ fullness = min(1, 穗数/16×0.7 + 秆长/800×0.3)，再钳到 [0,1]：`ShelfspicatumHost.kt:43`（WEIGHT_EARS）、`:46`（WEIGHT_STALK）；满量程 `:49`（EARS_FULL）、`:52`（STALK_FULL）；折算 `:180` `recompute()`，穗数项 `:181`，秆长项 `:182`，钳制 `:183`。
- ④ ears < 4 时 sparse=true，计 sparse（4 不判）：`ShelfspicatumHost.kt:40`（SPARSE_BELOW）；判定 `:184`，计数 `:129` 与 `:167`；标记优先级 SPARSE > CLAMPED > PLAIN（onSetEars `:131`、onSetStalk `:169`）。
- ⑤ 同穗数 / 秆长重复下发幂等，计 idempotent：`ShelfspicatumHost.kt:115`（穗数事件）、`:154`（秆长事件）。
- ⑥ 四态 Ready / Degraded（clamped/sparse）/ Empty（未设穗数）/ Failed：`ShelfspicatumModel.kt:70`（Stage 枚举）；迁移 `ShelfspicatumHost.kt:200` `refreshStage()`；Empty 口径 `:205`（earsSet）；本包入参全 Int，`fail()`/`INVALID`/`Failed` 当前不可达（见 §5）。
- ⑦ 未设穗数时秆长动作被拒，计 rejected：`ShelfspicatumHost.kt:146` 空态守卫。

### C `inkbice2`（石绿 bice2：石绿份 × 白比 → 鲜度 / 发粉）

- ① blueParts 钳到 [0, 10]，越界计 clamped：`Inkbice2Host.kt:29`（BLUE_MIN）、`:32`（BLUE_MAX）；判定 `:109`，钳制 `:110`，计数 `:123`。
- ② whiteRatio 钳到 [0, 1]；NaN / 无穷大校验 `:148` 落 Failed 计 INVALID；空态守卫 `:144` 先于有限值校验；判定 `:153`，钳制 `:154`，计数 `:166`。
- ③ freshness = min(1, 石绿份/10×0.7 + (1−白比)×0.3)，再钳到 [0,1]：`Inkbice2Host.kt:44`（WEIGHT_BLUE）、`:47`（WEIGHT_WHITE）；满量程 `:50`（BLUE_FULL）；折算 `:183` `recompute()`，石绿份项 `:184`，白比项 `:185`，钳制 `:186`。
- ④ whiteRatio > 0.75 时 powdery=true，计 powdery（0.75 不判）：`Inkbice2Host.kt:41`（POWDERY_ABOVE）；判定 `:187`，计数 `:127` 与 `:170`；标记优先级 POWDERY > CLAMPED > PLAIN（onSetBlue `:129`、onSetWhite `:172`）。
- ⑤ 同石绿份 / 白比重复下发幂等，计 idempotent：`Inkbice2Host.kt:113`（石绿份事件）、`:157`（白比事件）。
- ⑥ 四态 Ready / Degraded（clamped/powdery）/ Empty（未设石绿份）/ Failed：`Inkbice2Model.kt:70`（Stage 枚举）；迁移 `Inkbice2Host.kt:203` `refreshStage()`；Empty 口径 `:208`（blueSet）；非有限值 `:148` → `fail()` `:220`，invalidCount `:224`。
- ⑦ 未设石绿份时白比动作被拒，计 rejected：`Inkbice2Host.kt:144` 空态守卫。

### 断言基准值（测试锁定，均已用公式复算一致）

- A：24/3000 → airy 1.0（0.5+0.5=1.0）；4/800 → 0.2167（±1e-3，0.083333+0.133333）；12/1900 → 0.5667（±1e-3，0.25+0.316667）；walkway 2500 穿风、2400 不穿。
- B：16/800 → fullness 1.0（0.7+0.3=1.0）；1/100 → 0.0813（±1e-3，0.04375+0.0375）；8/450 → 0.5188（±1e-3，0.35+0.16875）；ears 3 稀疏、4 不稀。
- C：10/0 → freshness 1.0；0/1 → 0.0；5/0.5 → 0.5（0.35+0.15）；white 0.8 发粉、0.75 不粉。

## 3 查重五层（目录级口径，全仓口径留 CI）

本机曾因高频 git 操作 + 整仓枚举触发负载熔断，本单查重只扫本单三包目录；全仓 / HEAD / 远端树口径留云端 CI。

1. 目录名层：落盘前由调度器 `git ls-tree HEAD` 核 readingperipteros / shelfspicatum / inkbice2 三包零命中；本单目录与既有 800 余 host 子目录无重名（本次只读复核 `git ls-tree -r --name-only HEAD | grep -iE 'readingperipteros|shelfspicatum|inkbice2'` 无输出）。
2. 类名层：12 件顶层声明（Spec / State / Event / Mark / Stage / Host / Stats）包内 `uniq -d` 为空，跨包 `uniq -d` 为空（闸4 脚本 + L2 复核）。
3. 符号近义层：`core/host` 下既有 `inkbice/` 旧包；本包类型名带 `2` 后缀避让（`Bice2Spec`/`Bice2State`/`Inkbice2Host`/`Inkbice2Stats`），未 import 任何近义旧包。
4. HEAD 全量树层：本机禁高频 git 枚举，留 CI 执行 `git ls-tree -r --name-only HEAD | grep -iE 'readingperipteros|shelfspicatum|inkbice2'` 复核零命中。
5. 远端树层：同上留 CI 对 `origin/wip/q549-q553-20261129` 树复核；本单未推送、未产生远端引用。

处置：无目录冲突；后缀避让既有 `inkbice`；对照组 0。

## 4 四闸末行（自写目录级脚本 `/tmp/w582_check.sh`，只扫本单 12 件；目录级口径）

- 闸1 依赖闸（禁 android/androidx/java.io/java.nio/系统时钟/跨包 import）：`GATE1-OK 无禁用依赖与跨包 import`。
- 闸2 测试闸（每包 @Test ≥11、无 @Ignore、无占位断言）：`GATE2-OK 测试条数达标且无忽略/占位`（A 15 / B 15 / C 18）。
- 闸3 契约闸（Stats `snapshot()`+`Empty`；Host 持 state/stage/reason/lastMark/stats；Reset 为 `data object`）：`GATE3-OK 契约字段齐备`。
- 闸4 混算/重名闸（无 Double 字面量、无 minByOrNull、包内顶层声明不重名）：`GATE4-OK 混算与重名检查完成`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class（禁手写 copy/equals/hashCode/toString），Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount，C 包另含 invalidCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / draughty / sparse / powdery，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是归一（钳制后）规格；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。
- 拒绝优先序：第二字段事件先过 Failed 挡回、再过空态守卫（第一字段未设即 REJECTED），最后才做值校验；空态守卫先于浮点有限值校验，故 C 包石绿份未设时下发 NaN 白比记 rejected 而非 invalid。

### 反例与边界（≥3）

1. 闸门等号：draughty 2400 / sparse 4 / powdery 0.75 均为严格不等号（> / <）；恰好等于闸门值不得标记，已由等号边界测试锁定（A `walkway twenty four hundred stays not draughty`、B `ears four stays not sparse`、C `white seventy five stays not powdery`）。
2. 非有限入口：仅 C 包白比为 Float，NaN / 正无穷进 Failed 并置 INVALID、invalidCount+1，各有一条测试（`nan white enters failed and counts invalid`、`infinite white enters failed and counts invalid`）；A、B 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约对齐预留收口，公共事件当前不可达；后续若给 A/B 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 廊宽待柱数、B 秆长待穗数、C 白比待石绿份。
4. 浮点精度：通透度 / 丰茂度 / 鲜度折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-6 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 柱数 ≥4、B 穗数 ≥1、C 石绿份 ≥0，本包折算不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号落盘前已在调度器侧 git ls-tree 核过零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包（尤其既有 `inkbice`）。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/readingperipteros/`、`.../shelfspicatum/`、`.../inkbice2/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `PeripterosSpec`/`PeripterosState`/`ReadingperipterosHost`/`ReadingperipterosStats`、`SpicatumSpec`/`SpicatumState`/`ShelfspicatumHost`/`ShelfspicatumStats`、`Bice2Spec`/`Bice2State`/`Inkbice2Host`/`Inkbice2Stats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 廊宽待柱数、B 秆长待穗数、C 白比待石绿份）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。
- 基准复核：9 条锁定基准值已逐条代入锁定公式复算，全部一致。
- 逐包备份：12 件已 `cp -r` 到 `/home/user/host-backup/{readingperipteros,shelfspicatum,inkbice2}/`（main）与 `.../<包名>-test/`（test）；本报告同份备份在 `/home/user/host-backup/docs/`。

新发现问题：
- [观察] A/B 入参全 Int，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [观察] 特征标记计数在两条成功路径都累计（对齐既有体例），即标记持有时每条成功事件都 +1；若主控要求「仅首次命中计数」，需改口径并补测试。
- [待核] C 包空态守卫先于 NaN/Inf 校验：石绿份未设时非法白比记 REJECTED 不记 INVALID；若主控要求「非法值优先落 Failed」，需调换 `:144` 守卫与 `:148` 有限值校验的先后并补测试。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单三包已逐包备份到 host-backup，main 与 test 件分目录并存。

---
域: core/host/{readingperipteros,shelfspicatum,inkbice2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W582 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

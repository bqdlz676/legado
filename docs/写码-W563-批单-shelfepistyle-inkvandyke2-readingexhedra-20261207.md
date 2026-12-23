# 写码 W563 · 批单 shelfepistyle / inkvandyke2 / readingexhedra

## 1 范围

- 单号 W563（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；主代码 1136 行、测试 541 行，合计 1677 行（有效行 1153，去空行与注释/KDoc）。
- 测试 48 条（A 17 / B 16 / C 15，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言。
- 纯 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；包间互不 import（12 件 import 仅 `kotlin.math.min` 与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。
- 目录落位偏差（详见 §7 新发现问题）：B 包目标目录 `inkvandyke` 已被 W522 旧契约占用，同包符号重名必炸，按格式 §1 迂回落 `inkvandyke2/`，类型加 2 后缀；旧件未改未删。

### 件清单

生产件（main）：
1. `shelfepistyle/ShelfepistyleModel.kt`（81 行）：`EpistyleSpec` / `EpistyleState` / `ShelfepistyleEvent` / `ShelfepistyleMark` / `ShelfepistyleStage`。
2. `shelfepistyle/ShelfepistyleHost.kt`（303 行）：柱顶楣状态机迁移器。
3. `shelfepistyle/ShelfepistyleStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkvandyke2/Inkvandyke2Model.kt`（79 行）：`Inkvandyke2Spec` / `Inkvandyke2State` / `Inkvandyke2Event` / `Inkvandyke2Mark` / `Inkvandyke2Stage`。
5. `inkvandyke2/Inkvandyke2Host.kt`（249 行）：凡戴克褐状态机迁移器。
6. `inkvandyke2/Inkvandyke2Stats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingexhedra/ReadingexhedraModel.kt`（76 行）：`ExhedraSpec` / `ExhedraState` / `ReadingexhedraEvent` / `ReadingexhedraMark` / `ReadingexhedraStage`。
8. `readingexhedra/ReadingexhedraHost.kt`（243 行）：外廊坐席状态机迁移器。
9. `readingexhedra/ReadingexhedraStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfepistyle/ShelfepistyleHostTest.kt`（196 行，17 @Test）。
11. `inkvandyke2/Inkvandyke2HostTest.kt`（178 行，16 @Test）。
12. `readingexhedra/ReadingexhedraHostTest.kt`（167 行，15 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfepistyle`（柱顶楣：柱数 × 柱径 × 楣高 → 承重比 / 超载）

- ① columns 钳到 [2, 20]，越界计 clamped：`ShelfepistyleHost.kt:26`（COL_MIN）、`:29`（COL_MAX）；判定 `:138`，钳制 `:139`，计数 `:148`。
- ② columnDiaMm 钳到 [200, 1500]，越界计 clamped：`ShelfepistyleHost.kt:32`（DIA_MIN）、`:35`（DIA_MAX）；判定 `:180`，钳制 `:181`，计数 `:190`。
- ③ architraveMm 钳到 [150, 1200]，越界计 clamped：`ShelfepistyleHost.kt:38`（ARCH_MIN）、`:41`（ARCH_MAX）；判定 `:222`，钳制 `:223`，计数 `:231`。
- ④ capacity = 柱数 × 柱径 × 1.2f；loadRatio = min(2f, 楣高 × 柱数 / capacity)，钳到 [0,2]：`ShelfepistyleHost.kt:44`（CAPACITY_FACTOR）、`:47`（RATIO_MIN）、`:50`（RATIO_MAX）；折算 `:247` `recomputeRatio()`，钳制 `:250`。
- ⑤ loadRatio > 1.4f 时 overloaded=true，计 overloaded：`ShelfepistyleHost.kt:53`（OVERLOAD_GATE）；判定 `:144` / `:186` / `:227`，计数 `:153` / `:195` / `:236`。
- ⑥ 同柱数同柱径同楣高幂等，计 idempotent：`ShelfepistyleHost.kt:131`（柱数事件）、`:173`（柱径事件）、`:215`（楣高事件）；计数 `:133` / `:175` / `:217`。
- ⑦ 四态 Ready / Degraded（clamped/overloaded）/ Empty（未设柱）/ Failed：`ShelfepistyleModel.kt:76`（Stage 枚举）；迁移 `ShelfepistyleHost.kt:271` `refreshStage()`；Empty 口径 `:276`（columnsKnown）；Failed 预留收口 `:288` `fail()`。

### B `inkvandyke2`（凡戴克褐：土份 × 油量比 → 暖褐透明感 / 发浊）

- ① earthParts 钳到 [0, 16]，越界计 clamped：`Inkvandyke2Host.kt:22`（EARTH_MIN）、`:25`（EARTH_MAX）；判定 `:124`，钳制 `:125`，计数 `:134`。
- ② oilRatio 钳到 [0, 1]，越界计 clamped：`Inkvandyke2Host.kt:34`（OIL_MIN）、`:37`（OIL_MAX）；判定 `:170`，钳制 `:171`，计数 `:179`。
- ③ translucency = min(1f, 份/16f×0.55f + 油量×0.45f)，钳到 [0,1]：`Inkvandyke2Host.kt:28`（EARTH_BASE）、`:31`（EARTH_WEIGHT）、`:40`（OIL_WEIGHT）；折算 `:195` `recomputeTranslucency()`，钳制 `:199`。
- ④ oilRatio > 0.8f 时 muddy=true，计 muddy：`Inkvandyke2Host.kt:43`（MUDDY_GATE）；判定 `:130` / `:175`，计数 `:139` / `:184`。
- ⑤ 同土份同油量幂等，计 idempotent：`Inkvandyke2Host.kt:117`（土份事件）、`:163`（油量事件）；计数 `:119` / `:165`。
- ⑥ 四态 Ready / Degraded（clamped/muddy）/ Empty（未设土份）/ Failed：`Inkvandyke2Model.kt:74`（Stage 枚举）；迁移 `Inkvandyke2Host.kt:217` `refreshStage()`；Empty 口径 `:222`（earthKnown）；非有限值进 Failed `:157`（NaN/Inf 校验）→ `:234` `fail()`。

### C `readingexhedra`（外廊坐席：座数 × 廊深 → 静读适宜度 / 喧杂）

- ① seats 钳到 [1, 10]，越界计 clamped：`ReadingexhedraHost.kt:25`（SEAT_MIN）、`:28`（SEAT_MAX）；判定 `:121`，钳制 `:122`，计数 `:131`。
- ② depthMm 钳到 [900, 4000]，越界计 clamped：`ReadingexhedraHost.kt:31`（DEPTH_MIN）、`:34`（DEPTH_MAX）；判定 `:163`，钳制 `:164`，计数 `:172`。
- ③ perSeatMm = 廊深 / 座数（整数除法）；quiet = min(1f, 人均廊深 / 600f)，钳到 [0,1]：`ReadingexhedraHost.kt:37`（PERSEAT_NOMINAL）；人均 `:188` `perSeat()`；折算 `:191` `recomputeQuiet()`，钳制 `:193`。
- ④ perSeatMm < 200 时 noisy=true，计 noisy：`ReadingexhedraHost.kt:40`（NOISY_GATE）；判定 `:127` / `:168`，计数 `:136` / `:177`。
- ⑤ 同座数同廊深幂等，计 idempotent：`ReadingexhedraHost.kt:114`（座数事件）、`:156`（廊深事件）；计数 `:116` / `:158`。
- ⑥ 四态 Ready / Degraded（clamped/noisy）/ Empty（未设座数）/ Failed：`ReadingexhedraModel.kt:71`（Stage 枚举）；迁移 `ReadingexhedraHost.kt:211` `refreshStage()`；Empty 口径 `:216`（seatsKnown）；Failed 预留收口 `:228` `fail()`。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfepistyle|inkvandyke2|readingexhedra'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(EpistyleSpec|EpistyleState|ShelfepistyleHost|ShelfepistyleStats|Inkvandyke2Spec|Inkvandyke2State|Inkvandyke2Host|Inkvandyke2Stats|ExhedraSpec|ExhedraState|ReadingexhedraHost|ReadingexhedraStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'epistyle|vandyke|exhedra'` → 仅旧 W522 `inkvandyke/` 4 代码件 + 2 份 docs（对照组，未改未删）；无 epistyle / exhedra 近义件。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD` 全量比对，三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfepistyle|inkvandyke2|readingexhedra|exhedra'` → 无命中（exit 1）。

处置：B 包目录冲突已按 §1 迂回落 `inkvandyke2/`；对照组 = 旧 W522 `inkvandyke`（旧契约：泥炭浸提时长 × 铁盐比例 → 深棕沉着度 / 泛绿），并存不删。

## 4 四闸末行（自写 /tmp/w563_gates.py，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 尾逗号 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] core 纯净：12 件无平台依赖`。
- S4 包内孤儿：`[OK] 包内孤儿：顶层声明均有同包引用`。
- 行预算：`[OK] 行预算：有效 1153 行 / 总 1677 行（有效档 1000–1600，超 2000 判红）`。
- 总末行原文：`W563-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定，后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / overloaded / muddy / noisy，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记（如越界油量同时发浊）时，分支优先级 clamped 在前，特征标记不在本事件重复累计。

### 反例与边界（≥3）

1. 除零边界：C 包座数钳到 ≥1，人均廊深除零不可达；若后续把座数下限改成 0，适宜度折算会出 Inf/NaN，须先补分母保底。A 包柱径、B 包土份同理有区间下限兜底，改动下限前须复核分母。
2. 闸门等号：1.4f / 0.8f 为严格大于，200mm 为严格小于；恰好等于闸门值不得标记 overloaded / muddy / noisy，已由等号边界测试锁定（A `:4`、B `:4`、C `:3`）。
3. 非有限入口：仅 B 包油量为 Float，NaN / 无穷大进 Failed；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
4. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；A 包第三字段（楣高）还须待柱径已设；Failed 态下后续事件同样被拒。
5. 浮点精度：透明感 / 承重比 / 适宜度折算均经 `coerceIn(0,1)`（承重比 `coerceIn(0,2)`）兜底，测试断言用 1e-5f delta；极端比值下的末位舍入以云端 CI 实跑为准。
6. 整数除法：C 包人均廊深为 Int 除法向下取整，3 座 1000mm 得 333 而非 333.3，已由测试锁定；后续若改浮点人均，闸门 200mm 的等号口径须同步复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- `inkvandyke2` 后缀会引出「为何有两个 vandyke」的疑问：Model KDoc 与本报告 §7 已注明旧 W522 契约并存、不可盲目合并；旧包（泥炭时长 / 铁盐 → 沉着度 / 泛绿）与新包（土份 / 油量 → 透明感 / 发浊）参数语义不同。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- B 包实际落 `core/src/main/java/io/legado/app/core/host/inkvandyke2/`（非单 `inkvandyke`）；后续接线 import 路径须用 `inkvandyke2`，类型为 `Inkvandyke2Spec` / `Inkvandyke2State` / `Inkvandyke2Host` / `Inkvandyke2Stats`。
- 空态拒入顺序：第二字段须待第一字段已设；A 包楣高事件须待柱径已设。Host 只暴露 `state` / `stage` / `reason` / `lastMark` / `stats` 只读属性，写入只经 `dispatch`。

新发现问题：
- [已避让] HEAD 中 `inkvandyke/` 已被 W522 旧契约占用，`VandykeSpec` / `VandykeState` / `InkvandykeEvent` / `InkvandykeHost` / `InkvandykeStats` 同名族，同包重名编译必炸；本单迂回落 `inkvandyke2/` 并加 2 后缀，旧件未改未删。待主控仲裁：旧包退役 / 两包契约合并 / 正式改名。
- [待核] 单号 W563 在 20261206 已被另一线使用（报告 `写码-W563-批单-progressguard-20261206.md`，代码已跟踪）；本单按派单沿用 W563，号段撞车需主控重新编号或并档。
- [待核] 旧 W522 三包（`shelfplatband` / `inkvandyke` / `readingimpluvium`）在 HEAD 无外部 import，疑似自包含历史包袱；本单未清理，是否退役交主控盘点。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfepistyle,inkvandyke2,readingexhedra}/`，报告同份备份在 `/home/user/host-backup/`。

---
域: core/host/{shelfepistyle,inkvandyke2,readingexhedra}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W563 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 1

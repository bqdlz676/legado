# 写码 W567 · 批单 shelfankon / inkdragonblood2 / readingcancellus

## 1 范围

- 单号 W567（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；主代码 1045 行、测试 519 行，合计 1564 行（有效行 1076，去空行与注释/KDoc）。
- 测试 50 条（A 16 / B 18 / C 16，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言。
- 纯 Kotlin 标准库（仅 `kotlin.math.min`）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；包间互不 import（12 件 import 仅 `kotlin.math.min` 与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。
- 目录落位偏差（详见 §7 新发现问题）：B 包目标目录 `inkdragonblood` 已被 W547 旧契约占用，同包符号重名必炸，按体例迂回落 `inkdragonblood2/`，类型名一律带 2 后缀；旧件未改未删。

### 件清单

生产件（main）：
1. `shelfankon/ShelfankonModel.kt`（76 行）：`AnkonSpec` / `AnkonState` / `AnkonEvent` / `AnkonMark` / `AnkonStage`。
2. `shelfankon/ShelfankonHost.kt`（237 行）：托角状态机迁移器。
3. `shelfankon/ShelfankonStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkdragonblood2/Inkdragonblood2Model.kt`（76 行）：`Inkdragonblood2Spec` / `Inkdragonblood2State` / `Inkdragonblood2Event` / `Inkdragonblood2Mark` / `Inkdragonblood2Stage`。
5. `inkdragonblood2/Inkdragonblood2Host.kt`（238 行）：龙血褐状态机迁移器。
6. `inkdragonblood2/Inkdragonblood2Stats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingcancellus/ReadingcancellusModel.kt`（76 行）：`CancellusSpec` / `CancellusState` / `CancellusEvent` / `ReadingcancellusMark` / `ReadingcancellusStage`。
8. `readingcancellus/ReadingcancellusHost.kt`（237 行）：栏格状态机迁移器。
9. `readingcancellus/ReadingcancellusStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfankon/ShelfankonHostTest.kt`（166 行，16 @Test）。
11. `inkdragonblood2/Inkdragonblood2HostTest.kt`（188 行，18 @Test）。
12. `readingcancellus/ReadingcancellusHostTest.kt`（165 行，16 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfankon`（托角：臂长 × 承重 → 支撑效率 / 过载）

- ① armMm 钳到 [40, 320]，越界计 clamped：`ShelfankonHost.kt:25`（ARM_MIN）、`:28`（ARM_MAX）；判定 `:117`，钳制 `:118`，计数 `:127`。
- ② loadG 钳到 [0, 3000]，越界计 clamped：`ShelfankonHost.kt:31`（LOAD_MIN）、`:34`（LOAD_MAX）；判定 `:159`，钳制 `:160`，计数 `:168`。
- ③ support = min(1, 臂长/320×0.5 + (3000−承重)/3000×0.5)，再钳到 [0,1]：`ShelfankonHost.kt:40`（WEIGHT_ARM）、`:43`（WEIGHT_LOAD）；折算 `:184` `recomputeSupport()`，钳制 `:187`。
- ④ loadG > 2400 时 overloaded=true，计 overloaded：`ShelfankonHost.kt:37`（OVERLOAD_GATE）；判定 `:123` / `:164`，计数 `:132` / `:173`。
- ⑤ 同臂长同承重幂等，计 idempotent：`ShelfankonHost.kt:112`（臂长事件）、`:154`（承重事件）。
- ⑥ 四态 Ready / Degraded（clamped/overloaded）/ Empty（未设臂长）/ Failed：`ShelfankonModel.kt:71`（Stage 枚举）；迁移 `ShelfankonHost.kt:205` `refreshStage()`；Empty 口径 `:211`（armKnown）；Failed 预留收口 `:222` `fail()`。

### B `inkdragonblood2`（龙血褐：树脂份 × 酒精比 → 红褐深沉度 / 发浑）

- ① resinParts 钳到 [0, 20]，越界计 clamped：`Inkdragonblood2Host.kt:22`（RESIN_MIN）、`:25`（RESIN_MAX）；判定 `:114`，钳制 `:115`，计数 `:124`。
- ② spiritRatio 钳到 [0, 1]，越界计 clamped：`Inkdragonblood2Host.kt:28`（SPIRIT_MIN）、`:31`（SPIRIT_MAX）；NaN/Inf 校验 `:148`；判定 `:161`，钳制 `:162`，计数 `:170`。
- ③ depth = min(1, 份/20×0.7 + 酒精×0.3)，再钳到 [0,1]：`Inkdragonblood2Host.kt:37`（WEIGHT_RESIN）、`:40`（WEIGHT_SPIRIT）；折算 `:186` `recomputeDepth()`，钳制 `:189`。
- ④ spiritRatio > 0.8f 时 cloudy=true，计 cloudy：`Inkdragonblood2Host.kt:34`（CLOUDY_GATE）；判定 `:120` / `:166`，计数 `:129` / `:175`。
- ⑤ 同份同比幂等，计 idempotent：`Inkdragonblood2Host.kt:109`（树脂事件）、`:156`（酒精事件）。
- ⑥ 四态 Ready / Degraded（clamped/cloudy）/ Empty（未设树脂份）/ Failed：`Inkdragonblood2Model.kt:71`（Stage 枚举）；迁移 `Inkdragonblood2Host.kt:207` `refreshStage()`；Empty 口径 `:213`（resinKnown）；非有限值 `:148` → `fail()` `:224`。

### C `readingcancellus`（栏格：格数 × 透光率 → 隔噪清晰度 / 憋闷）

- ① cells 钳到 [1, 12]，越界计 clamped：`ReadingcancellusHost.kt:25`（CELL_MIN）、`:28`（CELL_MAX）；判定 `:117`，钳制 `:118`，计数 `:127`。
- ② lightPct 钳到 [0, 100]，越界计 clamped：`ReadingcancellusHost.kt:31`（LIGHT_MIN）、`:34`（LIGHT_MAX）；判定 `:159`，钳制 `:160`，计数 `:168`。
- ③ clarity = min(1, 格数/12×0.4 + 透光/100×0.6)，再钳到 [0,1]：`ReadingcancellusHost.kt:40`（WEIGHT_CELL）、`:43`（WEIGHT_LIGHT）；折算 `:184` `recomputeClarity()`，钳制 `:187`。
- ④ clarity < 0.3f 时 stuffy=true，计 stuffy：`ReadingcancellusHost.kt:37`（STUFFY_GATE）；判定 `:123` / `:164`，计数 `:132` / `:173`。
- ⑤ 同格数同透光幂等，计 idempotent：`ReadingcancellusHost.kt:112`（格数事件）、`:154`（透光事件）。
- ⑥ 四态 Ready / Degraded（clamped/stuffy）/ Empty（未设格数）/ Failed：`ReadingcancellusModel.kt:71`（Stage 枚举）；迁移 `ReadingcancellusHost.kt:205` `refreshStage()`；Empty 口径 `:211`（cellsKnown）；Failed 预留收口 `:222` `fail()`。

### 断言基准值（测试锁定）

- A：arm320/load0 → support 1；arm40/load3000 → 0.0625（±1e-4）；arm160/load1500 → 0.5；load2500 过载、load2400 不过载。
- B：20/0 → depth 0.7；0/1 → 0.3；10/0.5 → 0.5（±1e-4）；spirit0.9 浑、spirit0.8 不浑。
- C：12/100 → clarity 1；1/0 → 0.0333（±1e-4）；6/50 → 0.5；light0/cells1 判憋（0.0333<0.3）。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfankon|ankon|inkdragonblood2|readingcancellus|cancellus'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(AnkonSpec|AnkonState|ShelfankonHost|ShelfankonStats|Inkdragonblood2Spec|Inkdragonblood2State|Inkdragonblood2Host|Inkdragonblood2Stats|CancellusSpec|CancellusState|ReadingcancellusHost|ReadingcancellusStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'ankon|dragonblood|cancellus'` → 仅旧 W547 `inkdragonblood/` 4 代码件 + 2 份 docs（对照组，未改未删）；无 ankon / cancellus 近义件。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD` 全量比对，三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfankon|inkdragonblood2|readingcancellus|cancellus|ankon'` → 无命中（exit 1）。

处置：B 包目录冲突已按 §1 迂回落 `inkdragonblood2/`；对照组 = 旧 W547 `inkdragonblood`（旧契约：树脂纯度 Float × 研磨温度 Int → 殷红沉稳度 / 结疤），与新包（树脂份 Int × 酒精比 Float → 深沉度 / 发浑）参数语义不同，并存不删。

## 4 四闸末行（自写 /tmp/w567_gates.py，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] core 纯净：12 件无平台依赖`。
- S4 包内孤儿：`[OK] 包内孤儿：顶层声明均有同包引用`（测试入口类由 runner 反射拉起，不参与包内引用核对）。
- 行预算：`[OK] 行预算：有效 1076 行 / 总 1564 行（有效档 1000–1600，超 2000 判红）`。
- 总末行原文：`W567-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / overloaded / cloudy / stuffy，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记（如越界酒精比同时发浑）时，分支优先级 clamped 在前，特征标记不在本事件重复累计。

### 反例与边界（≥3）

1. 闸门等号：2400 克 / 0.8 酒精比为严格大于，0.3 清晰度为严格小于；恰好等于闸门值不得标记 overloaded / cloudy / stuffy，已由等号边界测试锁定（A `:12`、B `:11`、C `:12`）。
2. 非有限入口：仅 B 包酒精比为 Float，NaN / 无穷大进 Failed 并计 invalid；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。
4. 浮点精度：支撑效率 / 深沉度 / 清晰度折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-4 / 1e-5 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：C 包格数钳到 ≥1，本包不涉除零；若后续把格数下限改成 0，清晰度折算与 0.3 憋闷闸门须先复核分母口径。A 包臂长、B 包树脂份同理有区间下限兜底，改动下限前须复核折算。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- `inkdragonblood2` 后缀会引出「为何有两个 dragonblood」的疑问：Model KDoc 与本报告 §3 已注明旧 W547 契约并存、不可盲目合并；旧包（纯度 Float / 研磨温度 Int → 沉稳度 / 结疤）与新包（树脂份 Int / 酒精比 Float → 深沉度 / 发浑）参数语义不同。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- B 包实际落 `core/src/main/java/io/legado/app/core/host/inkdragonblood2/`（非单 `inkdragonblood`）；后续接线 import 路径须用 `inkdragonblood2`，类型为 `Inkdragonblood2Spec` / `Inkdragonblood2State` / `Inkdragonblood2Host` / `Inkdragonblood2Stats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 承重待臂长、B 酒精比待树脂份、C 透光待格数）。Host 只暴露 `state` / `stage` / `reason` / `lastMark` / `stats` 只读属性，写入只经 `dispatch`。

新发现问题：
- [待核] 单号 W567 在 20261206 已被另一线使用（报告 `docs/写码-W567-批单-dictlookup-20261206.md`）；本单按派单沿用 W567，号段撞车需主控重新编号或并档。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfankon,inkdragonblood2,readingcancellus}/`，md5 与源件逐件一致；报告同份备份在 `/home/user/host-backup/docs/`。
- [待核] 旧 W547 三包（`shelfimpost` / `inkdragonblood` / `readingcarrel`）在 HEAD 无外部 import，疑似自包含历史包袱；本单未清理，是否退役交主控盘点。

---
域: core/host/{shelfankon,inkdragonblood2,readingcancellus}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W567 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 1

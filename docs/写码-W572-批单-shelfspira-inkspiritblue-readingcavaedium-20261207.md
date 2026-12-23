# 写码 W572 · 批单 shelfspira / inkspiritblue / readingcavaedium

## 1 范围

- 单号 W572（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 943 行、test 496 行，合计 1439 行（有效 1025，去空行与注释/KDoc）。
- 测试 45 条（A 14 / B 17 / C 14，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `shelfspira/ShelfspiraModel.kt`（72 行）：`SpiraSpec` / `SpiraState` / `SpiraEvent` / `SpiraMark` / `SpiraStage`。
2. `shelfspira/ShelfspiraHost.kt`（206 行）：螺旋状态机迁移器。
3. `shelfspira/ShelfspiraStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkspiritblue/InkspiritblueModel.kt`（72 行）：`SpiritblueSpec` / `SpiritblueState` / `InkspiritblueEvent` / `InkspiritblueMark` / `InkspiritblueStage`。
5. `inkspiritblue/InkspiritblueHost.kt`（210 行）：酒精蓝状态机迁移器。
6. `inkspiritblue/InkspiritblueStats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingcavaedium/ReadingcavaediumModel.kt`（72 行）：`CavaediumSpec` / `CavaediumState` / `ReadingcavaediumEvent` / `ReadingcavaediumMark` / `ReadingcavaediumStage`。
8. `readingcavaedium/ReadingcavaediumHost.kt`（206 行）：中庭式厅状态机迁移器。
9. `readingcavaedium/ReadingcavaediumStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfspira/ShelfspiraHostTest.kt`（155 行，14 @Test）。
11. `inkspiritblue/InkspiritblueHostTest.kt`（186 行，17 @Test）。
12. `readingcavaedium/ReadingcavaediumHostTest.kt`（155 行，14 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfspira`（螺旋 spira：圈数 × 螺距 → 张紧度 / 松弛）

- ① turns 钳到 [1, 24]，越界计 clamped：`ShelfspiraHost.kt:26`（TURNS_MIN）、`:29`（TURNS_MAX）；判定 `:107`，钳制 `:108`，计数 `:112`。
- ② pitchMm 钳到 [4, 40]，越界计 clamped：`ShelfspiraHost.kt:32`（PITCH_MIN）、`:35`（PITCH_MAX）；判定 `:133`，钳制 `:134`，计数 `:139`。
- ③ tension = min(1, 圈数/24×0.55 + (40−螺距)/36×0.45)，再钳到 [0,1]：`ShelfspiraHost.kt:41`（WEIGHT_TURNS）、`:44`（WEIGHT_PITCH）；折算 `:168` `tensionOf()`，圈数项 `:169`，螺距项 `:170`，钳制 `:172`。
- ④ pitchMm > 32 时 slack=true，计 slack：`ShelfspiraHost.kt:38`（SLACK_ABOVE）；判定 `:176` `slackOf()`，计数 `:143`；标记优先级 SLACK > CLAMPED > PLAIN `:145`。
- ⑤ 同圈数 / 螺距重复下发幂等，计 idempotent：`ShelfspiraHost.kt:102`（圈数事件）、`:128`（螺距事件）。
- ⑥ 四态 Ready / Degraded（clamped/slack）/ Empty（未设圈数）/ Failed：`ShelfspiraModel.kt:67`（Stage 枚举）；迁移 `ShelfspiraHost.kt:178` `refreshStage()`；Empty 口径 `:183`（turnsSet）；`fail()` 收口 `:195`（Int-only 不可达，见 §5）。

### B `inkspiritblue`（酒精蓝：酒精份 × 胶比 → 清澈度 / 晕散）

- ① spiritParts 钳到 [0, 16]，越界计 clamped：`InkspiritblueHost.kt:26`（SPIRIT_MIN）、`:29`（SPIRIT_MAX）；判定 `:107`，钳制 `:108`，计数 `:112`。
- ② gumRatio 钳到 [0, 1]；NaN / 无穷大校验 `:127` 落 Failed 计 INVALID；判定 `:137`，钳制 `:138`，计数 `:143`。
- ③ clarity = min(1, 酒精份/16×0.6 + (1−胶比)×0.4)，再钳到 [0,1]：`InkspiritblueHost.kt:41`（WEIGHT_SPIRIT）、`:44`（WEIGHT_GUM）；折算 `:172` `clarityOf()`，酒精份项 `:173`，胶比项 `:174`，钳制 `:176`。
- ④ gumRatio > 0.7f 时 blooming=true，计 blooming：`InkspiritblueHost.kt:38`（BLOOMING_ABOVE）；判定 `:180` `bloomingOf()`，计数 `:147`；标记优先级 BLOOMING > CLAMPED > PLAIN `:149`。
- ⑤ 同酒精份 / 胶比重复下发幂等，计 idempotent：`InkspiritblueHost.kt:102`（酒精份事件）、`:132`（胶比事件）。
- ⑥ 四态 Ready / Degraded（clamped/blooming）/ Empty（未设酒精份）/ Failed：`InkspiritblueModel.kt:67`（Stage 枚举）；迁移 `InkspiritblueHost.kt:182` `refreshStage()`；Empty 口径 `:187`（spiritSet）；非有限值 `:127` → `fail()` `:199`。

### C `readingcavaedium`（中庭式厅 cavaedium：院宽 × 顶棚率 → 明亮度 / 返潮）

- ① courtMm 钳到 [1000, 7000]，越界计 clamped：`ReadingcavaediumHost.kt:26`（COURT_MIN）、`:29`（COURT_MAX）；判定 `:107`，钳制 `:108`，计数 `:112`。
- ② roofPct 钳到 [0, 100]，越界计 clamped：`ReadingcavaediumHost.kt:32`（ROOF_MIN）、`:35`（ROOF_MAX）；判定 `:133`，钳制 `:134`，计数 `:139`。
- ③ brightness = min(1, 院宽/7000×0.5 + (100−顶棚率)/100×0.5)，再钳到 [0,1]：`ReadingcavaediumHost.kt:41`（WEIGHT_COURT）、`:44`（WEIGHT_ROOF）；折算 `:168` `brightnessOf()`，院宽项 `:169`，顶棚项 `:170`，钳制 `:172`。
- ④ roofPct > 70 时 damp=true，计 damp：`ReadingcavaediumHost.kt:38`（DAMP_ABOVE）；判定 `:176` `dampOf()`，计数 `:143`；标记优先级 DAMP > CLAMPED > PLAIN `:145`。
- ⑤ 同院宽 / 顶棚率重复下发幂等，计 idempotent：`ReadingcavaediumHost.kt:102`（院宽事件）、`:128`（顶棚率事件）。
- ⑥ 四态 Ready / Degraded（clamped/damp）/ Empty（未设院宽）/ Failed：`ReadingcavaediumModel.kt:67`（Stage 枚举）；迁移 `ReadingcavaediumHost.kt:178` `refreshStage()`；Empty 口径 `:183`（courtSet）；`fail()` 收口 `:195`（Int-only 不可达，见 §5）。

### 断言基准值（测试锁定，均已按公式复算一致）

- A：24/4 → tension 1.0（0.55+0.45=1.0）；1/40 → 0.0229（±1e-3）；12/22 → 0.5（0.275+0.225）；pitch36 松弛、32 不松弛。
- B：16/0 → clarity 1.0；0/1 → 0.0；8/0.5 → 0.5（0.3+0.2）；gum0.8 晕散、0.7 不晕散。
- C：7000/0 → brightness 1.0；1000/100 → 0.0714（±1e-3）；4000/50 → 0.5357（±1e-3，0.2857+0.25=0.5357，未写成 0.5）；roof80 返潮、70 不返潮。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfspira|inkspiritblue|readingcavaedium|spiritblue|cavaedium'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(SpiraSpec|SpiraState|ShelfspiraHost|ShelfspiraStats|SpiritblueSpec|SpiritblueState|InkspiritblueHost|InkspiritblueStats|CavaediumSpec|CavaediumState|ReadingcavaediumHost|ReadingcavaediumStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'spira|spiritblue|cavaedium'` → 无命中（exit 1）。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD | grep -iE 'Shelfspira|Inkspiritblue|Readingcavaedium'` → 无命中（exit 1）；三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfspira|inkspiritblue|readingcavaedium|spiritblue|cavaedium'` → 无命中（exit 1）。

处置：无目录冲突，无需 `2` 后缀；对照组 0。

## 4 四闸末行（`python3 data_scripts/lint-unit.py`，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] 9 个 main 文件无平台依赖`。
- S3 行预算：`[OK] 有效 1025 行 / 总 1439 行（有效档 1000–1600，1600–2000 只报不拦，超 2000 判红）`。
- 总末行原文：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / slack / blooming / damp，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记（如越界胶比同时晕散）时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。
- 拒绝优先序：第二字段事件先过 Failed 挡回、再过空态守卫（第一字段未设即 REJECTED），最后才做值校验；空态守卫先于浮点有限值校验，故 B 包酒精份未设时下发 NaN 胶比记 rejected 而非 invalid。

### 反例与边界（≥3）

1. 闸门等号：32 螺距 / 0.7 胶比 / 70 顶棚率均为严格不等号（>）；恰好等于闸门值不得标记 slack / blooming / damp，已由等号边界测试锁定（A `pitch at thirty-two stays not slack`、B `gum at seventy stays not blooming`、C `roof at seventy stays not damp`）。
2. 非有限入口：仅 B 包胶比为 Float，NaN / 正无穷进 Failed 并置 INVALID，各有一条测试（`nan gum fails the host`、`infinite gum fails the host`）；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 螺距待圈数、B 胶比待酒精份、C 顶棚率待院宽。
4. 浮点精度：张紧度 / 清澈度 / 明亮度折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-6 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 圈数 ≥1、B 酒精份 ≥0、C 院宽 ≥1000，本包不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号已在 HEAD 与远端树零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/shelfspira/`、`.../inkspiritblue/`、`.../readingcavaedium/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `SpiraSpec`/`SpiraState`/`ShelfspiraHost`/`ShelfspiraStats`、`SpiritblueSpec`/`SpiritblueState`/`InkspiritblueHost`/`InkspiritblueStats`、`CavaediumSpec`/`CavaediumState`/`ReadingcavaediumHost`/`ReadingcavaediumStats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 螺距待圈数、B 胶比待酒精份、C 顶棚率待院宽）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。
- 基准复核：9 条锁定基准值已逐条代入锁定公式复算，全部一致；C 包 4000/50 精确值 0.535714，测试按 0.5357±1e-3 断言，未采写 0.5。

新发现问题：
- [观察] A/C 为 Int-only 入参，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfspira,inkspiritblue,readingcavaedium}/`，main 与 test 件同目录并存；报告同份备份在 `/home/user/host-backup/docs/`。
- [待核] B 包空态守卫先于 NaN/Inf 校验：酒精份未设时非法胶比记 REJECTED 不记 INVALID；若主控要求「非法值优先落 Failed」，需调换 `:124` 守卫与 `:127` 有限值校验的先后并补测试。
- [待核] 同构 host 子包体量已约 800，命名近义检索成本高；本包符号在 HEAD 与远端树零命中，后续接线时须以全限定包名核对，防止误 import 近义旧包。

---
域: core/host/{shelfspira,inkspiritblue,readingcavaedium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W572 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

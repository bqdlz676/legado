# 写码 W576 · 批单 shelfabacus2 / inklampblack2 / readingtriclinium

## 1 范围

- 单号 W576（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 964 行、test 496 行，合计 1460 行（有效 1036，去空行与注释/KDoc）。
- 测试 45 条（A 14 / B 17 / C 14，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言（无 `assertTrue(true)` / `assertFalse(false)` / `assertNull`）。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `shelfabacus2/Shelfabacus2Model.kt`（72 行）：`Abacus2Spec` / `Abacus2State` / `Shelfabacus2Event` / `Shelfabacus2Mark` / `Shelfabacus2Stage`。
2. `shelfabacus2/Shelfabacus2Host.kt`（214 行）：算盘板状态机迁移器。
3. `shelfabacus2/Shelfabacus2Stats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inklampblack2/Inklampblack2Model.kt`（72 行）：`Lampblack2Spec` / `Lampblack2State` / `Inklampblack2Event` / `Inklampblack2Mark` / `Inklampblack2Stage`。
5. `inklampblack2/Inklampblack2Host.kt`（215 行）：灯黑状态机迁移器。
6. `inklampblack2/Inklampblack2Stats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingtriclinium/ReadingtricliniumModel.kt`（72 行）：`TricliniumSpec` / `TricliniumState` / `ReadingtricliniumEvent` / `ReadingtricliniumMark` / `ReadingtricliniumStage`。
8. `readingtriclinium/ReadingtricliniumHost.kt`（214 行）：三榻厅状态机迁移器。
9. `readingtriclinium/ReadingtricliniumStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfabacus2/Shelfabacus2HostTest.kt`（155 行，14 @Test）。
11. `inklampblack2/Inklampblack2HostTest.kt`（186 行，17 @Test）。
12. `readingtriclinium/ReadingtricliniumHostTest.kt`（155 行，14 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfabacus2`（算盘板 abacus2：盘面宽 × 格数 → 铺展度 / 稀疏）

- ① panelMm 钳到 [100, 900]，越界计 clamped：`Shelfabacus2Host.kt:26`（PANEL_MIN）、`:29`（PANEL_MAX）；判定 `:113`，钳制 `:114`，计数 `:118`。
- ② coffers 钳到 [1, 9]，越界计 clamped：`Shelfabacus2Host.kt:32`（COFFER_MIN）、`:35`（COFFER_MAX）；判定 `:139`，钳制 `:140`，计数 `:144`。
- ③ spread = min(1, 盘面宽/900×0.5 + 格数/9×0.5)，再钳到 [0,1]：`Shelfabacus2Host.kt:41`（WEIGHT_PANEL）、`:44`（WEIGHT_COFFER）；满额 `:47`（PANEL_DENOM）、`:50`（COFFER_DENOM）；折算 `:173` `spreadOf()`，盘面项 `:177`，格数项 `:178`，钳制 `:180`。
- ④ coffers < 3 时 gappy=true，计 gappy（3 不判）：`Shelfabacus2Host.kt:38`（GAPPY_BELOW）；判定 `:184` `gappyOf()`，计数 `:148`；标记优先级 GAPPY > CLAMPED > PLAIN（onSetCoffers when 分支 `:151`）。
- ⑤ 同盘面宽 / 格数重复下发幂等，计 idempotent：`Shelfabacus2Host.kt:107`（盘面事件）、`:133`（格数事件）。
- ⑥ 四态 Ready / Degraded（clamped/gappy）/ Empty（未设盘面）/ Failed：`Shelfabacus2Model.kt:67`（Stage 枚举）；迁移 `Shelfabacus2Host.kt:186` `refreshStage()`；Empty 口径 `:191`（panelSet）；`fail()` 收口 `:203`（Int-only 不可达，见 §5）。

### B `inklampblack2`（灯黑 lamp black2：烟炱份 × 油比 → 黑密度 / 偏褐）

- ① sootParts 钳到 [0, 20]，越界计 clamped：`Inklampblack2Host.kt:26`（SOOT_MIN）、`:29`（SOOT_MAX）；判定 `:110`，钳制 `:111`，计数 `:115`。
- ② oilRatio 钳到 [0, 1]；NaN / 无穷大校验 `:130` 落 Failed 计 INVALID；空态守卫 `:127` 先于有限值校验；判定 `:140`，钳制 `:141`，计数 `:145`。
- ③ density = min(1, 烟炱份/20×0.8 + 油比×0.2)，再钳到 [0,1]：`Inklampblack2Host.kt:41`（WEIGHT_SOOT）、`:44`（WEIGHT_OIL）；满额 `:47`（SOOT_DENOM）；折算 `:174` `densityOf()`，烟炱项 `:178`，油比项 `:179`，钳制 `:181`。
- ④ oilRatio > 0.5f 时 brownish=true，计 brownish（0.5 不判）：`Inklampblack2Host.kt:38`（BROWNISH_ABOVE）；判定 `:185` `brownishOf()`，计数 `:149`；标记优先级 BROWNISH > CLAMPED > PLAIN（onSetOil when 分支 `:152`）。
- ⑤ 同烟炱份 / 油比重复下发幂等，计 idempotent：`Inklampblack2Host.kt:104`（烟炱事件）、`:134`（油比事件）。
- ⑥ 四态 Ready / Degraded（clamped/brownish）/ Empty（未设烟炱份）/ Failed：`Inklampblack2Model.kt:67`（Stage 枚举）；迁移 `Inklampblack2Host.kt:187` `refreshStage()`；Empty 口径 `:192`（sootSet）；非有限值 `:130` → `fail()` `:204`。

### C `readingtriclinium`（三榻厅 triclinium：榻数 × 灯距 → 闲谈氛围 / 昏暗）

- ① couches 钳到 [1, 9]，越界计 clamped：`ReadingtricliniumHost.kt:26`（COUCH_MIN）、`:29`（COUCH_MAX）；判定 `:113`，钳制 `:114`，计数 `:118`。
- ② lampMm 钳到 [200, 1600]，越界计 clamped：`ReadingtricliniumHost.kt:32`（LAMP_MIN）、`:35`（LAMP_MAX）；判定 `:139`，钳制 `:140`，计数 `:144`。
- ③ conviviality = min(1, 榻数/9×0.45 + 灯距/1600×0.55)，再钳到 [0,1]：`ReadingtricliniumHost.kt:41`（WEIGHT_COUCH）、`:44`（WEIGHT_LAMP）；满额 `:47`（COUCH_DENOM）、`:50`（LAMP_DENOM）；折算 `:173` `convivialityOf()`，榻数项 `:177`，灯距项 `:178`，钳制 `:180`。
- ④ lampMm < 400 时 dim=true，计 dim（400 不判）：`ReadingtricliniumHost.kt:38`（DIM_BELOW）；判定 `:184` `dimOf()`，计数 `:148`；标记优先级 DIM > CLAMPED > PLAIN（onSetLamp when 分支 `:151`）。
- ⑤ 同榻数 / 灯距重复下发幂等，计 idempotent：`ReadingtricliniumHost.kt:107`（榻数事件）、`:133`（灯距事件）。
- ⑥ 四态 Ready / Degraded（clamped/dim）/ Empty（未设榻数）/ Failed：`ReadingtricliniumModel.kt:67`（Stage 枚举）；迁移 `ReadingtricliniumHost.kt:186` `refreshStage()`；Empty 口径 `:191`（couchesSet）；`fail()` 收口 `:203`（Int-only 不可达，见 §5）。

### 断言基准值（测试锁定，均已按公式复算一致）

- A：900/9 → spread 1.0（0.5+0.5=1.0）；100/1 → 0.1111（±1e-3）；450/4 → 0.4722（±1e-3，0.25+0.2222=0.4722）；coffers2 稀、3 不稀。
- B：20/1 → density 1.0；0/0 → 0.0；10/0.5 → 0.5（0.4+0.1）；oil0.6 褐、0.5 不褐。
- C：9/1600 → conviviality 1.0（0.45+0.55=1.0）；1/200 → 0.1188（±1e-3，0.05+0.06875=0.11875）；5/900 → 0.5594（±1e-3，0.25+0.309375=0.559375，未写成 0.5）；lamp300 暗、400 不暗。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfabacus2|inklampblack2|readingtriclinium|abacus2|lampblack2|triclinium'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(Abacus2Spec|Abacus2State|Shelfabacus2Host|Shelfabacus2Stats|Lampblack2Spec|Lampblack2State|Inklampblack2Host|Inklampblack2Stats|TricliniumSpec|TricliniumState|ReadingtricliniumHost|ReadingtricliniumStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'abacus|lampblack|triclinium'` → 仅命中既有未加后缀的 `shelfabacus/`、`inklampblack/` 旧包及其旧 docs（本包类型名一律带 `2` 避让）；无 triclinium 近义命中。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD | grep -iE 'Shelfabacus2|Inklampblack2|Readingtriclinium'` → 无命中（exit 1）；三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfabacus2|inklampblack2|readingtriclinium|abacus2|lampblack2|triclinium'` → 无命中（exit 1）。

处置：无目录冲突；`2` 后缀为避让既有 `shelfabacus` / `inklampblack` 旧包；对照组 0。

## 4 四闸末行（`python3 data_scripts/lint-unit.py`，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] core 纯净：9 个 main 文件无平台依赖`。
- S3 行预算：`[OK] 行预算：有效 1036 行 / 总 1460 行（有效档 1000–1600，1600–2000 只报不拦，超 2000 判红）`。
- 总末行原文：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / gappy / brownish / dim，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。
- 拒绝优先序：第二字段事件先过 Failed 挡回、再过空态守卫（第一字段未设即 REJECTED），最后才做值校验；空态守卫先于浮点有限值校验，故 B 包烟炱份未设时下发 NaN 油比记 rejected 而非 invalid。

### 反例与边界（≥3）

1. 闸门等号：coffers 3 / oil 0.5f / lamp 400 均为严格不等号（< 与 >）；恰好等于闸门值不得标记 gappy / brownish / dim，已由等号边界测试锁定（A `three coffers stays not gappy`、B `oil at fifty stays not brownish`、C `lamp at four hundred stays not dim`）。
2. 非有限入口：仅 B 包油比为 Float，NaN / 正无穷进 Failed 并置 INVALID，各有一条测试（`nan oil fails the host`、`infinite oil fails the host`）；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 格数待盘面、B 油比待烟炱份、C 灯距待榻数。
4. 浮点精度：铺展度 / 黑密度 / 闲谈氛围折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-6 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 格数 ≥1、B 烟炱份 ≥0、C 榻数 ≥1，本包不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号已在 HEAD 与远端树零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包（尤其既有 `shelfabacus` / `inklampblack`）。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/shelfabacus2/`、`.../inklampblack2/`、`.../readingtriclinium/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `Abacus2Spec`/`Abacus2State`/`Shelfabacus2Host`/`Shelfabacus2Stats`、`Lampblack2Spec`/`Lampblack2State`/`Inklampblack2Host`/`Inklampblack2Stats`、`TricliniumSpec`/`TricliniumState`/`ReadingtricliniumHost`/`ReadingtricliniumStats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 格数待盘面、B 油比待烟炱份、C 灯距待榻数）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。
- 基准复核：9 条锁定基准值已逐条代入锁定公式复算，全部一致；C 包 5/900 精确值 0.559375，测试按 0.5594±1e-3 断言，未采写 0.5。
- 逐包备份：12 件已 `cp -r` 到 `/home/user/host-backup/{shelfabacus2,inklampblack2,readingtriclinium}/{main,test}/`；本报告同份备份在 `/home/user/host-backup/docs/`。

新发现问题：
- [观察] A/C 为 Int-only 入参，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单三包已逐包备份到 host-backup，main 与 test 件同目录并存。
- [待核] B 包空态守卫先于 NaN/Inf 校验：烟炱份未设时非法油比记 REJECTED 不记 INVALID；若主控要求「非法值优先落 Failed」，需调换 `:127` 守卫与 `:130` 有限值校验的先后并补测试。
- [待核] 同构 host 子包体量已约 800，命名近义检索成本高；本包符号在 HEAD 与远端树零命中，后续接线时须以全限定包名核对，防止误 import 既有 `shelfabacus` / `inklampblack` 近义旧包。

---
域: core/host/{shelfabacus2,inklampblack2,readingtriclinium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W576 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

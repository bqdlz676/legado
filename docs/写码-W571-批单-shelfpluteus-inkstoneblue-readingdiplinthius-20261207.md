# 写码 W571 · 批单 shelfpluteus / inkstoneblue / readingdiplinthius

## 1 范围

- 单号 W571（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 966 行、test 488 行，合计 1454 行（有效 1024，去空行与注释/KDoc）。
- 测试 45 条（A 14 / B 17 / C 14，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `shelfpluteus/ShelfpluteusModel.kt`（72 行）：`PluteusSpec` / `PluteusState` / `PluteusEvent` / `PluteusMark` / `PluteusStage`。
2. `shelfpluteus/ShelfpluteusHost.kt`（216 行）：托板状态机迁移器。
3. `shelfpluteus/ShelfpluteusStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkstoneblue/InkstoneblueModel.kt`（72 行）：`StoneblueSpec` / `StoneblueState` / `InkstoneblueEvent` / `InkstoneblueMark` / `InkstoneblueStage`。
5. `inkstoneblue/InkstoneblueHost.kt`（213 行）：石青配色状态机迁移器。
6. `inkstoneblue/InkstoneblueStats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingdiplinthius/ReadingdiplinthiusModel.kt`（72 行）：`DiplinthiusSpec` / `DiplinthiusState` / `ReadingdiplinthiusEvent` / `ReadingdiplinthiusMark` / `ReadingdiplinthiusStage`。
8. `readingdiplinthius/ReadingdiplinthiusHost.kt`（216 行）：双砖道状态机迁移器。
9. `readingdiplinthius/ReadingdiplinthiusStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfpluteus/ShelfpluteusHostTest.kt`（152 行，14 @Test）。
11. `inkstoneblue/InkstoneblueHostTest.kt`（182 行，17 @Test）。
12. `readingdiplinthius/ReadingdiplinthiusHostTest.kt`（154 行，14 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfpluteus`（托板 pluteus：板长 × 托架数 → 刚度 / 下弯）

- ① shelfMm 钳到 [200, 1600]，越界计 clamped：`ShelfpluteusHost.kt:26`（SHELF_MIN）、`:29`（SHELF_MAX）；判定 `:116`，钳制 `:117`，计数 `:122`。
- ② brackets 钳到 [2, 8]，越界计 clamped：`ShelfpluteusHost.kt:32`（BRACKET_MIN）、`:35`（BRACKET_MAX）；判定 `:151`，钳制 `:152`，计数 `:156`。
- ③ rigidity = min(1, (1600−板长)/1400×0.6 + 托架/8×0.4)，再钳到 [0,1]：`ShelfpluteusHost.kt:41`（WEIGHT_SHELF）、`:44`（WEIGHT_BRACKET）；折算 `:177` `rigidityOf()`，板长项 `:179`，托架项 `:180`，钳制 `:182`。
- ④ shelfMm > 1200 时 sagging=true，计 sagging：`ShelfpluteusHost.kt:38`（SAGGING_ABOVE）；判定 `:185` `saggingOf()`，计数 `:126`；标记优先级 SAGGING > CLAMPED > PLAIN `:128`。
- ⑤ 同板长 / 托架数重复下发幂等，计 idempotent：`ShelfpluteusHost.kt:111`（板长事件）、`:146`（托架事件）。
- ⑥ 四态 Ready / Degraded（clamped/sagging）/ Empty（未设板长）/ Failed：`ShelfpluteusModel.kt:67`（Stage 枚举）；迁移 `ShelfpluteusHost.kt:187` `refreshStage()`；Empty 口径 `:191`（shelfSet）；`fail()` 收口 `:205`（Int-only 不可达，见 §5）。

### B `inkstoneblue`（石青 stone blue：石青份 × 胶比 → 冷调深度 / 颗粒）

- ① azuriteParts 钳到 [0, 14]，越界计 clamped：`InkstoneblueHost.kt:26`（AZURITE_MIN）、`:29`（AZURITE_MAX）；判定 `:110`，钳制 `:111`，计数 `:115`。
- ② binderRatio 钳到 [0, 1]；NaN / 无穷大校验 `:128` 落 Failed 计 INVALID；判定 `:140`，钳制 `:141`，计数 `:146`。
- ③ coolness = min(1, 石青份/14×0.65 + (1−胶比)×0.35)，再钳到 [0,1]：`InkstoneblueHost.kt:41`（WEIGHT_AZURITE）、`:44`（WEIGHT_BINDER）；折算 `:175` `coolnessOf()`，石青份项 `:179`，胶比项 `:180`，钳制 `:182`。
- ④ binderRatio < 0.18f 时 granulating=true，计 granulating：`InkstoneblueHost.kt:38`（GRANULATING_BELOW）；判定 `:183` `granulatingOf()`，计数 `:150`；标记优先级 GRANULATING > CLAMPED > PLAIN `:153`。
- ⑤ 同石青份 / 胶比重复下发幂等，计 idempotent：`InkstoneblueHost.kt:105`（石青份事件）、`:135`（胶比事件）。
- ⑥ 四态 Ready / Degraded（clamped/granulating）/ Empty（未设石青份）/ Failed：`InkstoneblueModel.kt:67`（Stage 枚举）；迁移 `InkstoneblueHost.kt:185` `refreshStage()`；Empty 口径 `:190`（azuriteSet）；非有限值 `:128` → `fail()` `:202`。

### C `readingdiplinthius`（双砖道 diplinthius：排数 × 过道宽 → 人流顺畅度 / 拥挤）

- ① rows 钳到 [1, 10]，越界计 clamped：`ReadingdiplinthiusHost.kt:26`（ROW_MIN）、`:29`（ROW_MAX）；判定 `:116`，钳制 `:117`，计数 `:121`。
- ② aisleMm 钳到 [500, 2400]，越界计 clamped：`ReadingdiplinthiusHost.kt:32`（AISLE_MIN）、`:35`（AISLE_MAX）；判定 `:142`，钳制 `:143`，计数 `:148`。
- ③ flow = min(1, 过道/2400×0.7 + (10−排数)/9×0.3)，再钳到 [0,1]：`ReadingdiplinthiusHost.kt:41`（WEIGHT_AISLE）、`:44`（WEIGHT_ROW）；折算 `:177` `flowOf()`，过道项 `:179`，排数项 `:180`，钳制 `:182`。
- ④ aisleMm < 800 时 jostling=true，计 jostling：`ReadingdiplinthiusHost.kt:38`（JOSTLING_BELOW）；判定 `:185` `jostlingOf()`，计数 `:152`；标记优先级 JOSTLING > CLAMPED > PLAIN `:155`。
- ⑤ 同排数 / 过道宽重复下发幂等，计 idempotent：`ReadingdiplinthiusHost.kt:111`（排数事件）、`:137`（过道事件）。
- ⑥ 四态 Ready / Degraded（clamped/jostling）/ Empty（未设排数）/ Failed：`ReadingdiplinthiusModel.kt:67`（Stage 枚举）；迁移 `ReadingdiplinthiusHost.kt:187` `refreshStage()`；Empty 口径 `:191`（rowsSet）；`fail()` 收口 `:205`（Int-only 不可达，见 §5）。

### 断言基准值（测试锁定）

- A：1600/8 → rigidity 0.4；200/8 → 1（封顶截平）；900/5 → 0.55；shelf1300 下弯、1200 不下弯。
- B：14/0 → coolness 1（封顶截平）；0/1 → 0；7/0.5 → 0.5（±1e-4）；binder0.1 颗粒、0.18 不颗粒。
- C：2400/1 → flow 1（0.7+0.3）；500/10 → 公式折算 0.1458（±1e-3，基准标签冲突见 §7）；1450/5 → 0.5896（±1e-3）；aisle700 拥挤、800 不拥挤。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'pluteus|inkstoneblue|stoneblue|diplinthius|diplinth'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(PluteusSpec|PluteusState|ShelfpluteusHost|ShelfpluteusStats|StoneblueSpec|StoneblueState|InkstoneblueHost|InkstoneblueStats|DiplinthiusSpec|DiplinthiusState|ReadingdiplinthiusHost|ReadingdiplinthiusStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'pluteus|stoneblue|diplinth'` → 无命中（exit 1）。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD` 全量比对，三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'pluteus|inkstoneblue|stoneblue|diplinthius|diplinth'` → 无命中（exit 1）。

处置：无目录冲突，无需 `2` 后缀；对照组 0。

## 4 四闸末行（`python3 data_scripts/lint-unit.py`，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] 9 个 main 文件无平台依赖`。
- S3 行预算：`[OK] 有效 1024 行 / 总 1454 行（有效档 1000–1600，1600–2000 只报不拦，超 2000 判红）`。
- 总末行原文：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / sagging / granulating / jostling，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记（如越界胶比同时颗粒）时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。

### 反例与边界（≥3）

1. 闸门等号：1200 板长 / 0.18 胶比 / 800 过道宽均为严格不等号（>、<）；恰好等于闸门值不得标记 sagging / granulating / jostling，已由等号边界测试锁定（A `shelf1200 不弯`、B `binder0.18 不颗粒`、C `aisle800 不挤`）。
2. 非有限入口：仅 B 包胶比为 Float，NaN / 无穷大进 Failed 并置 INVALID，各有一条测试（`nan binder fails the host`、`infinite binder fails the host`）；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 托架待板长、B 胶比待石青份、C 过道待排数。
4. 浮点精度：刚度 / 冷调深度 / 顺畅度折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-4 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 托架 ≥2、B 石青份 ≥0、C 排数 ≥1，本包不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号已在 HEAD 与远端树零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/shelfpluteus/`、`.../inkstoneblue/`、`.../readingdiplinthius/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `PluteusSpec`/`PluteusState`/`ShelfpluteusHost`/`ShelfpluteusStats`、`StoneblueSpec`/`StoneblueState`/`InkstoneblueHost`/`InkstoneblueStats`、`DiplinthiusSpec`/`DiplinthiusState`/`ReadingdiplinthiusHost`/`ReadingdiplinthiusStats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 托架待板长、B 胶比待石青份、C 过道待排数）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。

新发现问题：
- [待核] C 包基准标签与锁定公式存在一处口径冲突：派单基准「500/10→0.2083」代入锁定公式 `flow = min(1, 500/2400×0.7 + (10−10)/9×0.3)` 得 0.145833，不为 0.2083；同一公式与另两条基准（2400/1→1、1450/5→0.5896）完全自洽。本单按锁定公式落码，测试锁 0.1458±1e-3；基准 0.2083 疑为未加权板长分数（500/2400）的笔误，需主控仲裁是否修订基准或公式。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfpluteus,inkstoneblue,readingdiplinthius}/`，main 与 test 件同目录并存；报告同份备份在 `/home/user/host-backup/docs/`。
- [观察] A/C 为 Int-only 入参，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [待核] 同构 host 子包体量已约 800，命名近义检索成本高；本包符号在 HEAD 与远端树零命中，后续接线时须以全限定包名核对，防止误 import 近义旧包。

---
域: core/host/{shelfpluteus,inkstoneblue,readingdiplinthius}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W571 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

# 写码 W569 · 批单 shelfbaculus / inkweld2 / readingpergula2

## 1 范围

- 单号 W569（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；主代码 969 行、测试 488 行，合计 1457 行（有效 1263，去空行与注释/KDoc）。
- 测试 45 条（A 14 / B 17 / C 14，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言。
- 纯 Kotlin 标准库（`minOf` 等 stdlib 比较函数）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；包间互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。
- 目录落位：B 包目标 `inkweld` 已被旧契约占用，落 `inkweld2/`，类型名一律带 2 后缀；C 包目标 `readingpergula` 已被旧契约占用，落 `readingpergula2/`，类型名一律带 2 后缀；旧件未改未删。

### 件清单

生产件（main）：
1. `shelfbaculus/ShelfbaculusModel.kt`（72 行）：`BaculusSpec` / `BaculusState` / `BaculusEvent` / `BaculusMark` / `BaculusStage`。
2. `shelfbaculus/ShelfbaculusHost.kt`（214 行）：撑杆状态机迁移器。
3. `shelfbaculus/ShelfbaculusStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkweld2/Inkweld2Model.kt`（74 行）：`Inkweld2Spec` / `Inkweld2State` / `Inkweld2Event` / `Inkweld2Mark` / `Inkweld2Stage`。
5. `inkweld2/Inkweld2Host.kt`（216 行）：焊色状态机迁移器。
6. `inkweld2/Inkweld2Stats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingpergula2/Readingpergula2Model.kt`（74 行）：`Pergula2Spec` / `Pergula2State` / `Readingpergula2Event` / `Readingpergula2Mark` / `Readingpergula2Stage`。
8. `readingpergula2/Readingpergula2Host.kt`（214 行）：凉棚状态机迁移器。
9. `readingpergula2/Readingpergula2Stats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfbaculus/ShelfbaculusHostTest.kt`（154 行，14 @Test）。
11. `inkweld2/Inkweld2HostTest.kt`（181 行，17 @Test）。
12. `readingpergula2/Readingpergula2HostTest.kt`（153 行，14 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfbaculus`（撑杆 baculus：杆长 × 插槽数 → 夹持度 / 松脱）

- ① rodMm 钳到 [200, 1200]，越界计 clamped：`ShelfbaculusHost.kt:26`（ROD_MIN）、`:29`（ROD_MAX）；判定 `:113`，钳制 `:114`，计数 `:118`。
- ② sockets 钳到 [1, 6]，越界计 clamped：`ShelfbaculusHost.kt:32`（SOCK_MIN）、`:35`（SOCK_MAX）；判定 `:147`，钳制 `:148`，计数 `:152`。
- ③ grip = min(1, (1200−杆长)/1000×0.5 + 插槽/6×0.5)，再钳到 [0,1]：`ShelfbaculusHost.kt:41`（WEIGHT_ROD）、`:44`（WEIGHT_SOCK）；折算 `:173` `gripOf()`，杆长项 `:177`，插槽项 `:178`，钳制 `:180`。
- ④ rodMm > 900 时 loose=true，计 loose：`ShelfbaculusHost.kt:38`（LOOSE_ABOVE）；判定 `:184` `looseOf()`，计数 `:122`；标记优先级 LOOSE > CLAMPED > PLAIN `:124`。
- ⑤ 同杆长同插槽幂等，计 idempotent：`ShelfbaculusHost.kt:108`（杆长事件）、`:142`（插槽事件）。
- ⑥ 四态 Ready / Degraded（clamped/loose）/ Empty（未设杆长）/ Failed：`ShelfbaculusModel.kt:67`（Stage 枚举）；迁移 `ShelfbaculusHost.kt:186` `refreshStage()`；Empty 口径 `:191`（rodSet）；`fail()` 收口 `:203`（Int-only 不可达，见 §5）。

### B `inkweld2`（焊色 weld：赭份 × 油比 → 漆膜厚实度 / 发黏）

- ① ochreParts 钳到 [0, 16]，越界计 clamped：`Inkweld2Host.kt:26`（OCHRE_MIN）、`:29`（OCHRE_MAX）；判定 `:110`，钳制 `:111`，计数 `:115`。
- ② oilRatio 钳到 [0, 1]；NaN/Inf 校验 `:127`；判定 `:140`，钳制 `:141`，计数 `:146`。
- ③ body = min(1, 赭份/16×0.6 + 油比×0.4)，再钳到 [0,1]：`Inkweld2Host.kt:41`（WEIGHT_OCHRE）、`:44`（WEIGHT_OIL）；折算 `:175` `bodyOf()`，赭份项 `:179`，油比项 `:180`，钳制 `:182`。
- ④ oilRatio > 0.85f 时 gummy=true，计 gummy：`Inkweld2Host.kt:38`（GUMMY_ABOVE）；判定 `:186` `gummyOf()`，计数 `:150`；标记优先级 GUMMY > CLAMPED > PLAIN `:153`。
- ⑤ 同赭份同油比幂等，计 idempotent：`Inkweld2Host.kt:105`（赭份事件）、`:135`（油比事件）。
- ⑥ 四态 Ready / Degraded（clamped/gummy）/ Empty（未设赭份）/ Failed：`Inkweld2Model.kt:69`（Stage 枚举）；迁移 `Inkweld2Host.kt:188` `refreshStage()`；Empty 口径 `:193`（ochreSet）；非有限值 `:127` → `fail()` `:205`。

### C `readingpergula2`（凉棚 pergula：间数 × 帆布覆盖率 → 遮阴度 / 下坠）

- ① bays 钳到 [1, 8]，越界计 clamped：`Readingpergula2Host.kt:26`（BAY_MIN）、`:29`（BAY_MAX）；判定 `:113`，钳制 `:114`，计数 `:118`。
- ② canvasPct 钳到 [0, 100]，越界计 clamped：`Readingpergula2Host.kt:32`（CANVAS_MIN）、`:35`（CANVAS_MAX）；判定 `:147`，钳制 `:148`，计数 `:152`。
- ③ shade = min(1, 帆布/100×0.7 + 间数/8×0.3)，再钳到 [0,1]：`Readingpergula2Host.kt:41`（WEIGHT_CANVAS）、`:44`（WEIGHT_BAY）；折算 `:173` `shadeOf()`，帆布项 `:177`，间数项 `:178`，钳制 `:180`。
- ④ bays > 6 时 sagging=true，计 sagging：`Readingpergula2Host.kt:38`（SAGGING_ABOVE）；判定 `:184` `saggingOf()`，计数 `:122`；标记优先级 SAGGING > CLAMPED > PLAIN `:124`。
- ⑤ 同间数同覆盖率幂等，计 idempotent：`Readingpergula2Host.kt:108`（间数事件）、`:142`（覆盖率事件）。
- ⑥ 四态 Ready / Degraded（clamped/sagging）/ Empty（未设间数）/ Failed：`Readingpergula2Model.kt:69`（Stage 枚举）；迁移 `Readingpergula2Host.kt:186` `refreshStage()`；Empty 口径 `:191`（baysSet）；`fail()` 收口 `:203`（Int-only 不可达，见 §5）。

### 断言基准值（测试锁定）

- A：200/6 → grip 1（封顶截平，公式 `gripOf()` 满额案例）；200/1 → 0.5833（±1e-3）；700/3 → 0.5；rod950 松脱、rod900 不松脱。
- B：16/0 → body 0.6；0/1 → body 0.4；8/0.5 → 0.5（±1e-4）；oil0.9 发黏、oil0.85 不黏。
- C：8/100 → shade 1；1/0 → 0.0375（±1e-4）；4/50 → 0.5；bays7 下坠、bays6 不下坠。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfbaculus|baculus|inkweld2|readingpergula2|pergula2'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(BaculusSpec|BaculusState|ShelfbaculusHost|ShelfbaculusStats|Inkweld2Spec|Inkweld2State|Inkweld2Host|Inkweld2Stats|Pergula2Spec|Pergula2State|Readingpergula2Host|Readingpergula2Stats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'weld|pergula|baculus'` → 仅旧 `inkweld/`（3 代码件 + 1 测试件）、旧 `readingpergula/`（3 代码件 + 1 测试件）及 3 份 docs 记载；无 baculus / pergula2 / inkweld2 近义件。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD` 全量比对，三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfbaculus|inkweld2|readingpergula2|pergula2|baculus'` → 无命中（exit 1）。

处置：B/C 目录冲突已按 §1 迂回落 `inkweld2/`、`readingpergula2/`；对照组 = 旧 `inkweld`（木犀草量 Float × 明矾比 Float → 澄黄明亮 / 沉淀）与旧 `readingpergula`（柱间距 Int × 跨度 Float → 旧契约口径），与新包参数语义不同，并存不删。

## 4 四闸末行（自写 /tmp/w569_gates.py，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] 12 件无平台依赖`。
- S4 包内孤儿：`[OK] 顶层声明均有同包引用`（测试入口类由 runner 反射拉起，不参与包内引用核对）。
- 行预算：`[OK] 有效 1263 行 / 总 1457 行（有效档 1000–1600，超 2000 判红）`。
- 总末行原文：`W569-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / loose / gummy / sagging，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记（如越界油比同时发黏）时，分支优先级 clamped 在前，特征标记不在本事件重复累计。

### 反例与边界（≥3）

1. 闸门等号：900 杆长 / 0.85 油比 / 6 间数均为严格大于；恰好等于闸门值不得标记 loose / gummy / sagging，已由等号边界测试锁定（A `rod900 不松`、B `oil0.85 不黏`、C `bays6 不垂`）。
2. 非有限入口：仅 B 包油比为 Float，NaN / 无穷大进 Failed 并置 INVALID，各有一条测试（`nan oil fails the host`、`infinite oil fails the host`）；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 插槽待杆长、B 油比待赭份、C 帆布待间数。
4. 浮点精度：夹持度 / 厚实度 / 遮阴度折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-4 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 插槽 ≥1、C 间数 ≥1，本包不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。A 杆长、B 赭份同理有区间下限兜底，改动下限前须复核折算。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- `inkweld2` / `readingpergula2` 后缀会引出「为何有两个 weld / pergula」的疑问：Model KDoc 与本报告 §3 已注明旧契约并存、不可盲目合并；旧包参数语义与新包不同。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- B 包实际落 `core/src/main/java/io/legado/app/core/host/inkweld2/`（非单 `inkweld`）；C 包落 `readingpergula2/`（非单 `readingpergula`）；后续接线 import 路径须带 2 后缀，类型分别为 `Inkweld2Spec`/`Inkweld2State`/`Inkweld2Host`/`Inkweld2Stats`、`Pergula2Spec`/`Pergula2State`/`Readingpergula2Host`/`Readingpergula2Stats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 插槽待杆长、B 油比待赭份、C 帆布待间数）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。

新发现问题：
- [待核] A 包基准标签与锁定公式存在一处口径冲突：派单基准「1200/6→1（截平）」代入公式 `min(1, (1200−1200)/1000×0.5 + 6/6×0.5)` 得 0.5，不为 1；同一公式与另两条基准（200/1→0.5833、700/3→0.5）完全自洽。本单按锁定公式落码，公式下封顶满额案例为 200/6→1.0；基准「1200/6→1」的标签疑为笔误，需主控仲裁是否应改为 200/6 或修订公式。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfbaculus,inkweld2,readingpergula2}/`，main 与 test 件 md5 与源件逐件一致；报告同份备份在 `/home/user/host-backup/docs/`。
- [待核] 旧 `inkweld` / `readingpergula` 两包在 HEAD 无外部 import，疑似自包含历史包袱；本单未清理，是否退役交主控盘点。
- [观察] A/C 为 Int-only 入参，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。

---
域: core/host/{shelfbaculus,inkweld2,readingpergula2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W569 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 2

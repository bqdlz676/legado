# 写码 W574 · 批单 shelfmutulus / inksoldierred / readingapodyterium

## 1 范围

- 单号 W574（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 965 行、test 496 行，合计 1461 行（有效 1037，去空行与注释/KDoc）。
- 测试 45 条（A 14 / B 17 / C 14，每包 ≥11）；判废 0；无 `@Ignore`、无占位断言（无 `assertTrue(true)` / `assertFalse(false)` / `assertNull`）。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `shelfmutulus/ShelfmutulusModel.kt`（72 行）：`MutulusSpec` / `MutulusState` / `MutulusEvent` / `MutulusMark` / `MutulusStage`。
2. `shelfmutulus/ShelfmutulusHost.kt`（214 行）：托块状态机迁移器。
3. `shelfmutulus/ShelfmutulusStats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inksoldierred/InksoldierredModel.kt`（72 行）：`SoldierredSpec` / `SoldierredState` / `SoldierredEvent` / `SoldierredMark` / `SoldierredStage`。
5. `inksoldierred/InksoldierredHost.kt`（216 行）：军服红状态机迁移器。
6. `inksoldierred/InksoldierredStats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingapodyterium/ReadingapodyteriumModel.kt`（72 行）：`ApodyteriumSpec` / `ApodyteriumState` / `ApodyteriumEvent` / `ApodyteriumMark` / `ApodyteriumStage`。
8. `readingapodyterium/ReadingapodyteriumHost.kt`（214 行）：更衣室状态机迁移器。
9. `readingapodyterium/ReadingapodyteriumStats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfmutulus/ShelfmutulusHostTest.kt`（155 行，14 @Test）。
11. `inksoldierred/InksoldierredHostTest.kt`（186 行，17 @Test）。
12. `readingapodyterium/ReadingapodyteriumHostTest.kt`（155 行，14 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfmutulus`（托块 mutulus：块长 × 栓数 → 承接度 / 松动）

- ① blockMm 钳到 [30, 240]，越界计 clamped：`ShelfmutulusHost.kt:26`（BLOCK_MIN）、`:29`（BLOCK_MAX）；判定 `:113`，钳制 `:114`，计数 `:118`。
- ② pegs 钳到 [1, 4]，越界计 clamped：`ShelfmutulusHost.kt:32`（PEG_MIN）、`:35`（PEG_MAX）；判定 `:139`，钳制 `:140`，计数 `:144`。
- ③ hold = min(1, 块长/240×0.5 + 栓数/4×0.5)，再钳到 [0,1]：`ShelfmutulusHost.kt:41`（WEIGHT_BLOCK）、`:44`（WEIGHT_PEGS）；折算 `:173` `holdOf()`，块长项 `:177`，栓数项 `:178`，钳制 `:180`。
- ④ pegs < 2 时 loose=true，计 loose（2 不判）：`ShelfmutulusHost.kt:38`（LOOSE_BELOW）；判定 `:184` `looseOf()`，计数 `:148`；标记优先级 LOOSE > CLAMPED > PLAIN（onSetPegs when 分支 `:151`）。
- ⑤ 同块长 / 栓数重复下发幂等，计 idempotent：`ShelfmutulusHost.kt:108`（块长事件）、`:134`（栓数事件）。
- ⑥ 四态 Ready / Degraded（clamped/loose）/ Empty（未设块长）/ Failed：`ShelfmutulusModel.kt:67`（Stage 枚举）；迁移 `ShelfmutulusHost.kt:186` `refreshStage()`；Empty 口径 `:191`（blockSet）；`fail()` 收口 `:203`（Int-only 不可达，见 §5）。

### B `inksoldierred`（军服红 soldier red：菘蓝份 × 明矾比 → 色泽均匀度 / 花斑）

- ① woadParts 钳到 [0, 18]，越界计 clamped：`InksoldierredHost.kt:26`（WOAD_MIN）、`:29`（WOAD_MAX）；判定 `:110`，钳制 `:111`，计数 `:115`。
- ② alumRatio 钳到 [0, 1]；NaN / 无穷大校验 `:130` 落 Failed 计 INVALID；判定 `:140`，钳制 `:141`，计数 `:146`。
- ③ evenness = min(1, 菘蓝份/18×0.65 + 明矾比×0.35)，再钳到 [0,1]：`InksoldierredHost.kt:41`（WEIGHT_WOAD）、`:44`（WEIGHT_ALUM）；折算 `:175` `evennessOf()`，菘蓝项 `:179`，明矾项 `:180`，钳制 `:182`。
- ④ alumRatio > 0.8f 时 blotchy=true，计 blotchy（0.8 不判）：`InksoldierredHost.kt:38`（BLOTCHY_ABOVE）；判定 `:186` `blotchyOf()`，计数 `:150`；标记优先级 BLOTCHY > CLAMPED > PLAIN（onSetAlum when 分支）。
- ⑤ 同菘蓝份 / 明矾比重复下发幂等，计 idempotent：`InksoldierredHost.kt:105`（菘蓝事件）、`:135`（明矾事件）。
- ⑥ 四态 Ready / Degraded（clamped/blotchy）/ Empty（未设菘蓝份）/ Failed：`InksoldierredModel.kt:67`（Stage 枚举）；迁移 `InksoldierredHost.kt:188` `refreshStage()`；Empty 口径 `:193`（woadSet）；非有限值 `:130` → `fail()` `:205`。

### C `readingapodyterium`（更衣室 apodyterium：柜数 × 凳长 → 秩序感 / 杂乱）

- ① lockers 钳到 [1, 12]，越界计 clamped：`ReadingapodyteriumHost.kt:26`（LOCKER_MIN）、`:29`（LOCKER_MAX）；判定 `:113`，钳制 `:114`，计数 `:118`。
- ② benchMm 钳到 [400, 2400]，越界计 clamped：`ReadingapodyteriumHost.kt:32`（BENCH_MIN）、`:35`（BENCH_MAX）；判定 `:139`，钳制 `:140`，计数 `:144`。
- ③ order = min(1, (12−柜数)/11×0.5 + 凳长/2400×0.5)，再钳到 [0,1]：`ReadingapodyteriumHost.kt:41`（WEIGHT_LOCKER）、`:44`（WEIGHT_BENCH）；折算 `:173` `orderOf()`，柜数项 `:177`，凳长项 `:178`，钳制 `:180`。
- ④ lockers > 9 时 cluttered=true，计 cluttered（9 不判）：`ReadingapodyteriumHost.kt:38`（CLUTTERED_ABOVE）；判定 `:184` `clutteredOf()`，计数 `:148`；标记优先级 CLUTTERED > CLAMPED > PLAIN（onSetBench when 分支）。
- ⑤ 同柜数 / 凳长重复下发幂等，计 idempotent：`ReadingapodyteriumHost.kt:108`（柜数事件）、`:134`（凳长事件）。
- ⑥ 四态 Ready / Degraded（clamped/cluttered）/ Empty（未设柜数）/ Failed：`ReadingapodyteriumModel.kt:67`（Stage 枚举）；迁移 `ReadingapodyteriumHost.kt:186` `refreshStage()`；Empty 口径 `:191`（lockerSet）；`fail()` 收口 `:203`（Int-only 不可达，见 §5）。

### 断言基准值（测试锁定，均已按公式复算一致）

- A：240/4 → hold 1.0（0.5+0.5=1.0）；30/1 → 0.1875（±1e-3）；120/2 → 0.5（0.25+0.25）；pegs1 松、2 不松。
- B：18/1 → evenness 1.0；0/0 → 0.0；9/0.5 → 0.5（0.325+0.175）；alum0.85 斑、0.8 不斑。
- C：1/2400 → order 1.0（0.5+0.5）；12/400 → 0.0833（±1e-3）；6/1400 → 0.5644（±1e-3，0.2727+0.2917=0.5644，未写成 0.5）；lockers10 乱、9 不乱。

## 3 查重五层（目录级口径，全仓口径留 CI）

命令与输出（只读，未跑 git 写）：

1. 目录名层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfmutulus|inksoldierred|readingapodyterium|mutulus|soldierred|apodyterium'` → 无命中（exit 1）。
2. 类名层：`git grep -lE '\b(MutulusSpec|MutulusState|ShelfmutulusHost|ShelfmutulusStats|SoldierredSpec|SoldierredState|InksoldierredHost|InksoldierredStats|ApodyteriumSpec|ApodyteriumState|ReadingapodyteriumHost|ReadingapodyteriumStats)\b' HEAD -- '*.kt'` → 无命中（exit 1）。
3. 符号近义层：`git ls-tree -r --name-only HEAD | grep -iE 'mutulus|soldier|apodyter'` → 无命中（exit 1）。
4. HEAD 全量树层：`git ls-tree -r --name-only HEAD | grep -iE 'Shelfmutulus|Inksoldierred|Readingapodyterium'` → 无命中（exit 1）；三包目录与 12 个文件名零命中；既有同族体例仅作参考，未 import。
5. 远端树层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -iE 'shelfmutulus|inksoldierred|readingapodyterium|mutulus|soldierred|apodyterium'` → 无命中（exit 1）。

处置：无目录冲突，无需 `2` 后缀；对照组 0。

## 4 四闸末行（`python3 data_scripts/lint-unit.py`，只扫本单 12 件；目录级口径）

- S1 逐件（括号平衡 / 单行 ≤200 字符）：12 件全部 `[OK] …：干净`。
- S2 core 纯净：`[OK] core 纯净：9 个 main 文件无平台依赖`。
- S3 行预算：`[OK] 行预算：有效 1037 行 / 总 1461 行（有效档 1000–1600，1600–2000 只报不拦，超 2000 判红）`。
- 总末行原文：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class，Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / loose / blotchy / cluttered，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是原始（未钳制）入参；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。
- 拒绝优先序：第二字段事件先过 Failed 挡回、再过空态守卫（第一字段未设即 REJECTED），最后才做值校验；空态守卫先于浮点有限值校验，故 B 包菘蓝份未设时下发 NaN 明矾比记 rejected 而非 invalid。

### 反例与边界（≥3）

1. 闸门等号：pegs 2 / alum 0.8f / lockers 9 均为严格不等号（< 与 >）；恰好等于闸门值不得标记 loose / blotchy / cluttered，已由等号边界测试锁定（A `two pegs stays not loose`、B `alum at eighty stays not blotchy`、C `nine lockers stays not cluttered`）。
2. 非有限入口：仅 B 包明矾比为 Float，NaN / 正无穷进 Failed 并置 INVALID，各有一条测试（`nan alum fails the host`、`infinite alum fails the host`）；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 栓数待块长、B 明矾比待菘蓝份、C 凳长待柜数。
4. 浮点精度：承接度 / 均匀度 / 秩序感折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-4 / 1e-6 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 栓数 ≥1、B 菘蓝份 ≥0、C 柜数 ≥1，本包不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号已在 HEAD 与远端树零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/shelfmutulus/`、`.../inksoldierred/`、`.../readingapodyterium/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `MutulusSpec`/`MutulusState`/`ShelfmutulusHost`/`ShelfmutulusStats`、`SoldierredSpec`/`SoldierredState`/`InksoldierredHost`/`InksoldierredStats`、`ApodyteriumSpec`/`ApodyteriumState`/`ReadingapodyteriumHost`/`ReadingapodyteriumStats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 栓数待块长、B 明矾比待菘蓝份、C 凳长待柜数）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。
- 基准复核：9 条锁定基准值已逐条代入锁定公式复算，全部一致；C 包 6/1400 精确值 0.564394，测试按 0.5644±1e-3 断言，未采写 0.5。

新发现问题：
- [观察] A/C 为 Int-only 入参，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单 12 件已逐包 `cp -r` 备份到 `/home/user/host-backup/{shelfmutulus,inksoldierred,readingapodyterium}/`，main 与 test 件同目录并存；报告同份备份在 `/home/user/host-backup/docs/`。
- [待核] B 包空态守卫先于 NaN/Inf 校验：菘蓝份未设时非法明矾比记 REJECTED 不记 INVALID；若主控要求「非法值优先落 Failed」，需调换 `:127` 守卫与 `:130` 有限值校验的先后并补测试。
- [待核] 同构 host 子包体量已约 800，命名近义检索成本高；本包符号在 HEAD 与远端树零命中，后续接线时须以全限定包名核对，防止误 import 近义旧包。

---
域: core/host/{shelfmutulus,inksoldierred,readingapodyterium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W574 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

# 写码 W595 · 批单 shelfepistyle3 / inkpalecadmium3 / readingauditorium3

## 1 范围

- 单号 W595（纯 JVM）｜2026-12-07｜根 legado，分支 wip/q549-q553-20261129。
- 新建 12 件：三包 ×（Model / Host / Stats / Test）；main 1096 行、test 516 行，合计 1612 行。
- 测试 47 条（A 15 / B 17 / C 15，每包 ≥14）；判废 0；无 `@Ignore`、无占位断言（无 `assertTrue(true)` / `assertFalse(false)`）。
- 纯 Kotlin 标准库（`minOf`/`coerceIn` 等）+ org.junit；无 android/androidx/java.io/java.nio/java.time/kotlinx 协程/系统钟/日志/随机；三包互不 import（12 件 import 仅同包符号与 `org.junit.Assert.*`/`org.junit.Test`）。
- 未改既有文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件；未本地编译、未跑任何 git 写命令。

### 件清单

生产件（main）：
1. `shelfepistyle3/ShelfEpistyle3Model.kt`（72 行）：`Epistyle3Spec` / `Epistyle3State` / `Shelfepistyle3Event` / `Shelfepistyle3Mark` / `Shelfepistyle3Stage`。
2. `shelfepistyle3/ShelfEpistyle3Host.kt`（259 行）：额枋状态机迁移器。
3. `shelfepistyle3/ShelfEpistyle3Stats.kt`（35 行）：计数只读快照 + `Empty`。
4. `inkpalecadmium3/InkPalecadmium3Model.kt`（72 行）：`Palecadmium3Spec` / `Palecadmium3State` / `Inkpalecadmium3Event` / `Inkpalecadmium3Mark` / `Inkpalecadmium3Stage`。
5. `inkpalecadmium3/InkPalecadmium3Host.kt`（257 行）：淡镉黄状态机迁移器。
6. `inkpalecadmium3/InkPalecadmium3Stats.kt`（35 行）：计数只读快照 + `Empty`。
7. `readingauditorium3/ReadingAuditorium3Model.kt`（72 行）：`Auditorium3Spec` / `Auditorium3State` / `Readingauditorium3Event` / `Readingauditorium3Mark` / `Readingauditorium3Stage`。
8. `readingauditorium3/ReadingAuditorium3Host.kt`（259 行）：听众席状态机迁移器。
9. `readingauditorium3/ReadingAuditorium3Stats.kt`（35 行）：计数只读快照 + `Empty`。

测试件（test）：
10. `shelfepistyle3/ShelfEpistyle3HostTest.kt`（166 行，15 @Test）。
11. `inkpalecadmium3/InkPalecadmium3HostTest.kt`（184 行，17 @Test）。
12. `readingauditorium3/ReadingAuditorium3HostTest.kt`（166 行，15 @Test）。

## 2 契约（判据 ↔ 文件:行）

### A `shelfepistyle3`（额枋 epistyle：梁数 × 跨度 → 横担感 / 下挠）

- ① beams 钳到 [1, 7]，越界计 clamped：`ShelfEpistyle3Host.kt:29`（BEAM_MIN）、`:32`（BEAM_MAX）；判定 `:136`，钳制 `:137`，计数 `:147`。
- ② spanMm 钳到 [1200, 4800]，越界计 clamped：`ShelfEpistyle3Host.kt:35`（SPAN_MIN）、`:38`（SPAN_MAX）；判定 `:178`，钳制 `:179`，计数 `:188`。
- ③ lintel = min(1, 梁数/7×0.4 + 跨度/4800×0.6)，再钳到 [0,1]：`ShelfEpistyle3Host.kt:47`（BEAM_WEIGHT）、`:50`（SPAN_WEIGHT）；归一基准 `:41`（BEAM_BASE）、`:44`（SPAN_BASE）；折算 `:204` `recomputeLintel()`，梁数项 `:205`，跨度项 `:206`，钳制 `:207`。
- ④ spanMm > 4000 时 sagging=true，计 sagging（4000 不判）：`ShelfEpistyle3Host.kt:53`（SAGGING_ABOVE）；判定 `:143`（梁数路径，spanKnown 守卫）、`:184`（跨度路径）；计数 `:152` 与 `:193`；标记优先级 SAGGING > CLAMPED > PLAIN。
- ⑤ 同梁数 / 跨度重复下发幂等，计 idempotent：`ShelfEpistyle3Host.kt:129`（梁数事件）、`:171`（跨度事件）。
- ⑥ 四态 Ready / Degraded（clamped/sagging）/ Empty（未设梁数）/ Failed：`ShelfEpistyle3Model.kt:67`（Stage 枚举）；迁移 `ShelfEpistyle3Host.kt:227` `refreshStage()`；Empty 口径 `:232`（beamsKnown）；本包入参全 Int，`fail()`/`INVALID`/`Failed` 当前不可达（见 §5）。
- ⑦ 未设梁数时跨度动作被拒，计 rejected：`ShelfEpistyle3Host.kt:167` 空态守卫。

### B `inkpalecadmium3`（淡镉黄 pale cadmium：装料 × 镉比 → 柠黄调 / 浮粉）

- ① charge 钳到 [0, 14]，越界计 clamped：`InkPalecadmium3Host.kt:26`（CHARGE_MIN）、`:29`（CHARGE_MAX）；判定 `:130`，钳制 `:131`，计数 `:141`。
- ② cadmiumRatio 钳到 [0, 1]；NaN / 无穷大校验 `:164` 落 Failed 计 INVALID；空态守卫 `:161` 先于有限值校验；判定 `:176`，钳制 `:177`，计数 `:186`。
- ③ lemon = min(1, 装料/14×0.65 + 镉比×0.35)，再钳到 [0,1]：`InkPalecadmium3Host.kt:35`（CHARGE_WEIGHT）、`:44`（CAD_WEIGHT）；归一基准 `:32`（CHARGE_BASE）；折算 `:202` `recomputeLemon()`，装料项 `:203`，镉比项 `:204`，钳制 `:205`。
- ④ cadmiumRatio < 0.22 时 powdery=true，计 powdery（0.22 不判）：`InkPalecadmium3Host.kt:47`（POWDERY_BELOW）；判定 `:137`（装料路径，cadmiumKnown 守卫）、`:182`（镉比路径）；计数 `:146` 与 `:191`；标记优先级 POWDERY > CLAMPED > PLAIN。
- ⑤ 同装料 / 镉比重复下发幂等，计 idempotent：`InkPalecadmium3Host.kt:123`（装料事件）、`:171`（镉比事件）。
- ⑥ 四态 Ready / Degraded（clamped/powdery）/ Empty（未设装料）/ Failed：`InkPalecadmium3Model.kt:67`（Stage 枚举）；迁移 `InkPalecadmium3Host.kt:225` `refreshStage()`；Empty 口径 `:230`（chargeKnown）；非有限值 `:164` → `fail()` `:242`。
- ⑦ 未设装料时镉比动作被拒，计 rejected：`InkPalecadmium3Host.kt:161` 空态守卫。

### C `readingauditorium3`（听众席 auditorium：层数 × 起坡 → 声场感 / 闷塞）

- ① tiers 钳到 [2, 14]，越界计 clamped：`ReadingAuditorium3Host.kt:29`（TIER_MIN）、`:32`（TIER_MAX）；判定 `:136`，钳制 `:137`，计数 `:147`。
- ② riseMm 钳到 [300, 1800]，越界计 clamped：`ReadingAuditorium3Host.kt:35`（RISE_MIN）、`:38`（RISE_MAX）；判定 `:178`，钳制 `:179`，计数 `:188`。
- ③ acoustics = min(1, 层数/14×0.45 + 起坡/1800×0.55)，再钳到 [0,1]：`ReadingAuditorium3Host.kt:47`（TIER_WEIGHT）、`:50`（RISE_WEIGHT）；归一基准 `:41`（TIER_BASE）、`:44`（RISE_BASE）；折算 `:204` `recomputeAcoustics()`，层数项 `:205`，起坡项 `:206`，钳制 `:207`。
- ④ riseMm < 500 时 muffled=true，计 muffled（500 不判）：`ReadingAuditorium3Host.kt:53`（MUFFLED_BELOW）；判定 `:143`（层数路径，riseKnown 守卫）、`:184`（起坡路径）；计数 `:152` 与 `:193`；标记优先级 MUFFLED > CLAMPED > PLAIN。
- ⑤ 同层数 / 起坡重复下发幂等，计 idempotent：`ReadingAuditorium3Host.kt:129`（层数事件）、`:171`（起坡事件）。
- ⑥ 四态 Ready / Degraded（clamped/muffled）/ Empty（未设层数）/ Failed：`ReadingAuditorium3Model.kt:67`（Stage 枚举）；迁移 `ReadingAuditorium3Host.kt:227` `refreshStage()`；Empty 口径 `:232`（tiersKnown）；本包入参全 Int，`fail()`/`INVALID`/`Failed` 当前不可达（见 §5）。
- ⑦ 未设层数时起坡动作被拒，计 rejected：`ReadingAuditorium3Host.kt:167` 空态守卫。

### 断言基准值（测试锁定，均已用公式复算一致）

- A：7/4800 → lintel 1.0（0.4+0.6=1.0）；1/1200 → 0.2071（±1e-3，0.0571+0.15）；4/2900 → 0.5911（±1e-3，0.2286+0.3625）；span 4200 下挠、4000 不挠。
- B：14/1 → lemon 1.0（0.65+0.35=1.0）；0/0 → 0.0；7/0.5 → 0.5（0.325+0.175）；cadmium 0.18 浮粉、0.22 不粉。
- C：14/1800 → acoustics 1.0（0.45+0.55=1.0）；2/300 → 0.156（±1e-3，0.0643+0.0917）；8/1050 → 0.5779（±1e-3，0.2571+0.3208）；rise 450 闷塞、500 不闷。

## 3 查重五层（目录级口径，全仓口径留 CI）

本机曾因高频 git 操作 + 整仓枚举触发负载熔断，本单查重只扫本单三包目录；全仓 / HEAD / 远端树口径留云端 CI。

1. 目录名层：落盘前由调度器 `git ls-tree HEAD` 核 shelfepistyle3 / inkpalecadmium3 / readingauditorium3 三包零命中；本单目录与既有 800 余 host 子目录无重名（本次只读复核 `git ls-tree HEAD core/src/main/java/io/legado/app/core/host/ | grep -E 'shelfepistyle3|inkpalecadmium3|readingauditorium3'` 无输出，test 树同检无输出）。
2. 类名层：12 件顶层声明（Spec / State / Event / Mark / Stage / Host / Stats）包内 `uniq -d` 为空，跨包 `uniq -d` 为空（闸4 脚本 + L2 复核）。
3. 符号近义层：`core/host` 下既有 `shelfepistyle/`、`inkpalecadmium/`、`readingauditorium/` 旧包；本包类型名带 `3` 后缀避让（`Epistyle3Spec`/`Palecadmium3Spec`/`Auditorium3Spec` 及对应 Host/Stats），未 import 任何近义旧包。
4. HEAD 全量树层：本机禁高频 git 枚举，留 CI 执行 `git ls-tree -r --name-only HEAD | grep -iE 'shelfepistyle3|inkpalecadmium3|readingauditorium3'` 复核零命中。
5. 远端树层：同上留 CI 对 `origin/wip/q549-q553-20261129` 树复核；本单未推送、未产生远端引用。

处置：无目录冲突；后缀避让既有三个同名旧包；对照组 0。

## 4 四闸末行（自写目录级脚本 `/tmp/w595_check.sh`，只扫本单 12 件；目录级口径）

- 闸1 依赖闸（禁 android/androidx/java.io/java.nio/系统时钟/跨包 import）：`GATE1-OK 无禁用依赖与跨包 import`。
- 闸2 测试闸（每包 @Test ≥14、无 @Ignore、无占位断言）：`GATE2-OK 测试条数达标且无忽略/占位`（A 15 / B 17 / C 15）。
- 闸3 契约闸（Stats `snapshot()`+`Empty`；Host 持 state/stage/reason/lastMark/stats；Reset 为 `data object`）：`GATE3-OK 契约字段齐备`。
- 闸4 混算/重名闸（无 Double 字面量、无 minByOrNull、包内顶层声明不重名）：`GATE4-OK 混算与重名检查完成`。

## 5 二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 调用面：三包在 HEAD 无任何外部 import，新增文件不改变既有编译面；后续壳层接线只能经 `dispatch(event)` 发动作，Host 内部状态不可就地改写。
- 统计面：Stats 为不可变 data class（禁手写 copy/equals/hashCode/toString），Host 经生成的 `copy()` 累加计数；`snapshot()` 键名稳定（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount），后续观测打点可直接消费；统计不参与 Ready/Degraded 判定，计数口径变化不回灌状态机。
- 降级粘性：一旦发生 clamped / sagging / powdery / muffled，`degraded` 置位并保持，后续普通事件不复位，直到 `Reset`；累计统计在 Reset 后不清零。二阶影响：接线侧若在一次越界后再发正常值，读到的仍是 Degraded，不能据此判新值越界。
- 幂等口径：幂等比对的是下发原始值；Reset 后原始值清空，复位后首条事件不记幂等。钳制计数只在成功路径记一次；同一事件同时命中钳制与特征标记时，分支优先级特征标记在前、钳制在后，特征标记不在本事件重复累计。
- 拒绝优先序：第二字段事件先过 Failed 挡回、再过空态守卫（第一字段未设即 REJECTED），最后才做值校验；B 包空态守卫先于 NaN/Inf 校验，故装料未设时下发非法镉比记 rejected 而非 invalid。

### 反例与边界（≥3）

1. 闸门等号：sagging 4000 / powdery 0.22 / muffled 500 均为严格不等号（> / <）；恰好等于闸门值不得标记，已由等号边界测试锁定（A `span at four thousand stays not sagging`、B `cadmium at twenty two stays not powdery`、C `rise at five hundred stays not muffled`）。
2. 非有限入口：仅 B 包镉比为 Float，NaN / 正无穷进 Failed 并置 INVALID，各有一条测试（`NaN cadmium fails the host`、`infinite cadmium fails the host`）；A、C 两字段恒 Int，`fail()`/`INVALID`/`Failed` 为四态契约对齐预留收口，公共事件当前不可达；后续若给 A/C 接浮点事件，必须先补有限值校验再钳制。
3. 空态拒入：第二字段在第一字段未设前上报被拒（REJECTED），快照保持 Empty，不计成功数；Failed 态下后续事件同样被拒。拒入顺序：A 跨度待梁数、B 镉比待装料、C 起坡待层数。
4. 浮点精度：横担感 / 柠黄调 / 声场感折算均经 `coerceIn(0,1)` 兜底，测试断言用 1e-3 / 1e-6 delta；极端比值下的末位舍入以云端 CI 实跑为准。
5. 区间下限兜底：A 梁数 ≥1、B 装料 ≥0、C 层数 ≥2，本包折算不涉除零；若后续把下限改成 0，折算与闸门口径须先复核。

### 认知成本

- 三包骨架同构（Spec / State / Event / Mark / Stage / Host / Stats），新工程师读通一个 Host 即可类推另两个；差异只在区间、权重、闸门与特征标记名。
- Int-only 包里不可达的 `fail()` 收口易被误读为死代码；注释已说明是四态契约对齐预留，激活前须补有限值校验。
- host 子包数量体量很大，命名近义体多；本包符号落盘前已在调度器侧 git ls-tree 核过零命中，后续接线 import 路径必须带全小写包名，避免撞到近义旧包（既有 `shelfepistyle` / `inkpalecadmium` / `readingauditorium`）。

## 6 未验证项

- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI green-next。
- 浮点折算与闸门判定的运行期行为以 CI 测试为准；本单未接任何 IO / 网络 / 时钟，空数据与断网场景由调用方兜底。

## 7 交接 / 新发现问题

交接：
- 三包落位：`core/src/main/java/io/legado/app/core/host/shelfepistyle3/`、`.../inkpalecadmium3/`、`.../readingauditorium3/`；测试对应 `core/src/test/java/io/legado/app/core/host/<包名>/`。类型分别为 `Epistyle3Spec`/`Epistyle3State`/`ShelfEpistyle3Host`/`ShelfEpistyle3Stats`、`Palecadmium3Spec`/`Palecadmium3State`/`InkPalecadmium3Host`/`InkPalecadmium3Stats`、`Auditorium3Spec`/`Auditorium3State`/`ReadingAuditorium3Host`/`ReadingAuditorium3Stats`。
- 空态拒入顺序：第二字段须待第一字段已设（A 跨度待梁数、B 镉比待装料、C 起坡待层数）。Host 只暴露 `state`/`stage`/`reason`/`lastMark`/`stats` 只读属性，写入只经 `dispatch`。
- 基准复核：9 条锁定基准值已逐条代入锁定公式复算，全部一致（0.207143 / 0.591071 / 0.5 / 0.155952 / 0.577976 均落在 ±1e-3 内）。
- 逐包备份：12 件已 `cp -r` 到 `/home/user/host-backup/{shelfepistyle3,inkpalecadmium3,readingauditorium3}/main/` 与 `.../<包名>/test/`；本报告同份备份在 `/home/user/host-backup/docs/`。

新发现问题：
- [观察] A/C 入参全 Int，`fail()`/`INVALID`/`Failed` 三态收口当前不可达；若后续派单给这两包补浮点字段，须同步补 NaN/Inf 校验与对应测试。
- [观察] 特征标记计数在两条成功路径都累计（对齐既有体例），即标记持有时每条成功事件都 +1；若主控要求「仅首次命中计数」，需改口径并补测试。
- [待核] B 包空态守卫先于 NaN/Inf 校验：装料未设时非法镉比记 REJECTED 不记 INVALID；若主控要求「非法值优先落 Failed」，需调换 `:161` 守卫与 `:164` 有限值校验的先后并补测试。
- [观察] 从属判定口径（W586 教训沉淀）：A 的 sagging、C 的 muffled 由第二字段决定；首字段 setter 回读标记时带第二字段 known 守卫，避免首字段刚设置、第二字段仍是默认值时误判；第二字段 setter 成功后直接回读。本单已按此口径落码。
- [观察] 并行线高频 git 操作下未跟踪文件有被清风险；本单三包已逐包备份到 host-backup，main 与 test 件分目录并存。

---
域: core/host/{shelfepistyle3,inkpalecadmium3,readingauditorium3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W595 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0

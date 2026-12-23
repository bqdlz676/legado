# 写码批单 W-584：shelfvolute3 / inkorpiment3 / readingbasis

- 域: core/host/{shelfvolute3,inkorpiment3,readingbasis}
- 未验证: 编译+单测，待 green-next
- state: 待验
- RECEIPT: W584 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

## 一、范围

- 仓库：bqdlz676/legado，分支 wip/q549-q553-20261129。
- 本单新建三包、每包四件（Model / Host / Stats / HostTest），共 12 个纯 JVM 文件。
- 依赖面：仅 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；三包互不 import，也不 import core/host 其他子包。
- 避让：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（除本报告）。
- 行数合计 1516（A 492 / B 530 / C 494）；测试条数 A 15 / B 18 / C 15，合计 48，每包 ≥11；无 @Ignore、无占位断言。

### 新建文件清单

- A `core/src/main/java/io/legado/app/core/host/shelfvolute3/Shelfvolute3Model.kt`（75 行）
- A `core/src/main/java/io/legado/app/core/host/shelfvolute3/Shelfvolute3Host.kt`（225 行）
- A `core/src/main/java/io/legado/app/core/host/shelfvolute3/Shelfvolute3Stats.kt`（36 行）
- A `core/src/test/java/io/legado/app/core/host/shelfvolute3/Shelfvolute3HostTest.kt`（156 行，15 条 @Test）
- B `core/src/main/java/io/legado/app/core/host/inkorpiment3/Inkorpiment3Model.kt`（75 行）
- B `core/src/main/java/io/legado/app/core/host/inkorpiment3/Inkorpiment3Host.kt`（233 行）
- B `core/src/main/java/io/legado/app/core/host/inkorpiment3/Inkorpiment3Stats.kt`（36 行）
- B `core/src/test/java/io/legado/app/core/host/inkorpiment3/Inkorpiment3HostTest.kt`（186 行，18 条 @Test）
- C `core/src/main/java/io/legado/app/core/host/readingbasis/ReadingbasisModel.kt`（75 行）
- C `core/src/main/java/io/legado/app/core/host/readingbasis/ReadingbasisHost.kt`（225 行）
- C `core/src/main/java/io/legado/app/core/host/readingbasis/ReadingbasisStats.kt`（36 行）
- C `core/src/test/java/io/legado/app/core/host/readingbasis/ReadingbasisHostTest.kt`（158 行，15 条 @Test）

## 二、契约（判据 ↔ 文件:行）

### A shelfvolute3（涡卷饰：圈数 + 进深 → 卷曲度 / 是否松脱）

- 判据① turns 钳 [1,8]：`Shelfvolute3Host.kt:28-31`（常量）、`:111-112`（钳制与 clamped 判定）。
- 判据② depthMm 钳 [10,120]：`Shelfvolute3Host.kt:34-37`、`:150-151`。
- 判据③ coil = min(1, 圈数/8×0.55 + 进深/120×0.45)，钳 [0,1]：`Shelfvolute3Host.kt:182-183`；权重常量 `:42-47`。
- 判据④ loose：turns < 3 判松脱（3 不判）：`Shelfvolute3Host.kt:40`、`:184`。
- 判据⑤ 同值幂等：`Shelfvolute3Host.kt:114-118`（圈数侧）、`:153-157`（进深侧）。
- 判据⑥ 四态 Ready / Degraded / Empty / Failed，Empty=未设圈数：`Shelfvolute3Host.kt:203-208`。
- 判据⑦ 未设圈数时进深动作被拒：`Shelfvolute3Host.kt:146-148`。
- Model 类型：`Shelfvolute3Model.kt:14-19` `Volute3Spec(turns: Int, depthMm: Int)`；`:26-30` `Volute3State(spec, coil: Float, loose: Boolean)`；`:35-44` `Shelfvolute3Event.SetTurns/SetDepth/Reset`；`:48-66` Mark；`:70-75` Stage。
- Stats：`Shelfvolute3Stats.kt:13-19` 六字段；`:22-29` `snapshot()`；`:32-34` `companion object { val Empty }`。
- 断言基准（公式复算）：8/120 → 1.0（0.55+0.45）；1/10 → 0.1063（0.0688+0.0375，±1e-3）；4/60 → 0.5（0.275+0.225）；turns=2 松脱、turns=3 不松脱。

### B inkorpiment3（雌黄：粒份 + 硫比 → 金黄调 / 是否发秽）

- 判据① grain 钳 [0,20]：`Inkorpiment3Host.kt:28-31`、`:108-109`。
- 判据② sulfurRatio 钳 [0,1]；NaN / Inf 落 Failed 计 INVALID：`Inkorpiment3Host.kt:34-37`、`:143-145`（非有限校验）、`:152-153`。
- 判据③ gold = min(1, 粒份/20×0.6 + 硫比×0.4)，钳 [0,1]：`Inkorpiment3Host.kt:185`；权重常量 `:42-44`。
- 判据④ grimy：sulfur > 0.75f 判发秽（0.75 不判）：`Inkorpiment3Host.kt:40`、`:186`。
- 判据⑤ 同值幂等：`Inkorpiment3Host.kt:114-118`（粒份侧）、`:156-160`（硫比侧）。
- 判据⑥ 四态，Empty=未设粒份：`Inkorpiment3Host.kt:205-210`。
- 判据⑦ 未设粒份时硫比动作被拒：`Inkorpiment3Host.kt:148-150`。
- Model 类型：`Inkorpiment3Model.kt:14-19` `Orpiment3Spec(grain: Int, sulfurRatio: Float)`；`:26-30` `Orpiment3State(spec, gold: Float, grimy: Boolean)`；`:35-44` `Inkorpiment3Event.SetGrain/SetSulfur/Reset`；`:48-66` Mark；`:70-75` Stage。
- Stats：`Inkorpiment3Stats.kt:13-19` 六字段；`:22-29` `snapshot()`；`:32-34` `Empty`。
- 断言基准（公式复算）：20/1 → 1.0；0/0 → 0.0；10/0.5 → 0.5（0.3+0.2）；sulfur=0.8 发秽、0.75 不发秽。
- NaN / Inf 分支各有一条测试：`Inkorpiment3HostTest.kt`（`non finite NaN sulfur fails the host`、`non finite infinite sulfur fails the host`）。

### C readingbasis（台基：级数 + 基座宽 → 稳重度 / 是否矮趴）

- 判据① steps 钳 [1,9]：`ReadingbasisHost.kt:28-31`、`:111-112`。
- 判据② plinthMm 钳 [200,1500]：`ReadingbasisHost.kt:34-37`、`:150-151`。
- 判据③ stance = min(1, 级数/9×0.5 + 基座宽/1500×0.5)，钳 [0,1]：`ReadingbasisHost.kt:183`；权重常量 `:42-47`。
- 判据④ squat：plinthMm > 1200 判矮趴（1200 不判）：`ReadingbasisHost.kt:40`、`:184`。
- 判据⑤ 同值幂等：`ReadingbasisHost.kt:114-118`（级数侧）、`:153-157`（基座宽侧）。
- 判据⑥ 四态，Empty=未设级数：`ReadingbasisHost.kt:203-208`。
- 判据⑦ 未设级数时基座宽动作被拒：`ReadingbasisHost.kt:146-148`。
- Model 类型：`ReadingbasisModel.kt:14-19` `BasisSpec(steps: Int, plinthMm: Int)`；`:26-30` `BasisState(spec, stance: Float, squat: Boolean)`；`:35-44` `ReadingbasisEvent.SetSteps/SetPlinth/Reset`；`:48-66` Mark；`:70-75` Stage。
- Stats：`ReadingbasisStats.kt:13-19` 六字段；`:22-29` `snapshot()`；`:32-34` `Empty`。
- 断言基准（公式复算）：9/1500 → 1.0；1/200 → 0.1222（0.0556+0.0667，±1e-3）；5/850 → 0.5611（0.2778+0.2833，±1e-3）；1300 矮趴、1200 不矮趴。

### 统计键统一口径

eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount；flag 键：A `looseCount`、B `grimyCount`、C `squatCount`。钳制计数只在成功路径记一次。

## 三、四闸末行（目录级口径，全仓口径留 CI）

- 闸1 文件闸：`闸1末行: 文件数=12 (预期 12)`
- 闸2 包闸：`闸2末行: 包/越界import 异常数=0 (预期 0)`
- 闸3 契约闸：`闸3末行: 契约缺失数=0 (预期 0)`
- 闸4 禁令闸：`闸4末行: 禁令命中数=0 (预期 0)`

闸口脚本：`/tmp/w584_gates.sh`；原始输出：`/tmp/w584_gates.out`。扫描范围仅本单 12 文件，未做全仓枚举。

## 四、五层查重命令与输出

- L1 同包声明名不重名：`grep -oE '(data class|class|sealed interface|enum class|data object|object) [A-Za-z0-9]+' <main 三包> | awk '{print $NF}' | sort | uniq -d` → `L1末行: 同包重名如上 (空=通过)`。
- L2 跨包不 import 其他 host 子包：`grep -hn '^import io.legado.app.core.host.' <12 文件> | grep -vE 'shelfvolute3|inkorpiment3|readingbasis'` → `L2末行: 跨包 import 如上 (空=通过)`。
- L3 各 Stats snapshot 键名不重复：`grep -oE '"[a-zA-Z]+" to' <Stats> | sort | uniq -d` → `L3末行: 键名重复如上 (空=通过)`。
- L4 各测试类方法名不重复：`grep -oE 'fun \`[^`]+\`' <HostTest> | sort | uniq -d` → `L4末行: 测试方法重名如上 (空=通过)`。
- L5 跨包类名零碰撞：对 15 个新声明类名在 `core/src/main/java/io/legado/app/core/host` 全树 Grep，排除本单三包目录 → 无 COLLIDE 输出（前置 Grep 复核：`BasisSpec/BasisState` 及各 Host/Event/Stats 名仅命中本单文件）。

## 五、二阶三阶影响 + 反例边界 + 认知成本

### 二阶影响

- 三包当前不被任何现有模块引用，属纯内核状态机；接线侧后续只能通过 `dispatch(event)` 改状态，`state/stage/reason/lastMark/stats` 均为私有 set，外部不可就地篡改。
- Stats 为不可变 data class，累计计数通过编译器生成的 `copy` 递增；`snapshot()` 键名稳定，后续壳层观测打点可直接消费，不参与 Ready/Degraded 判定。
- 降级置位 `degraded` 一旦发生即保持，直到 `Reset` 才清；`Reset` 只清状态、不清累计统计，与参考包口径一致。

### 三阶影响

- 后续壳层若按 Stage 做 UI 降级展示，需注意 Empty（未设主键）与 Failed（非法输入）语义不同：Empty 可继续下发主键事件，Failed 后所有事件一律 REJECTED。
- 若未来给 A/C 包增补 Float 入参，必须同步补 NaN/Inf → Failed/INVALID 分支（当前 A/C 入参全为 Int，该分支不可达，属契约对齐保留）。
- 三包同构，后续新增同构包可直接套本范式；但泛化名（如 `BasisSpec/BasisState`）再开新包时需继续做 L5 避让。

### 反例边界（≥3）

- 边界值不判 flag：turns=3 不松脱、sulfur=0.75 不发秽、plinthMm=1200 不矮趴；测试已锁边界值与越界值两侧。
- 越界极值钳回区间且不抛异常：turns=0/9、grain=-1/21、steps=0/10、depth=5/200、plinth=100/2000，均钳到对应上下限并计 clamped。
- Empty 态下发 secondary 事件（进深 / 硫比 / 基座宽）被拒，快照保持空态，但 eventTotal 仍计入。
- B 包硫比 NaN / ±Inf 直接落 Failed，此后事件一律 REJECTED；本包无 Failed 自恢复路径（Reset 仅用于回到 Empty）。
- 同值重复下发走 idempotent：不计 success、不改快照、不重复计 clamped/flag。

### 认知成本

- 三包结构同构：读通一个 Model/Host/Stats/Test 范式即可类推另外两个；KDoc 已在每件首行说明收口职责与适用条件。
- 命名差异来源：A 类型前缀 `Volute3`、B 类型前缀 `Orpiment3`、C 类型前缀 `Basis`，而事件/标记/宿主/统计用包名前缀；差异为派单锁定口径，非随意取名，已在 Model KDoc 注明。
- 状态机迁移要点逐条写在 Host 类 KDoc（判据①–⑦），接手工程师无需翻历史轨迹即可对照判据核行为。

## 六、未验证项

- 编译与单测未跑：本单禁令为禁本地编译（不得跑 gradlew/gradle/javac/kotlinc），编译只走云端 CI；基准值均为公式复算，待 green-next 复核。
- `snapshot()` 键名被接线侧消费的上下游兼容性未核（本单无消费方）。
- 全仓口径查重、全仓 lint 主脚本未跑（目录级口径已过，全仓留 CI）。
- 三包与 Legado 既有排版引擎的接线集成未在本单范围。

## 七、交接

- 源码落位：main/test 对应目录见第一节清单。
- 本地备份：`/home/user/host-backup/shelfvolute3/{main,test}/`、`/home/user/host-backup/inkorpiment3/{main,test}/`、`/home/user/host-backup/readingbasis/{main,test}/`；本报告同份备份至 `/home/user/host-backup/`。
- 后续动作：云端 CI 出包链 green-next 后复核编译与 48 条单测；若 CI 报红，按最小改动修红并回贴本单。

## 八、新发现问题

- [已记录] core/host 下同构包已逾千，泛化类型名（`BasisSpec/BasisState` 类）后续再开新包需持续做 L5 避让；本单已核零碰撞。
- [已记录] A/C 两包 `INVALID` 标记与 `Failed` 分支在 Int 入参下不可达，属契约对齐保留；若后续加 Float 入参须补 NaN/Inf 分支。
- [观察] 参考包与本单沿用同一计数口径：flag 在 secondary 成功事件上也会重复计 flag；若业务要求 flag 只计首次触发，需跨包统一改造，不在本单范围。
- [已记录] 本单未跑编译/单测，所有基准值为公式复算，存在待 CI 复核的未验证面。

## 九、尾部锚点

- 域: core/host/{shelfvolute3,inkorpiment3,readingbasis}
- 未验证: 编译+单测，待 green-next
- state: 待验
- RECEIPT: W584 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

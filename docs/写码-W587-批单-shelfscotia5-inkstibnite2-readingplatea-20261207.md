# 写码批单 W-587：shelfscotia5 / inkstibnite2 / readingplatea

- 域: core/host/{shelfscotia5,inkstibnite2,readingplatea}
- 未验证: 编译+单测，待 green-next
- state: 待验
- RECEIPT: W587 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

## 一、范围

- 仓库：bqdlz676/legado，分支 wip/q549-q553-20261129。
- 本单新建三包、每包四件（Model / Host / Stats / HostTest），共 12 个纯 JVM 文件。
- 依赖面：仅 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；三包互不 import，也不 import core/host 其他子包。
- 避让：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（除本报告）。
- 行数合计 1515（A 491 / B 534 / C 490）；测试条数 A 14 / B 17 / C 14，合计 45，每包 ≥11；无 @Ignore、无占位断言。

### 新建文件清单

- A `core/src/main/java/io/legado/app/core/host/shelfscotia5/Shelfscotia5Model.kt`（75 行）
- A `core/src/main/java/io/legado/app/core/host/shelfscotia5/Shelfscotia5Host.kt`（225 行）
- A `core/src/main/java/io/legado/app/core/host/shelfscotia5/Shelfscotia5Stats.kt`（36 行）
- A `core/src/test/java/io/legado/app/core/host/shelfscotia5/Shelfscotia5HostTest.kt`（155 行，14 条 @Test）
- B `core/src/main/java/io/legado/app/core/host/inkstibnite2/Inkstibnite2Model.kt`（74 行）
- B `core/src/main/java/io/legado/app/core/host/inkstibnite2/Inkstibnite2Host.kt`（238 行）
- B `core/src/main/java/io/legado/app/core/host/inkstibnite2/Inkstibnite2Stats.kt`（36 行）
- B `core/src/test/java/io/legado/app/core/host/inkstibnite2/Inkstibnite2HostTest.kt`（186 行，17 条 @Test）
- C `core/src/main/java/io/legado/app/core/host/readingplatea/ReadingPlateaModel.kt`（74 行）
- C `core/src/main/java/io/legado/app/core/host/readingplatea/ReadingPlateaHost.kt`（225 行）
- C `core/src/main/java/io/legado/app/core/host/readingplatea/ReadingPlateaStats.kt`（36 行）
- C `core/src/test/java/io/legado/app/core/host/readingplatea/ReadingPlateaHostTest.kt`（155 行，14 条 @Test）

## 二、契约（判据 ↔ 文件:行）

### A shelfscotia5（凹弧线脚 scotia：弧深 + 唇厚 → 阴影层次 / 是否夹窄）

- 判据① channelMm 钳 [4, 60]：`Shelfscotia5Host.kt:28-31`（常量）、`:111-112`（钳制与 clamped 判定）。
- 判据② lipMm 钳 [6, 50]：`Shelfscotia5Host.kt:34-37`、`:150-151`。
- 判据③ shadow = min(1, 弧深/60×0.55 + 唇厚/50×0.45)，钳 [0,1]：`Shelfscotia5Host.kt:180-183`；权重常量 `:43-46`。
- 判据④ pinched：channelMm < 12 判夹窄（12 不判）：`Shelfscotia5Host.kt:40`、`:184`。
- 判据⑤ 同值幂等：`Shelfscotia5Host.kt:114-118`（弧深侧）、`:153-157`（唇厚侧）。
- 判据⑥ 四态 Ready / Degraded / Empty / Failed，Empty=未设弧深：`Shelfscotia5Host.kt:200-208`。
- 判据⑦ 未设弧深时唇厚动作被拒：`Shelfscotia5Host.kt:146-148`。
- Model 类型：`Shelfscotia5Model.kt:16-19` `Scotia5Spec(channelMm: Int, lipMm: Int)`；`:28-32` `Scotia5State(spec, shadow: Float, pinched: Boolean)`；`:35-44` `Shelfscotia5Event.SetChannel/SetLip/Reset`；`:48-67` Mark；`:70-75` Stage。
- Stats：`Shelfscotia5Stats.kt:13-19` 六字段；`:23-30` `snapshot()`；`:32-34` `companion object { val Empty }`。
- 断言基准（公式复算，与派单一致无差异）：60/50 → 1.0（0.55+0.45）；4/6 → 0.0907（0.0367+0.054，±1e-3）；30/28 → 0.527（0.275+0.252）；channel=11 夹窄、12 不夹。

### B inkstibnite2（辉锑矿 stibnite：针数 + 闪泽比 → 闪泽 / 是否发脆）

- 判据① needle 钳 [0, 20]：`Inkstibnite2Host.kt:28-31`、`:111-112`。
- 判据② sheenRatio 钳 [0, 1]；NaN / Inf 落 Failed 计 INVALID：`Inkstibnite2Host.kt:34-37`、`:149`（非有限校验）、`:154-155`。
- 判据③ glint = min(1, 针数/20×0.6 + 闪泽比×0.4)，钳 [0,1]：`Inkstibnite2Host.kt:185-188`；权重常量 `:43-46`。
- 判据④ brittle：sheenRatio < 0.2f 判发脆（0.2 不判）：`Inkstibnite2Host.kt:40`、`:189`。
- 判据⑤ 同值幂等：`Inkstibnite2Host.kt:114-118`（针数侧）、`:157-161`（闪泽比侧）。
- 判据⑥ 四态，Empty=未设针数：`Inkstibnite2Host.kt:206-214`。
- 判据⑦ 未设针数时闪泽比动作被拒：`Inkstibnite2Host.kt:146-148`。
- Model 类型：`Inkstibnite2Model.kt:15-19` `Stibnite2Spec(needle: Int, sheenRatio: Float)`；`:27-31` `Stibnite2State(spec, glint: Float, brittle: Boolean)`；`:34-43` `Inkstibnite2Event.SetNeedle/SetSheen/Reset`；`:47-66` Mark；`:69-74` Stage。
- Stats：`Inkstibnite2Stats.kt:13-19` 六字段；`:23-30` `snapshot()`；`:32-34` `Empty`。
- 断言基准（公式复算，与派单一致无差异）：20/1 → 1.0；0/0 → 0.0；10/0.5 → 0.5（0.3+0.2）；sheen=0.15 发脆、0.2 不发脆。
- NaN / Inf 分支各有一条测试：`Inkstibnite2HostTest.kt`（`non finite NaN sheen fails the host`、`non finite infinite sheen fails the host`）；另有 `event after failure is rejected and stays failed` 锁 Failed 后拒入。

### C readingplatea（观众席前平场 platea：场宽 + 起坡 → 开阔度 / 是否下沉）

- 判据① widthMm 钳 [800, 6000]：`ReadingPlateaHost.kt:28-31`、`:111-112`。
- 判据② riseMm 钳 [0, 400]：`ReadingPlateaHost.kt:34-37`、`:150-151`。
- 判据③ expanse = min(1, 场宽/6000×0.55 + 起坡/400×0.45)，钳 [0,1]：`ReadingPlateaHost.kt:180-183`；权重常量 `:43-46`。
- 判据④ sunken：riseMm < 30 判下沉（30 不判）：`ReadingPlateaHost.kt:40`、`:184`。
- 判据⑤ 同值幂等：`ReadingPlateaHost.kt:114-118`（场宽侧）、`:153-157`（起坡侧）。
- 判据⑥ 四态，Empty=未设场宽：`ReadingPlateaHost.kt:200-208`。
- 判据⑦ 未设场宽时起坡动作被拒：`ReadingPlateaHost.kt:146-148`。
- Model 类型：`ReadingPlateaModel.kt:15-19` `PlateaSpec(widthMm: Int, riseMm: Int)`；`:27-31` `PlateaState(spec, expanse: Float, sunken: Boolean)`；`:34-43` `ReadingplateaEvent.SetWidth/SetRise/Reset`；`:47-66` Mark；`:69-74` Stage。
- Stats：`ReadingPlateaStats.kt:13-19` 六字段；`:23-30` `snapshot()`；`:32-34` `Empty`。
- 断言基准（公式复算，与派单一致无差异）：6000/400 → 1.0；800/0 → 0.0733（±1e-3）；3400/200 → 0.5367（0.3117+0.225，±1e-3）；rise=20 下沉、30 不下沉。

### 统计键统一口径

eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount；flag 键：A `pinchedCount`、B `brittleCount`、C `sunkenCount`。钳制计数只在成功路径记一次。

## 三、四闸末行（目录级口径，全仓口径留 CI）

- 闸1 文件闸：`闸1末行: 文件数=12 (预期 12) 缺失=0`
- 闸2 包闸：`闸2末行: 包/越界import 异常数=0 (预期 0)`
- 闸3 契约闸：`闸3末行: 契约缺失数=0 (预期 0)`
- 闸4 禁令闸：`闸4末行: 禁令命中数=0 (预期 0)`

闸口脚本：`/tmp/w587_gates.sh`；原始输出：`/tmp/w587_gates.out`。扫描范围仅本单 12 文件，未做全仓枚举。

## 四、五层查重命令与输出

- L1 同包声明名不重名：`grep -oE '(data class|class|sealed interface|enum class|data object|object) [A-Za-z0-9_]+' <main 三包> | awk '{print $NF}' | sort | uniq -d` → `L1末行: 同包重名如上 (空=通过)`。
- L2 跨包不 import 其他 host 子包：`grep -hn '^import io.legado.app.core.host.' <12 文件> | grep -vE 'host\.(shelfscotia5|inkstibnite2|readingplatea)\.'` → `L2末行: 跨包 import 如上 (空=通过)`。
- L3 各 Stats snapshot 键名不重复（各 Stats 文件内部）：`grep -oE '"[a-zA-Z]+" to' <Stats> | sort | uniq -d` → `L3末行: 键名重复如上 (空=通过)`。
- L4 各测试类方法名不重复：`grep -oE 'fun \`[^`]+\`' <HostTest> | sort | uniq -d` → `L4末行: 测试方法重名如上 (空=通过)`。
- L5 跨包类名零碰撞：21 个新声明类名经 ripgrep 在 `core/src/main/java/io/legado/app/core/host` 全树比对，排除本单三包目录后无 COLLIDE 输出；test 树同样仅命中本单 3 个测试文件 → `L5末行: 碰撞数=0 (预期 0)`。

查重脚本：`/tmp/w587_dedup.sh`；原始输出：`/tmp/w587_dedup.out`。

## 五、二阶三阶影响 + 反例边界 + 认知成本

### 二阶影响

- 三包当前不被任何现有模块引用，属纯内核状态机；接线侧后续只能通过 `dispatch(event)` 改状态，`state/stage/reason/lastMark/stats` 均为私有 set，外部不可就地篡改。
- Stats 为不可变 data class，累计计数通过编译器生成的 `copy` 递增；`snapshot()` 键名稳定，后续壳层观测打点可直接消费，不参与 Ready/Degraded 判定。
- 降级置位 `degraded` 一旦发生即保持，直到 `Reset` 才清；`Reset` 只清状态、不清累计统计，与参考包口径一致。

### 三阶影响

- 后续壳层若按 Stage 做 UI 降级展示，需注意 Empty（未设主键）与 Failed（非法输入）语义不同：Empty 可继续下发主键事件，Failed 后所有事件一律 REJECTED。
- 若未来给 A/C 包增补 Float 入参，必须同步补 NaN/Inf → Failed/INVALID 分支（当前 A/C 入参全为 Int，该分支不可达，属契约对齐保留）。
- 三包同构，后续新增同构包可直接套本范式；但泛化名（如 `PlateaSpec/PlateaState`）再开新包时需继续做 L5 避让。

### 反例边界（≥3）

- 边界值不判 flag：channel=12 不夹窄、sheen=0.2 不发脆、rise=30 不下沉；测试已锁边界值与越界值两侧。
- 越界极值钳回区间且不抛异常：channel=-1/61、lip=-2/55、needle=-1/21、sheen=-0.2/1.2、width=400/7000、rise=-20/500，均钳到对应上下限并计 clamped。
- Empty 态下发 secondary 事件（唇厚 / 闪泽比 / 起坡）被拒，快照保持空态，但 eventTotal 仍计入。
- B 包闪泽比 NaN / ±Inf 直接落 Failed，此后事件一律 REJECTED；本包无 Failed 自恢复路径（Reset 仅用于回到 Empty）。
- 同值重复下发走 idempotent：不计 success、不改快照、不重复计 clamped/flag。

### 认知成本

- 三包结构同构：读通一个 Model/Host/Stats/Test 范式即可类推另外两个；KDoc 已在每件首行说明收口职责与适用条件。
- 命名差异来源：A 类型前缀 `Scotia5`、B 类型前缀 `Stibnite2`、C 类型前缀 `Platea`，而事件/标记/宿主/统计用包名前缀；C 按派单锁定 `ReadingPlateaHost`/`ReadingPlateaStats` 大写 P，Event/Mark/Stage 用 `Readingplatea` 小写 p；差异为锁定口径，非随意取名，已在 Model KDoc 注明。
- 状态机迁移要点逐条写在 Host 类 KDoc（判据①–⑦），接手工程师无需翻历史轨迹即可对照判据核行为。

## 六、未验证项

- 编译与单测未跑：本单禁令为禁本地编译（不得跑 gradlew/gradle/javac/kotlinc），编译只走云端 CI；基准值均为公式复算，待 green-next 复核。
- `snapshot()` 键名被接线侧消费的上下游兼容性未核（本单无消费方）。
- 全仓口径查重、全仓 lint 主脚本未跑（目录级口径已过，全仓留 CI）。
- 三包与 Legado 既有排版引擎的接线集成未在本单范围。

## 七、交接

- 源码落位：main/test 对应目录见第一节清单。
- 本地备份：`/home/user/host-backup/shelfscotia5/{main,test}/`、`/home/user/host-backup/inkstibnite2/{main,test}/`、`/home/user/host-backup/readingplatea/{main,test}/`；本报告同份备份至 `/home/user/host-backup/`。
- 后续动作：云端 CI 出包链 green-next 后复核编译与 45 条单测；若 CI 报红，按最小改动修红并回贴本单。

## 八、新发现问题

- [已记录] A/C 两包 `INVALID` 标记与 `Failed` 分支在 Int 入参下不可达，属契约对齐保留；B 包闪泽比为 Float，已真做 NaN/Inf → Failed/INVALID 分支并各配一条测试。
- [已记录] core/host 下同构包已逾八百，泛化类型名（`PlateaSpec/PlateaState` 类）后续再开新包需持续做 L5 避让；本单已核零碰撞。
- [观察] 参考包与本单沿用同一计数口径：flag 在 secondary 成功事件上也会重复计 flag；若业务要求 flag 只计首次触发，需跨包统一改造，不在本单范围。
- [已记录] 本单未跑编译/单测，所有基准值为公式复算，存在待 CI 复核的未验证面。
- [观察] 本机高频 git 操作与整仓枚举曾触发负载熔断；本单四闸 / 查重均限定本单目录，L5 用 ripgrep 单次交替匹配避免逐名遍历，全仓口径留 CI。

## 九、尾部锚点

- 域: core/host/{shelfscotia5,inkstibnite2,readingplatea}
- 未验证: 编译+单测，待 green-next
- state: 待验
- RECEIPT: W587 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

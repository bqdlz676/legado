# 写码-W481-批单-shelfquirk-inkashen-readingperistyle-20261205

## §范围
一次性写码单 W-481：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfquirk/`：ShelfquirkModel.kt / ShelfquirkHost.kt / ShelfquirkStats.kt
2. `inkashen/`：InkashenModel.kt / InkashenHost.kt / InkashenStats.kt
3. `readingperistyle/`：ReadingperistyleModel.kt / ReadingperistyleHost.kt / ReadingperistyleStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfquirk/ShelfquirkHostTest.kt`（19 条 @Test）
2. `inkashen/InkashenHostTest.kt`（18 条 @Test）
3. `readingperistyle/ReadingperistyleHostTest.kt`（18 条 @Test）

合计 12 文件，物理行 1700；@Test 共 55 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfquirk（书架折角）
- ① filletRadiusMm 钳到 [0, 25]，越界计 clamped：`ShelfquirkHost.kt:142`（clamped 判定）、`:143`（coerceIn）。
- ② cornerAngleDeg 钳到 [30, 90]，越界计 clamped：`ShelfquirkHost.kt:184`、`:185`。
- ③ softening = min(1, radius/25 × 0.6 + (1 − angle/90) × 0.4)，钳到 [0,1]：`ShelfquirkHost.kt:203`（recomputeSoftening）、`:207`（min + coerceIn）。
- ④ radius < 1mm 且 angle > 85° 时 chipped=true，计 chipped：`ShelfquirkHost.kt:211`（refreshChipped）、`:212`（angleKnown 守卫 + 闸门比较）、`:213`（跃迁落账），`publish()` 状态落盘。
- ⑤ 同半径同角度幂等，计 idempotent：`ShelfquirkHost.kt:135`、`:177`。
- ⑥ Ready/Degraded(有 clamped/chipped)/Empty(未设折角)/Failed：`ShelfquirkHost.kt:236-243`（`:241` Empty）。

### 包 B inkashen（墨灰）
- ① ashCoverRatio 钳到 [0, 1]，越界计 clamped：`InkashenHost.kt:130`、`:131`。
- ② inkColdness 钳到 [0, 1]，越界计 clamped：`InkashenHost.kt:170`、`:171`。
- ③ desolation = min(1, cover×0.5 + coldness×0.5)，钳到 [0,1]：`InkashenHost.kt:191`（recomputeDesolation）、`:195`（min + coerceIn）。
- ④ desolation > 0.85 时 deadGray=true，计 deadGray：`InkashenHost.kt:199`（refreshDeadGray）、`:200`（闸门比较）、`:201`（跃迁落账）。
- ⑤ 同覆盖同冷度幂等，计 idempotent：`InkashenHost.kt:123`、`:163`。
- ⑥ Ready/Degraded(clamped/deadGray)/Empty(未设覆盖比)/Failed：`InkashenHost.kt:223-230`（`:228` Empty）。

### 包 C readingperistyle（阅读列柱廊）
- ① columnCount 钳到 [6, 40]，越界计 clamped：`ReadingperistyleHost.kt:129`、`:130`。
- ② columnSlenderness 钳到 [0, 1]，越界计 clamped：`ReadingperistyleHost.kt:173`、`:174`。
- ③ rhythm = min(1, count/40 × 0.4 + slenderness × 0.6)，钳到 [0,1]：`ReadingperistyleHost.kt:194`（recomputeRhythm）、`:198`（min + coerceIn）。
- ④ columnSlenderness < 0.2 时 blocksView=true，计 blocksView：`ReadingperistyleHost.kt:202`（refreshBlocks）、`:203`（闸门比较）、`:204`（跃迁落账）。
- ⑤ 同柱数同柱粗比幂等，计 idempotent：`ReadingperistyleHost.kt:122`、`:166`。
- ⑥ Ready/Degraded(clamped/blocksView)/Empty(未设柱数)/Failed：`ReadingperistyleHost.kt:226-233`（`:231` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfquirk|inkashen|readingperistyle'` → `inkashen` / `readingperistyle` / `shelfquirk`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfquirk|inkashen|readingperistyle'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfquirk|Inkashen|Readingperistyle|QuirkSpec|QuirkState|AshenSpec|AshenState|PeristyleSpec|PeristyleState'`，12 个生产/测试基名各计数 = 1（Shelfquirk/Inkashen/Readingperistyle 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfquirk|QuirkSpec|QuirkState|Inkashen|AshenSpec|AshenState|Readingperistyle|PeristyleSpec|PeristyleState' core --include=*.kt | grep -vE '/(shelfquirk|inkashen|readingperistyle)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfquirk|inkashen|readingperistyle|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，一次性传入 12 件与逐文件单件驱动均 RC=124 超时（单文件 30s 即被熔断，属阻塞式扫描而非语法报错；未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3337 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记跃迁计数：chipped/deadGray/blocksView 均只在 false→true 跃迁时落账一次，避免同态双计；标记布尔值在每次重算后回写快照。若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要待第二维事件落账（A 包角度未上报前由 angleKnown 守卫不判崩角），快照布尔值不提前置位。
- 三阶·乱序投递门槛：第二维事件（角度 / 冷度 / 柱粗比）在第一维（半径 / 覆盖比 / 柱数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包半径恰 1mm 不崩角，B 包萧索恰 0.85 不死灰，C 包柱粗比恰 0.2 不遮景，三条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（半径 0.9mm / 萧索 0.86 / 柱粗比 0.19）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成崩角 / 死灰 / 遮景；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负柔化 / 负萧索 / 负节奏；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（柱数）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。C 包柱数为 Int，折算路径显式 `toFloat()`，基准常量取 Float，避免 Int/Float 混算歧义；其余入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 55 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 55 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfquirk`，类名前缀 `Shelfquirk*`，Spec/State 取 `Quirk*`；B 包 `inkashen` → `Inkashen*`，Spec/State 取 `Ashen*`；C 包 `readingperistyle` → `Readingperistyle*`，Spec/State 取 `Peristyle*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfquirkHost/InkashenHost/ReadingperistyleHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架折角柔化崩角、墨灰萧索死灰、列柱廊节奏遮景对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包角度未上报前默认 90° 不参与崩角判定（angleKnown 守卫），避免空数据误报；B 包冷度默认 0、C 包柱粗比默认 1 均不触发对应负向标记，空数据不误报。
- 待裁：本单 grep 已确认 `QuirkSpec/QuirkState/AshenSpec/AshenState/PeristyleSpec/PeristyleState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：C 包柱数为 Int，折算路径 `count.toFloat()/40f × 0.4` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢，单文件 user 时间即阻塞），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfquirk,inkashen,readingperistyle}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W481 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0

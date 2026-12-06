# 写码-W482-批单-shelfniche-inkcharcoal-readingparlor-20261205

## §范围
一次性写码单 W-482：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfniche/`：ShelfnicheModel.kt / ShelfnicheHost.kt / ShelfnicheStats.kt
2. `inkcharcoal/`：InkcharcoalModel.kt / InkcharcoalHost.kt / InkcharcoalStats.kt
3. `readingparlor/`：ReadingparlorModel.kt / ReadingparlorHost.kt / ReadingparlorStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfniche/ShelfnicheHostTest.kt`（17 条 @Test）
2. `inkcharcoal/InkcharcoalHostTest.kt`（17 条 @Test）
3. `readingparlor/ReadingparlorHostTest.kt`（17 条 @Test）

合计 12 文件，物理行 1656；@Test 共 51 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfniche（书架壁龛位）
- ① nicheDepthMm 钳到 [100, 500]，越界计 clamped：`ShelfnicheHost.kt:139`（clamped 判定）、`:140`（coerceIn）。
- ② nicheWidthMm 钳到 [100, 800]，越界计 clamped：`ShelfnicheHost.kt:176`、`:177`。
- ③ margin = min(1, nicheDepthMm/500 × 0.5 + nicheWidthMm/800 × 0.5)，钳到 [0,1]：`ShelfnicheHost.kt:201`（recomputeMargin）、`:205`（min + coerceIn）。
- ④ margin < 0.2 时 jammed=true，计 jammed：`ShelfnicheHost.kt:145`（龛深维度只读回写）、`:181`（龛宽维度计数路径），闸门 `:57` JAMMED_GATE，`publish()` 状态落盘 `:249`。
- ⑤ 同深同宽幂等，计 idempotent：`ShelfnicheHost.kt:132`、`:169`。
- ⑥ Ready/Degraded(有 clamped/jammed)/Empty(未设龛深)/Failed：`ShelfnicheHost.kt:224-231`（`:229` Empty）。

### 包 B inkcharcoal（墨炭）
- ① carbonBlockCount 钳到 [1, 20]，越界计 clamped：`InkcharcoalHost.kt:132`、`:133`。
- ② inkBlackness 钳到 [0, 1]，越界计 clamped：`InkcharcoalHost.kt:173`、`:174`。
- ③ density = min(1, carbonBlockCount/20 × 0.5 + inkBlackness × 0.5)，钳到 [0,1]：`InkcharcoalHost.kt:198`（recomputeDensity）、`:202`（min + coerceIn）。
- ④ inkBlackness > 0.95 时 scorched=true，计 scorched：`InkcharcoalHost.kt:138`（块数维度只读回写）、`:178`（黑度维度计数路径），闸门 `:54` SCORCH_GATE，`publish()` 状态落盘 `:246`。
- ⑤ 同块同黑幂等，计 idempotent：`InkcharcoalHost.kt:125`、`:166`。
- ⑥ Ready/Degraded(clamped/scorched)/Empty(未设炭块)/Failed：`InkcharcoalHost.kt:221-228`（`:226` Empty）。

### 包 C readingparlor（阅读起居室）
- ① seatingDistanceDp 钳到 [400, 2000]，越界计 clamped：`ReadingparlorHost.kt:140`、`:141`。
- ② bookWallRatio 钳到 [0, 1]，越界计 clamped：`ReadingparlorHost.kt:181`、`:182`。
- ③ cosiness = min(1, (1 − |座距−1200|/2000)×0.5 + 书墙比×0.5)，钳到 [0,1]：`ReadingparlorHost.kt:206`（recomputeCosiness）、`:210`（min + coerceIn）。
- ④ cosiness < 0.25 时 cramped=true，计 cramped：`ReadingparlorHost.kt:146`（座距维度只读回写）、`:186`（书墙比维度计数路径），闸门 `:58` CRAMP_GATE，`publish()` 状态落盘 `:254`。
- ⑤ 同距同比幂等，计 idempotent：`ReadingparlorHost.kt:133`、`:174`。
- ⑥ Ready/Degraded(clamped/cramped)/Empty(未设座距)/Failed：`ReadingparlorHost.kt:229-236`（`:234` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfniche|inkcharcoal|readingparlor'` → `inkcharcoal` / `readingparlor` / `shelfniche`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfniche|inkcharcoal|readingparlor'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfniche|Inkcharcoal|Readingparlor|NicheSpec|NicheState|CharcoalSpec|CharcoalState|ParlorSpec|ParlorState'`，12 个生产/测试基名各计数 = 1（Shelfniche/Inkcharcoal/Readingparlor 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfniche|NicheSpec|NicheState|Inkcharcoal|CharcoalSpec|CharcoalState|Readingparlor|ParlorSpec|ParlorState' core --include=*.kt | grep -vE '/(shelfniche|inkcharcoal|readingparlor)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfniche|inkcharcoal|readingparlor|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，一次性传入 12 件 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3334 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：jammed/scorched/cramped 分别归属龛宽 / 黑度 / 书墙比维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（龛宽 / 黑度 / 书墙比）在第一维（龛深 / 炭块 / 座距）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包余裕度恰 0.2 不判塞满，B 包黑度恰 0.95 不判焦死，C 包舒适度恰 0.25 不判局促，三条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（龛宽 150mm / 黑度 0.96）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成塞满 / 焦死 / 局促；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负余裕度 / 负沉厚度 / 负舒适度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（炭块数）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包块数为 Int，折算路径显式 `toFloat()`，避免 Int/Float 混算歧义；其余入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 51 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 51 条后基线抬升由调度侧同提交处理。
- C 包局促分支在钳制合法域内不可达（见 §新发现问题），crampedCount 的正向落账路径待规格复核后补测。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfniche`，类名前缀 `Shelfniche*`，Spec/State 取 `Niche*`；B 包 `inkcharcoal` → `Inkcharcoal*`，Spec/State 取 `Charcoal*`；C 包 `readingparlor` → `Readingparlor*`，Spec/State 取 `Parlor*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfniche` ≠ 既有 `readingalcove`，无撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 待裁：C 包判据③公式在钳制合法域内（座距 [400,2000]、墙比 [0,1]）cosiness 下限为 0.3（座距 400/2000、墙比 0 时），高于判据④局促闸门 0.25；即 cramped 分支在合法输入下不可达，crampedCount 无正向落账路径。分支按契约原样保留，需规格复核是下调闸门、放宽座距域，还是调整折算分母；复核前不擅改阈值。
- 已入队：三个 Host（ShelfnicheHost/InkcharcoalHost/ReadingparlorHost）及三包公开符号均无生产调用方，需后续接线单把三包接入壁龛陈列余裕、墨炭沉厚焦死、起居室久坐舒适对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包龛宽未设前默认 100mm、B 包炭块未设前默认 1 块、C 包书墙比未设前默认 0；第二维默认值均不触发对应负向标记（jammed/scorched/cramped 读取均有 known 守卫），空数据不误报。
- 已处置：B 包炭块数为 Int，折算路径 `blocks.toFloat()/BLOCK_BASE × WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `NicheSpec/NicheState/CharcoalSpec/CharcoalState/ParlorSpec/ParlorState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfniche,inkcharcoal,readingparlor}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W482 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0

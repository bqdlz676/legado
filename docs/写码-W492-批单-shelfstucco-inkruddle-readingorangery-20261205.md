# 写码-W492-批单-shelfstucco-inkruddle-readingorangery-20261205

## §范围
一次性写码单 W-492：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfstucco/`：ShelfstuccoModel.kt / ShelfstuccoHost.kt / ShelfstuccoStats.kt
2. `inkruddle/`：InkruddleModel.kt / InkruddleHost.kt / InkruddleStats.kt
3. `readingorangery/`：ReadingorangeryModel.kt / ReadingorangeryHost.kt / ReadingorangeryStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfstucco/ShelfstuccoHostTest.kt`（18 条 @Test）
2. `inkruddle/InkruddleHostTest.kt`（17 条 @Test）
3. `readingorangery/ReadingorangeryHostTest.kt`（17 条 @Test）

合计 12 文件，物理行 1633；@Test 共 52 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfstucco（书架灰泥饰面）
- ① plasterThicknessMm 钳到 [1, 30]，越界计 clamped：`ShelfstuccoHost.kt:137`（clamped 判定）、`:138`（coerceIn）。
- ② sandRatio 钳到 [0, 1]，越界计 clamped：`ShelfstuccoHost.kt:182`、`:183`。
- ③ adhesion = min(1, 厚度/30×0.4 + (1 − |砂灰比−0.5|/1.0)×0.6)，钳到 [0,1]：`ShelfstuccoHost.kt:202`（recomputeAdhesion）、`:206`（min + coerceIn）。
- ④ plasterThicknessMm > 24 时 shelling=true，计 shelling：`ShelfstuccoHost.kt:142`（厚度维度置位）、`:188`（砂灰维度只读回写），闸门常量 `SHELL_GATE` 在 companion，计数落账 `:151`，`publish()` 状态落盘。
- ⑤ 同厚同砂幂等，计 idempotent：`ShelfstuccoHost.kt:130`、`:175`。
- ⑥ Ready/Degraded(有 clamped/shelling)/Empty(未设灰厚)/Failed：`ShelfstuccoHost.kt:229`（Empty）、`:230`（Degraded）、`:231`（Ready）。

### 包 B inkruddle（赭石墨）
- ① ochrePowderG 钳到 [0, 80]，越界计 clamped：`InkruddleHost.kt:133`、`:134`。
- ② glueViscosity 钳到 [0, 1]，越界计 clamped：`InkruddleHost.kt:173`、`:174`。
- ③ earthTone = min(1, 赭粉/80×0.6 + (1 − 黏度)×0.4)，钳到 [0,1]：`InkruddleHost.kt:198`（recomputeTone）、`:202`（min + coerceIn）。
- ④ glueViscosity < 0.2 时 sediment=true，计 sediment：`InkruddleHost.kt:139`（粉量维度只读回写）、`:178`（黏度维度置位），闸门常量 `SEDIMENT_GATE` 在 companion，计数落账 `:187`，`publish()` 状态落盘。
- ⑤ 同粉同胶幂等，计 idempotent：`InkruddleHost.kt:126`、`:166`。
- ⑥ Ready/Degraded(clamped/sediment)/Empty(未设赭粉)/Failed：`InkruddleHost.kt:225`（Empty）、`:226`（Degraded）、`:227`（Ready）。

### 包 C readingorangery（阅读橙园温室）
- ① glassPaneCount 钳到 [4, 40]，越界计 clamped：`ReadingorangeryHost.kt:129`、`:130`。
- ② humidityRatio 钳到 [0, 1]，越界计 clamped：`ReadingorangeryHost.kt:169`、`:170`。
- ③ winterLight = min(1, 格数/40×0.6 + (1 − 湿度)×0.4)，钳到 [0,1]：`ReadingorangeryHost.kt:194`（recomputeLight）、`:198`（min + coerceIn）。
- ④ humidityRatio > 0.8 时 damp=true，计 damp：`ReadingorangeryHost.kt:135`（格数维度只读回写）、`:174`（湿度维度置位），闸门常量 `DAMP_GATE` 在 companion，计数落账 `:183`，`publish()` 状态落盘。
- ⑤ 同格同湿幂等，计 idempotent：`ReadingorangeryHost.kt:122`、`:162`。
- ⑥ Ready/Degraded(clamped/damp)/Empty(未设玻璃)/Failed：`ReadingorangeryHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfstucco|inkruddle|readingorangery'` → `inkruddle` / `readingorangery` / `shelfstucco`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfstucco|inkruddle|readingorangery'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfstucco|Inkruddle|Readingorangery'`，12 个生产/测试基名各计数 = 1（Shelfstucco/Inkruddle/Readingorangery 的 Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfstucco|StuccoSpec|StuccoState|Inkruddle|RuddleSpec|RuddleState|Readingorangery|OrangerySpec|OrangeryState' core --include=*.kt | grep -vE '/(shelfstucco|inkruddle|readingorangery)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfstucco|inkruddle|readingorangery|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3457 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：shelling/sediment/damp 分别归属厚度 / 黏度 / 湿度维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 SHELLING/SEDIMENT/DAMP 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（砂灰比 / 黏度 / 湿度）在第一维（厚度 / 赭粉 / 玻璃）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包厚度恰 24mm 不判起壳，B 包黏度恰 0.2 不判沉渣，C 包湿度恰 0.8 不判返潮；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成起壳 / 沉渣 / 返潮；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负附着力 / 负沉稳度 / 负阅读光；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包格数为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。C 包格数为 Int，折算路径显式 `panes.toFloat()/PANE_BASE × WEIGHT`，避免 Int/Float 混算歧义；A/B 入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 52 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 52 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 格数无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfstucco`，类名前缀 `Shelfstucco*`，Spec/State 取 `Stucco*`；B 包 `inkruddle` → `Inkruddle*`，Spec/State 取 `Ruddle*`；C 包 `readingorangery` → `Readingorangery*`，Spec/State 取 `Orangery*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 待裁：C 包判据④返潮分支在合法域内可达（湿度 > 0.8 有正向用例），但四态中的 Failed 分支在合法输入下不可达（Int 格数无非有限形态，仅湿度 Float 可喂 NaN）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法格数收口路径，待规格复核，复核前不擅改。
- 已入队：三个 Host（ShelfstuccoHost/InkruddleHost/ReadingorangeryHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入饰面附着力、赭石墨沉稳度、温室阅读光对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包厚度未设前默认 1、B 包赭粉未设前默认 0、C 包格数未设前默认 4；第二维默认值均不触发对应负向标记（shelling/sediment/damp 读取均有 known 守卫），空数据不误报。
- 已处置：C 包格数为 Int，折算路径 `panes.toFloat()/PANE_BASE × PANE_WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `StuccoSpec/StuccoState/RuddleSpec/RuddleState/OrangerySpec/OrangeryState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfstucco,inkruddle,readingorangery}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W492 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0

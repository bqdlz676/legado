# 写码-W501-批单-shelfmutule-inkgamboge-readingpantheon-20261205

## §范围
一次性写码单 W-501：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfmutule/`：ShelfmutuleModel.kt / ShelfmutuleHost.kt / ShelfmutuleStats.kt
2. `inkgamboge/`：InkgambogeModel.kt / InkgambogeHost.kt / InkgambogeStats.kt
3. `readingpantheon/`：ReadingpantheonModel.kt / ReadingpantheonHost.kt / ReadingpantheonStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfmutule/ShelfmutuleHostTest.kt`（15 条 @Test）
2. `inkgamboge/InkgambogeHostTest.kt`（15 条 @Test）
3. `readingpantheon/ReadingpantheonHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1597；@Test 共 46 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfmutule（书架托块）
- ① blockCount 钳到 [1, 20]，越界计 clamped：`ShelfmutuleHost.kt:126`（clamped 判定）、`:127`（coerceIn）。
- ② insetMm 钳到 [10, 120]，越界计 clamped：`ShelfmutuleHost.kt:172`、`:173`。
- ③ bearing = min(1, 托块数/20×0.5 + 嵌墙深/120×0.5)，钳到 [0,1]：`ShelfmutuleHost.kt:214`（recomputeBearing）、`:218`（min + coerceIn）。
- ④ insetMm < 30 时 hollow=true，计 hollow：`ShelfmutuleHost.kt:132`（托块路径带 insetKnown 守卫）、`:178`（嵌墙深路径），闸门常量 `HOLLOW_THRESHOLD` 在 `:48`，计数落账 `:141` / `:187`，`publish()` 状态落盘 `:246`-`:250`。
- ⑤ 同托块同嵌墙深幂等，计 idempotent：`ShelfmutuleHost.kt:119`、`:165`。
- ⑥ Ready/Degraded(有 clamped/hollow)/Empty(未设托块)/Failed：`ShelfmutuleHost.kt:226`（Empty）、`:227`（Degraded）、`:228`（Ready）。

### 包 B inkgamboge（藤黄墨）
- ① gambogeResinG 钳到 [0, 50]，越界计 clamped：`InkgambogeHost.kt:134`、`:135`。
- ② waterTempC 钳到 [10, 100]，越界计 clamped：`InkgambogeHost.kt:180`、`:181`。
- ③ brightness = min(1, 脂量/50×0.6 + (1 − |水温−55|/100)×0.4)，钳到 [0,1]：`InkgambogeHost.kt:222`（recomputeBrightness）、`:226`（min + coerceIn）。
- ④ waterTempC > 85 时 dulled=true，计 dulled：`InkgambogeHost.kt:140`（脂量路径带 tempKnown 守卫）、`:186`（水温路径），闸门常量 `DULL_THRESHOLD` 在 `:52`，计数落账 `:149` / `:195`，`publish()` 状态落盘 `:254`-`:258`。
- ⑤ 同脂量同水温幂等，计 idempotent：`InkgambogeHost.kt:127`、`:173`。
- ⑥ Ready/Degraded(clamped/dulled)/Empty(未设脂量)/Failed：`InkgambogeHost.kt:234`（Empty）、`:235`（Degraded）、`:236`（Ready）。

### 包 C readingpantheon（阅读诸贤圆厅）
- ① nicheCount 钳到 [4, 32]，越界计 clamped：`ReadingpantheonHost.kt:129`、`:130`。
- ② oculusDiameterMm 钳到 [400, 4000]，越界计 clamped：`ReadingpantheonHost.kt:175`、`:176`。
- ③ grandeur = min(1, 壁龛/32×0.5 + 口径/4000×0.5)，钳到 [0,1]：`ReadingpantheonHost.kt:217`（recomputeGrandeur）、`:221`（min + coerceIn）。
- ④ 口径 > 3000 且壁龛 < 8 时 unbalanced=true，计 unbalanced：`ReadingpantheonHost.kt:135`（壁龛路径带 oculusKnown 守卫）、`:181`（口径路径），闸门常量 `OCULUS_BIG` 在 `:48`、`NICHE_FEW` 在 `:51`，计数落账 `:144` / `:190`，`publish()` 状态落盘 `:249`-`:253`。
- ⑤ 同壁龛同口径幂等，计 idempotent：`ReadingpantheonHost.kt:122`、`:168`。
- ⑥ Ready/Degraded(clamped/unbalanced)/Empty(未设壁龛)/Failed：`ReadingpantheonHost.kt:229`（Empty）、`:230`（Degraded）、`:231`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfmutule|inkgamboge|readingpantheon'` → `inkgamboge` / `readingpantheon` / `shelfmutule`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfmutule|inkgamboge|readingpantheon'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfmutule|Inkgamboge|Readingpantheon'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfmutule|MutuleSpec|MutuleState|Inkgamboge|GambogeSpec|GambogeState|Readingpantheon|PantheonSpec|PantheonState' core app --include=*.kt | grep -vE '/(shelfmutule|inkgamboge|readingpantheon)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅标准库 `kotlin.math.abs` / `kotlin.math.min` + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test`；同包符号无需 import；`grep -vE 'shelfmutule|inkgamboge|readingpantheon|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3577 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：hollow/dulled/unbalanced 分别归属嵌墙深 / 水温 / 口径维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独上报而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位（带 known 守卫，空数据不误报）。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 HOLLOW/DULLED/UNBALANCED 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（嵌墙深 / 水温 / 口径）在第一维（托块数 / 脂量 / 壁龛数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包嵌墙深恰 30mm 不判脱空，B 包水温恰 85℃ 不判发暗，C 包口径恰 3000mm 或壁龛恰 8 不判失衡；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成脱空 / 发暗 / 失衡；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负悬挑承载 / 负透亮 / 负庄重；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A/C 包首维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/C 包首维为 Int，折算路径显式 `blockCount.toFloat()/BASE × WEIGHT`、`nicheCount.toFloat()/BASE × WEIGHT`，避免 Int/Float 混算歧义；B 包两维均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 46 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 46 条后基线抬升由调度侧同提交处理。
- A/C 包 Failed / INVALID / reason 收口在首维合法输入下不可达（Int 托块数 / 壁龛数无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfmutule`，类名前缀 `Shelfmutule*`，Spec/State 取 `Mutule*`；B 包 `inkgamboge` → `Inkgamboge*`，Spec/State 取 `Gamboge*`；C 包 `readingpantheon` → `Readingpantheon*`，Spec/State 取 `Pantheon*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfmutuleHost/InkgambogeHost/ReadingpantheonHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入托块悬挑承载、藤黄墨透亮、圆厅庄重对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：A/C 包判据④负向分支在合法域内可达（嵌墙深 <30 / 口径 >3000 且壁龛 <8 有正向用例），但四态中的 Failed 分支在首维合法输入下不可达（Int 托块数 / 壁龛数无非有限形态，仅 Float 维度可喂 NaN/∞）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：A 包托块未设前默认 0、B 包脂量未设前默认 0、C 包壁龛未设前默认 0；第二维默认值均不触发对应负向标记（hollow/dulled/unbalanced 读取均有 known 守卫），空数据不误报。
- 已处置：C 包失衡判定为双条件（口径 >3000 且壁龛 <8），壁龛事件不重算口径侧缺失，口径未上报前不会因 0 口径误报失衡；壁龛钳制后恒 ≥4，折算路径不会除零。
- 已处置：A/C 包首维为 Int，折算路径显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `MutuleSpec/MutuleState/GambogeSpec/GambogeState/PantheonSpec/PantheonState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：本单 `fail()` 收口不记 rejectedCount（对齐 INVALID 独立口径与既有批单报告口径）；与仓内个别样例包 `fail` 内累加拒数的旧写法不同，属按契约校正，未改动任何既有件。

---
域: core/host/{shelfmutule,inkgamboge,readingpantheon}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W501 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0

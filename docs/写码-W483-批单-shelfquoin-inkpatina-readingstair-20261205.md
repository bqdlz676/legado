# 写码-W483-批单-shelfquoin-inkpatina-readingstair-20261205

## §范围
一次性写码单 W-483：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfquoin/`：ShelfquoinModel.kt / ShelfquoinHost.kt / ShelfquoinStats.kt
2. `inkpatina/`：InkpatinaModel.kt / InkpatinaHost.kt / InkpatinaStats.kt
3. `readingstair/`：ReadingstairModel.kt / ReadingstairHost.kt / ReadingstairStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfquoin/ShelfquoinHostTest.kt`（18 条 @Test）
2. `inkpatina/InkpatinaHostTest.kt`（19 条 @Test）
3. `readingstair/ReadingstairHostTest.kt`（19 条 @Test）

合计 12 文件，物理行 1722；@Test 共 56 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfquoin（书架隅石）
- ① quoinCount 钳到 [1, 24]，越界计 clamped：`ShelfquoinHost.kt:132`（clamped 判定）、`:133`（coerceIn）。
- ② interlockRatio 钳到 [0, 1]，越界计 clamped：`ShelfquoinHost.kt:174`、`:175`。
- ③ stability = min(1, count/24 × 0.6 + interlockRatio × 0.4)，钳到 [0,1]：`ShelfquoinHost.kt:193`（recomputeStability）、`:197`（min + coerceIn）。
- ④ stability < 0.3 时 loose=true，计 loose：`ShelfquoinHost.kt:201`（refreshLoose 跃迁落账），闸门 `:58` LOOSE_GATE，`publish()` 状态落盘 `:251`。
- ⑤ 同石数同咬合度幂等，计 idempotent：`ShelfquoinHost.kt:125`（石数维度）、`:167`（咬合度维度）。
- ⑥ Ready/Degraded(有 clamped/loose)/Empty(未设石数)/Failed：`ShelfquoinHost.kt:226-233`（`:231` Empty）。

### 包 B inkpatina（墨锈）
- ① agingYears 钳到 [0, 200]，越界计 clamped：`InkpatinaHost.kt:135`、`:136`。
- ② oxidizeRatio 钳到 [0, 1]，越界计 clamped：`InkpatinaHost.kt:177`、`:178`。
- ③ patinaDepth = min(1, years/200 × 0.7 + oxidizeRatio × 0.3)，钳到 [0,1]：`InkpatinaHost.kt:196`（recomputeDepth）、`:200`（min + coerceIn）。
- ④ oxidizeRatio > 0.9 且 agingYears > 150 时 eroded=true，计 eroded：`InkpatinaHost.kt:204`（refreshEroded 跃迁落账），闸门 `:57` ERODE_RATIO_GATE / `:61` ERODE_YEARS_GATE，`publish()` 状态落盘 `:254`。
- ⑤ 同年数同氧化度幂等，计 idempotent：`InkpatinaHost.kt:128`（年数维度）、`:170`（氧化度维度）。
- ⑥ Ready/Degraded(clamped/eroded)/Empty(未设年数)/Failed：`InkpatinaHost.kt:229-236`（`:234` Empty）。

### 包 C readingstair（阅读阶梯）
- ① riserMm 钳到 [120, 220]，越界计 clamped：`ReadingstairHost.kt:143`、`:144`。
- ② treadMm 钳到 [200, 400]，越界计 clamped：`ReadingstairHost.kt:185`、`:186`。
- ③ comfort = min(1, (1 − |踏步高−170|/220)×0.5 + 踏面深/400×0.5)，钳到 [0,1]：`ReadingstairHost.kt:204`（recomputeComfort）、`:208`（min + coerceIn）。
- ④ riserMm > 200 时 steep=true，计 steep：`ReadingstairHost.kt:212`（refreshSteep 跃迁落账），闸门 `:60` STEEP_GATE，`publish()` 状态落盘 `:262`。
- ⑤ 同踏步高同踏面深幂等，计 idempotent：`ReadingstairHost.kt:136`（踏步高维度）、`:178`（踏面深维度）。
- ⑥ Ready/Degraded(clamped/steep)/Empty(未设踏步)/Failed：`ReadingstairHost.kt:237-244`（`:242` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfquoin|inkpatina|readingstair'` → `inkpatina` / `readingstair` / `shelfquoin`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfquoin|inkpatina|readingstair'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfquoin|Inkpatina|Readingstair|QuoinSpec|QuoinState|PatinaSpec|PatinaState|StairSpec|StairState'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfquoin|QuoinSpec|QuoinState|Inkpatina|PatinaSpec|PatinaState|Readingstair|StairSpec|StairState' core --include=*.kt | grep -vE '/(shelfquoin|inkpatina|readingstair)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfquoin|inkpatina|readingstair|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，一次性传入 12 件 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3397 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：loose/eroded/steep 分别在各自跃迁时落账，另一维度事件只回读快照布尔、不重复累计，避免同态双计；但若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位（见 §新发现问题 已处置项）。
- 三阶·乱序投递门槛：第二维事件（咬合度 / 氧化度 / 踏面深）在第一维（石数 / 年数 / 踏步高）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包稳固度恰 0.3 不判松动，B 包年数恰 150 / 氧化度恰 0.9 不判蚀穿，C 包踏步高恰 200mm 不判陡危，三条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（石数 11 / 氧化度 0.95 / 踏步高 201）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成松动 / 蚀穿 / 陡危；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负稳固度 / 负包浆厚 / 负舒适度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（隅石数 / 陈化年数）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A 包石数、B 包年数为 Int，折算路径显式 `toFloat()`，避免 Int/Float 混算歧义；其余入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 56 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 56 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfquoin`，类名前缀 `Shelfquoin*`，Spec/State 取 `Quoin*`；B 包 `inkpatina` → `Inkpatina*`，Spec/State 取 `Patina*`；C 包 `readingstair` → `Readingstair*`，Spec/State 取 `Stair*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfquoin/inkpatina/readingstair` 不与既有目录撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfquoinHost/InkpatinaHost/ReadingstairHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架隅石稳固、墨锈包浆蚀穿、阅读阶梯舒适对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包咬合度未设前默认 0、B 包氧化度未设前默认 0、C 包踏面深未设前默认 200mm；第二维默认值均不触发对应负向标记（loose/eroded/steep 读取均有 known 守卫），空数据不误报。
- 已处置：A 包石数、B 包年数为 Int，折算路径 `count.toFloat()/COUNT_BASE × WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `QuoinSpec/QuoinState/PatinaSpec/PatinaState/StairSpec/StairState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfquoin,inkpatina,readingstair}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W483 | 新建 12 | 测试 56 条 | 判废 0 | 对照组 0

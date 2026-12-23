# 写码-W475-批单-shelfstring-inkgranite-readingcasement-20261205

## §范围
一次性写码单 W-475：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfstring/`：ShelfstringModel.kt / ShelfstringHost.kt / ShelfstringStats.kt
2. `inkgranite/`：InkgraniteModel.kt / InkgraniteHost.kt / InkgraniteStats.kt
3. `readingcasement/`：ReadingcasementModel.kt / ReadingcasementHost.kt / ReadingcasementStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfstring/ShelfstringHostTest.kt`（16 条 @Test）
2. `inkgranite/InkgraniteHostTest.kt`（16 条 @Test）
3. `readingcasement/ReadingcasementHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1556；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfstring（书架拉线）
- ① wireDiameterMm 钳到 [0.5, 4]，越界计 clamped：`ShelfstringHost.kt:106`（clamped 判定）、`:107`（coerceIn）。
- ② tensionN 钳到 [0, 200]，越界计 clamped：`ShelfstringHost.kt:149`、`:150`。
- ③ antiSway = min(1, 线径/4 × 0.4 + 张力/200 × 0.6)，钳到 [0,1]：`ShelfstringHost.kt:226`（computeAntiSway）、`:229`（min + coerceIn）。
- ④ tensionN < 30 时 slack=true，计 slack：`ShelfstringHost.kt:120`（线径路径）、`:162`（张力路径），闸门 `:42` SLACK_THRESHOLD，`publish()` 状态落盘 `:220`。
- ⑤ 同 diameter+tension 幂等，计 idempotent：`ShelfstringHost.kt:109`、`:151`。
- ⑥ Ready/Degraded(有 clamped/slack)/Empty(未设线径)/Failed：`ShelfstringHost.kt:195-196`（`:196` Empty）。

### 包 B inkgranite（墨岩）
- ① stratumCount 钳到 [1, 12]，越界计 clamped：`InkgraniteHost.kt:102`、`:103`。
- ② inkTextureDensity 钳到 [0, 1]，越界计 clamped：`InkgraniteHost.kt:145`、`:146`。
- ③ weight = min(1, 纹数/12 × 0.5 + 密度 × 0.5)，钳到 [0,1]：`InkgraniteHost.kt:222`（computeWeight）、`:225`（min + coerceIn）。
- ④ inkTextureDensity > 0.9 时 clogged=true，计 clogged：`InkgraniteHost.kt:116`（纹数路径）、`:158`（密度路径），闸门 `:42` CLOG_GATE，`publish()` 状态落盘 `:216`。
- ⑤ 同 strata+density 幂等，计 idempotent：`InkgraniteHost.kt:105`、`:147`。
- ⑥ Ready/Degraded(clamped/clogged)/Empty(未设岩层)/Failed：`InkgraniteHost.kt:191-192`（`:192` Empty）。

### 包 C readingcasement（阅读窗扇）
- ① sashWidthDp 钳到 [300, 1200]，越界计 clamped：`ReadingcasementHost.kt:106`、`:107`。
- ② openAngleDeg 钳到 [0, 90]，越界计 clamped：`ReadingcasementHost.kt:149`、`:150`。
- ③ ventilation = min(1, 扇宽/1200 × 0.4 + 角度/90 × 0.6)，钳到 [0,1]：`ReadingcasementHost.kt:226`（computeVentilation）、`:229`（min + coerceIn）。
- ④ openAngleDeg < 15 时 backlit=true，计 backlit：`ReadingcasementHost.kt:120`（扇宽路径）、`:162`（角度路径），闸门 `:42` BACKLIT_GATE，`publish()` 状态落盘 `:220`。
- ⑤ 同 width+angle 幂等，计 idempotent：`ReadingcasementHost.kt:109`、`:151`。
- ⑥ Ready/Degraded(clamped/backlit)/Empty(未设扇宽)/Failed：`ReadingcasementHost.kt:195-196`（`:196` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfstring|inkgranite|readingcasement'` → `inkgranite` / `readingcasement` / `shelfstring`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfstring|inkgranite|readingcasement'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfstring|Inkgranite|Readingcasement'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfstring|StringSpec|StringState|Inkgranite|GraniteSpec|GraniteState|Readingcasement|CasementSpec|CasementState' core --include=*.kt | grep -vE '/(shelfstring|inkgranite|readingcasement)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfstring|inkgranite|readingcasement|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，逐文件批驱 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3253 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（张力 / 密度 / 开启角）在第一维（线径 / 岩层数 / 扇宽）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包张力恰 30N 不判松弛，C 包开启角恰 15° 不判逆光，两条闸门为严格小于；B 包壅塞为严格大于，密度恰 0.9 不判壅塞。等号用例已入单测，越线一侧（张力 29N / 密度 0.95 / 角度 14°）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成松弛 / 壅塞 / 逆光；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负抗摆动 / 负厚重 / 负通风；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin 等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfstring`，类名前缀 `Shelfstring*`，Spec/State 取 `StringSpec/StringState`；B 包 `inkgranite` → `Inkgranite*`，Spec/State 取 `GraniteSpec/GraniteState`；C 包 `readingcasement` → `Readingcasement*`，Spec/State 取 `CasementSpec/CasementState`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfstringHost/InkgraniteHost/ReadingcasementHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架拉线抗摆动、墨岩厚重壅塞、窗扇通风逆光对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：第二维默认值不触发负向标记——张力 0N、密度 0、角度 0° 均未越各自阈值（30 / 0.9 / 15），首维就绪前不出松弛 / 壅塞 / 逆光误报，无需同类额外守卫。
- 待裁：本单 grep 已确认 `StringSpec/StringState/GraniteSpec/GraniteState/CasementSpec/CasementState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：B 包纹数为 Int，折算路径 `strata.toFloat() / STRATUM_MAX.toFloat() × 0.5f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 待裁：既有样例包 `inkrock` 的 `InkrockHost.fail()` 仍把 INVALID 计入 rejectedCount，与派单交接口径「INVALID 不计入 rejectedCount」存在偏差；本单按口径对齐（fail 不增 rejectedCount），样例包是否回修留调度侧裁断，本单未越界改动。

---
域: core/host/{shelfstring,inkgranite,readingcasement}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W475 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

# 写码-W491-批单-shelfcornice-inkvermilion-readingstudy-20261205

## §范围
一次性写码单 W-491：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfcornice/`：ShelfcorniceModel.kt / ShelfcorniceHost.kt / ShelfcorniceStats.kt
2. `inkvermilion/`：InkvermilionModel.kt / InkvermilionHost.kt / InkvermilionStats.kt
3. `readingstudy/`：ReadingstudyModel.kt / ReadingstudyHost.kt / ReadingstudyStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfcornice/ShelfcorniceHostTest.kt`（16 条 @Test）
2. `inkvermilion/InkvermilionHostTest.kt`（16 条 @Test）
3. `readingstudy/ReadingstudyHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1621；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfcornice（书架檐口线脚）
- ① mouldingCount 钳到 [1, 7]，越界计 clamped：`ShelfcorniceHost.kt:137`（clamped 判定）、`:138`（coerceIn）。
- ② projectionMm 钳到 [10, 90]，越界计 clamped：`ShelfcorniceHost.kt:178`、`:179`。
- ③ rhythm = min(1, 层数/7×0.6 + 出挑/90×0.4)，钳到 [0,1]：`ShelfcorniceHost.kt:203`（recomputeRhythm）、`:207`（min + coerceIn）。
- ④ projectionMm > 70mm 时 dusty=true，计 dusty：`ShelfcorniceHost.kt:143`（层数维度只读回写）、`:183`（挑长维度计数路径），闸门常量 `DUSTY_GATE` 在 companion，`publish()` 状态落盘 `:252`。
- ⑤ 同层同挑幂等，计 idempotent：`ShelfcorniceHost.kt:130`、`:171`。
- ⑥ Ready/Degraded(有 clamped/dusty)/Empty(未设层数)/Failed：`ShelfcorniceHost.kt:231`（Empty）、`:232`（Degraded）、`:233`（Ready）。

### 包 B inkvermilion（朱砂墨）
- ① grainMicron 钳到 [5, 60]，越界计 clamped：`InkvermilionHost.kt:142`、`:143`。
- ② alumRatio 钳到 [0, 1]，越界计 clamped：`InkvermilionHost.kt:183`、`:184`。
- ③ saturation = min(1, (1 − |粒径−20|/60)×0.6 + 胶矾比×0.4)，钳到 [0,1]：`InkvermilionHost.kt:208`（recomputeSaturation）、`:212`（min + coerceIn）。
- ④ alumRatio > 0.75 时 clogging=true，计 clogging：`InkvermilionHost.kt:148`（粒径维度只读回写）、`:188`（胶矾维度计数路径），闸门常量 `CLOG_GATE` 在 companion，`publish()` 状态落盘 `:257`。
- ⑤ 同粒同矾幂等，计 idempotent：`InkvermilionHost.kt:135`、`:176`。
- ⑥ Ready/Degraded(clamped/clogging)/Empty(未设粒径)/Failed：`InkvermilionHost.kt:236`（Empty）、`:237`（Degraded）、`:238`（Ready）。

### 包 C readingstudy（阅读书斋）
- ① deskCount 钳到 [1, 6]，越界计 clamped：`ReadingstudyHost.kt:141`、`:142`。
- ② windowLightRatio 钳到 [0, 1]，越界计 clamped：`ReadingstudyHost.kt:182`、`:183`。
- ③ focus = min(1, 书案/6×0.4 + (1 − |窗光−0.45|/1.0)×0.6)，钳到 [0,1]：`ReadingstudyHost.kt:207`（recomputeFocus）、`:211`（min + coerceIn）。
- ④ windowLightRatio > 0.85 时 glare=true，计 glare：`ReadingstudyHost.kt:147`（书案维度只读回写）、`:187`（窗光维度计数路径），闸门常量 `GLARE_GATE` 在 companion，`publish()` 状态落盘 `:256`。
- ⑤ 同案同光幂等，计 idempotent：`ReadingstudyHost.kt:134`、`:175`。
- ⑥ Ready/Degraded(clamped/glare)/Empty(未设书案)/Failed：`ReadingstudyHost.kt:235`（Empty）、`:236`（Degraded）、`:237`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实三目录在 main 与 test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfcornice|inkvermilion|readingstudy'` → `inkvermilion` / `readingstudy` / `shelfcornice`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfcornice|inkvermilion|readingstudy'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfcornice|Inkvermilion|Readingstudy|CorniceSpec|CorniceState|VermilionSpec|VermilionState|StudySpec|StudyState'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfcornice|CorniceSpec|CorniceState|Inkvermilion|VermilionSpec|VermilionState|Readingstudy|StudySpec|StudyState' core --include=*.kt | grep -vE '/(shelfcornice|inkvermilion|readingstudy)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertNotNull/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfcornice|inkvermilion|readingstudy|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3455 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：dusty/clogging/glare 分别归属出挑 / 胶矾 / 窗光第二维计数，第一维事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（出挑 / 胶矾 / 窗光）在第一维（层数 / 粒径 / 书案）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包出挑恰 70mm 不判积尘，B 包胶矾比恰 0.75 不判滞笔，C 包窗光比恰 0.85 不判眩光；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成积尘 / 滞笔 / 眩光；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负韵律 / 负饱和 / 负专注；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（层数 / 书案）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。C 包书案为 Int，折算路径显式 `toFloat()`，避免 Int/Float 混算歧义；A/B 入参均含 Float，无该类风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。
- 三包 Failed / INVALID / reason 收口在合法输入下不可达（A/C 首维 Int 无非有限形态，仅第二维 Float 可触发），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfcornice`，类名前缀 `Shelfcornice*`，Spec/State 取 `Cornice*`；B 包 `inkvermilion` → `Inkvermilion*`，Spec/State 取 `Vermilion*`；C 包 `readingstudy` → `Readingstudy*`，Spec/State 取 `Study*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 待裁：三包判据④负向分支在合法域内可达（出挑 > 70 / 胶矾 > 0.75 / 窗光 > 0.85 均有正向用例），但四态中的 Failed 分支在合法输入下不可达（A/C 首维 Int 无非有限形态，仅第二维 Float 可触发）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法输入收口路径，待规格复核，复核前不擅改。
- 已入队：三个 Host（ShelfcorniceHost/InkvermilionHost/ReadingstudyHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入檐口韵律、朱砂滞笔、书斋专注对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包层数未设前默认 1、B 包粒径未设前默认 5、C 包书案未设前默认 1；第二维默认值均不触发对应负向标记（dusty/clogging/glare 读取均有 known 守卫），空数据不误报。
- 已处置：C 包书案为 Int，折算路径 `desks.toFloat()/DESK_BASE × WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `CorniceSpec/CorniceState/VermilionSpec/VermilionState/StudySpec/StudyState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfcornice,inkvermilion,readingstudy}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W491 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

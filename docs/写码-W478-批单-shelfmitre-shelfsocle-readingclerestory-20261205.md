# 写码-W478-批单-shelfmitre-shelfsocle-readingclerestory-20261205

## §范围
一次性写码单 W-478：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfmitre/`：ShelfmitreModel.kt / ShelfmitreHost.kt / ShelfmitreStats.kt
2. `shelfsocle/`：ShelfsocleModel.kt / ShelfsocleHost.kt / ShelfsocleStats.kt
3. `readingclerestory/`：ReadingclerestoryModel.kt / ReadingclerestoryHost.kt / ReadingclerestoryStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfmitre/ShelfmitreHostTest.kt`（15 条 @Test）
2. `shelfsocle/ShelfsocleHostTest.kt`（16 条 @Test）
3. `readingclerestory/ReadingclerestoryHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1609；@Test 共 47 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfmitre（书架斜接角）
- ① mitreAngleDeg 钳到 [30, 60]，越界计 clamped：`ShelfmitreHost.kt:137`（clamped 判定）、`:138`（coerceIn）。
- ② jointLengthMm 钳到 [20, 300]，越界计 clamped：`ShelfmitreHost.kt:165`、`:166`。
- ③ tightness = min(1, (1 - |角-45|/15) × 0.7 + 接缝长/300 × 0.3)，钳到 [0,1]：`ShelfmitreHost.kt:194`（computeTightness）、`:199`（min + coerceIn）。
- ④ tightness < 0.3 时 cracked=true，计 cracked：`ShelfmitreHost.kt:174`（取值）、`:179`（false→true 跳变计数），闸门 `:203` crackedNow，快照落盘 `:248`。
- ⑤ 同角同长幂等，计 idempotent：`ShelfmitreHost.kt:130`（角度路径）、`:158`（长度路径）。
- ⑥ Ready/Degraded(clamped/cracked)/Empty(未设斜接角)/Failed：`ShelfmitreHost.kt:219`（refreshStage）、`:224`（Empty 分支）。

### 包 B shelfsocle（书架底座线脚）
- ① mouldingHeightMm 钳到 [0, 180]，越界计 clamped：`ShelfsocleHost.kt:133`、`:134`。
- ② projectionMm 钳到 [0, 60]，越界计 clamped：`ShelfsocleHost.kt:161`、`:162`。
- ③ presence = min(1, 线脚高/180 × 0.7 + 凸出量/60 × 0.3)，钳到 [0,1]：`ShelfsocleHost.kt:190`（computePresence）、`:194`（min + coerceIn）。
- ④ projectionMm > 40 时 tripHazard=true，计 tripHazard：`ShelfsocleHost.kt:170`（取值）、`:198`（tripHazardNow 闸门），快照落盘 `:242`。
- ⑤ 同高同凸出幂等，计 idempotent：`ShelfsocleHost.kt:126`（高度路径）、`:154`（凸出路径）。
- ⑥ Ready/Degraded(clamped/tripHazard)/Empty(未设线脚高)/Failed：`ShelfsocleHost.kt:214`、`:219`（Empty 分支）。

### 包 C readingclerestory（阅读高侧窗）
- ① bandHeightDp 钳到 [100, 800]，越界计 clamped：`ReadingclerestoryHost.kt:136`、`:137`。
- ② bandLengthDp 钳到 [400, 2400]，越界计 clamped：`ReadingclerestoryHost.kt:164`、`:165`。
- ③ topLight = min(1, 窗带高/800 × 0.5 + 窗带长/2400 × 0.5)，钳到 [0,1]：`ReadingclerestoryHost.kt:193`（computeTopLight）、`:197`（min + coerceIn）。
- ④ bandHeightDp > 600 且 bandLengthDp > 2000 时 glaring=true，计 glaring：`ReadingclerestoryHost.kt:173`（取值）、`:201`（glaringNow 双闸门），快照落盘 `:246`。
- ⑤ 同高同长幂等，计 idempotent：`ReadingclerestoryHost.kt:129`（高度路径）、`:157`（长度路径）。
- ⑥ Ready/Degraded(clamped/glaring)/Empty(未设窗带高)/Failed：`ReadingclerestoryHost.kt:218`、`:223`（Empty 分支）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfmitre|shelfsocle|readingclerestory'` → `readingclerestory` / `shelfmitre` / `shelfsocle`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfmitre|shelfsocle|readingclerestory'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfmitre|Shelfsocle|Readingclerestory|Mitre|Socle|Clerestory'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfmitre|MitreSpec|MitreState|Shelfsocle|SocleSpec|SocleState|Readingclerestory|ClerestorySpec|ClerestoryState' core app --include=*.kt | grep -vE '/(shelfmitre|shelfsocle|readingclerestory)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfmitre|shelfsocle|readingclerestory|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，逐文件批驱 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3301 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 各 6）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（接缝长 / 凸出量 / 窗带长）在第一维（斜接角 / 线脚高 / 窗带高）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包严密度恰 0.3 不判开裂，B 包凸出量恰 40mm 不判绊脚，C 包窗带高恰 600dp / 长恰 2000dp 不判眩目，三条闸门均为严格小于 / 严格大于；等号用例已入单测，越线一侧（严密度 0.29、凸出 41mm、高 601dp / 长 2001dp）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成开裂 / 绊脚 / 眩目；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负严密度 / 负重视感 / 负采光；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。三包入参均为 Float，折算路径无 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 47 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin 等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 47 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfmitre`，类名前缀 `Shelfmitre*`，Spec/State 取 `MitreSpec/MitreState`；B 包 `shelfsocle` → `Shelfsocle*`，Spec/State 取 `SocleSpec/SocleState`；C 包 `readingclerestory` → `Readingclerestory*`，Spec/State 取 `ClerestorySpec/ClerestoryState`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 负向标记计数口径：本三包均按 false→true 跳变计数（持续开裂 / 绊脚 / 眩目不重复累加），与仓内 readinglantern 逐事件计数口径不同，接线侧读 `crackedCount/tripHazardCount/glaringCount` 时按跳变次数理解。

## §新发现问题
- 已入队：三个 Host（ShelfmitreHost/ShelfsocleHost/ReadingclerestoryHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架斜接角严密开裂、底座线脚绊脚、高侧窗采光眩目对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：第二维默认值不触发负向标记——接缝长 20mm、凸出量 0mm、窗带长 400dp 均未越各自阈值，首维就绪前不出开裂 / 绊脚 / 眩目误报，无需同类额外守卫。
- 待裁：本单 grep 已确认 `MitreSpec/MitreState/SocleSpec/SocleState/ClerestorySpec/ClerestoryState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：三包入参均为 Float，折算路径直接 Float 运算，无 Int/Float 混算风险，未引入额外显式转换。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 待裁：既有样例包 `readinglantern` 的 `fail()` 仍把 INVALID 计入 rejectedCount，与派单交接口径「INVALID 不计入 rejectedCount」存在偏差；本单按口径对齐（fail 不增 rejectedCount、标记 INVALID），样例包是否回修留调度侧裁断，本单未越界改动。
- 待裁：负向标记计数仓内并存两种口径——readinglantern 等按逐事件计数，本三包按状态跳变计数；是否统一为一种口径，留调度侧裁断后回扫历史包。

---
域: core/host/{shelfmitre,shelfsocle,readingclerestory}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W478 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0

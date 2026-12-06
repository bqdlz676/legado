# 写码-W499-批单-shelfcyma-inkorpiment-readingtabularium-20261205

## §范围
一次性写码单 W-499：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfcyma/`：ShelfcymaModel.kt / ShelfcymaHost.kt / ShelfcymaStats.kt
2. `inkorpiment/`：InkorpimentModel.kt / InkorpimentHost.kt / InkorpimentStats.kt
3. `readingtabularium/`：ReadingtabulariumModel.kt / ReadingtabulariumHost.kt / ReadingtabulariumStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfcyma/ShelfcymaHostTest.kt`（15 条 @Test）
2. `inkorpiment/InkorpimentHostTest.kt`（15 条 @Test）
3. `readingtabularium/ReadingtabulariumHostTest.kt`（14 条 @Test）

合计 12 文件，物理行 1560；@Test 共 44 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfcyma（书架反曲线檐）
- ① waveCount 钳到 [1, 16]，越界计 clamped：`ShelfcymaHost.kt:123`（clamped 判定）、`:124`（coerceIn）。
- ② amplitudeMm 钳到 [2, 40]，越界计 clamped：`ShelfcymaHost.kt:169`、`:170`。
- ③ tension = min(1, 波数/16×0.5 + 波幅/40×0.5)，钳到 [0,1]：`ShelfcymaHost.kt:209`（recomputeTension）、`:213`（min + coerceIn）。
- ④ amplitudeMm > 32 时 fractured=true，计 fractured：`ShelfcymaHost.kt:129`、`:174`（断裂置位），闸门常量 `FRACTURE_THRESHOLD` 在 companion，计数落账 `:138` / `:183`，`publish()` 状态落盘 `:244`。
- ⑤ 同波数同波幅幂等，计 idempotent：`ShelfcymaHost.kt:116`、`:162`。
- ⑥ Ready/Degraded(有 clamped/fractured)/Empty(未设波数)/Failed：`ShelfcymaHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 B inkorpiment（雌黄墨）
- ① orpimentG 钳到 [0, 60]，越界计 clamped：`InkorpimentHost.kt:124`、`:125`。
- ② glueDensity 钳到 [0, 1]，越界计 clamped：`InkorpimentHost.kt:170`、`:171`。
- ③ yellowTone = min(1, 雌黄/60×0.7 + (1 − 胶比重)×0.3)，钳到 [0,1]：`InkorpimentHost.kt:210`（recomputeTone）、`:213`（min + coerceIn）。
- ④ glueDensity > 0.85 时 flocculent=true，计 flocculent：`InkorpimentHost.kt:130`、`:175`（絮凝置位），闸门常量 `FLOCC_GATE` 在 companion，计数落账 `:139` / `:184`，`publish()` 状态落盘 `:244`。
- ⑤ 同雌黄同胶比重幂等，计 idempotent：`InkorpimentHost.kt:117`、`:163`。
- ⑥ Ready/Degraded(clamped/flocculent)/Empty(未设雌黄)/Failed：`InkorpimentHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 C readingtabularium（阅读档案库）
- ① cabinetColumnCount 钳到 [2, 40]，越界计 clamped：`ReadingtabulariumHost.kt:126`、`:127`。
- ② tagCount 钳到 [10, 4000]，越界计 clamped：`ReadingtabulariumHost.kt:168`、`:169`。
- ③ lookupRate = min(1, 柜列/40×0.3 + 检索牌/4000×0.7)，钳到 [0,1]：`ReadingtabulariumHost.kt:210`（recomputeRate）、`:214`（min + coerceIn）。
- ④ 检索牌 / 柜列 < 40 时 backlogged=true，计 backlogged：`ReadingtabulariumHost.kt:174`（积压置位）、`:218`（isBacklogged），闸门常量 `BACKLOG_GATE` 在 companion，计数落账 `:141` / `:183`，`publish()` 状态落盘 `:251`。
- ⑤ 同柜列同检索牌幂等，计 idempotent：`ReadingtabulariumHost.kt:119`、`:161`。
- ⑥ Ready/Degraded(clamped/backlogged)/Empty(未设柜列)/Failed：`ReadingtabulariumHost.kt:228`（Empty）、`:229`（Degraded）、`:230`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfcyma|inkorpiment|readingtabularium'` → `inkorpiment` / `readingtabularium` / `shelfcyma`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfcyma|inkorpiment|readingtabularium'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfcyma|Inkorpiment|Readingtabularium'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfcyma|CymaSpec|CymaState|Inkorpiment|OrpimentSpec|OrpimentState|Readingtabularium|TabulariumSpec|TabulariumState' core --include=*.kt | grep -vE '/(shelfcyma|inkorpiment|readingtabularium)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfcyma|inkorpiment|readingtabularium|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3537 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：fractured/flocculent/backlogged 分别归属波幅 / 胶比重 / 检索牌维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 FRACTURED/FLOCCULENT/BACKLOGGED 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（波幅 / 胶比重 / 检索牌）在第一维（波数 / 雌黄 / 柜列）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包波幅恰 32mm 不判断裂，B 包胶比重恰 0.85 不判絮凝，C 包检索牌/柜列恰 40 不判积压；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成断裂 / 絮凝 / 积压；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负张力 / 负藤黄调 / 负查档速率；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A/C 包首维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/C 包首维为 Int，折算路径显式 `waveCount.toFloat()/BASE × WEIGHT`、`cabinetColumnCount.toFloat()/BASE × WEIGHT`，避免 Int/Float 混算歧义；B 包两维均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 44 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 44 条后基线抬升由调度侧同提交处理。
- A/C 包 Failed / INVALID / reason 收口在首维合法输入下不可达（Int 波数 / 柜列无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfcyma`，类名前缀 `Shelfcyma*`，Spec/State 取 `Cyma*`；B 包 `inkorpiment` → `Inkorpiment*`，Spec/State 取 `Orpiment*`；C 包 `readingtabularium` → `Readingtabularium*`，Spec/State 取 `Tabularium*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfcymaHost/InkorpimentHost/ReadingtabulariumHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入曲线檐张力、雌黄墨藤黄调、档案库查档速率对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：A/C 包判据④负向分支在合法域内可达（波幅 >32 / 检索牌比 <40 有正向用例），但四态中的 Failed 分支在首维合法输入下不可达（Int 波数 / 柜列无非有限形态，仅 Float 维度可喂 NaN/∞）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：A 包波数未设前默认 0、B 包雌黄未设前默认 0、C 包柜列未设前默认 0；第二维默认值均不触发对应负向标记（fractured/flocculent/backlogged 读取均有 known 守卫），空数据不误报。
- 已处置：C 包积压判定加 `tagsKnown` 守卫——柜列事件不重算积压标记，检索牌未上报前不会因 0 检索牌误报积压；柜列钳制后恒 ≥2，`isBacklogged()` 不会除零。
- 已处置：A/C 包首维为 Int，折算路径显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `CymaSpec/CymaState/OrpimentSpec/OrpimentState/TabulariumSpec/TabulariumState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfcyma,inkorpiment,readingtabularium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W499 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0

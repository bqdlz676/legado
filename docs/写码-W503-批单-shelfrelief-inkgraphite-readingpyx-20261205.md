# 写码-W503-批单-shelfrelief-inkgraphite-readingpyx-20261205

## §范围
一次性写码单 W-503：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfrelief/`：ShelfreliefModel.kt（72）/ ShelfreliefHost.kt（246）/ ShelfreliefStats.kt（35）
2. `inkgraphite/`：InkgraphiteModel.kt（72）/ InkgraphiteHost.kt（249）/ InkgraphiteStats.kt（35）
3. `readingpyx/`：ReadingpyxModel.kt（72）/ ReadingpyxHost.kt（245）/ ReadingpyxStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfrelief/ShelfreliefHostTest.kt`（183，16 条 @Test）
2. `inkgraphite/InkgraphiteHostTest.kt`（185，16 条 @Test）
3. `readingpyx/ReadingpyxHostTest.kt`（170，15 条 @Test）

合计 12 文件，物理行 1599；@Test 共 47 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfrelief（书架浮雕板）
- ① reliefHeightMm 钳到 [0.5, 12]，越界计 clamped：`ShelfreliefHost.kt:115`（clamped 判定）、`:116`（coerceIn）。
- ② groundDensity 钳到 [0, 1]，越界计 clamped：`ShelfreliefHost.kt:158`、`:159`。
- ③ depth = min(1, 高度/12×0.6 + 底纹密×0.4)，钳到 [0,1]：`ShelfreliefHost.kt:203`（recomputeDepth）、`:206`（min + coerceIn）。
- ④ 钳制后高度 < 1.5 时 worn=true，计 worn：`ShelfreliefHost.kt:210`（isWorn），闸门常量 `WORN_GATE` 在 `:45`，计数落账 `:131`（高度维度事件），`publish()` 状态落盘 `:239`。
- ⑤ 同高度同底纹密幂等，计 idempotent：`ShelfreliefHost.kt:117`、`:160`。
- ⑥ Ready/Degraded(有 clamped/worn)/Empty(未设浮凸高)/Failed：`ShelfreliefHost.kt:219`（Empty）、`:220`（Degraded）、`:221`（Ready）。

### 包 B inkgraphite（石墨墨）
- ① flakeMicron 钳到 [1, 80]，越界计 clamped：`InkgraphiteHost.kt:118`、`:119`。
- ② crushForceN 钳到 [0, 300]，越界计 clamped：`InkgraphiteHost.kt:161`、`:162`。
- ③ sheen = min(1, 鳞径/80×0.4 + 压力/300×0.6)，钳到 [0,1]：`InkgraphiteHost.kt:206`（recomputeSheen）、`:209`（min + coerceIn）。
- ④ 钳制后压力 > 240 时 flaked=true，计 flaked：`InkgraphiteHost.kt:213`（isFlaked），闸门常量 `FLAKE_GATE` 在 `:48`，计数落账 `:176`（压力维度事件），`publish()` 状态落盘 `:242`。
- ⑤ 同鳞径同压力幂等，计 idempotent：`InkgraphiteHost.kt:120`、`:163`。
- ⑥ Ready/Degraded(clamped/flaked)/Empty(未设鳞径)/Failed：`InkgraphiteHost.kt:222`（Empty）、`:223`（Degraded）、`:224`（Ready）。

### 包 C readingpyx（阅读圣饼匣柜）
- ① compartmentCount 钳到 [1, 12]，越界计 clamped：`ReadingpyxHost.kt:117`、`:118`。
- ② latchCount 钳到 [1, 6]，越界计 clamped：`ReadingpyxHost.kt:156`、`:157`。
- ③ solemnity = min(1, 匣格/12×0.5 + 锁舌/6×0.5)，钳到 [0,1]：`ReadingpyxHost.kt:201`（recomputeSolemnity）、`:205`（min + coerceIn）。
- ④ 锁舌 ≥5 且匣格 > 8 时 sticking=true，计 sticking：`ReadingpyxHost.kt:209`（isSticking），闸门常量 `STICK_LATCH_GATE`/`STICK_COMP_GATE` 在 `:48`/`:51`，计数落账 `:171`（锁舌维度事件），`publish()` 状态落盘 `:238`。
- ⑤ 同匣格同锁舌幂等，计 idempotent：`ReadingpyxHost.kt:119`、`:158`。
- ⑥ Ready/Degraded(clamped/sticking)/Empty(未设匣格)/Failed：`ReadingpyxHost.kt:218`（Empty）、`:219`（Degraded）、`:220`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfrelief|inkgraphite|readingpyx'` → `inkgraphite` / `readingpyx` / `shelfrelief`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfrelief|inkgraphite|readingpyx'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfrelief|Inkgraphite|Readingpyx'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfrelief|ReliefSpec|ReliefState|Inkgraphite|GraphiteSpec|GraphiteState|Readingpyx|PyxSpec|PyxState' core --include=*.kt | grep -vE '/(shelfrelief|inkgraphite|readingpyx)/'`，仅命中既有 `terrainrelief` 包内的 `ReliefSpec`/`ReliefState`（不同包、既有件，本包测试已用显式 FQN import 消歧）；`GraphiteSpec/GraphiteState/PyxSpec/PyxState` 跨包无命中。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfrelief|inkgraphite|readingpyx|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3577 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：worn/flaked/sticking 分别归属高度 / 压力 / 锁舌维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 WORN/FLAKED/STICKING 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（底纹密 / 压力 / 锁舌）在第一维（高度 / 鳞径 / 匣格）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包高度恰 1.5mm 不判磨平，B 包压力恰 240N 不判剥层；C 包为双侧门：锁舌恰 5 但匣格恰 8 不判卡涩，锁舌 4 匣格 9 亦不判；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成磨平 / 剥层 / 卡涩；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负层次 / 负光泽 / 负庄重；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包两维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入必跨负向闸门——高度 12/鳞径 80/匣格 12 配满第二维时，B 包压力 300N、C 包锁舌 6 舌均越过剥层 / 卡涩阈值，满档用例断言负向标记为真且落 Degraded，不断言无标记。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/B 包两维均为 Float，折算路径基准常量取 Float；C 包首维为 Int，折算路径显式 `compartments.toFloat()/BASE × WEIGHT`、`latches.toFloat()/LATCH_BASE`，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 47 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 47 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 匣格 / 锁舌无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfrelief`，类名前缀 `Shelfrelief*`，Spec/State 取 `Relief*`；B 包 `inkgraphite` → `Inkgraphite*`，Spec/State 取 `Graphite*`；C 包 `readingpyx` → `Readingpyx*`，Spec/State 取 `Pyx*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfreliefHost/InkgraphiteHost/ReadingpyxHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入浮雕层次、石墨光泽、匣柜庄重对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包短名 `ReliefSpec/ReliefState` 与既有 `terrainrelief` 包同名（不同包、不同字段：terrainrelief 为四字段构造）；本包测试已写显式 FQN import，main 件仅同包内引用；后续若在跨包引用处复用这些短名，须写显式 FQN 避免同名歧义。
- 待裁：C 包判据④负向分支在合法域内可达（锁舌 5+、匣格 9 以上有正向用例），但四态中的 Failed 分支在首维合法输入下不可达（Int 匣格 / 锁舌无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已修：初稿负向计数会在第二维事件上重复累计（磨平 / 剥层 / 卡涩双计）；已改为归属维度计数——worn 只在高度事件、flaked 只在压力事件、sticking 只在锁舌事件落账，另一维度仅回读快照标记。
- 已处置：满档输入（B 压力 300N、C 锁舌 6 舌）必然越过剥层 / 卡涩闸门；对应满档用例断言负向标记为真且落 Degraded，未再误断无标记。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：A 包高度未设前默认取下限 0.5、B 包鳞径未设前默认取下限 1、C 包匣格未设前默认取下限 1；第二维默认值均不触发对应负向标记（worn/flaked/sticking 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelfrelief,inkgraphite,readingpyx}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W503 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0

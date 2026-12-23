# 写码-W504-批单-shelfantefix-inkazurite-readingcurio-20261205

## §范围
一次性写码单 W-504：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfantefix/`：ShelfantefixModel.kt（72）/ ShelfantefixHost.kt（250）/ ShelfantefixStats.kt（35）
2. `inkazurite/`：InkazuriteModel.kt（72）/ InkazuriteHost.kt（253）/ InkazuriteStats.kt（35）
3. `readingcurio/`：ReadingcurioModel.kt（72）/ ReadingcurioHost.kt（246）/ ReadingcurioStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfantefix/ShelfantefixHostTest.kt`（189，17 条 @Test）
2. `inkazurite/InkazuriteHostTest.kt`（196，18 条 @Test）
3. `readingcurio/ReadingcurioHostTest.kt`（168，15 条 @Test）

合计 12 文件，物理行 1623；@Test 共 50 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfantefix（书架瓦檐尖饰）
- ① finialCount 钳到 [1, 24]，越界计 clamped：`ShelfantefixHost.kt:129`（clamped 判定）、`:130`（coerceIn）。
- ② tiltDeg 钳到 [0, 60]，越界计 clamped：`ShelfantefixHost.kt:170`、`:171`。
- ③ skyline = min(1, 尖饰数/24×0.6 + 仰角/60×0.4)，钳到 [0,1]：`ShelfantefixHost.kt:195`（recomputeSkyline）、`:199`（min + coerceIn）。
- ④ tiltDeg > 45 时 ridgeBroken=true，计 ridgeBroken：`ShelfantefixHost.kt:175`（broken 回读），闸门常量 `RIDGE_GATE` 在 `:51`，计数落账 `:184`（仰角维度事件），`publish()` 状态落盘 `:243`。
- ⑤ 同尖饰同仰角幂等，计 idempotent：`ShelfantefixHost.kt:122`、`:163`。
- ⑥ Ready/Degraded(有 clamped/ridgeBroken)/Empty(未设尖饰)/Failed：`ShelfantefixHost.kt:223`（Empty）、`:224`（Degraded）、`:225`（Ready）。

### 包 B inkazurite（石青墨）
- ① azuritePowderG 钳到 [0, 80]，越界计 clamped：`InkazuriteHost.kt:136`、`:137`。
- ② washTimes 钳到 [0, 9]，越界计 clamped：`InkazuriteHost.kt:173`、`:174`。
- ③ blueness = min(1, 粉重/80×0.5 + 漂洗/9.0×0.5)，钳到 [0,1]：`InkazuriteHost.kt:198`（recomputeBlueness）、`:202`（min + coerceIn）。
- ④ washTimes ≤ 2 且 azuritePowderG > 40 时 efflorescent=true，计 efflorescent：`InkazuriteHost.kt:178`（efflorescent 回读），闸门常量 `POWDER_EFFLO_GATE`/`WASH_EFFLO_GATE` 在 `:51`/`:54`，计数落账 `:187`（漂洗维度事件），`publish()` 状态落盘 `:246`。
- ⑤ 同粉重同漂洗幂等，计 idempotent：`InkazuriteHost.kt:129`、`:166`。
- ⑥ Ready/Degraded(clamped/efflorescent)/Empty(未设粉重)/Failed：`InkazuriteHost.kt:226`（Empty）、`:227`（Degraded）、`:228`（Ready）。

### 包 C readingcurio（阅读珍玩柜）
- ① shelfCount 钳到 [1, 20]，越界计 clamped：`ReadingcurioHost.kt:129`、`:130`。
- ② spotlightCount 钳到 [0, 12]，越界计 clamped：`ReadingcurioHost.kt:166`、`:167`。
- ③ focus = min(1, 格架/20×0.4 + 射灯/12.0×0.6)，钳到 [0,1]：`ReadingcurioHost.kt:191`（recomputeFocus）、`:195`（min + coerceIn）。
- ④ spotlightCount > 9 时 overexposed=true，计 overexposed：`ReadingcurioHost.kt:171`（overexposed 回读），闸门常量 `SPOT_GATE` 在 `:51`，计数落账 `:180`（射灯维度事件），`publish()` 状态落盘 `:239`。
- ⑤ 同格架同射灯幂等，计 idempotent：`ReadingcurioHost.kt:122`、`:159`。
- ⑥ Ready/Degraded(clamped/overexposed)/Empty(未设格架)/Failed：`ReadingcurioHost.kt:219`（Empty）、`:220`（Degraded）、`:221`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfantefix|inkazurite|readingcurio'` → `inkazurite` / `readingcurio` / `shelfantefix`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfantefix|inkazurite|readingcurio'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfantefix|Inkazurite|Readingcurio'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'AntefixSpec|AntefixState|AzuriteSpec|AzuriteState|CurioSpec|CurioState|Shelfantefix|Inkazurite|Readingcurio' core --include=*.kt | grep -vE '/(shelfantefix|inkazurite|readingcurio)/'`，跨包无命中（rc=1）；三包短名在仓内无同名既存件。
- 层 5 import 白名单：`find <新12文件> -exec grep -hE '^import ' {} + | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfantefix|inkazurite|readingcurio|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 pack-map / 起源与可见性探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3637 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：ridgeBroken/efflorescent/overexposed 分别归属仰角 / 漂洗 / 射灯维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 RIDGE_BROKEN/EFFLORESCENT/OVEREXPOSED 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（仰角 / 漂洗 / 射灯）在第一维（尖饰 / 粉重 / 格架）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（A 仰角、B 粉重两条 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包仰角恰 45° 不判断脊；B 包粉重恰 40g 不判返碱（且漂洗恰 2 仍需粉重 > 40）；C 包射灯恰 9 不判过曝；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成断脊 / 返碱 / 过曝；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负天际 / 负青碧 / 负聚焦；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包两维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入必跨负向闸门——仰角 60°、漂洗 9、射灯 12 均越过各自阈值；对应满档用例断言负向标记为真且落 Degraded，不断言无标记。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A 包首维 Int、次维 Float；B 包首维 Float、次维 Int；C 包两维均为 Int；折算路径显式 `toFloat()/BASE × WEIGHT`，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 50 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 50 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 格架 / 射灯无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfantefix`，类名前缀 `Shelfantefix*`，Spec/State 取 `Antefix*`；B 包 `inkazurite` → `Inkazurite*`，Spec/State 取 `Azurite*`；C 包 `readingcurio` → `Readingcurio*`，Spec/State 取 `Curio*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfantefixHost/InkazuriteHost/ReadingcurioHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入瓦檐韵律、石青青碧、珍玩聚焦对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：C 包判据④负向分支在合法域内可达（射灯 10 以上有正向用例），但四态中的 Failed 分支在首维合法输入下不可达（Int 格架 / 射灯无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已修：初稿负向计数会在非归属维度事件上重复累计（断脊 / 返碱 / 过曝双计）；已改为归属维度计数——ridgeBroken 只在仰角事件、efflorescent 只在漂洗事件、overexposed 只在射灯事件落账，另一维度仅回读快照标记。
- 已处置：满档输入（仰角 60°、漂洗 9、射灯 12）必然越过断脊 / 返碱 / 过曝闸门；对应满档用例断言负向标记为真且落 Degraded，未再误断无标记。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 pack-map / 起源与可见性探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓探测改为逐文件驱动，超时根因待裁。
- 已处置：A 包尖饰未设前默认取下限 1、B 包粉重未设前默认取下限 0、C 包格架未设前默认取下限 1；第二维默认值均不触发对应负向标记（断脊 / 返碱 / 过曝读取均有 known 守卫），空数据不误报。
- 判废：本单未发现跨包同名符号或既存件占用，A/B/C 短名（Antefix/Azurite/Curio）在 core 内无冲突，无需 FQN 消歧；测试件已按同包显式 FQN import 引入本包符号，后续若跨包复用短名再补 FQN。

---
域: core/host/{shelfantefix,inkazurite,readingcurio}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W504 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0

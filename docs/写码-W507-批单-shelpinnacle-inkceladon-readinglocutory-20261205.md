# 写码-W507-批单-shelpinnacle-inkceladon-readinglocutory-20261205

## §范围
一次性写码单 W-507：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelpinnacle/`：ShelpinnacleModel.kt（72）/ ShelpinnacleHost.kt（240）/ ShelpinnacleStats.kt（35）
2. `inkceladon/`：InkceladonModel.kt（72）/ InkceladonHost.kt（252）/ InkceladonStats.kt（35）
3. `readinglocutory/`：ReadinglocutoryModel.kt（72）/ ReadinglocutoryHost.kt（240）/ ReadinglocutoryStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelpinnacle/ShelpinnacleHostTest.kt`（166，15 条 @Test）
2. `inkceladon/InkceladonHostTest.kt`（164，15 条 @Test）
3. `readinglocutory/ReadinglocutoryHostTest.kt`（157，14 条 @Test）

合计 12 文件，物理行 1540；@Test 共 44 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelpinnacle（书架尖塔顶）
- ① tierCount 钳到 [1, 8]，越界计 clamped：`ShelpinnacleHost.kt:107`（clamped 判定）、`:108`（coerceIn）。
- ② taperRatio 钳到 [0.1, 1]，越界计 clamped：`ShelpinnacleHost.kt:153`、`:154`。
- ③ soaring = min(1, 塔级/8×0.5 + 收分率×0.5)，钳到 [0,1]：`ShelpinnacleHost.kt:184`（recomputeSoaring）、`:185`（塔级项）、`:186`（min + coerceIn）。
- ④ taperRatio > 0.85 时 unstable=true，计 unstable：`ShelpinnacleHost.kt:191`（isUnstable），闸门常量 `UNSTABLE_GATE` 在 `:39`，计数落账 `:167`（收分率维度事件），快照布尔回读。
- ⑤ 同塔级同收分率幂等，计 idempotent：`ShelpinnacleHost.kt:109`、`:155`。
- ⑥ Ready/Degraded(有 clamped/unstable)/Empty(未设塔级)/Failed：`ShelpinnacleHost.kt:213`（Empty）、`:214`（Degraded）、`:215`（Ready）。

### 包 B inkceladon（青瓷墨）
- ① glazeG 钳到 [0, 120]，越界计 clamped：`InkceladonHost.kt:118`、`:119`。
- ② kilnTempC 钳到 [1000, 1400]，越界计 clamped：`InkceladonHost.kt:164`、`:165`。
- ③ jadeGlow = min(1, 釉量/120×0.5 + (1-|窑温-1250|/400)×0.5)，钳到 [0,1]：`InkceladonHost.kt:195`（recomputeGlow）、`:196`（釉量项）、`:197`（窑温距离项）、`:198`（min + coerceIn）。
- ④ kilnTempC > 1330 时 crazed=true，计 crazed：`InkceladonHost.kt:203`（isCrazed），闸门常量 `CRAZE_GATE` 在 `:54`，计数落账 `:178`（窑温维度事件），快照布尔回读。
- ⑤ 同釉量同窑温幂等，计 idempotent：`InkceladonHost.kt:120`、`:166`。
- ⑥ Ready/Degraded(clamped/crazed)/Empty(未设釉量)/Failed：`InkceladonHost.kt:225`（Empty）、`:226`（Degraded）、`:227`（Ready）。

### 包 C readinglocutory（阅读对谈室）
- ① cellCount 钳到 [1, 12]，越界计 clamped：`ReadinglocutoryHost.kt:107`、`:108`。
- ② absorptionRatio 钳到 [0, 1]，越界计 clamped：`ReadinglocutoryHost.kt:153`、`:154`。
- ③ privacy = min(1, 隔间/12×0.4 + 吸音率×0.6)，钳到 [0,1]：`ReadinglocutoryHost.kt:184`（recomputePrivacy）、`:185`（隔间项）、`:186`（min + coerceIn）。
- ④ absorptionRatio < 0.35 时 crosstalk=true，计 crosstalk：`ReadinglocutoryHost.kt:191`（isCrosstalk），闸门常量 `CROSS_GATE` 在 `:45`，计数落账 `:167`（吸音率维度事件），快照布尔回读。
- ⑤ 同隔间同吸音率幂等，计 idempotent：`ReadinglocutoryHost.kt:109`、`:155`。
- ⑥ Ready/Degraded(clamped/crosstalk)/Empty(未设隔间)/Failed：`ReadinglocutoryHost.kt:213`（Empty）、`:214`（Degraded）、`:215`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelpinnacle|inkceladon|readinglocutory'` → `inkceladon` / `readinglocutory` / `shelpinnacle`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelpinnacle|inkceladon|readinglocutory'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelpinnacle|Inkceladon|Readinglocutory|Pinnacle|Celadon|Locutory'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelpinnacle|PinnacleSpec|PinnacleState|Inkceladon|CeladonSpec|CeladonState|Readinglocutory|LocutorySpec|LocutoryState' core --include=*.kt | grep -vE '/(shelpinnacle|inkceladon|readinglocutory)/'`，无命中（rc=1）；`PinnacleSpec/PinnacleState/CeladonSpec/CeladonState/LocutorySpec/LocutoryState` 跨包均无既有同名件。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelpinnacle|inkceladon|readinglocutory|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3637 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于归一后规格：两条原始值不同但钳到同一区间的输入，不算幂等（按归一后 spec 比对）；其影响是「钳制后同值」不记幂等，统计不会虚高，也避免把一次钳制误判成无操作。
- 二阶·负向标记归属维度：unstable/crazed/crosstalk 分别归属收分率 / 窑温 / 吸音率维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 UNSTABLE/CRAZED/CROSSTALK 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（收分率 / 窑温 / 吸音率）在第一维（塔级 / 釉量 / 隔间）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包收分率恰 0.85 不判失衡，B 包窑温恰 1330℃ 不判开片，C 包吸音率恰 0.35 不判串音；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成失衡 / 开片 / 串音；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负高耸 / 负温润 / 负清晰；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A/C 包首维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入必不触发负向闸门的对偶情形——A 包塔级 8 配收分率 0.5、B 包釉量 120 配窑温 1250℃、C 包隔间 12 配吸音率 1.0，折算值均封顶 1.0 且无负向标记；满档越界用例（塔级 9、釉量 121、隔间 13）断言被钳回上限并落 Degraded。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包两维均为 Float，折算路径基准常量取 Float；A/C 包首维为 Int，折算路径显式 `tiers.toFloat()/TIER_BASE`、`cells.toFloat()/CELL_BASE`，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 44 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 44 条后基线抬升由调度侧同提交处理。
- A/C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 塔级 / 隔间无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelpinnacle`，类名前缀 `Shelpinnacle*`，Spec/State 取 `Pinnacle*`；B 包 `inkceladon` → `Inkceladon*`，Spec/State 取 `Celadon*`；C 包 `readinglocutory` → `Readinglocutory*`，Spec/State 取 `Locutory*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelpinnacleHost/InkceladonHost/ReadinglocutoryHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入塔势高耸、青釉温润、对谈清晰对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：A/C 包判据④负向分支在合法域内可达（收分率 0.9、吸音率 0.2 有正向用例），但四态中的 Failed 分支在首维合法输入下不可达（Int 塔级 / 隔间无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已修：初稿负向计数会在第二维事件上重复累计（失衡 / 开片 / 串音双计）；已改为归属维度计数——unstable 只在收分率事件、crazed 只在窑温事件、crosstalk 只在吸音率事件落账，另一维度仅回读快照标记。
- 已处置：满档越界输入（塔级 9、釉量 121、隔间 13）必然越过对应钳制上限；对应满档用例断言被钳回上限并落 Degraded，未再误断无标记。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：A 包塔级未设前默认取下限 1、B 包釉量未设前默认取下限 0、C 包隔间未设前默认取下限 1；第二维默认值均不触发对应负向标记（unstable/crazed/crosstalk 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelpinnacle,inkceladon,readinglocutory}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W507 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0

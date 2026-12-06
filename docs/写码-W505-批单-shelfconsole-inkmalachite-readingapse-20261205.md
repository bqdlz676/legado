# 写码-W505-批单-shelfconsole-inkmalachite-readingapse-20261205

## §范围
一次性写码单 W-505：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfconsole/`：ShelfconsoleModel.kt（72）/ ShelfconsoleHost.kt（244）/ ShelfconsoleStats.kt（35）
2. `inkmalachite/`：InkmalachiteModel.kt（72）/ InkmalachiteHost.kt（248）/ InkmalachiteStats.kt（35）
3. `readingapse/`：ReadingapseModel.kt（72）/ ReadingapseHost.kt（251）/ ReadingapseStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfconsole/ShelfconsoleHostTest.kt`（164，15 条 @Test）
2. `inkmalachite/InkmalachiteHostTest.kt`（164，15 条 @Test）
3. `readingapse/ReadingapseHostTest.kt`（164，15 条 @Test）

合计 12 文件，物理行 1556；@Test 共 45 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfconsole（书架托台）
- ① bracketCount 钳到 [1, 16]，越界计 clamped：`ShelfconsoleHost.kt:111`（clamped 判定）、`:112`（coerceIn）。
- ② projectionRatio 钳到 [0, 1]，越界计 clamped：`ShelfconsoleHost.kt:155`、`:156`。
- ③ depth = min(1, 托台数/16×0.5 + 出挑比×0.5)，钳到 [0,1]：`ShelfconsoleHost.kt:201`（recomputeDepth）、`:204`（min + coerceIn）。
- ④ projectionRatio > 0.8 时 tilted=true，计 tilted：`ShelfconsoleHost.kt:208`（isTilted），闸门常量 `TILT_GATE` 在 `:45`，计数落账 `:171`（出挑维度事件），`publish()` 状态落盘 `:236`。
- ⑤ 同托台同出挑幂等，计 idempotent：`ShelfconsoleHost.kt:113`、`:157`。
- ⑥ Ready/Degraded(有 clamped/tilted)/Empty(未设托台)/Failed：`ShelfconsoleHost.kt:217`（Empty）、`:218`（Degraded）、`:219`（Ready）。

### 包 B inkmalachite（石绿墨）
- ① malachiteG 钳到 [0, 90]，越界计 clamped：`InkmalachiteHost.kt:115`、`:116`。
- ② glueRatio 钳到 [0, 1]，越界计 clamped：`InkmalachiteHost.kt:159`、`:160`。
- ③ greenness = min(1, 石量/90×0.6 + 胶质比×0.4)，钳到 [0,1]：`InkmalachiteHost.kt:205`（recomputeGreenness）、`:208`（min + coerceIn）。
- ④ glueRatio < 0.2 时 yellowed=true，计 yellowed：`InkmalachiteHost.kt:212`（isYellowed），闸门常量 `YELLOW_GATE` 在 `:45`，计数落账 `:175`（胶质维度事件），`publish()` 状态落盘 `:240`。
- ⑤ 同石量同胶质幂等，计 idempotent：`InkmalachiteHost.kt:117`、`:161`。
- ⑥ Ready/Degraded(clamped/yellowed)/Empty(未设石量)/Failed：`InkmalachiteHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 C readingapse（阅读半圆后殿）
- ① arcRadiusMm 钳到 [800, 4000]，越界计 clamped：`ReadingapseHost.kt:118`、`:119`。
- ② nicheDepthMm 钳到 [100, 900]，越界计 clamped：`ReadingapseHost.kt:162`、`:163`。
- ③ enclosure = min(1, 弧半径/4000×0.4 + 龛深/900×0.6)，钳到 [0,1]：`ReadingapseHost.kt:208`（recomputeEnclosure）、`:211`（min + coerceIn）。
- ④ 龛深 / 弧半径 > 0.5 时 oppressive=true，计 oppressive：`ReadingapseHost.kt:215`（isOppressive），闸门常量 `OPPRESSIVE_RATIO` 在 `:48`，计数落账 `:178`（龛深维度事件），`publish()` 状态落盘 `:243`。
- ⑤ 同半径同龛深幂等，计 idempotent：`ReadingapseHost.kt:120`、`:164`。
- ⑥ Ready/Degraded(clamped/oppressive)/Empty(未设弧半径)/Failed：`ReadingapseHost.kt:224`（Empty）、`:225`（Degraded）、`:226`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfconsole|inkmalachite|readingapse'` → `inkmalachite` / `readingapse` / `shelfconsole`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfconsole|inkmalachite|readingapse'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfconsole|Inkmalachite|Readingapse|ConsoleSpec|ConsoleState|MalachiteSpec|MalachiteState|ApseSpec|ApseState'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfconsole|ConsoleSpec|ConsoleState|Inkmalachite|MalachiteSpec|MalachiteState|Readingapse|ApseSpec|ApseState' core --include=*.kt | grep -vE '/(shelfconsole|inkmalachite|readingapse)/'`，无跨包命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfconsole|inkmalachite|readingapse|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3626 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：tilted/yellowed/oppressive 分别归属出挑比 / 胶质比 / 龛深维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 TILTED/YELLOWED/OPPRESSIVE 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（出挑比 / 胶质比 / 龛深）在第一维（托台数 / 石量 / 弧半径）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包出挑比恰 0.8 不判倾斜，B 包胶质比恰 0.2 不判返黄，C 包深径比恰 0.5 不判压抑；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成倾斜 / 返黄 / 压抑；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负纵深 / 负石绿层次 / 负围合感；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A 包首维托台数为 Int，无非有限形态，只做区间钳制。
- 反例边界 4：满档输入不必然触发负向闸门——A 包满档出挑比 1.0 越过倾斜闸门（断言 tilted 为真），B 包满档胶质比 1.0 不返黄、C 包满档龛深 900 配满半径 4000 深径比 0.225 不压抑；满档用例按各自判据断言，未误断无标记。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A 包首维为 Int，折算路径显式 `brackets.toFloat()/BRACKET_BASE × WEIGHT`；B/C 包两维均为 Float，折算路径基准常量取 Float，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 45 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 45 条后基线抬升由调度侧同提交处理。
- Failed / INVALID / reason 收口在合法输入下不可达（A 包 Int 托台数无非有限形态；B/C 包浮点首维之外的第二维非法值路径已留守卫），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfconsole`，类名前缀 `Shelfconsole*`，Spec/State 取 `Console*`；B 包 `inkmalachite` → `Inkmalachite*`，Spec/State 取 `Malachite*`；C 包 `readingapse` → `Readingapse*`，Spec/State 取 `Apse*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfconsoleHost/InkmalachiteHost/ReadingapseHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入托台纵深、石绿层次、后殿围合对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：Failed 分支在合法输入下不可达——A 包首维为 Int 无非有限形态；B/C 包虽为双浮点，但非法首维进 Failed 后第二维路径仅能被 reject 拦截。`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维的显式收口用例，待规格复核，复核前不擅改。
- 已修：初稿负向计数会在第二维事件上重复累计（tilted/yellowed/oppressive 双计）；已改为归属维度计数——tilted 只在出挑事件、yellowed 只在胶质事件、oppressive 只在龛深事件落账，另一维度仅回读快照标记。
- 已处置：满档输入按各自判据分别断言——A 包出挑比满档 1.0 判倾斜，B 包满档胶质比不返黄，C 包满档深径比不压抑；未再误断无标记。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：托台数 / 石量 / 弧半径未设前默认取下限，第二维默认值均不触发对应负向标记（tilted/yellowed/oppressive 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelfconsole,inkmalachite,readingapse}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W505 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

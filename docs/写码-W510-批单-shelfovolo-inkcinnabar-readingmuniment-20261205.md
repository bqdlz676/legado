# 写码-W510-批单-shelfovolo-inkcinnabar-readingmuniment-20261205

## §范围
一次性写码单 W-510：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfovolo/`：ShelfovoloModel.kt（72）/ ShelfovoloHost.kt（250）/ ShelfovoloStats.kt（35）
2. `inkcinnabar/`：InkcinnabarModel.kt（72）/ InkcinnabarHost.kt（242）/ InkcinnabarStats.kt（35）
3. `readingmuniment/`：ReadingmunimentModel.kt（72）/ ReadingmunimentHost.kt（245）/ ReadingmunimentStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfovolo/ShelfovoloHostTest.kt`（179，16 条 @Test）
2. `inkcinnabar/InkcinnabarHostTest.kt`（179，16 条 @Test）
3. `readingmuniment/ReadingmunimentHostTest.kt`（180，16 条 @Test）

合计 12 文件，物理行 1596；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfovolo（书架凸圆线）
- ① ovoloHeightMm 钳到 [2, 30]，越界计 clamped：`ShelfovoloHost.kt:118`（clamped 判定）、`:119`（coerceIn）。
- ② gapMm 钳到 [2, 40]，越界计 clamped：`ShelfovoloHost.kt:161`、`:162`。
- ③ tension = min(1, 凸高/30×0.6 + (1 - 间距/40)×0.4)，钳到 [0,1]：`ShelfovoloHost.kt:206`（recomputeTension）、`:210`（min + coerceIn）。
- ④ 凸圆高 < 5 时 flattened=true，计 flattened：`ShelfovoloHost.kt:214`（isFlattened），闸门常量 `FLAT_HEIGHT_GATE` 在 `:48`，计数落账 `:134`（凸高维度事件），`publish()` 状态落盘 `:243`。
- ⑤ 同高同距幂等，计 idempotent：`ShelfovoloHost.kt:120`、`:163`。
- ⑥ Ready/Degraded(有 clamped/flattened)/Empty(未设凸高)/Failed：`ShelfovoloHost.kt:223`（Empty）、`:224`（Degraded）、`:225`（Ready）。

### 包 B inkcinnabar（辰砂墨）
- ① purityRatio 钳到 [0, 1]，越界计 clamped：`InkcinnabarHost.kt:115`、`:116`。
- ② grindMinutes 钳到 [0, 120]，越界计 clamped：`InkcinnabarHost.kt:154`、`:155`。
- ③ luster = min(1, 纯度×0.6 + 时长/120×0.4)，钳到 [0,1]：`InkcinnabarHost.kt:199`（recomputeLuster）、`:202`（min + coerceIn）。
- ④ 纯度 < 0.4 时 darkened=true，计 darkened：`InkcinnabarHost.kt:206`（isDarkened），闸门常量 `DARK_PURITY_GATE` 在 `:45`，计数落账 `:131`（纯度维度事件），`publish()` 状态落盘 `:235`。
- ⑤ 同纯度同时长幂等，计 idempotent：`InkcinnabarHost.kt:117`、`:156`。
- ⑥ Ready/Degraded(clamped/darkened)/Empty(未设纯度)/Failed：`InkcinnabarHost.kt:215`（Empty）、`:216`（Degraded）、`:217`（Ready）。

### 包 C readingmuniment（阅读契券库）
- ① chestCount 钳到 [1, 80]，越界计 clamped：`ReadingmunimentHost.kt:117`、`:118`。
- ② securityGrade 钳到 [0, 5]，越界计 clamped：`ReadingmunimentHost.kt:156`、`:157`。
- ③ protection = min(1, 契箱/80×0.4 + 等级/5×0.6)，钳到 [0,1]：`ReadingmunimentHost.kt:201`（recomputeProtection）、`:205`（min + coerceIn）。
- ④ 等级 ≤ 1 且契箱 > 40 时 corroded=true，计 corroded：`ReadingmunimentHost.kt:209`（isCorroded），闸门常量 `CORRODE_GRADE_GATE` 在 `:48`、`CORRODE_CHEST_GATE` 在 `:52`，计数落账 `:171`（等级维度事件），`publish()` 状态落盘 `:238`。
- ⑤ 同箱同级幂等，计 idempotent：`ReadingmunimentHost.kt:119`、`:158`。
- ⑥ Ready/Degraded(clamped/corroded)/Empty(未设契箱)/Failed：`ReadingmunimentHost.kt:218`（Empty）、`:219`（Degraded）、`:220`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfovolo|inkcinnabar|readingmuniment'` → `inkcinnabar` / `readingmuniment` / `shelfovolo`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfovolo|inkcinnabar|readingmuniment'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfovolo|Inkcinnabar|Readingmuniment|Ovolo|Cinnabar|Muniment'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfovolo|OvoloSpec|OvoloState|Inkcinnabar|CinnabarSpec|CinnabarState|Readingmuniment|MunimentSpec|MunimentState' core --include=*.kt | grep -vE '/(shelfovolo|inkcinnabar|readingmuniment)/'`，无命中（rc=1）；`OvoloSpec/OvoloState/CinnabarSpec/CinnabarState/MunimentSpec/MunimentState` 跨包无同名件。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertNotNull/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfovolo|inkcinnabar|readingmuniment|org\.junit\.|kotlin\.math\.min'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3697 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Event + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：flattened/darkened/corroded 分别归属凸高 / 纯度 / 等级维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 FLATTENED/DARKENED/CORRODED 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（间距 / 时长 / 等级）在第一维（凸高 / 纯度 / 契箱）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包凸高恰 5mm 不判压扁，B 包纯度恰 0.4 不判发暗，C 包等级恰 1 且契箱恰 40 不判锈蚀；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成压扁 / 发暗 / 锈蚀；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负张力 / 负明艳 / 负防护；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包两维均为 Int，无非有限形态，只做区间钳制。
- 反例边界 4：负向闸门在低限侧触发——A 凸高下限 2mm 命中压扁闸门，B 纯度下限 0 命中发暗闸门，C 等级 0 配 41 箱命中锈蚀闸门；对应下限与满档用例断言负向标记如实取真 / 假，未再误断无标记。
- 反例边界 5：A 包间距项 `(1 - 间距/40)×0.4`，间距钳到 [2, 40] 后该项 ∈ [0, 0.38]，不会穿成负值；折算路径内部仍显式 coerceIn(0,1) 兜底，防越界输入直穿。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包时长为 Int，折算路径显式 `minutes.toFloat()/MINUTES_BASE`；C 包两维均为 Int，折算路径显式 `chests.toFloat()/CHEST_BASE`、`grade.toFloat()/GRADE_BASE`，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。
- C 包 Failed 分支在合法 Int 输入下不可达（两维均无非有限形态），相关 `INVALID`/`reason`/`fail()` 字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfovolo`，类名前缀 `Shelfovolo*`，Spec/State 取 `Ovolo*`；B 包 `inkcinnabar` → `Inkcinnabar*`，Spec/State 取 `Cinnabar*`；C 包 `readingmuniment` → `Readingmuniment*`，Spec/State 取 `Muniment*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfovoloHost/InkcinnabarHost/ReadingmunimentHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入凸圆张力、朱光明艳、契券防护对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：C 包判据④负向分支在合法域内可达（等级 1 配 41 箱有正向用例），但四态中的 Failed 分支在两维合法 Int 输入下不可达；`Failed`/`INVALID`/`reason`/`fail()` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：低限侧输入（A 凸高 2mm、B 纯度 0、C 等级 0 配 41 箱）必然命中压扁 / 发暗 / 锈蚀闸门；对应下限与满档用例断言负向标记如实取真 / 假，未再误断无标记。
- 已修：负向计数归属维度落账——flattened 只在凸高事件、darkened 只在纯度事件、corroded 只在等级事件累计，另一维度仅回读快照标记，杜绝双计。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：A 包凸高未设前默认取下限 2、间距取下限 2；B 包纯度未设前默认取下限 0、时长取下限 0；C 包契箱未设前默认取下限 1、等级取下限 0；第二维默认值不触发对应负向标记（flattened/darkened/corroded 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelfovolo,inkcinnabar,readingmuniment}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W510 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

# 写码-W489-批单-shelfkeystone-inksepia-readingpulpit-20261205

## §范围
一次性写码单 W-489：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfkeystone/`：ShelfkeystoneModel.kt（72 行）/ ShelfkeystoneHost.kt（253 行）/ ShelfkeystoneStats.kt（35 行）
2. `inksepia/`：InksepiaModel.kt（72 行）/ InksepiaHost.kt（264 行）/ InksepiaStats.kt（35 行）
3. `readingpulpit/`：ReadingpulpitModel.kt（72 行）/ ReadingpulpitHost.kt（264 行）/ ReadingpulpitStats.kt（35 行）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfkeystone/ShelfkeystoneHostTest.kt`（191 行，18 条 @Test）
2. `inksepia/InksepiaHostTest.kt`（191 行，18 条 @Test）
3. `readingpulpit/ReadingpulpitHostTest.kt`（190 行，18 条 @Test）

合计 12 文件，物理行 1674；@Test 共 54 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfkeystone（书架拱顶石）
- ① stoneCount 钳到 [1, 9]，越界计 clamped：`ShelfkeystoneHost.kt:132`（clamped 判定）、`:133`（coerceIn）。
- ② wedgeFit 钳到 [0, 1]，越界计 clamped：`ShelfkeystoneHost.kt:173`、`:174`。
- ③ stressFit = min(1, 石数/9×0.5 + 嵌紧度×0.5)，钳到 [0,1]：`ShelfkeystoneHost.kt:198`（recomputeStress）、`:202`（min + coerceIn）。
- ④ wedgeFit < 0.35 时 slipped=true，计 slipped：`ShelfkeystoneHost.kt:138`（石数维度只读回读）、`:178`（嵌紧度维度计数路径），闸门 `:54` SLIPPED_GATE，`publish()` 状态落盘 `:249`。
- ⑤ 同石同紧幂等，计 idempotent：`ShelfkeystoneHost.kt:125`、`:166`。
- ⑥ Ready/Degraded(有 clamped/slipped)/Empty(未设石数)/Failed：`ShelfkeystoneHost.kt:226`（Empty）、`:227`（Degraded），refreshStage `:221-230`。

### 包 B inksepia（墨褐）
- ① sepiaMl 钳到 [0, 50]，越界计 clamped：`InksepiaHost.kt:143`、`:144`。
- ② storeTempC 钳到 [-10, 40]，越界计 clamped：`InksepiaHost.kt:184`、`:185`。
- ③ stability = min(1, 墨量/50×0.5 + (1 − |保存温−18|/40)×0.5)，钳到 [0,1]：`InksepiaHost.kt:209`（recomputeStability）、`:213`（min + coerceIn）。
- ④ storeTempC > 32 时 faded=true，计 faded：`InksepiaHost.kt:149`（墨量维度只读回读）、`:189`（温度维度计数路径），闸门 `:61` FADED_GATE，`publish()` 状态落盘 `:260`。
- ⑤ 同墨同温幂等，计 idempotent：`InksepiaHost.kt:136`、`:177`。
- ⑥ Ready/Degraded(clamped/faded)/Empty(未设墨量)/Failed：`InksepiaHost.kt:237`（Empty）、`:238`（Degraded），refreshStage `:232-240`。

### 包 C readingpulpit（阅读讲经台）
- ① topTiltDeg 钳到 [0, 45]，越界计 clamped：`ReadingpulpitHost.kt:143`、`:144`。
- ② railHeightMm 钳到 [600, 1200]，越界计 clamped：`ReadingpulpitHost.kt:184`、`:185`。
- ③ recitalComfort = min(1, (1 − |倾角−15|/45)×0.5 + 扶手/1200×0.5)，钳到 [0,1]：`ReadingpulpitHost.kt:209`（recomputeComfort）、`:213`（min + coerceIn）。
- ④ railHeightMm < 750 时 wristPressed=true，计 wristPressed：`ReadingpulpitHost.kt:149`（倾角维度只读回读）、`:189`（扶手维度计数路径），闸门 `:61` WRIST_GATE，`publish()` 状态落盘 `:260`。
- ⑤ 同角同扶幂等，计 idempotent：`ReadingpulpitHost.kt:136`、`:177`。
- ⑥ Ready/Degraded(clamped/wristPressed)/Empty(未设倾角)/Failed：`ReadingpulpitHost.kt:237`（Empty）、`:238`（Degraded），refreshStage `:232-240`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 下均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfkeystone|inksepia|readingpulpit'` → `inksepia` / `readingpulpit` / `shelfkeystone`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfkeystone|inksepia|readingpulpit'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfkeystone|Inksepia|Readingpulpit|KeystoneSpec|KeystoneState|SepiaSpec|SepiaState|PulpitSpec|PulpitState'`，12 个生产/测试基名各计数 = 1（Shelfkeystone/Inksepia/Readingpulpit 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfkeystone|KeystoneSpec|KeystoneState|Inksepia|SepiaSpec|SepiaState|Readingpulpit|PulpitSpec|PulpitState' core --include=*.kt | grep -vE '/(shelfkeystone|inksepia|readingpulpit)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfkeystone|inksepia|readingpulpit|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单文件直喂即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3457 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：slipped/faded/wristPressed 分别归属嵌紧度 / 保存温度 / 扶手高维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（嵌紧度 / 保存温度 / 扶手高）在第一维（石数 / 墨量 / 倾角）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包嵌紧度恰 0.35 不判错位，B 包保存温恰 32℃ 不判褪色，C 包扶手恰 750mm 不判压腕，三条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（嵌紧度 0.34 / 保存温 33℃ / 扶手 749mm）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成错位 / 褪色 / 压腕；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负合拢应力 / 负褐调稳度 / 负诵读舒适度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A 包石数为 Int、其余入参为 Float，折算路径无 Int×Long、Int/Float 混算；B/C 包 `abs`、三包 `min` 均显式导入标准库。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A 包折算只用到 min，B/C 包用到 abs + min；折算基准与权重集中在 Host 私有伴生常量，禁散落魔法数。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 54 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S3 十六进制字面量 / S5 内部 import / S8 符号来源 / 包错配 / 可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 54 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfkeystone`，类名前缀 `Shelfkeystone*`，Spec/State 取 `Keystone*`；B 包 `inksepia` → `Inksepia*`，Spec/State 取 `Sepia*`；C 包 `readingpulpit` → `Readingpulpit*`，Spec/State 取 `Pulpit*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfkeystone` ≠ 既有 `shelfvoussoir` 等近名目录，无撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfkeystoneHost/InksepiaHost/ReadingpulpitHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架拱顶石合拢应力错位、墨褐稳度褪色、讲经台舒适压腕对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：第二维未设前默认值（嵌紧度 0 / 保存温 -10℃ / 扶手 600mm）均不触发对应负向标记（slipped/faded/wristPressed 读取均有 known 守卫），空数据不误报。
- 已处置：三包入参类型为 Int（A 包石数）或 Float，统计计数为 Int 自增，折算路径无 Int×Long、Int/Float 混算；标准库 `abs`/`min` 显式导入，未引用不存在的顶层函数。
- 待裁：本单 grep 已确认 `KeystoneSpec/KeystoneState/SepiaSpec/SepiaState/PulpitSpec/PulpitState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已修：派单事件名 `SetCount/SetFit/SetSepia/SetTemp/SetTilt/SetRail` 与 Host 分发分支逐字对齐，测试内 `XxxEvent.Reset` 均为不带括号的 data object 引用，无 `Reset()` 构造误用。

---
域: core/host/{shelfkeystone,inksepia,readingpulpit}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W489 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0

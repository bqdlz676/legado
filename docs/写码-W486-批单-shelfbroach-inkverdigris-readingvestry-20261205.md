# 写码-W486-批单-shelfbroach-inkverdigris-readingvestry-20261205

## §范围
一次性写码单 W-486：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfbroach/`：ShelfbroachModel.kt / ShelfbroachHost.kt / ShelfbroachStats.kt
2. `inkverdigris/`：InkverdigrisModel.kt / InkverdigrisHost.kt / InkverdigrisStats.kt
3. `readingvestry/`：ReadingvestryModel.kt / ReadingvestryHost.kt / ReadingvestryStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfbroach/ShelfbroachHostTest.kt`（16 条 @Test）
2. `inkverdigris/InkverdigrisHostTest.kt`（16 条 @Test）
3. `readingvestry/ReadingvestryHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1611；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfbroach（书架尖锥顶饰）
- ① coneAngleDeg 钳到 [30, 120]，越界计 clamped：`ShelfbroachHost.kt:147`（clamped 判定）、`:148`（coerceIn）。
- ② overhangMm 钳到 [0, 80]，越界计 clamped：`ShelfbroachHost.kt:188`、`:189`。
- ③ sharpness = min(1, (1 − |锥角−60|/120)×0.6 + 出挑/80×0.4)，钳到 [0,1]：`ShelfbroachHost.kt:213`（recomputeSharpness）、`:218`（min + coerceIn）。
- ④ 出挑 > 60mm 且锥角 < 45° 时 fragile=true，计 fragile：`ShelfbroachHost.kt:153`（锥角维度只读回写）、`:193`（挑长维度计数路径），闸门常量在 companion，`publish()` 状态落盘 `:265`。
- ⑤ 同角同挑幂等，计 idempotent：`ShelfbroachHost.kt:140`、`:181`。
- ⑥ Ready/Degraded(有 clamped/fragile)/Empty(未设锥角)/Failed：`ShelfbroachHost.kt:241-244`（`:242` Empty、`:243` Degraded、`:244` Ready）。

### 包 B inkverdigris（墨铜绿）
- ① copperDustG 钳到 [0, 40]，越界计 clamped：`InkverdigrisHost.kt:136`、`:137`。
- ② alkaliHumidity 钳到 [0, 1]，越界计 clamped：`InkverdigrisHost.kt:177`、`:178`。
- ③ verdigrisDepth = min(1, 铜尘/40×0.5 + 碱湿×0.5)，钳到 [0,1]：`InkverdigrisHost.kt:202`（recomputeDepth）、`:206`（min + coerceIn）。
- ④ verdigrisDepth > 0.85 时 pitted=true，计 pitted：`InkverdigrisHost.kt:142`（铜尘维度只读回写）、`:182`（湿度维度计数路径），闸门 `:54` PIT_GATE，`publish()` 状态落盘 `:253`。
- ⑤ 同尘同湿幂等，计 idempotent：`InkverdigrisHost.kt:129`、`:170`。
- ⑥ Ready/Degraded(clamped/pitted)/Empty(未设铜尘)/Failed：`InkverdigrisHost.kt:229-232`（`:230` Empty、`:231` Degraded、`:232` Ready）。

### 包 C readingvestry（阅读圣器室）
- ① codexCount 钳到 [1, 120]，越界计 clamped：`ReadingvestryHost.kt:138`、`:139`。
- ② sealGrade 钳到 [0, 5]，越界计 clamped：`ReadingvestryHost.kt:175`、`:176`。
- ③ preciousness = min(1, 册数/120×0.4 + 等级/5×0.6)，钳到 [0,1]：`ReadingvestryHost.kt:200`（recomputePreciousness）、`:204`（min + coerceIn）。
- ④ 等级 ≤ 1 且册数 > 80 时 mouldy=true，计 mouldy：`ReadingvestryHost.kt:144`（册数维度只读回写）、`:180`（等级维度计数路径），闸门常量在 companion，`publish()` 状态落盘 `:244`。
- ⑤ 同册同级幂等，计 idempotent：`ReadingvestryHost.kt:131`、`:168`。
- ⑥ Ready/Degraded(clamped/mouldy)/Empty(未设册函)/Failed：`ReadingvestryHost.kt:227-230`（`:228` Empty、`:229` Degraded、`:230` Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfbroach|inkverdigris|readingvestry'` → `inkverdigris` / `readingvestry` / `shelfbroach`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfbroach|inkverdigris|readingvestry'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfbroach|Inkverdigris|Readingvestry|BroachSpec|BroachState|VerdigrisSpec|VerdigrisState|VestrySpec|VestryState'`，12 个生产/测试基名各计数 = 1（Shelfbroach/Inkverdigris/Readingvestry 的 Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfbroach|BroachSpec|BroachState|Inkverdigris|VerdigrisSpec|VerdigrisState|Readingvestry|VestrySpec|VestryState' core --include=*.kt | grep -vE '/(shelfbroach|inkverdigris|readingvestry)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertNotNull/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfbroach|inkverdigris|readingvestry|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3397 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：fragile/pitted/mouldy 分别归属挑长 / 湿度 / 等级维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（挑长 / 湿度 / 等级）在第一维（锥角 / 铜尘 / 册数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包出挑恰 60mm、锥角恰 45° 不判易折，B 包绿锈厚恰 0.85 不判穿孔，C 数据包数恰 80 不判霉变；其中 C 包等级 ≤ 1 含等号（等级 0、1 均计入霉变）。严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成易折 / 穿孔 / 霉变；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负锐利感 / 负锈厚 / 负珍藏度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（册数 / 等级）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。C 包册数 / 等级为 Int，折算路径显式 `toFloat()`，避免 Int/Float 混算歧义；A/B 入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfbroach`，类名前缀 `Shelfbroach*`，Spec/State 取 `Broach*`；B 包 `inkverdigris` → `Inkverdigris*`，Spec/State 取 `Verdigris*`；C 包 `readingvestry` → `Readingvestry*`，Spec/State 取 `Vestry*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 待裁：C 包判据④霉变分支在合法域内可达（册数 > 80、等级 ≤ 1 有正向用例），但四态中的 Failed 分支在合法输入下不可达（Int 入参无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法输入收口路径，待规格复核，复核前不擅改。
- 已入队：三个 Host（ShelfbroachHost/InkverdigrisHost/ReadingvestryHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入顶饰锐利感、铜绿穿孔、圣器室珍藏对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包锥角未设前默认 30°、B 包铜尘未设前默认 0、C 包册数未设前默认 1；第二维默认值均不触发对应负向标记（fragile/pitted/mouldy 读取均有 known 守卫），空数据不误报。
- 已处置：C 包册数 / 等级为 Int，折算路径 `codex.toFloat()/CODEX_BASE × WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `BroachSpec/BroachState/VerdigrisSpec/VerdigrisState/VestrySpec/VestryState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfbroach,inkverdigris,readingvestry}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W486 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

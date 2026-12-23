# 写码-W502-批单-shelfbeading-inksinopia-readingchartophylax-20261205

锚点卡：docs/锚点/W502-shelfbeading-inksinopia-readingchartophylax.md

## §范围
一次性写码单 W-502：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfbeading/`：ShelfbeadingModel.kt / ShelfbeadingHost.kt / ShelfbeadingStats.kt（书架串珠线脚：按珠径与珠距算匀珠节奏与是否断线）
2. `inksinopia/`：InksinopiaModel.kt / InksinopiaHost.kt / InksinopiaStats.kt（赭红墨：按赤铁矿量与研磨圈数算砖红匀度与是否夹晶）
3. `readingchartophylax/`：ReadingchartophylaxModel.kt / ReadingchartophylaxHost.kt / ReadingchartophylaxStats.kt（阅读典籍掌守处：按函匣数与钤印等级算调阅权限层级与是否滞办）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfbeading/ShelfbeadingHostTest.kt`（17 条 @Test）
2. `inksinopia/InksinopiaHostTest.kt`（16 条 @Test）
3. `readingchartophylax/ReadingchartophylaxHostTest.kt`（15 条 @Test）

合计 12 文件，物理行 1597；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfbeading（书架串珠线脚）
- ① beadDiameterMm 钳到 [2, 20]，越界计 clamped：`ShelfbeadingHost.kt:130`（clamped 判定）、`:131`（coerceIn）。
- ② beadGapMm 钳到 [1, 20]，越界计 clamped：`ShelfbeadingHost.kt:172`、`:173`。
- ③ cadence = min(1, 珠径/20×0.5 + (1 - 珠距/20)×0.5)，钳到 [0,1]：`ShelfbeadingHost.kt:197`（recomputeCadence）、`:201`（min + coerceIn）。
- ④ beadGapMm > 15 时 broken=true，计 broken：`ShelfbeadingHost.kt:137`（珠径路径带 gapKnown 守卫）、`:177`（珠距路径），闸门常量 `BROKEN_GATE` 在 `:48`，计数落账 `:183`（brokenCount），`publish()` 状态落盘 `:246`-`:250`。
- ⑤ 同珠径同珠距幂等，计 idempotent：`ShelfbeadingHost.kt:123`、`:165`。
- ⑥ Ready/Degraded(有 clamped/broken)/Empty(未设珠径)/Failed：`ShelfbeadingHost.kt:224`（!diamKnown → Empty）、`:225`（degraded → Degraded）、`:226`（else → Ready）。

### 包 B inksinopia（赭红墨）
- ① hematiteG 钳到 [0, 80]，越界计 clamped：`InksinopiaHost.kt:130`、`:131`。
- ② grindingTurns 钳到 [0, 400]，越界计 clamped：`InksinopiaHost.kt:168`、`:169`。
- ③ evenness = min(1, 矿量/80×0.4 + 圈数/400×0.6)，钳到 [0,1]：`InksinopiaHost.kt:193`（recomputeEvenness）、`:197`（min + coerceIn）。
- ④ grindingTurns < 60 时 gritty=true，计 gritty：`InksinopiaHost.kt:137`（矿量路径带 turnsKnown 守卫）、`:173`（圈数路径），闸门常量 `GRIT_GATE` 在 `:48`，计数落账 `:183`（grittyCount），`publish()` 状态落盘 `:243`-`:246`。
- ⑤ 同矿量同圈数幂等，计 idempotent：`InksinopiaHost.kt:123`、`:161`。
- ⑥ Ready/Degraded(clamped/gritty)/Empty(未设矿量)/Failed：`InksinopiaHost.kt:220`（!hemKnown → Empty）、`:221`（degraded → Degraded）、`:222`（else → Ready）。

### 包 C readingchartophylax（阅读典籍掌守处）
- ① capsaCount 钳到 [1, 60]，越界计 clamped：`ReadingchartophylaxHost.kt:132`、`:133`。
- ② sealGrade 钳到 [0, 6]，越界计 clamped：`ReadingchartophylaxHost.kt:170`、`:171`。
- ③ authority = min(1, 函匣/60×0.4 + 印级/6×0.6)，钳到 [0,1]：`ReadingchartophylaxHost.kt:195`（recomputeAuthority）、`:199`（min + coerceIn）。
- ④ sealGrade <= 1 且 capsaCount > 30 时 pending=true，计 pending：`ReadingchartophylaxHost.kt:139`（函匣路径带 sealKnown 守卫）、`:175`（印级路径），闸门常量 `PENDING_SEAL_MAX` 在 `:51`、`PENDING_CAPSA_MIN` 在 `:54`，计数落账 `:183`（pendingCount），`publish()` 状态落盘 `:245`-`:248`。
- ⑤ 同函匣同印级幂等，计 idempotent：`ReadingchartophylaxHost.kt:125`、`:163`。
- ⑥ Ready/Degraded(clamped/pending)/Empty(未设函匣)/Failed（保留终态）：`ReadingchartophylaxHost.kt:222`（!capsaKnown → Empty）、`:223`（degraded → Degraded）、`:224`（else → Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性：`find core app -type d | grep -iE 'shelfbeading|inksinopia|readingchartophylax'`
  ```
  core/src/main/java/io/legado/app/core/host/inksinopia
  core/src/main/java/io/legado/app/core/host/readingchartophylax
  core/src/main/java/io/legado/app/core/host/shelfbeading
  core/src/test/java/io/legado/app/core/host/inksinopia
  core/src/test/java/io/legado/app/core/host/readingchartophylax
  core/src/test/java/io/legado/app/core/host/shelfbeading
  ```
  生产侧与测试侧均仅出现本单三个新目录；建前已核实三目录在 main/test 两侧均不存在。
- 层 2 宿主类声明唯一性：`grep -rn 'class ShelfbeadingHost\|class InksinopiaHost\|class ReadingchartophylaxHost' core/src app/src`
  ```
  core/src/main/java/io/legado/app/core/host/inksinopia/InksinopiaHost.kt:17:class InksinopiaHost {
  core/src/main/java/io/legado/app/core/host/readingchartophylax/ReadingchartophylaxHost.kt:20:class ReadingchartophylaxHost {
  core/src/main/java/io/legado/app/core/host/shelfbeading/ShelfbeadingHost.kt:17:class ShelfbeadingHost {
  core/src/test/java/io/legado/app/core/host/inksinopia/InksinopiaHostTest.kt:11:class InksinopiaHostTest {
  core/src/test/java/io/legado/app/core/host/readingchartophylax/ReadingchartophylaxHostTest.kt:11:class ReadingchartophylaxHostTest {
  core/src/test/java/io/legado/app/core/host/shelfbeading/ShelfbeadingHostTest.kt:11:class ShelfbeadingHostTest {
  ```
  3 个生产 Host + 3 个测试 HostTest，各计数 = 1，无重复声明。
- 层 3 跨包符号冲突：`grep -rnE 'ShelfbeadingHost|BeadingSpec|BeadingState|ShelfbeadingEvent|ShelfbeadingMark|ShelfbeadingStage|ShelfbeadingStats|InksinopiaHost|SinopiaSpec|SinopiaState|InksinopiaEvent|InksinopiaMark|InksinopiaStage|InksinopiaStats|ReadingchartophylaxHost|ChartophylaxSpec|ChartophylaxState|ReadingchartophylaxEvent|ReadingchartophylaxMark|ReadingchartophylaxStage|ReadingchartophylaxStats' core/src app/src | grep -vE 'host/(shelfbeading|inksinopia|readingchartophylax)/'` → 无文件命中（rc=1）。
- 层 4 HEAD 在册冲突：`git ls-tree -r --name-only HEAD | grep -iE 'shelfbeading|inksinopia|readingchartophylax|ShelfbeadingHost|InksinopiaHost|ReadingchartophylaxHost'` → 0 行（rc=1）。
- 层 5 远端 green 冲突：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfbeading|host/inksinopia|host/readingchartophylax|ShelfbeadingHost|InksinopiaHost|ReadingchartophylaxHost'` → 0 行（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / 全仓声明表重建偏慢（仓内 5917 个 .kt，`find` 自身即 44s），显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改逐文件驱动，调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字 / S6 internal import / S3 fontFamily / S8b 扩展属性纯函数复核，S8 符号出处表收窄到本单三包 12 文件，末行：`KOTLIN-LINT-DRIVER: PASS（12 个文件，硬错 0 条）`，`LINT_RC=0`。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3577 个 .kt 无平台/androidx 与 ui 反向依赖`，`PURITY_RC=0`。
- `check-orphan-entries.py`：默认扫描口径 `扫描声明 19 个；无外部引用 0 个：`，`ORPHAN_RC=0`（默认只扫 Sky*/Field*，本三包不在其扫描范围，此 PASS 近乎空判）；按三包生产目录加 `--roots` 复扫：`扫描声明 18 个；无外部引用 18 个：`，RC=0。18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，`BUDGET_RC=0`，12 件全部 IN-BAND（Host 有效行 161-168、物理行 248-252；Model 物理行 72；Stats 物理行 35；Test 物理行 167-183）。

## §二阶三阶改坏推演、反例边界与认知成本

改坏推演：若把钳制闸门放开（珠径/珠距/矿量/圈数/函匣/印级不回区间），折算值会越出 [0,1] 并带动负向标记误报；若去掉 known 守卫，第二维默认 0 会在空态先触发断线/夹晶/滞办；若幂等按钳后值比对，重复同参会虚增 idempotent 计数。本单测已对这三类改坏路径各留对照断言。
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：broken/gritty/pending 分别归属珠距 / 圈数 / 印级+函匣双条件维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独上报而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位（带 known 守卫，空数据不误报）。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 BROKEN/GRITTY/PENDING 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（珠距 / 圈数 / 印级）在第一维（珠径 / 矿量 / 函匣数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包珠距恰 15mm 不判断线，B 包圈数恰 60 不判夹晶，C 包函匣恰 30 或印级恰 2 不判滞办；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成断线 / 夹晶 / 滞办；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负节奏 / 负匀度 / 负权限；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包两维均为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B/C 包折算路径对 Int 入参显式 `toFloat()/BASE × WEIGHT`，避免 Int/Float 混算歧义；A 包两维均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅以逐文件纯函数驱动回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5 包错配 / S8 全仓符号出处 / S7 可见性传递等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（两维均为 Int，无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfbeading`，类名前缀 `Shelfbeading*`，Spec/State 取 `Beading*`；B 包 `inksinopia` → `Inksinopia*`，Spec/State 取 `Sinopia*`；C 包 `readingchartophylax` → `Readingchartophylax*`，Spec/State 取 `Chartophylax*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfbeadingHost/InksinopiaHost/ReadingchartophylaxHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入串珠节奏、赭墨匀度、典籍权限对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：C 包判据④滞办分支在合法域内可达（印级 ≤1 且函匣 >30 有正向用例），但四态中的 Failed 分支在合法输入下不可达（两维均为 Int，无非有限形态，仅 Float 维度可喂 NaN/∞）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：A 包珠径未设前默认 0、B 包矿量未设前默认 0、C 包函匣未设前默认 0；第二维默认值均不触发对应负向标记（broken/gritty/pending 读取均有 known 守卫），空数据不误报。
- 已处置：C 包滞办判定为双条件（印级 ≤1 且函匣 >30），函匣事件不重算印级侧缺失，印级未上报前不会因 0 印级误报滞办；函匣钳制后恒 ≥1，折算路径不会除零。
- 已处置：B/C 包 Int 入参折算路径显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `BeadingSpec/BeadingState/SinopiaSpec/SinopiaState/ChartophylaxSpec/ChartophylaxState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / 全仓声明表重建慢，5917 个 .kt 磁盘 IO 争用），本单仅以逐文件纯函数驱动回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：本单 `fail()` 收口不记 rejectedCount（对齐 INVALID 独立口径与既有批单报告口径）；与仓内个别样例包 `fail` 内累加拒数的旧写法不同，属按契约校正，未改动任何既有件。

---
域: core/host/{shelfbeading,inksinopia,readingchartophylax}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W502 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

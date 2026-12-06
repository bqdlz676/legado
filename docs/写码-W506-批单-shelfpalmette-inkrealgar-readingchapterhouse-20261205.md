# 写码-W506-批单-shelfpalmette-inkrealgar-readingchapterhouse-20261205

## §范围
一次性写码单 W-506：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfpalmette/`：ShelfpalmetteModel.kt（72）/ ShelfpalmetteHost.kt（243）/ ShelfpalmetteStats.kt（35）
2. `inkrealgar/`：InkrealgarModel.kt（72）/ InkrealgarHost.kt（242）/ InkrealgarStats.kt（35）
3. `readingchapterhouse/`：ReadingchapterhouseModel.kt（72）/ ReadingchapterhouseHost.kt（238）/ ReadingchapterhouseStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfpalmette/ShelfpalmetteHostTest.kt`（158，14 条 @Test）
2. `inkrealgar/InkrealgarHostTest.kt`（168，15 条 @Test）
3. `readingchapterhouse/ReadingchapterhouseHostTest.kt`（162，14 条 @Test）

合计 12 文件，物理行 1532；@Test 共 43 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfpalmette（书架棕叶饰）
- ① leafCount 钳到 [3, 15]，越界计 clamped：`ShelfpalmetteHost.kt:115`（clamped 判定）、`:116`（coerceIn）。
- ② spreadDeg 钳到 [30, 180]，越界计 clamped：`ShelfpalmetteHost.kt:159`、`:160`。
- ③ radiance = min(1, 叶瓣/15×0.5 + 展开角/180×0.5)，钳到 [0,1]：`ShelfpalmetteHost.kt:204`（recomputeRadiance）、`:208`（min + coerceIn）。
- ④ leafCount < 5 时 folded=true，计 folded：`ShelfpalmetteHost.kt:122`（folded 回读），闸门常量 `FOLD_GATE` 在 `:48`，计数落账 `:132`（叶瓣维度事件），`publish()` 状态落盘 `:239`。
- ⑤ 同叶瓣同展开角幂等，计 idempotent：`ShelfpalmetteHost.kt:118`、`:161`。
- ⑥ Ready/Degraded(有 clamped/folded)/Empty(未设叶瓣)/Failed：`ShelfpalmetteHost.kt:216`（Empty）、`:217`（Degraded）、`:218`（Ready）。

### 包 B inkrealgar（雄黄墨）
- ① realgarG 钳到 [0, 60]，越界计 clamped：`InkrealgarHost.kt:116`、`:117`。
- ② wineRatio 钳到 [0, 1]，越界计 clamped：`InkrealgarHost.kt:159`、`:160`。
- ③ brightness = min(1, 雄黄/60×0.7 + 酒研比×0.3)，钳到 [0,1]：`InkrealgarHost.kt:204`（recomputeBrightness）、`:207`（min + coerceIn）。
- ④ wineRatio < 0.15 时 crystallized=true，计 crystallized：`InkrealgarHost.kt:123`（crystallized 回读），闸门常量 `CRYST_GATE` 在 `:45`，计数落账 `:174`（酒研比维度事件），`publish()` 状态落盘 `:238`。
- ⑤ 同雄黄同酒研比幂等，计 idempotent：`InkrealgarHost.kt:119`、`:161`。
- ⑥ Ready/Degraded(clamped/crystallized)/Empty(未设雄黄)/Failed：`InkrealgarHost.kt:215`（Empty）、`:216`（Degraded）、`:217`（Ready）。

### 包 C readingchapterhouse（阅读议事厅）
- ① seatCount 钳到 [3, 40]，越界计 clamped：`ReadingchapterhouseHost.kt:115`、`:116`。
- ② sessionMinutes 钳到 [10, 240]，越界计 clamped：`ReadingchapterhouseHost.kt:154`、`:155`。
- ③ efficiency = min(1, 座位/40×0.4 + (1 − 时限/240)×0.6)，钳到 [0,1]：`ReadingchapterhouseHost.kt:199`（recomputeEfficiency）、`:203`（min + coerceIn）。
- ④ sessionMinutes > 180 时 overtime=true，计 overtime：`ReadingchapterhouseHost.kt:122`（overtime 回读），闸门常量 `OVERTIME_GATE` 在 `:48`，计数落账 `:169`（时限维度事件），`publish()` 状态落盘 `:234`。
- ⑤ 同座位同时限幂等，计 idempotent：`ReadingchapterhouseHost.kt:118`、`:156`。
- ⑥ Ready/Degraded(clamped/overtime)/Empty(未设座位)/Failed：`ReadingchapterhouseHost.kt:211`（Empty）、`:212`（Degraded）、`:213`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfpalmette|inkrealgar|readingchapterhouse'` → `inkrealgar` / `readingchapterhouse` / `shelfpalmette`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfpalmette|inkrealgar|readingchapterhouse'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfpalmette|Inkrealgar|Readingchapterhouse'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfpalmette|PalmetteSpec|PalmetteState|Inkrealgar|RealgarSpec|RealgarState|Readingchapterhouse|ChapterhouseSpec|ChapterhouseState' core --include=*.kt | grep -vE '/(shelfpalmette|inkrealgar|readingchapterhouse)/'`，无命中（输出 `none`），三包短名跨包无歧义，测试无需显式 FQN import。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅 `kotlin.math.min` + `org.junit.Assert.assertEquals/assertFalse/assertTrue` + `org.junit.Test`；`grep -vE 'shelfpalmette|inkrealgar|readingchapterhouse|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核（驱动脚本 `/tmp/w506_lint_fallback.py`），末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3635 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界 / 仍折瓣析晶超时」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界；C 包「超时后回到 120 分钟仍 Degraded」用例已固化此口径。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等；另一维度未设时，按本维度重复口径计幂等（单维重复不落第二维假设），其影响是统计不会因钳制后同值而虚高。
- 二阶·负向标记归属维度：folded/crystallized/overtime 分别归属叶瓣 / 酒研比 / 时限维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 FOLDED/CRYSTALLIZED/OVERTIME 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（展开角 / 酒研比 / 时限）在第一维（叶瓣 / 雄黄 / 座位）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入，A 包展开角、B 包雄黄与酒研比）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包叶瓣恰 5 不折瓣，B 包酒研比恰 0.15 不析晶，C 包时限恰 180 不超时；严格小于 / 严格大于两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成折瓣 / 析晶 / 超时；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负层次 / 负明度 / 负效率；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包两维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入必不越负向闸门侧误报——B 包雄黄 60g 配酒研比 1 不析晶，C 包座位 40 配时限 10 不超时；析晶 / 超时用例另用低酒比 / 长时限触发，未对满档用例误断负向标记。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/B 包各含一个 Float 维度，折算路径基准常量取 Float；C 包两维均为 Int，折算路径显式 `seats.toFloat()/BASE × WEIGHT`、`minutes.toFloat()/MIN_BASE`，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 43 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 43 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 座位 / 时限无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfpalmette`，类名前缀 `Shelfpalmette*`，Spec/State 取 `Palmette*`；B 包 `inkrealgar` → `Inkrealgar*`，Spec/State 取 `Realgar*`；C 包 `readingchapterhouse` → `Readingchapterhouse*`，Spec/State 取 `Chapterhouse*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfpalmetteHost/InkrealgarHost/ReadingchapterhouseHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入棕叶层次、雄黄明度、议事效率对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：三包短名 `PalmetteSpec/PalmetteState/RealgarSpec/RealgarState/ChapterhouseSpec/ChapterhouseState` 跨包扫描无命中（层 4 none），无与既有 host 包同名冲突，测试件未写 FQN import；后续若在跨包引用处复用这些短名，须再扫一次歧义。
- 待裁：C 包判据④负向分支在合法域内可达（时限 200 分钟有正向用例），但四态中的 Failed 分支在首维合法输入下不可达（Int 座位 / 时限无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已修：初稿快照用例对同一钳制值重复投递，第二条越界事件会再次累计 clampedCount（与幂等计数混在一起）；已改为「首条越界 + 后两条合规重复」，断言 clampedCount=1、idempotentCount=1，避免统计口径自相矛盾。
- 已修：幂等口径初稿要求另一维度也已设值，导致单维重复投递不计幂等；已改为另一维度未设时按本维度重复计幂等，与判据⑤「同 leaves+spread / realgar+wine / seats+minutes 幂等」的快照用例对齐。
- 已处置：满档输入（B 酒研比 1、C 时限 10 分钟）必然不越析晶 / 超时闸门；对应满档用例断言负向标记为假且落 Ready，未再误断析晶 / 超时。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：A 包叶瓣未设前默认取下限 3、B 包雄黄未设前默认取下限 0、C 包座位未设前默认取下限 3；第二维默认值均不触发对应负向标记（folded/crystallized/overtime 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelfpalmette,inkrealgar,readingchapterhouse}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W506 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0

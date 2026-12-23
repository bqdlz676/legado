# 写码-W496-批单-shelfhelix-inkbitumen-readingherbarium-20261205

## §范围
一次性写码单 W-496：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfhelix/`：ShelfhelixModel.kt / ShelfhelixHost.kt / ShelfhelixStats.kt
2. `inkbitumen/`：InkbitumenModel.kt / InkbitumenHost.kt / InkbitumenStats.kt
3. `readingherbarium/`：ReadingherbariumModel.kt / ReadingherbariumHost.kt / ReadingherbariumStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfhelix/ShelfhelixHostTest.kt`（18 条 @Test）
2. `inkbitumen/InkbitumenHostTest.kt`（18 条 @Test）
3. `readingherbarium/ReadingherbariumHostTest.kt`（18 条 @Test）

合计 12 文件，物理行 1653；@Test 共 54 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfhelix（书架涡卷饰）
- ① pitchMm 钳到 [2, 40]，越界计 clamped：`ShelfhelixHost.kt:136`（clamped 判定）、`:137`（coerceIn）。
- ② turnCount 钳到 [1, 12]，越界计 clamped：`ShelfhelixHost.kt:172`、`:173`。
- ③ coilDensity = min(1, (1 − 螺距/40)×0.5 + 卷数/12×0.5)，钳到 [0,1]：`ShelfhelixHost.kt:197`（recomputeDensity）、`:201`（min + coerceIn）。
- ④ coilDensity > 0.85 时 tangled=true，计 tangled：`ShelfhelixHost.kt:142`（螺距维度回读）、`:177`（卷数维度置位），闸门常量 `TANGLE_GATE` 在 companion，计数落账 `:186`，`publish()` 状态落盘。
- ⑤ 同距同卷幂等，计 idempotent：`ShelfhelixHost.kt:129`、`:165`。
- ⑥ Ready/Degraded(有 clamped/tangled)/Empty(未设螺距)/Failed：`ShelfhelixHost.kt:224`（Empty）、`:225`（Degraded）、`:226`（Ready）。

### 包 B inkbitumen（沥青墨）
- ① bitumenG 钳到 [0, 90]，越界计 clamped：`InkbitumenHost.kt:133`、`:134`。
- ② thinnerRatio 钳到 [0, 1]，越界计 clamped：`InkbitumenHost.kt:173`、`:174`。
- ③ coverage = min(1, 沥青/90×0.6 + 稀释比×0.4)，钳到 [0,1]：`InkbitumenHost.kt:198`（recomputeCoverage）、`:202`（min + coerceIn）。
- ④ thinnerRatio < 0.15 时 sluggish=true，计 sluggish：`InkbitumenHost.kt:139`（沥青维度回读）、`:178`（稀释维度置位），闸门常量 `SLUG_GATE` 在 companion，计数落账 `:187`，`publish()` 状态落盘。
- ⑤ 同墨同稀幂等，计 idempotent：`InkbitumenHost.kt:126`、`:166`。
- ⑥ Ready/Degraded(clamped/sluggish)/Empty(未设沥青)/Failed：`InkbitumenHost.kt:225`（Empty）、`:226`（Degraded）、`:227`（Ready）。

### 包 C readingherbarium（阅读标本室）
- ① specimenBookCount 钳到 [1, 200]，越界计 clamped：`ReadingherbariumHost.kt:129`、`:130`。
- ② drynessRatio 钳到 [0, 1]，越界计 clamped：`ReadingherbariumHost.kt:169`、`:170`。
- ③ preservation = min(1, 册数/200×0.3 + 干湿度×0.7)，钳到 [0,1]：`ReadingherbariumHost.kt:194`（recomputePreservation）、`:198`（min + coerceIn）。
- ④ drynessRatio < 0.3 时 infested=true，计 infested：`ReadingherbariumHost.kt:135`（册数维度回读）、`:174`（干湿度维度置位），闸门常量 `INFEST_GATE` 在 companion，计数落账 `:183`，`publish()` 状态落盘。
- ⑤ 同册同干幂等，计 idempotent：`ReadingherbariumHost.kt:122`、`:162`。
- ⑥ Ready/Degraded(clamped/infested)/Empty(未设册数)/Failed：`ReadingherbariumHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfhelix|inkbitumen|readingherbarium'` → `inkbitumen` / `readingherbarium` / `shelfhelix`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfhelix|inkbitumen|readingherbarium'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfhelix|Inkbitumen|Readingherbarium'`，12 个生产/测试基名各计数 = 1（Shelfhelix/Inkbitumen/Readingherbarium 的 Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfhelix|HelixSpec|HelixState|Inkbitumen|BitumenSpec|BitumenState|Readingherbarium|HerbariumSpec|HerbariumState' core --include=*.kt | grep -vE '/(shelfhelix|inkbitumen|readingherbarium)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfhelix|inkbitumen|readingherbarium|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3507 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：tangled/sluggish/infested 分别归属卷数 / 稀释比 / 干湿度维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 TANGLED/SLUGGISH/INFESTED 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（卷数 / 稀释比 / 干湿度）在第一维（螺距 / 沥青 / 册数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包密度恰 0.85 不判纠缠，B 包稀释比恰 0.15 不判滞涩，C 包干湿度恰 0.3 不判虫蛀；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成纠缠 / 滞涩 / 虫蛀；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负缠绕密度 / 负黝黑覆盖 / 负保存年限；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包册数为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。C 包册数为 Int，折算路径显式 `books.toFloat()/BOOK_BASE × BOOK_WEIGHT`，避免 Int/Float 混算歧义；A/B 入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 54 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 54 条后基线抬升由调度侧同提交处理。
- C 包 Failed / INVALID / reason 收口在合法输入下不可达（Int 册数无非有限形态，仅干湿度 Float 可喂 NaN），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfhelix`，类名前缀 `Shelfhelix*`，Spec/State 取 `Helix*`；B 包 `inkbitumen` → `Inkbitumen*`，Spec/State 取 `Bitumen*`；C 包 `readingherbarium` → `Readingherbarium*`，Spec/State 取 `Herbarium*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 待裁：C 包判据④虫蛀分支在合法域内可达（干湿度 < 0.3 有正向用例），但四态中的 Failed 分支在合法输入下不可达（Int 册数无非有限形态，仅干湿度 Float 可喂 NaN）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法册数收口路径，待规格复核，复核前不擅改。
- 已入队：三个 Host（ShelfhelixHost/InkbitumenHost/ReadingherbariumHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入涡卷缠绕密度、沥青黝黑覆盖、标本保存年限对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包螺距未设前默认 2、B 包沥青未设前默认 0、C 包册数未设前默认 1；第二维默认值均不触发对应负向标记（tangled/sluggish/infested 读取均有 known 守卫），空数据不误报。
- 已处置：C 包册数为 Int，折算路径 `books.toFloat()/BOOK_BASE × BOOK_WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `HelixSpec/HelixState/BitumenSpec/BitumenState/HerbariumSpec/HerbariumState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfhelix,inkbitumen,readingherbarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W496 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0

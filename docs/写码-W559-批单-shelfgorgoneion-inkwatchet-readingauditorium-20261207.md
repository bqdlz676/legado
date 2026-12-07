# 写码-W559-批单-shelfgorgoneion-inkwatchet-readingauditorium-20261207

## §范围
一次性写码单 W-559：新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test），三包互不 import，
仅用 Kotlin 标准库 + `kotlin.math.min` + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；
每包 ≥11 条 @Test；禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfgorgoneion/`：ShelfgorgoneionModel.kt（72）/ ShelfgorgoneionHost.kt（253）/ ShelfgorgoneionStats.kt（35）
2. `inkwatchet/`：InkwatchetModel.kt（72）/ InkwatchetHost.kt（247）/ InkwatchetStats.kt（35）
3. `readingauditorium/`：ReadingauditoriumModel.kt（72）/ ReadingauditoriumHost.kt（248）/ ReadingauditoriumStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfgorgoneion/ShelfgorgoneionHostTest.kt`（185，17 条 @Test）
2. `inkwatchet/InkwatchetHostTest.kt`（185，17 条 @Test）
3. `readingauditorium/ReadingauditoriumHostTest.kt`（181，17 条 @Test）

合计 12 文件，物理行 1620；@Test 共 51 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfgorgoneion（兽面饰 gorgoneion）
- ① eyeSpanMm 钳到 [10, 200]，越界计 clamped：`ShelfgorgoneionHost.kt:130`（clamped 判定）、`:131`（coerceIn）。
- ② fangLengthMm 钳到 [0, 120]，越界计 clamped：`ShelfgorgoneionHost.kt:173`、`:174`。
- ③ ferocity = min(1, 目距/200×0.45 + 獠牙/120×0.55)，钳到 [0,1]：`ShelfgorgoneionHost.kt:198`（recomputeFerocity）、`:202`（min + coerceIn）；权重常量 `:39`（EYE_WEIGHT 0.45f）、`:42`（FANG_WEIGHT 0.55f）。
- ④ fangLengthMm < 12f 时 disordered=true，计 disordered：`ShelfgorgoneionHost.kt:178`（归属獠牙事件判定），闸门常量 `DISORDER_GATE` 在 `:48`，计数落账 `:187`（disorderedCount）；目距事件只读回读 `:138`，`publish()` 状态落盘 `:246`。
- ⑤ 同目距同獠牙幂等，计 idempotent：`ShelfgorgoneionHost.kt:123`、`:166`。
- ⑥ Ready/Degraded(有 clamped/disordered)/Empty(未设目距)/Failed：`ShelfgorgoneionHost.kt:226`（Empty）、`:227`（Degraded）、`:228`（Ready）。

### 包 B inkwatchet（淡靛蓝 watchet）
- ① dilution 钳到 [0, 1]，越界计 clamped：`InkwatchetHost.kt:124`、`:125`。
- ② greyWhite 钳到 [0, 1]，越界计 clamped：`InkwatchetHost.kt:167`、`:168`。
- ③ paleness = min(1, 稀释×0.6 + 灰白×0.4)，钳到 [0,1]：`InkwatchetHost.kt:192`（recomputePaleness）、`:196`（min + coerceIn）；权重常量 `:33`（DIL_WEIGHT 0.6f）、`:36`（GREY_WEIGHT 0.4f）。
- ④ greyWhite > 0.85f 时 murky=true，计 murky：`InkwatchetHost.kt:172`（归属灰白事件判定），闸门常量 `MURKY_GATE` 在 `:42`，计数落账 `:181`（murkyCount）；稀释事件只读回读 `:132`，`publish()` 状态落盘 `:240`。
- ⑤ 同稀释同灰白幂等，计 idempotent：`InkwatchetHost.kt:117`、`:160`。
- ⑥ Ready/Degraded(clamped/murky)/Empty(未设稀释)/Failed：`InkwatchetHost.kt:220`（Empty）、`:221`（Degraded）、`:222`（Ready）。

### 包 C readingauditorium（听读堂 auditorium）
- ① seatRows 钳到 [1, 40]，越界计 clamped：`ReadingauditoriumHost.kt:129`、`:130`。
- ② sources 钳到 [1, 8]，越界计 clamped：`ReadingauditoriumHost.kt:168`、`:169`。
- ③ clarity = min(1, (40-座序)/39×0.5 + 声源/8×0.5)，钳到 [0,1]：`ReadingauditoriumHost.kt:193`（recomputeClarity）、`:197`（min + coerceIn）；权重常量 `:42`（ROW_WEIGHT 0.5f）、`:45`（SOURCE_WEIGHT 0.5f）。
- ④ sources > 5 时 reverberant=true，计 reverberant：`ReadingauditoriumHost.kt:173`（归属声源事件判定），闸门常量 `REVERB_GATE` 在 `:51`，计数落账 `:182`（reverberantCount）；座序事件只读回读 `:137`，`publish()` 状态落盘 `:241`。
- ⑤ 同座序同声源幂等，计 idempotent：`ReadingauditoriumHost.kt:122`、`:161`。
- ⑥ Ready/Degraded(clamped/reverberant)/Empty(未设座序)/Failed：`ReadingauditoriumHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实三目录在仓内 main/test 两侧均零跟踪；本单创建后回扫，两侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'gorgoneion|watchet|auditorium'` → `inkwatchet` / `readingauditorium` / `shelfgorgoneion`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'gorgoneion|watchet|auditorium'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfgorgoneion|Gorgoneion|Inkwatchet|Watchet|Readingauditorium|Auditorium'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'GorgoneionSpec|GorgoneionState|WatchetSpec|WatchetState|AuditoriumSpec|AuditoriumState|Shelfgorgoneion|Inkwatchet|Readingauditorium' core --include=*.kt | grep -vE '/(shelfgorgoneion|inkwatchet|readingauditorium)/'`，无命中（rc=1）；app 侧同关键词 grep 亦无命中。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅 `kotlin.math.min` + `org.junit.Assert.assertEquals/assertFalse/assertTrue` + `org.junit.Test`；`grep -vE 'org\.junit\.|kotlin\.math\.min'` 无命中（rc=1）。

## §四闸末行原文（目录级口径，全仓口径留 CI）
- 闸 1 纯净度 `check-core-purity.py`（分别扫三生产目录，目录级）：三目录末行均为 `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- 闸 2 孤儿入口 `check-orphan-entries.py --roots <三生产目录> --globs '*.kt'`：末行 `ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- 闸 3 行预算 `check-line-budget.py`（12 件显式路径）：末行 `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。
- 闸 4 语法 S1/S2/S4：`kotlin-syntax-lint.py` 主脚本未跑（满槽并发下内部全仓 glob / 符号原点探测偏慢，显式传单文件亦易 RC=124 超时，不谎报 PASS）；按派单预案回退驱动 `/tmp/w559_s1s2s4.py`，复用主脚本内 strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk 四个纯函数逐文件复核，末行 `FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：disordered/murky/reverberant 分别归属獠牙 / 灰白调 / 声源维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 DISORDERED/MURKY/REVERBERANT 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（獠牙 / 灰白调 / 声源）在第一维（目距 / 稀释 / 座序）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 A、B 两个 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。C 包两维均为 Int，公开事件集无非有限形态。
- 反例边界 1：阈值等号不判——A 獠牙恰 12mm 不判失序，B 灰白恰 0.85 不判浑浊，C 声源恰 5 不判混响；严格小于 / 严格大于比较的临界值用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成失序 / 浑浊 / 混响；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负威吓 / 负灰度 / 负清晰；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包两维 Int，无非有限形态，只做区间钳制。
- 反例边界 4：满档输入未必跨负向闸门——A 目距 200mm、B 灰白 1.0、C 声源 8 均不触发失序 / 浑浊 / 混响；而下限附近输入（A 獠牙 6mm、B 灰白 0.95、C 声源 7）如实取负向标记，满档与下限用例断言负向标记如实取真 / 假，未再误断无标记。
- 反例边界 5：折算项均显式 `coerceIn(0,1)` 兜底，防越界输入直穿产生负归一值；C 包 Int 维度折算路径显式 `toFloat()/基准`，消除 Int/Float 混算歧义；全仓字面量权重与基准均取 Float 后缀，无 Double 混算。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/负向计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A、B 两包首维次维均为 Float，C 包两维均为 Int；折算路径基准常量与权重常量均取 Float 后缀，避免字面量 Double 混算。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 51 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时风险，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 51 条后基线抬升由调度侧同提交处理。
- C 包两维 Int 在合法域内无非有限形态，`Failed`/`INVALID`/`reason` 字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfgorgoneion`，Host/Stats/Event/Mark/Stage 前缀 `Shelfgorgoneion*`，Spec/State 取 `Gorgoneion*`；B 包 `inkwatchet` → `Inkwatchet*`，Spec/State 取 `Watchet*`；C 包 `readingauditorium` → `Readingauditorium*`，Spec/State 取 `Auditorium*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfgorgoneionHost/InkwatchetHost/ReadingauditoriumHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入兽面饰威吓、淡靛蓝色泽、听读堂清晰对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：C 包两维 Int 在合法域内无非有限形态，`Failed`/`INVALID`/`reason` 按契约原样保留；是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：满档输入（A 目距 200mm、B 灰白 1.0、C 声源 8）不触发负向闸门，下限附近输入如实取失序 / 浑浊 / 混响；对应满档与下限用例断言负向标记如实取真 / 假，未再误断无标记。
- 已修：负向计数归属维度落账——disordered 只在獠牙事件、murky 只在灰白事件、reverberant 只在声源事件累计，另一维度仅回读快照标记，杜绝双计。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定偏慢（内部全仓 glob / 符号原点探测），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：空态默认规格——A 目距未设前默认 0f、獠牙 0f；B 稀释未设前默认 0f、灰白 0f；C 座序未设前默认 0、声源 0；第二维默认值不触发对应负向标记（disordered/murky/reverberant 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelfgorgoneion,inkwatchet,readingauditorium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W559 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0

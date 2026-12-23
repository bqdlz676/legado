# 写码-W512-批单-shelfannulet-inktannin-readingrefectorium-20261205

## §范围
一次性写码单 W-512：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfannulet/`：ShelfannuletModel.kt（72）/ ShelfannuletHost.kt（248）/ ShelfannuletStats.kt（35）
2. `inktannin/`：InktanninModel.kt（72）/ InktanninHost.kt（248）/ InktanninStats.kt（35）
3. `readingrefectorium/`：ReadingrefectoriumModel.kt（72）/ ReadingrefectoriumHost.kt（249）/ ReadingrefectoriumStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfannulet/ShelfannuletHostTest.kt`（159，14 条 @Test）
2. `inktannin/InktanninHostTest.kt`（158，14 条 @Test）
3. `readingrefectorium/ReadingrefectoriumHostTest.kt`（157，14 条 @Test）

合计 12 文件，物理行 1540；@Test 共 42 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfannulet（书架小圆环饰）
- ① ringCount 钳到 [2, 40]，越界计 clamped：`ShelfannuletHost.kt:123`（clamped 判定）、`:124`（coerceIn）。
- ② spacingMm 钳到 [1, 24]，越界计 clamped：`ShelfannuletHost.kt:169`、`:170`。
- ③ evenness = min(1, 环数/40×0.5 + (1-间距/24)×0.5)，钳到 [0,1]：`ShelfannuletHost.kt:209`（recomputeEvenness）、`:213`（min + coerceIn）。
- ④ evenness < 0.25f 时 missing=true，计 missing：`ShelfannuletHost.kt:129`（环数维度事件回读置位）、`:174`（间距维度事件回读置位），闸门常量 `MISSING_GATE` 在私有伴生对象，计数落账于对应 `missing` 分支，`publish()` 状态落盘 `:244`。
- ⑤ 同环数同间距幂等，计 idempotent：`ShelfannuletHost.kt:116`、`:162`。
- ⑥ Ready/Degraded(有 clamped/missing)/Empty(未设环数)/Failed：`ShelfannuletHost.kt:220`（when 收口）、`:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 B inktannin（单宁墨）
- ① tanninG 钳到 [0, 90]，越界计 clamped：`InktanninHost.kt:124`、`:125`。
- ② ironMordantRatio 钳到 [0, 1]，越界计 clamped：`InktanninHost.kt:170`、`:171`。
- ③ depth = min(1, 单宁/90×0.6 + 铁媒比×0.4)，钳到 [0,1]：`InktanninHost.kt:210`（recomputeDepth）、`:213`（min + coerceIn）。
- ④ ironMordantRatio < 0.2f 时 greenish=true，计 greenish：`InktanninHost.kt:130`（单宁维度事件回读置位）、`:175`（铁媒维度事件回读置位），闸门常量 `GREENISH_GATE` 在私有伴生对象，计数落账于对应 `greenish` 分支，`publish()` 状态落盘 `:244`。
- ⑤ 同单宁同铁媒幂等，计 idempotent：`InktanninHost.kt:117`、`:163`。
- ⑥ Ready/Degraded(clamped/greenish)/Empty(未设单宁)/Failed：`InktanninHost.kt:220`（when 收口）、`:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 C readingrefectorium（阅读修习食堂）
- ① longTableCount 钳到 [1, 20]，越界计 clamped：`ReadingrefectoriumHost.kt:126`、`:127`。
- ② pickupHatchCount 钳到 [1, 10]，越界计 clamped：`ReadingrefectoriumHost.kt:168`、`:169`。
- ③ supply = min(1, 长桌/20×0.5 + 取书口/10×0.5)，钳到 [0,1]：`ReadingrefectoriumHost.kt:210`（recomputeSupply）、`:214`（min + coerceIn）。
- ④ 长桌数 / 取书口数 > 4 时 jammed=true，计 jammed：`ReadingrefectoriumHost.kt:132`（长桌维度事件，带 hatchesKnown 除零守卫）、`:174`（取书口维度事件），闸门常量 `JAMMED_GATE` 在私有伴生对象，计数落账于对应 `jammed` 分支，`publish()` 状态落盘 `:245`。
- ⑤ 同长桌同取书口幂等，计 idempotent：`ReadingrefectoriumHost.kt:119`、`:161`。
- ⑥ Ready/Degraded(clamped/jammed)/Empty(未设长桌)/Failed：`ReadingrefectoriumHost.kt:221`（when 收口）、`:222`（Empty）、`:223`（Degraded）、`:224`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfannulet|inktannin|readingrefectorium'` → `inktannin` / `readingrefectorium` / `shelfannulet`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfannulet|inktannin|readingrefectorium'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfannulet|Inktannin|Readingrefectorium|Annulet|Tannin|Refectorium'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfannulet|AnnuletSpec|AnnuletState|Inktannin|TanninSpec|TanninState|Readingrefectorium|RefectoriumSpec|RefectoriumState' core --include=*.kt | grep -vE '/(shelfannulet|inktannin|readingrefectorium)/'`，无命中（rc=1）；`AnnuletSpec/AnnuletState/TanninSpec/TanninState/RefectoriumSpec/RefectoriumState` 跨包无同名件。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅标准库 `kotlin.math.min` + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test`；`grep -vE 'shelfannulet|inktannin|readingrefectorium|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3697 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：missing/greenish/jammed 分别在归属维度事件回读置位，另一维度事件只回读快照布尔、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 MISSING/GREENISH/JAMMED 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（间距 / 铁媒比 / 取书口）在第一维（环数 / 单宁 / 长桌）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包匀净恰 0.25 不判缺环，B 包铁媒比恰 0.2 不判泛绿，C 包桌口比恰 4 不判拥塞；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成缺环 / 泛绿 / 拥塞；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负匀净 / 负沉褐 / 负补给；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A、C 两包首维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入必达归一上限——A 环数 40、间距 1；B 单宁 90、铁媒比 1；C 长桌 20、取书口 10，折算后均钳到 1 以内，满档与下限用例断言归一值如实取值，未再误断无标记。
- 反例边界 5：C 包桌口比为整数除法风险点——代码显式 `tables.toFloat() / hatches.toFloat()` 转 Float 再比较，避免 Int 整除截断（如 13/3 被截成 4 而漏判）；取书口未设时用 `hatchesKnown` 守卫除零，长桌单独上报不产生误拥塞。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/C 包首维为 Int、折算路径显式 `toFloat()`，B 包两维均为 Float；常量统一 `f` 后缀，消除 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 42 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 42 条后基线抬升由调度侧同提交处理。
- A、C 包 Failed 分支在首维合法输入下不可达（Int 环数 / 长桌数无非有限形态），相关 `INVALID`/`reason` 字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfannulet`，类名前缀 `Shelfannulet*`，Spec/State 取 `Annulet*`；B 包 `inktannin` → `Inktannin*`，Spec/State 取 `Tannin*`；C 包 `readingrefectorium` → `Readingrefectorium*`，Spec/State 取 `Refectorium*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfannuletHost/InktanninHost/ReadingrefectoriumHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入环饰匀净、单宁沉褐、食堂补给对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：A、C 包判据④负向分支在合法域内可达，但四态中的 Failed 分支在首维合法输入下不可达（Int 环数 / 长桌数无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：满档输入（A 环数 40/间距 1、B 单宁 90/铁媒比 1、C 长桌 20/取书口 10）归一值均达上限区间；对应满档与下限用例断言归一值如实取值，未再误断无标记。
- 已修：负向计数归属维度落账——missing 只在归属事件、greenish 只在归属事件、jammed 只在归属事件累计，另一维度仅回读快照标记，杜绝双计。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：A 包环数未设前默认环数 0、间距 0f；B 包单宁未设前默认单宁 0f、铁媒比 0f；C 包长桌未设前默认长桌 0、取书口 0；第二维默认值不触发对应负向标记（missing/greenish/jammed 读取均有 known 守卫或除零守卫），空数据不误报。

---
域: core/host/{shelfannulet,inktannin,readingrefectorium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W512 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0

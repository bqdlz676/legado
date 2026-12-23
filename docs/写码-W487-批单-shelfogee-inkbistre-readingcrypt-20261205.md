# 写码-W487-批单-shelfogee-inkbistre-readingcrypt-20261205

## §范围
一次性写码单 W-487：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfogee/`：ShelfogeeModel.kt（72 行）/ ShelfogeeHost.kt（260 行）/ ShelfogeeStats.kt（35 行）
2. `inkbistre/`：InkbistreModel.kt（72 行）/ InkbistreHost.kt（257 行）/ InkbistreStats.kt（35 行）
3. `readingcrypt/`：ReadingcryptModel.kt（72 行）/ ReadingcryptHost.kt（256 行）/ ReadingcryptStats.kt（35 行）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfogee/ShelfogeeHostTest.kt`（188 行，17 条 @Test）
2. `inkbistre/InkbistreHostTest.kt`（188 行，17 条 @Test）
3. `readingcrypt/ReadingcryptHostTest.kt`（188 行，17 条 @Test）

合计 12 文件，物理行 1658；@Test 共 51 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfogee（书架葱形拱）
- ① archRiseMm 钳到 [40, 240]，越界计 clamped：`ShelfogeeHost.kt:143`（clamped 判定）、`:144`（coerceIn）。
- ② riseSpanRatio 钳到 [0.1, 1.0]，越界计 clamped：`ShelfogeeHost.kt:180`、`:181`。
- ③ elegance = min(1, (1 − |矢跨比−0.5|/1.0)×0.6 + 拱高/240×0.4)，钳到 [0,1]：`ShelfogeeHost.kt:205`（recomputeElegance）、`:209`（min + coerceIn）。
- ④ riseSpanRatio < 0.2 时 unstable=true，计 unstable：`ShelfogeeHost.kt:149`（拱高维度只读回读）、`:185`（矢跨比维度计数路径），闸门 `:61` UNSTABLE_GATE，`publish()` 状态落盘 `:256`。
- ⑤ 同拱高同比幂等，计 idempotent：`ShelfogeeHost.kt:136`、`:173`。
- ⑥ Ready/Degraded(有 clamped/unstable)/Empty(未设拱高)/Failed：`ShelfogeeHost.kt:233`（Empty）、`:234`（Degraded），refreshStage `:230-235`。

### 包 B inkbistre（焦茶墨）
- ① teaLiquorRatio 钳到 [0, 1]，越界计 clamped：`InkbistreHost.kt:140`、`:141`。
- ② roastTempC 钳到 [60, 200]，越界计 clamped：`InkbistreHost.kt:177`、`:178`。
- ③ mellowness = min(1, 茶汤×0.5 + (1 − |烘焙温−120|/200)×0.5)，钳到 [0,1]：`InkbistreHost.kt:202`（recomputeMellowness）、`:206`（min + coerceIn）。
- ④ roastTempC > 180 时 bitter=true，计 bitter：`InkbistreHost.kt:146`（茶汤维度只读回读）、`:182`（烘焙温维度计数路径），闸门 `:58` BITTER_GATE，`publish()` 状态落盘 `:253`。
- ⑤ 同浓度同温幂等，计 idempotent：`InkbistreHost.kt:133`、`:170`。
- ⑥ Ready/Degraded(clamped/bitter)/Empty(未设茶汤)/Failed：`InkbistreHost.kt:230`（Empty）、`:231`（Degraded），refreshStage `:227-232`。

### 包 C readingcrypt（阅读地窖书库）
- ① cellarDepthM 钳到 [1, 12]，越界计 clamped：`ReadingcryptHost.kt:139`、`:140`。
- ② bookDensity 钳到 [0, 1]，越界计 clamped：`ReadingcryptHost.kt:176`、`:177`。
- ③ coolness = min(1, 窖深/12×0.5 + 密度×0.5)，钳到 [0,1]：`ReadingcryptHost.kt:201`（recomputeCoolness）、`:205`（min + coerceIn）。
- ④ cellarDepthM > 8 且 bookDensity > 0.8 时 damp=true，计 damp：`ReadingcryptHost.kt:145`（窖深维度只读回读）、`:181`（密度维度计数路径），闸门 `:54` DAMP_DEPTH_GATE、`:57` DAMP_DENSITY_GATE，`publish()` 状态落盘 `:252`。
- ⑤ 同深同密度幂等，计 idempotent：`ReadingcryptHost.kt:132`、`:169`。
- ⑥ Ready/Degraded(clamped/damp)/Empty(未设窖深)/Failed：`ReadingcryptHost.kt:229`（Empty）、`:230`（Degraded），refreshStage `:226-231`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 下均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfogee|inkbistre|readingcrypt'` → `inkbistre` / `readingcrypt` / `shelfogee`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfogee|inkbistre|readingcrypt'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfogee|Inkbistre|Readingcrypt|OgeeSpec|OgeeState|BistreSpec|BistreState|CryptSpec|CryptState'`，12 个生产/测试基名各计数 = 1（Shelfogee/Inkbistre/Readingcrypt 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfogee|OgeeSpec|OgeeState|Inkbistre|BistreSpec|BistreState|Readingcrypt|CryptSpec|CryptState' core --include=*.kt | grep -vE '/(shelfogee|inkbistre|readingcrypt)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfogee|inkbistre|readingcrypt|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单文件直喂即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3397 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：unstable/bitter/damp 分别归属矢跨比 / 烘焙温 / 密度维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（矢跨比 / 烘焙温 / 密度）在第一维（拱高 / 茶汤 / 窖深）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包矢跨比恰 0.2 不判失稳，B 包烘焙温恰 180℃ 不判焦苦，C 包窖深恰 8m 且密度恰 0.8 不判回潮，三条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（矢跨比 0.19 / 烘焙温 181℃ / 窖深 9m 且密度 0.81）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成失稳 / 焦苦 / 回潮；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负优雅度 / 负褐润度 / 负阴凉度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。三包入参均为 Float，无 Int/Float 混算路径。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A 包折算用到 abs + min，B 包用到 abs + min，C 包只用到 min；折算基准与权重集中在 Host 私有伴生常量，禁散落魔法数。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 51 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 51 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfogee`，类名前缀 `Shelfogee*`，Spec/State 取 `Ogee*`；B 包 `inkbistre` → `Inkbistre*`，Spec/State 取 `Bistre*`；C 包 `readingcrypt` → `Readingcrypt*`，Spec/State 取 `Crypt*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfogee` ≠ 既有 `readingalcove` 等近名目录，无撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfogeeHost/InkbistreHost/ReadingcryptHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架葱形拱优雅失稳、焦茶墨褐润焦苦、地窖书库阴凉回潮对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：第二维未设前默认值（矢跨比 0.1 / 烘焙温 60℃ / 密度 0）均不触发对应负向标记（unstable/bitter/damp 读取均有 known 守卫），空数据不误报。
- 已处置：三包入参均为 Float，统计计数为 Int 自增，折算路径无 Int×Long、Int/Float 混算；A/B 包 `abs`、三包 `min` 均显式导入标准库，未引用不存在的顶层函数。
- 待裁：本单 grep 已确认 `OgeeSpec/OgeeState/BistreSpec/BistreState/CryptSpec/CryptState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已修：派单事件名 `SetRise/SetRatio/SetLiquor/SetTemp/SetDepth/SetDensity` 与 Host 分发分支逐字对齐，测试内 `XxxEvent.Reset` 均为不带括号的 data object 引用，无 `Reset()` 构造误用。

---
域: core/host/{shelfogee,inkbistre,readingcrypt}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W487 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0

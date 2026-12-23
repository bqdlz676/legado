# 写码-W497-批单-shelfvolute-inkminium-readingcellarium-20261205

## §范围
一次性写码单 W-497：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfvolute/`：ShelfvoluteModel.kt / ShelfvoluteHost.kt / ShelfvoluteStats.kt
2. `inkminium/`：InkminiumModel.kt / InkminiumHost.kt / InkminiumStats.kt
3. `readingcellarium/`：ReadingcellariumModel.kt / ReadingcellariumHost.kt / ReadingcellariumStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfvolute/ShelfvoluteHostTest.kt`（17 条 @Test）
2. `inkminium/InkminiumHostTest.kt`（17 条 @Test）
3. `readingcellarium/ReadingcellariumHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1624；@Test 共 50 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfvolute（书架涡卷）
- ① eyeGapMm 钳到 [4, 40]，越界计 clamped：`ShelfvoluteHost.kt:130`（clamped 判定）、`:131`（coerceIn）。
- ② scrollHeightMm 钳到 [20, 160]，越界计 clamped：`ShelfvoluteHost.kt:172`、`:173`。
- ③ tension = min(1, 眼距/40×0.4 + 高度/160×0.6)，钳到 [0,1]：`ShelfvoluteHost.kt:197`（recomputeTension）、`:201`（min + coerceIn）。
- ④ tension < 0.2 时 collapsed=true，计 collapsed：`ShelfvoluteHost.kt:137`（眼距维度只读回写）、`:177`（高度维度置位），闸门常量 `COLLAPSE_GATE` 在 companion，计数落账 `:186`，`publish()` 状态落盘 `:248`。
- ⑤ 同眼距同高度幂等，计 idempotent：`ShelfvoluteHost.kt:123`、`:165`。
- ⑥ Ready/Degraded(有 clamped/collapsed)/Empty(未设卷口)/Failed：`ShelfvoluteHost.kt:225`（Empty）、`:226`（Degraded）、`:227`（Ready）。

### 包 B inkminium（铅丹墨）
- ① leadOxideG 钳到 [0, 70]，越界计 clamped：`InkminiumHost.kt:133`、`:134`。
- ② vinegarMixTimes 钳到 [0, 8]，越界计 clamped：`InkminiumHost.kt:171`、`:172`。
- ③ redness = min(1, 铅丹/70×0.6 + 调次/8.0×0.4)，钳到 [0,1]：`InkminiumHost.kt:196`（recomputeRedness）、`:200`（min + coerceIn）。
- ④ leadOxideG > 55 且 vinegarMixTimes < 2 时 darkening=true，计 darkening：`InkminiumHost.kt:140`（铅丹维度只读回写）、`:176`（调次维度置位），闸门常量 `DARK_LEAD_GATE`/`DARK_MIX_GATE` 在 companion，计数落账 `:185`，`publish()` 状态落盘 `:247`。
- ⑤ 同铅丹同调次幂等，计 idempotent：`InkminiumHost.kt:126`、`:164`。
- ⑥ Ready/Degraded(clamped/darkening)/Empty(未设铅丹)/Failed：`InkminiumHost.kt:224`（Empty）、`:225`（Degraded）、`:226`（Ready）。

### 包 C readingcellarium（阅读酒窖藏书）
- ① rackCount 钳到 [2, 60]，越界计 clamped：`ReadingcellariumHost.kt:130`、`:131`。
- ② cellarTempC 钳到 [2, 24]，越界计 clamped：`ReadingcellariumHost.kt:172`、`:173`。
- ③ calm = min(1, 架数/60×0.4 + (1 − |窖温−12|/24)×0.6)，钳到 [0,1]：`ReadingcellariumHost.kt:197`（recomputeCalm）、`:201`（min + coerceIn）。
- ④ cellarTempC > 20 时 musty=true，计 musty：`ReadingcellariumHost.kt:137`（架数维度只读回写）、`:177`（窖温维度置位），闸门常量 `MUSTY_GATE` 在 companion，计数落账 `:186`，`publish()` 状态落盘 `:248`。
- ⑤ 同架数同窖温幂等，计 idempotent：`ReadingcellariumHost.kt:123`、`:165`。
- ⑥ Ready/Degraded(clamped/musty)/Empty(未设架数)/Failed：`ReadingcellariumHost.kt:225`（Empty）、`:226`（Degraded）、`:227`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfvolute|inkminium|readingcellarium'` → `inkminium` / `readingcellarium` / `shelfvolute`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfvolute|inkminium|readingcellarium'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfvolute|Inkminium|Readingcellarium'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfvolute|VoluteSpec|VoluteState|Inkminium|MiniumSpec|MiniumState|Readingcellarium|CellariumSpec|CellariumState' core --include=*.kt | grep -vE '/(shelfvolute|inkminium|readingcellarium)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'kotlin\.math\.|org\.junit\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3517 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：collapsed/darkening/musty 分别归属高度 / 调次 / 窖温维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 COLLAPSED/DARKENED/MUSTY 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（高度 / 调次 / 窖温）在第一维（眼距 / 铅丹 / 架数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包张力恰 0.20 不判塌陷，B 包铅丹恰 55、调次恰 2 不判发暗，C 包窖温恰 20 不判霉湿；严格比较用例与越线一侧用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成塌陷 / 发暗 / 霉湿；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负张力 / 负显色 / 负安定感；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。B 包调次、C 包架数为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B/C 包整数维度折算路径显式 `mixTimes.toFloat()/MIX_BASE × WEIGHT`、`racks.toFloat()/RACK_BASE × WEIGHT`，避免 Int/Float 混算歧义；A 包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 50 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 50 条后基线抬升由调度侧同提交处理。
- B/C 包 Failed / INVALID / reason 收口在合法输入下仅 Float 维度可达（Int 维度无非有限形态），相关字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfvolute`，类名前缀 `Shelfvolute*`，Spec/State 取 `Volute*`；B 包 `inkminium` → `Inkminium*`，Spec/State 取 `Minium*`；C 包 `readingcellarium` → `Readingcellarium*`，Spec/State 取 `Cellarium*`，与仓内 reading* 目录 → Reading* 约定一致；已核三目录与短名均不撞既有件。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已修：C 包初版「远离理想温」用例窖温取 24℃，同时落入 musty 闸门（>20），与该用例 `assertFalse(musty)` 冲突；已改为窖温 4℃，并重算安定感期望值 0.4133（容差 1e-3），复测回退复核与行数闸均通过。
- 已入队：三个 Host（ShelfvoluteHost/InkminiumHost/ReadingcellariumHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入卷势张力、铅丹显色、酒窖安定感对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：B 包调次 Int、C 包架数 Int 无非有限形态，Failed/INVALID/reason 分支在合法输入下不可达；字段按契约原样保留，是否需要补一条非法整数收口路径，待规格复核，复核前不擅改。
- 已处置：三包第二维未设前负向标记均有 known 守卫（A 包 heightKnown、B 包 mixKnown、C 包 tempKnown），空数据不误报；Reset 不清累计统计，事件总数只增不减。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 待裁：SetEye/SetHeight/SetLead/SetMix/SetRacks/SetTemp 等短事件名与仓内其他包嵌套事件同名；本包内自引用经封闭接口前缀消歧无冲突，后续批次若跨包复用这些短名，须写显式 FQN，避免同名类歧义。

---
域: core/host/{shelfvolute,inkminium,readingcellarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W497 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0

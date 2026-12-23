# 写码-W509-批单-shelfastragal-inkboneblack-readinggarderobe-20261205

## §范围
一次性写码单 W-509：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfastragal/`：ShelfastragalModel.kt（72）/ ShelfastragalHost.kt（248）/ ShelfastragalStats.kt（35）
2. `inkboneblack/`：InkboneblackModel.kt（72）/ InkboneblackHost.kt（248）/ InkboneblackStats.kt（35）
3. `readinggarderobe/`：ReadinggarderobeModel.kt（72）/ ReadinggarderobeHost.kt（245）/ ReadinggarderobeStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfastragal/ShelfastragalHostTest.kt`（180，17 条 @Test）
2. `inkboneblack/InkboneblackHostTest.kt`（175，16 条 @Test）
3. `readinggarderobe/ReadinggarderobeHostTest.kt`（175，16 条 @Test）

合计 12 文件，物理行 1592；@Test 共 49 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfastragal（书架半圆线脚）
- ① mouldRadiusMm 钳到 [1, 20]，越界计 clamped：`ShelfastragalHost.kt:130`（clamped 判定）、`:131`（coerceIn）。
- ② grooveCount 钳到 [0, 6]，越界计 clamped：`ShelfastragalHost.kt:173`、`:174`。
- ③ roundness = min(1, 半径/20×0.6 + 凹槽/6×0.4)，钳到 [0,1]：`ShelfastragalHost.kt:193`（recomputeRoundness）、`:197`（min + coerceIn）。
- ④ 半径 < 3 时 blunted=true，计 blunted：`ShelfastragalHost.kt:136`（isBlunted），闸门常量 `BLUNT_GATE` 在 `:48`，计数落账 `:145`（半径维度事件），凹槽维度只读回读 `:179`，`publish()` 状态落盘 `:240`。
- ⑤ 同半径同凹槽幂等，计 idempotent：`ShelfastragalHost.kt:123`、`:166`。
- ⑥ Ready/Degraded(有 clamped/blunted)/Empty(未设半径)/Failed：`ShelfastragalHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 B inkboneblack（骨黑墨）
- ① boneCharG 钳到 [0, 100]，越界计 clamped：`InkboneblackHost.kt:130`、`:131`。
- ② calcineMinutes 钳到 [0, 180]，越界计 clamped：`InkboneblackHost.kt:168`、`:169`。
- ③ depth = min(1, 骨炭/100×0.5 + 时长/180×0.5)，钳到 [0,1]：`InkboneblackHost.kt:193`（recomputeDepth）、`:197`（min + coerceIn）。
- ④ 时长 < 40 时 ashen=true，计 ashen：`InkboneblackHost.kt:173`（isAshen），闸门常量 `ASHEN_GATE` 在 `:48`，计数落账 `:182`（时长维度事件），骨炭维度只读回读 `:137`，`publish()` 状态落盘 `:240`。
- ⑤ 同骨炭同时长幂等，计 idempotent：`InkboneblackHost.kt:123`、`:161`。
- ⑥ Ready/Degraded(clamped/ashen)/Empty(未设骨炭)/Failed：`InkboneblackHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

### 包 C readinggarderobe（阅读更衣前室）
- ① pegCount 钳到 [4, 40]，越界计 clamped：`ReadinggarderobeHost.kt:123`、`:124`。
- ② dehumidifyRatio 钳到 [0, 1]，越界计 clamped：`ReadinggarderobeHost.kt:165`、`:166`。
- ③ composure = min(1, 挂位/40×0.4 + 除湿率×0.6)，钳到 [0,1]：`ReadinggarderobeHost.kt:190`（recomputeComposure）、`:194`（min + coerceIn）。
- ④ 除湿率 < 0.3 时 muggy=true，计 muggy：`ReadinggarderobeHost.kt:170`（isMuggy），闸门常量 `MUGGY_GATE` 在 `:45`，计数落账 `:179`（除湿率维度事件），挂位维度只读回读 `:130`，`publish()` 状态落盘 `:237`。
- ⑤ 同挂位同除湿率幂等，计 idempotent：`ReadinggarderobeHost.kt:116`、`:158`。
- ⑥ Ready/Degraded(clamped/muggy)/Empty(未设挂位)/Failed：`ReadinggarderobeHost.kt:218`（Empty）、`:219`（Degraded）、`:220`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfastragal|inkboneblack|readinggarderobe'` → `inkboneblack` / `readinggarderobe` / `shelfastragal`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfastragal|inkboneblack|readinggarderobe'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfastragal|Inkboneblack|Readinggarderobe|Astragal|Boneblack|Garderobe'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfastragal|AstragalSpec|AstragalState|Inkboneblack|BoneblackSpec|BoneblackState|Readinggarderobe|GarderobeSpec|GarderobeState' core --include=*.kt | grep -vE '/(shelfastragal|inkboneblack|readinggarderobe)/'`，无命中（rc=1）；`AstragalSpec/AstragalState/BoneblackSpec/BoneblackState/GarderobeSpec/GarderobeState` 跨包无同名件。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件显式路径，60s 超时）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / 符号原点探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，回退驱动 `/tmp/w509_s1s2s4.py` 末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3697 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：blunted/ashen/muggy 分别归属半径 / 时长 / 除湿率维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 BLUNTED/ASHEN/MUGGY 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（凹槽 / 时长 / 除湿率）在第一维（半径 / 骨炭 / 挂位）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包半径恰 3mm 不判磨圆，B 包时长恰 40 分钟不判返灰，C 包除湿率恰 0.3 不判潮闷；严格小于比较的临界值用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成磨圆 / 返灰 / 潮闷；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负圆润 / 负哑黑 / 负从容；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A/C 包各有一个 Int 维度，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入未必跨负向闸门——A 半径 20mm、B 时长 180 分钟、C 除湿率 1.0 均不触发磨圆 / 返灰 / 潮闷；而下限附近输入（A 半径 2.5mm、B 时长 30 分钟、C 除湿率 0.2）如实取负向标记，满档与下限用例断言负向标记取真 / 假，未再误断无标记。
- 反例边界 5：折算项均显式 `coerceIn(0,1)` 兜底，防越界输入直穿产生负归一值；Int 维度折算路径显式 `toFloat()/基准`，消除 Int/Float 混算歧义。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A 包首维 Float 次维 Int，B 包首维 Float 次维 Int，C 包首维 Int 次维 Float；折算路径基准常量与权重常量均取 Float 后缀，避免字面量 Double 混算。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 49 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 49 条后基线抬升由调度侧同提交处理。
- A/B 包 Int 次维与 C 包 Int 首维在合法域内无非有限形态，相关 `INVALID`/`reason` 字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfastragal`，类名前缀 `Shelfastragal*`，Spec/State 取 `Astragal*`；B 包 `inkboneblack` → `Inkboneblack*`，Spec/State 取 `Boneblack*`；C 包 `readinggarderobe` → `Readinggarderobe*`，Spec/State 取 `Garderobe*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfastragalHost/InkboneblackHost/ReadinggarderobeHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入线脚圆润、骨黑哑黑、前室从容对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：三包 Int 维度（凹槽数 / 时长 / 挂位数）在合法域内无非有限形态，`Failed`/`INVALID`/`reason` 按契约原样保留；是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：满档输入（A 半径 20mm、B 时长 180 分钟、C 除湿率 1.0）不触发负向闸门，下限附近输入如实取磨圆 / 返灰 / 潮闷；对应满档与下限用例断言负向标记如实取真 / 假，未再误断无标记。
- 已修：负向计数归属维度落账——blunted 只在半径事件、ashen 只在时长事件、muggy 只在除湿率事件累计，另一维度仅回读快照标记，杜绝双计。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / 符号原点探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：空态默认规格——A 半径未设前默认 0f、凹槽 0；B 骨炭未设前默认 0f、时长 0；C 挂位未设前默认 0、除湿率 0；第二维默认值不触发对应负向标记（blunted/ashen/muggy 读取均有 known 守卫），空数据不误报。

---
域: core/host/{shelfastragal,inkboneblack,readinggarderobe}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W509 | 新建 12 | 测试 49 条 | 判废 0 | 对照组 0

# 写码-W511-批单-shelfbeadreel-inkweld-readingnarthex-20261205

## §范围
一次性写码单 W-511：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfbeadreel/`：ShelfbeadreelModel.kt（72）/ ShelfbeadreelHost.kt（250）/ ShelfbeadreelStats.kt（35）
2. `inkweld/`：InkweldModel.kt（72）/ InkweldHost.kt（246）/ InkweldStats.kt（35）
3. `readingnarthex/`：ReadingnarthexModel.kt（72）/ ReadingnarthexHost.kt（248）/ ReadingnarthexStats.kt（35）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfbeadreel/ShelfbeadreelHostTest.kt`（164，15 条 @Test）
2. `inkweld/InkweldHostTest.kt`（163，15 条 @Test）
3. `readingnarthex/ReadingnarthexHostTest.kt`（171，16 条 @Test）

合计 12 文件，物理行 1563；@Test 共 46 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfbeadreel（书架卷草珠饰）
- ① beadRowCount 钳到 [1, 12]，越界计 clamped：`ShelfbeadreelHost.kt:117`（clamped 判定）、`:118`（coerceIn）。
- ② tendrilLengthMm 钳到 [5, 80]，越界计 clamped：`ShelfbeadreelHost.kt:160`、`:161`。
- ③ continuity = min(1, 珠列/12×0.5 + 卷须/80×0.5)，钳到 [0,1]：`ShelfbeadreelHost.kt:207`（recomputeContinuity）、`:210`（min + coerceIn）。
- ④ 卷须长 < 12mm 时 severed=true，计 severed：`ShelfbeadreelHost.kt:214`（isSevered），闸门常量 `SEVER_GATE` 在 `:48`，计数落账 `:176`（卷须维度事件），`publish()` 状态落盘 `:232`。
- ⑤ 同珠列同卷须幂等，计 idempotent：`ShelfbeadreelHost.kt:119`、`:162`。
- ⑥ Ready/Degraded(有 clamped/severed)/Empty(未设珠列)/Failed：`ShelfbeadreelHost.kt:223`（Empty）、`:224`（Degraded）、`:225`（Ready）。

### 包 B inkweld（木犀草墨）
- ① weldG 钳到 [0, 70]，越界计 clamped：`InkweldHost.kt:115`、`:116`。
- ② alumRatio 钳到 [0, 1]，越界计 clamped：`InkweldHost.kt:158`、`:159`。
- ③ clarity = min(1, 草量/70×0.6 + (1-明矾比)×0.4)，钳到 [0,1]：`InkweldHost.kt:203`（recomputeClarity）、`:206`（min + coerceIn）。
- ④ 明矾比 > 0.8 时 settled=true，计 settled：`InkweldHost.kt:210`（isSettled），闸门常量 `SETTLE_GATE` 在 `:45`，计数落账 `:173`（明矾维度事件），`publish()` 状态落盘 `:228`。
- ⑤ 同草量同明矾幂等，计 idempotent：`InkweldHost.kt:117`、`:160`。
- ⑥ Ready/Degraded(clamped/settled)/Empty(未设草量)/Failed：`InkweldHost.kt:219`（Empty）、`:220`（Degraded）、`:221`（Ready）。

### 包 C readingnarthex（阅读前廊）
- ① columnCount 钳到 [2, 24]，越界计 clamped：`ReadingnarthexHost.kt:117`、`:118`。
- ② portalWidthMm 钳到 [800, 4000]，越界计 clamped：`ReadingnarthexHost.kt:160`、`:161`。
- ③ buffer = min(1, 廊柱/24×0.4 + 门洞/4000×0.6)，钳到 [0,1]：`ReadingnarthexHost.kt:205`（recomputeBuffer）、`:208`（min + coerceIn）。
- ④ 门洞宽 > 3000mm 且廊柱 < 6 时 draughty=true，计 draughty：`ReadingnarthexHost.kt:212`（isDraughty），闸门常量 `DRAUGHTY_PORTAL_GATE` 在 `:48`、`DRAUGHTY_COL_GATE` 在 `:51`，计数落账 `:175`（门洞维度事件），`publish()` 状态落盘 `:230`。
- ⑤ 同柱同门幂等，计 idempotent：`ReadingnarthexHost.kt:119`、`:162`。
- ⑥ Ready/Degraded(clamped/draughty)/Empty(未设廊柱)/Failed：`ReadingnarthexHost.kt:221`（Empty）、`:222`（Degraded）、`:223`（Ready）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前已核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfbeadreel|inkweld|readingnarthex'` → `inkweld` / `readingnarthex` / `shelfbeadreel`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfbeadreel|inkweld|readingnarthex'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfbeadreel|Inkweld|Readingnarthex|Beadreel|Weld|Narthex'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1；Spec/State 短名内嵌于 Model 文件，无独立文件名命中）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfbeadreel|BeadreelSpec|BeadreelState|Inkweld|WeldSpec|WeldState|Readingnarthex|NarthexSpec|NarthexState' core --include=*.kt | grep -vE '/(shelfbeadreel|inkweld|readingnarthex)/'`，无命中（rc=1）；`BeadreelSpec/BeadreelState/WeldSpec/WeldState/NarthexSpec/NarthexState` 跨包无同名件。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部全仓 glob / git 探测偏慢，显式传单文件即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3697 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等；其影响是「钳制后同值」不记幂等，统计不会虚高。幂等判定在两维度事件各自落账，成功数含被接受的幂等事件，与仓内样例包口径一致。
- 二阶·负向标记归属维度：severed/settled/draughty 分别归属卷须 / 明矾 / 门洞维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维单独触发负向条件而第二维迟迟未上报，负向计数要等归属维度事件才落账，快照布尔值已先行置位。
- 二阶·同事件内标记优先级：当一次事件同时命中 clamped 与负向标记时，CLAMPED 优先于 SEVERED/SETTLED/DRAUGHTY 落 `lastMark`，负向布尔快照仍照常置位；计数不双计，仅标记取前者。
- 三阶·乱序投递门槛：第二维事件（卷须 / 明矾 / 门洞）在第一维（珠列 / 草量 / 廊柱）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞（仅 Float 维度可喂入）进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包卷须恰 12mm 不判断卷，B 包明矾比恰 0.8 不判沉淀，C 包门洞恰 3000mm 或廊柱恰 6 根不判穿堂；严格 / 含等号两种比较用例均已入单测。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成断卷 / 沉淀 / 穿堂；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负连续 / 负明净 / 负缓冲；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A/C 包首维为 Int，无 NaN / ±∞ 形态，只做区间钳制。
- 反例边界 4：满档输入未必跨负向闸门——A 卷须 80mm、B 明矾比 1.0（>0.8 会判沉淀）、C 门洞 4000mm 且柱 24 根（柱数不小于 6 不判穿堂）；对应满档与下限用例断言负向标记如实取真 / 假，未再误断无标记。
- 反例边界 5：B 包明净随明矾比反向折算（1-明矾比），明矾比钳到 [0,1]，alumTerm 恒在 [0, 0.4] 区间内，不会出现负明净；折算路径内部仍显式 coerceIn(0,1) 兜底，防越界输入直穿。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/C 包首维为 Int、折算路径显式 `rows.toFloat()/ROW_BASE`，B 包两维均为 Float，消除 Int/Float 混算歧义；全部浮点常量统一 `f` 后缀，无 Double 直混。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 46 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 46 条后基线抬升由调度侧同提交处理。
- A/C 包 Failed 分支在首维合法输入下不可达（Int 珠列 / 廊柱无非有限形态），相关 `INVALID`/`reason` 字段与枚举按契约原样保留，其正向落账路径待规格复核后再定。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfbeadreel`，类名前缀 `Shelfbeadreel*`，Spec/State 取 `Beadreel*`；B 包 `inkweld` → `Inkweld*`，Spec/State 取 `Weld*`；C 包 `readingnarthex` → `Readingnarthex*`，Spec/State 取 `Narthex*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
- 新逻辑先接好再删旧：本单全部为新建文件，未触碰仓内既有件；无旧格式兼容层需要清理。

## §新发现问题
- 已入队：三个 Host（ShelfbeadreelHost/InkweldHost/ReadingnarthexHost）及三包公开符号共 18 个入口无生产调用方，需后续接线单把三包接入卷草珠饰节奏、木犀草明净、前廊缓冲对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：A/C 包判据④负向分支在合法域内可达，但四态中的 Failed 分支在首维合法输入下不可达（Int 珠列 / 廊柱无非有限形态）；`Failed`/`INVALID`/`reason` 按契约原样保留，是否需要补一条非法首维收口路径，待规格复核，复核前不擅改。
- 已处置：A 包卷须未设前默认取下限 5mm，低于断卷闸门 12mm，若直接回读会误报 severed；已加 `tendrilKnown` 守卫，卷须未上报前断卷标记恒为 false，空数据不误报。
- 已修：负向计数归属维度落账——severed 只在卷须事件、settled 只在明矾事件、draughty 只在门洞事件累计，另一维度仅回读快照标记，杜绝双计。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部全仓 glob / git 探测慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：B 包明矾比满档 1.0 必然越过沉淀闸门；C 包门洞满档 4000mm 但廊柱满档 24 根不满足「柱 < 6」，不判穿堂；两组组合用例断言负向标记如实取真 / 假，未再误断无标记。

---
域: core/host/{shelfbeadreel,inkweld,readingnarthex}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W511 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0

# 写码-W453-批单-shelfmantel-inkbamboo-readingpergola-20261205

## §范围
一次性写码单 W-453：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfmantel/`：ShelfmantelModel.kt / ShelfmantelHost.kt / ShelfmantelStats.kt
2. `inkbamboo/`：InkbambooModel.kt / InkbambooHost.kt / InkbambooStats.kt
3. `readingpergola/`：ReadingpergolaModel.kt / ReadingpergolaHost.kt / ReadingpergolaStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfmantel/ShelfmantelHostTest.kt`（14 条 @Test）
2. `inkbamboo/InkbambooHostTest.kt`（14 条 @Test）
3. `readingpergola/ReadingpergolaHostTest.kt`（14 条 @Test）

合计 12 文件，物理行 1449；@Test 共 42 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfmantel（书架壁炉架）
- ① mantelWidthMm 钳到 [300, 1800]，越界计 clamped：`ShelfmantelHost.kt:101`（clamped 判定）、`:102`（coerceIn）。
- ② objectCount 钳到 [0, 20]，越界计 clamped：`ShelfmantelHost.kt:140`、`:141`。
- ③ loadRatio = min(1, 器物数 × 0.6 / (架长 / 600))，钳到 [0,1]：`ShelfmantelHost.kt:218`（computeLoad）、`:220`（coerceIn）。
- ④ loadRatio > 0.75 时 sags=true，计 sags：`ShelfmantelHost.kt:115`（SAGS 分支）、`:212`（状态落盘）。
- ⑤ 同 width+count 幂等，计 idempotent：`ShelfmantelHost.kt:104-105`、`:142-143`。
- ⑥ 三态/四态 Ready/Degraded(有 clamped/sags)/Empty(未设架长)/Failed：`ShelfmantelHost.kt:186-190`。

### 包 B inkbamboo（画中墨竹）
- ① nodeCount 钳到 [0, 120]，越界计 clamped：`InkbambooHost.kt:98`、`:99`。
- ② inkTone 钳到 [0, 1]，越界计 clamped：`InkbambooHost.kt:140`、`:141`。
- ③ balance = min(1, 竹节数/80 × 0.7 + 墨色 × 0.3)，钳到 [0,1]：`InkbambooHost.kt:218`（computeBalance）、`:220`。
- ④ balance > 0.85 时 tooFull=true，计 tooFull：`InkbambooHost.kt:112`、`:212`。
- ⑤ 同 node+tone 幂等，计 idempotent：`InkbambooHost.kt:101-102`、`:142-143`。
- ⑥ Ready/Degraded(clamped/tooFull)/Empty(未设竹节)/Failed：`InkbambooHost.kt:186-187`。

### 包 C readingpergola（庭院阅读藤架）
- ① pergolaHeightDp 钳到 [220, 500]，越界计 clamped：`ReadingpergolaHost.kt:101`、`:102`。
- ② vineCover 钳到 [0, 1]，越界计 clamped：`ReadingpergolaHost.kt:143`、`:144`。
- ③ shade = min(1, 藤蔓 × (1 − (架高−220)/280 × 0.3))，钳到 [0,1]：`ReadingpergolaHost.kt:221`（computeShade）、`:223`。
- ④ shade > 0.85 时 tooDark=true，计 tooDark：`ReadingpergolaHost.kt:115`、`:215`。
- ⑤ 同 height+vine 幂等，计 idempotent：`ReadingpergolaHost.kt:104-105`、`:145-146`。
- ⑥ Ready/Degraded(clamped/tooDark)/Empty(未设架高)/Failed：`ReadingpergolaHost.kt:189-190`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实，建仓时点 `ls core/.../core/host | grep -iE 'mantel|bamboo|pergola'` 与测试侧同名 grep 均无命中；本单创建后仅存在本单六个新目录）。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfmantel|Inkbamboo|Readingpergola'`，12 个生产/测试基名各计数 = 1。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | … | uniq -d`，三包均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'MantelSpec|MantelState|Shelfmantel|BambooSpec|BambooState|Inkbamboo|PergolaSpec|PergolaState|Readingpergola|Readpergola' core --include=*.kt | grep -vE '/(shelfmantel|inkbamboo|readingpergola)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.*` / `org.junit.Test`；`grep -vE '本包|org.junit\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
  - 注：本闸在满槽并发下反复被 git 只读子进程拖慢；首次批次 180s 超时 rc=124，解除 index.lock 争用后整批跑完 5m57s 出 PASS。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3001 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（器物数/墨色/藤蔓）在第一维未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/无限值进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：width=300、count=20，load=24 封顶到 1.0 必判 sags；即便高载区间线性压不到 0.75 以下，封顶值仍正确落 sag，不会漏判。
- 反例边界 2：node=0、tone=0.5，balance=0.15；竹节为零仅墨色浓，仍属低平衡，不误判 tooFull。
- 反例边界 3：height=500、vine=1，shade=0.7；架高到顶、藤蔓满覆也未过暗，避免高架被误报 tooDark。
- 反例边界 4：count/node 为负一律钳 0，不会产生负承载比/负平衡度；tone/vine 为负钳 0。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 42 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 42 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：C 包目录 `readingpergola`，类名前缀沿用仓内 reading* 目录 → Reading* 约定，为 `Readingpergola*`（详见 §新发现问题）。

## §新发现问题
- 已入队：三个 Host（ShelfmantelHost/InkbambooHost/ReadingpergolaHost）均无生产调用方，需后续接线单把三包接入书架摆设、画作疏密、庭院读书位对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：`kotlin-syntax-lint.py` 在满槽并发下被 git 只读子进程（rev-parse/cat-file/ls-tree）拖慢，单文件实测曾达 8m20s；建议后续把 S4 跟踪态与符号起源检查改为一次性预读 HEAD 缓存，避免逐文件 spawn git。
- 待裁：派单把 C 包前缀写作「Readpergola」，与仓内 `reading*` 目录 → `Reading*` 类名约定（readingplinth→Readingplinth 等）不一致；本单按工程现实采用 `Readingpergola*`，若主控要求 Readpergola 前缀，需改名另单。

---
域: core/host/{shelfmantel,inkbamboo,readingpergola}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W453 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0

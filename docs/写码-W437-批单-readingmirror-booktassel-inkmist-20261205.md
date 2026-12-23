# 写码报告 W-437 · 批单一单三包（阅读镜 / 书签穗 / 墨雾）

## 1. 范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{readingmirror,booktassel,inkmist}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；Model 与 Mark 各自声明。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/readingmirror/`：`ReadingmirrorModel.kt`、`ReadingmirrorHost.kt`、`ReadingmirrorStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readingmirror/ReadingmirrorHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/booktassel/`：`BooktasselModel.kt`、`BooktasselHost.kt`、`BooktasselStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/booktassel/BooktasselHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/inkmist/`：`InkmistModel.kt`、`InkmistHost.kt`、`InkmistStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/inkmist/InkmistHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math.ceil` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（`System.currentTimeMillis()` / `SystemClock`）。
- 本单只写状态机：不写 Compose 渲染、不写持久化、不接壳层；未碰避让清单目录（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、help/artifact、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`）。
- 规模：12 文件合计 1372 物理行；`@Test` 合计 39 条（A 14 / B 13 / C 12），无 `@Ignore`、无占位断言；单文件最大 202 物理行（≤600 行预算）。

## 2. 三包契约

### 2.1 包 A · 阅读镜（双镜对照视图）

公开签名：
- `data class MirrorSpec(pageGap: Int, fontSizeSp: Float)`（Model.kt:14）
- `data class MirrorState(spec, leftVisible: Boolean, rightVisible: Boolean)`（Model.kt:26）
- `sealed interface ReadingmirrorEvent`：`SetGap(n: Int)` / `SetFontSize(v: Float)` / `Reset`（Model.kt:33-42）
- `enum class ReadingmirrorMark { PLAIN, CLAMPED, HIDDEN, REJECTED, INVALID }`（Model.kt:46）
- `enum class ReadingmirrorStage { Ready, Degraded, Empty, Failed }`（Model.kt:64）
- `class ReadingmirrorHost`：`dispatch(event): MirrorState`；`state` / `stage` / `reason` / `lastMark` / `stats`（Host.kt:43-59）
- `data class ReadingmirrorStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、21、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（pageGap 钳到 [1, 5]，越界计 clamped）：Host.kt:88 越界判定、Host.kt:89 `coerceIn`、Host.kt:90-92 计 `clampedCount`；Test.kt:45 `gap above five clamps to five and counts clamped`。
- 判据②（fontSizeSp 钳到 [12, 32]，越界计 clamped）：Host.kt:110 越界判定、Host.kt:111 `coerceIn`、Host.kt:114-116 计 `clampedCount`；Test.kt:94 `font below twelve clamps and counts clamped`、Test.kt:103 上界钳制。
- 判据③（字号 ≥ 20 时左侧镜隐藏，计 hidden）：Host.kt:39 阈值常量、Host.kt:113 `hidden` 派生、Host.kt:118-120 计 `hiddenCount`、Host.kt:148 左镜可见性；Test.kt:83 `font at twenty hides left mirror and counts hidden`。
- 判据④（pageGap 为 0 或负值时被拒，计 rejected）：Host.kt:85-87 `rawGap <= 0` 驳回；Test.kt:54 负值驳回、Test.kt:63 零与负双驳回且状态不动。
- 判据⑤（两镜同时不可见归 Empty，仅一则 Degraded）：Host.kt:161 未设页距 Empty、Host.kt:162 双藏 Empty、Host.kt:163 仅一镜 Degraded；Test.kt:113 `only one mirror visible is degraded and both hidden is empty`。
- 判据⑥（三态 Ready / Degraded（有 clamped/hidden）/ Empty（未设页距）/ Failed）：Model.kt:64 枚举；Host.kt:154-167 `refreshStage` 分态；Test.kt:35 Ready、Test.kt:45 Degraded、Test.kt:25 Empty、Test.kt:138 Failed。

### 2.2 包 B · 书签穗（丝穗股数与摆动相位）

公开签名：
- `data class TasselSpec(strandCount: Int, lengthCm: Float)`（Model.kt:14）
- `data class TasselState(spec, phase: Float, tangled: Boolean)`（Model.kt:26）
- `sealed interface BooktasselEvent`：`SetLength(v: Float)` / `Swing(delta: Float)` / `Reset`（Model.kt:33-42）
- `enum class BooktasselMark { PLAIN, CLAMPED, TANGLED, IDEMPOTENT, REJECTED, INVALID }`（Model.kt:46）
- `enum class BooktasselStage { Ready, Degraded, Empty, Failed }`（Model.kt:67）
- `class BooktasselHost`：`dispatch(event): TasselState`；`state` / `stage` / `reason` / `lastMark` / `stats`（Host.kt:46-62）
- `data class BooktasselStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、21、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（lengthCm 钳到 [2, 12] cm，计 clamped）：Host.kt:105 `coerceIn`；Test.kt:44 下界钳 2、Test.kt:52 上界钳 12。
- 判据②（strandCount = ceil(lengthCm)，钳到 [2, 12]）：Host.kt:106 `ceil(normalized).toInt().coerceIn(...)`；Test.kt:35 `strand count is ceil of length`、Test.kt:52 股数封顶 12。
- 判据③（Swing 累加 phase 并回绕到 [0, 1)，delta ≤ 0 被拒计 rejected）：Host.kt:136-138 非正驳回、Host.kt:139 累加、Host.kt:159-164 `wrap` 回绕；Test.kt:60 相位累加与回绕、Test.kt:70 非正增量驳回且相位不动。
- 判据④（丝股 > 8 且穗长 > 10 时 tangled=true，计 tangled）：Host.kt:39/42 阈值常量、Host.kt:107 纠缠判定；Test.kt:80 纠缠成立、Test.kt:90 股长 9.9 不纠缠。
- 判据⑤（连续相同 lengthCm 幂等，计 idempotent）：Host.kt:98-101 上次原值比对、计 `idempotentCount`；Test.kt:98 `repeated identical length is idempotent and does not bump success`。
- 判据⑥（三态 Ready / Degraded（有 clamped/tangled）/ Empty（未设穗长）/ Failed）：Model.kt:67 枚举；Host.kt:167-175 `refreshStage` 分态；Test.kt:35 Ready、Test.kt:44 Degraded、Test.kt:25 Empty、Test.kt:120 Failed。

### 2.3 包 C · 墨雾（翻页残留消退）

公开签名：
- `data class MistLayer(bornMs: Long, density: Float)`（Model.kt:14）
- `data class InkmistState(layers: List<MistLayer>, opacity: Float)`（Model.kt:25）
- `sealed interface InkmistEvent`：`Spawn(density, atMs)` / `Fade(nowMs)` / `Reset`（Model.kt:31-40）
- `enum class InkmistMark { PLAIN, CLAMPED, DISPLACED, EXPIRED, REJECTED, INVALID }`（Model.kt:44）
- `enum class InkmistStage { Ready, Degraded, Empty, Failed }`（Model.kt:65）
- `class InkmistHost`：`dispatch(event): InkmistState`；`state` / `stage` / `reason` / `lastMark` / `stats`（Host.kt:45-61）
- `data class InkmistStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、21、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（density 钳到 [0, 0.35]，计 clamped）：Host.kt:89 `coerceIn`；Test.kt:36 负密度钳 0、超 0.35 钳 0.35。
- 判据②（同时最多 3 层，超出时最早的消散，计 displaced）：Host.kt:32 层数常量、Host.kt:92-97 满层挤出最早层；Test.kt:47 `fourth spawn displaces the oldest layer and keeps three`。
- 判据③（Fade 按 (nowMs - bornMs) 超 400ms 的层移除，计 expired）：Host.kt:35 超龄阈值、Host.kt:131-133 超龄判定、Host.kt:139-141 计 `expiredCount`；Test.kt:61 超龄移除、Test.kt:73 窗口内保留。
- 判据④（nowMs < bornMs 被拒，计 rejected）：Host.kt:124-126 时间倒流驳回；Test.kt:84 `fade before birth time is rejected and layers untouched`。
- 判据⑤（opacity 为各层 density 之和，钳到 [0, 1]，计 clamped）：Host.kt:190-193 求和、Host.kt:194-197 越顶计 clamped、Host.kt:198 `coerceIn`；Test.kt:94 `opacity sums densities and clamps to one`。
- 判据⑥（三态 Ready / Degraded（有 clamped/displaced/expired）/ Empty（无雾）/ Failed）：Model.kt:65 枚举；Host.kt:160-167 `refreshStage` 分态；Test.kt:26 Ready、Test.kt:36 Degraded、Test.kt:18 Empty、Test.kt:116 Failed。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name readingmirror -o -name booktassel -o -name inkmist \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/booktassel
core/src/main/java/io/legado/app/core/host/inkmist
core/src/main/java/io/legado/app/core/host/readingmirror
core/src/test/java/io/legado/app/core/host/booktassel
core/src/test/java/io/legado/app/core/host/inkmist
core/src/test/java/io/legado/app/core/host/readingmirror
```
仅命中本单新建的三个 main 目录 + 三个 test 目录，无既有同名目录。

### 3.2 类型声明层

命令（ripgrep，`core/src` 全量，类型名 + 声明关键字）：
```
Grep "(class|object|enum class|sealed interface) (MirrorSpec|MirrorState|TasselSpec|TasselState|MistLayer|InkmistState|ReadingmirrorHost|BooktasselHost|InkmistHost|ReadingmirrorStats|BooktasselStats|InkmistStats)" core/src
```
输出：12 个类型名各恰好声明 1 次，全部落在本单三包内；`app/src` 同名扫描 0 文件命中。同包内 class/object/enum 重名 `uniq -d` 为空（三包各自无重复声明）。

### 3.3 符号 / 复制块层

命令（跨文件重复有效代码行统计，剔除 package/import/注释/空行）：
```
python3 - <<'EOF'  # 三包 9 个 main 文件，统计 ≥2 文件共有的代码行
EOF
```
输出：跨文件重复代码行 45 条，逐条核对全部是契约统一骨架——四态枚举常量（Ready/Degraded/Empty/Failed、PLAIN/CLAMPED/REJECTED/INVALID）、Stats `snapshot` 键名、Host 的 `reject/fail/refreshStage/degraded` 样板；无任何判据业务分支被整段复制。三包语义（镜位派生 / 穗股相位 / 雾层消退）各自独立。

### 3.4 已入库层（HEAD）

命令（只读）：
```
git ls-tree -r --name-only HEAD | grep -iE 'readingmirror|booktassel|inkmist'
```
输出 0 行（exit=1）：本单三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令（只读；`origin/green` 校验为 `a9e6ef930c57a001b617018aa03ba7d9f11caf20`）：
```
git ls-tree -r --name-only origin/green | grep -iE 'readingmirror|booktassel|inkmist'
```
输出 0 行（exit=1）：本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个新文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；未为过闸拆类或复制类。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py core
```
末行原文：
```
✓ core 纯净：2824 个 .kt 无平台/androidx 与 ui 反向依赖
```
Test 三包另以 import 行人工复核：仅同包 import + `org.junit`，无 android/androidx/java.io/java.nio/系统时钟。

3. 孤儿入口清单（默认口径）：
```
python3 data_scripts/check-orphan-entries.py
```
末行原文：
```
ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）
```
备注：孤儿闸默认扫描根为 globe astro/ 与 host/Sky*，不含本单三个新子目录。显式 `--roots` 扫三包 main 时 18 个公开符号暂无生产引用（未接线，见 §7 交接）；本单范围只写纯内核，壳层调用方不在本单。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个新文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件有效行均落 IN-BAND：Host 132/144/147，Model 28/29/28，Stats 19/21/21，Test 149/131/132。

## 5. 二阶三阶影响 + 反例边界

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`MirrorState` / `TasselState` / `InkmistState`）与事件封闭集合，Host 是纯迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：双镜对照视图接包 A，书签丝穗股数 / 摆动相位接包 B，翻页墨雾残留消退接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。Stats 为 data class 且计数字段带默认值，后续新增计数项对旧调用方二进制兼容。三阶后果：三包 Host/Model/Stats 三件套同构，后续第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；四态枚举与全仓 host 惯例沿用，未来若统一抽公共 Stage 接口可另立重构单，本单不提前抽象。
- 性能：包 C 层上限 3，挤出选最早层为 `minByOrNull` 单键 O(3)；Fade 单遍遍历 ≤3 层，无热点。

### 5.2 反例与边界（逐条写兜底）

1. 包 A 字号边界：19sp 双镜可见、20sp 整左镜隐藏、32sp 为上界；字号未设（只设页距）时左镜按可见回退处理，不因 `fontSize==null` 藏镜；`fontSizeSp` 传 NaN / 无穷大进 Failed，后续事件一律驳回，不把非有限值带进钳制区间（Host.kt:104-108、145-148）。
2. 包 A 页距 0 与负值同走拒入通道，不进入钳制分支（不会被钳到 1）；被拒后页距仍为未设，stage 保持 Empty；`Reset` 清 degraded 标记与镜位，但累计统计不清零（Host.kt:85-87、126-135）。
3. 包 B 相位回绕边界：正增量累加后按 `% 1f` 回绕，负值补一圈兜底；`delta=0` 与负增量同判 rejected，相位原样不动。穗长 `10.0cm` 不纠缠（纠缠要求严格 >10）；`ceil` 结果再钳 [2,12]，避免短穗股数掉到 1 股（Host.kt:106-107、136-139、159-164）。
4. 包 B 幂等口径：相邻两次 `SetLength` 原始入参相同即计 idempotent，不重复计 success、不改状态；`Swing` 不刷新「上次穗长」记录，跨一次摆动再设相同穗长仍按幂等处理——若产品要求「摆动后视为新一轮、相同值不算幂等」，接线单需在 `onSwing` 里清 `lastRawLength`（Host.kt:98-101、131-144）。
5. 包 C 同出生时间多层：`minByOrNull` 在相同 `bornMs` 下保留先到先出；超龄判定为严格 >400ms，恰好 400ms 的层保留。`Fade` 对空雾层接受并计 success，不制造空白报错；`nowMs` 早于任一层 `bornMs` 整批驳回，不移动任何层（Host.kt:92-97、124-135）。
6. 包 C 不透明度：三层各 0.35 求和 1.05，钳到 1.0；钳制计数只在成功落盘路径计一次，拒入 / 复位路径不重算派生快照，避免同一份雾层被重复累计 clamped（Host.kt:183-201 `withOpacityClamp` 守卫）。
7. 统计累计口径：Stats 是只读累计快照，`Reset` 清状态不清累计计数；`Empty` 基线与实测快照不同对象，测试按全零集合断言防别名。

### 5.3 认知成本

- 本单延续既有 Host / Model / Stats / Event / Mark / Stage 六件套口径；三包枚举各自独立声明，前缀区分（Readingmirror* / Booktassel* / Inkmist*），接手者可对照同仓 `bookstrap` 包。
- 命名澄清：包 A 无挤出 / 纠缠支路、包 B 无隐藏 / 挤出支路、包 C 无幂等支路，Stats 只按本包取子集；接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；主线只有一条「事件进、快照出」。包 C 的 `bornMs/nowMs` 由事件入参传入，Host 不取系统时钟，时间可测、可回放。

## 6. 未验证项

- 编译：未验证，待云端 CI。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存（禁本地编译）。
- 单测运行：39 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据与 `@Test` 数。
- 壳层接线：三包公开状态机暂无生产调用方，双镜视图 / 书签穗 / 墨雾尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ReadingmirrorHost` / `BooktasselHost` / `InkmistHost` 及各自 State/Stats 公开符号暂无外部引用；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。
- 观察项（非本单缺陷）：包 B 幂等是否跨 `Swing` 延续，当前口径为「跨摆动仍幂等」；若接线侧要求打断幂等序列，改 `onSwing` 清 `lastRawLength` 一处即可。包 C 挤出最早层按 `bornMs` 单键排序，同时间戳先到先出；若后续要按密度或插入序优先，需另立规则。
- 观察项：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 避让复核：本单未改既有 host 子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`help/artifact`、`.gitignore`、assets、`ForceLayout.kt` 与既有 docs。

## 8. 回执

域: core/host/{readingmirror,booktassel,inkmist}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W437 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0

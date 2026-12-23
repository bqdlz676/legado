# 写码 · W604 批单：shelfmensa3 / inkpalesienna / readingandron2（2026-12-07）

## 一、范围

- 任务编号：W604；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfmensa3/`：案桌（mensa），按桌数与台面厚算台面感、是否晃荡。
- 包 B `core/src/main/java/io/legado/app/core/host/inkpalesienna/`：淡赭（pale sienna），按砂份与铁比算浅褐调、是否粗糙。
- 包 C `core/src/main/java/io/legado/app/core/host/readingandron2/`：男室（andron），按床数与过道宽算私密感、是否局促。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本，未做无参数 `git status`；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI），临时脚本写 /tmp，未删 index.lock。
- 行数：A 包 509 行（Model 72 / Host 207 / Stats 35 / Test 195）；B 包 523 行（Model 72 / Host 211 / Stats 35 / Test 205）；C 包 509 行（Model 72 / Host 207 / Stats 35 / Test 195）；合计 1541 行。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfmensa3（Host：`ShelfMensa3Host.kt`）

- 判据① tables 钳到 [1,8]，越界计 clamped：常量 `TABLE_MIN=1`（:26）、`TABLE_MAX=8`（:29）；落地 `onSetTables`（:96）。
- 判据② topMm 钳到 [18,96]，越界计 clamped；未设桌数时 SetTop 拒入：常量 `TOP_MIN=18`（:32）、`TOP_MAX=96`（:35）；落地 `onSetTop`（:120），顺序拒绝守卫在同函数前部（:125）。
- 判据③ surface = min(1, 桌数/8×0.45 + 台面厚/96×0.55)，钳到 [0,1]：`surfaceOf`（:169），权重 `WEIGHT_TABLE=0.45f`（:41）、`WEIGHT_TOP=0.55f`（:44）。
- 判据④ topMm < 28 判 rickety（28 不判）：`ricketyOf`（:177），阈值 `RICKETY_BELOW=28`（:38）。
- 判据⑤ 同桌数 / 同台面厚重复下发幂等，计 idempotent：`onSetTables` 幂等早退（:101 区）、`onSetTop` 幂等早退（:128 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / rickety）/ Empty（未设桌数）/ Failed：`refreshStage`（:179）。
- 类型名：`Mensa3Spec(tables: Int, topMm: Int)`、`Mensa3State(spec, surface: Float, rickety: Boolean)`、事件 `Shelfmensa3Event.SetTables(n:Int)/SetTop(mm:Int)/Reset`、标记 `Shelfmensa3Mark{PLAIN,CLAMPED,RICKETY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Shelfmensa3Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：8/96 → 1.0；1/18 → 0.0563+0.1031=0.1594（±1e-3）；4/56 → 0.225+0.3208=0.5458（±1e-3）；top24 晃、28 不晃。

### 包 B inkpalesienna（Host：`InkPalesiennaHost.kt`）

- 判据① sand 钳到 [0,18]，越界计 clamped：常量 `SAND_MIN=0`（:26）、`SAND_MAX=18`（:29）；落地 `onSetSand`（:96）。
- 判据② ironRatio 钳到 [0,1]，越界计 clamped；未设砂份时 SetIron 拒入：常量 `IRON_MIN=0f`（:32）、`IRON_MAX=1f`（:35）；落地 `onSetIron`（:120），顺序拒绝守卫在同函数前部（:129）。
- 判据③ buff = min(1, 砂份/18×0.6 + 铁比×0.4)，钳到 [0,1]：`buffOf`（:173），权重 `WEIGHT_SAND=0.6f`（:41）、`WEIGHT_IRON=0.4f`（:44）。
- 判据④ ironRatio < 0.2 判 gritty（0.2 不判）：`grittyOf`（:181），阈值 `GRITTY_BELOW=0.2f`（:38）。
- 判据⑤ 非有限浮点（NaN / ±Inf）落 Failed 计 INVALID：`onSetIron` 内 `isNaN() || isInfinite()` 分支（:124–126）。
- 判据⑥ 同砂份 / 同铁比重复下发幂等；四态 Ready / Degraded / Empty / Failed：`refreshStage`（:183）。
- 类型名：`PalesiennaSpec(sand: Int, ironRatio: Float)`、`PalesiennaState(spec, buff: Float, gritty: Boolean)`、事件 `InkpalesiennaEvent.SetSand(n:Int)/SetIron(v:Float)/Reset`、标记 `InkpalesiennaMark{PLAIN,CLAMPED,GRITTY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `InkpalesiennaStage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：18/1 → 1.0；0/0 → 0.0；9/0.5 → 0.5（0.3+0.2）；iron0.15 粗、0.2 不粗。

### 包 C readingandron2（Host：`ReadingAndron2Host.kt`）

- 判据① beds 钳到 [1,6]，越界计 clamped：常量 `BED_MIN=1`（:26）、`BED_MAX=6`（:29）；落地 `onSetBeds`（:96）。
- 判据② passageMm 钳到 [700,2400]，越界计 clamped；未设床数时 SetPassage 拒入：常量 `PASSAGE_MIN=700`（:32）、`PASSAGE_MAX=2400`（:35）；落地 `onSetPassage`（:120），顺序拒绝守卫在同函数前部（:125）。
- 判据③ privacy = min(1, 床数/6×0.45 + 过道宽/2400×0.55)，钳到 [0,1]：`privacyOf`（:169），权重 `WEIGHT_BED=0.45f`（:41）、`WEIGHT_PASSAGE=0.55f`（:44）。
- 判据④ passageMm < 950 判 cramped（950 不判）：`crampedOf`（:177），阈值 `CRAMPED_BELOW=950`（:38）。
- 判据⑤ 同床数 / 同过道宽重复下发幂等：`onSetBeds` 幂等早退（:101 区）、`onSetPassage` 幂等早退（:128 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设床数）/ Failed：`refreshStage`（:179）。
- 类型名：`Andron2Spec(beds: Int, passageMm: Int)`、`Andron2State(spec, privacy: Float, cramped: Boolean)`、事件 `Readingandron2Event.SetBeds(n:Int)/SetPassage(mm:Int)/Reset`、标记 `Readingandron2Mark{PLAIN,CLAMPED,CRAMPED,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Readingandron2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：6/2400 → 1.0；1/700 → 0.075+0.1604=0.2354（±1e-3）；3/1500 → 0.225+0.3438=0.5688（±1e-3）；passage900 局、950 不局。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=ricketyCount，B=grittyCount，C=crampedCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（脚本 `/tmp/w604_gate.sh`，12 个显式路径，无 glob）

- L1 路径层：声明 12 条路径，去重后 12 条，missing=0、empty=0，重复路径数 0。
- L2 类型名层：跨三包 class / interface / enum / object 名去重比对，无跨包重名（`cross_package_dup_names=[]`）。
- L3 import 层：import_lines=47，包内重复 import=0；违禁依赖（android / androidx / java.io / java.nio / 系统时钟）forbidden_hits=0；自有包 import 全部指向本包子包，无跨 host 子包引用；org.junit 断言/测试注解在三个测试件各出现一次，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应——
  - A：fields=[clampedCount, eventTotal, idempotentCount, rejectedCount, ricketyCount, successCount]，keys 同序同集。
  - B：fields=[clampedCount, grittyCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
  - C：fields=[clampedCount, crampedCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 Top 为闭合括号 `}`、`@Test`、`}`、`val h = XxxHost()` 等样板行，无大段业务代码复制。

## 四、四闸末行原文（目录级口径）

- 闸1 路径闸末行：`L1 files_declared=12 unique_paths=12 missing=0 empty=0`。
- 闸2 依赖闸末行：`L3 import_lines=47 duplicate_import_in_file=0 forbidden_hits=0 non_junit_non_stdlib=0`。
- 闸3 契约闸末行：`GATE3 test_total=55 ignore_total=0 placeholder_assertions=[]`（闸内 @Test 数 18 / 19 / 18，@Ignore 全 0，无 junit `fail(` / `assertTrue(true)` / `assertFalse(false)` 占位断言）。
- 闸4 红线闸末行：`GATE4 minByOrNull=0 handwritten_override=[]`；`Reset()` 实例化复核：三包内 `Event.Reset()` 命中 0 处，grep 命中的 6 行均为 `onReset()` 方法定义与 `is ...Reset -> onReset()` 分支调用，数据对象 `Reset` 本身不带括号。
- 脚本汇总：除闸4 启发式对 `onReset()` 的误报外，L1/L2/L3/L4/GATE3 全部干净；真实红线（Stats 手写覆写、minByOrNull 返回 Pair、Reset 实例化）命中均为 0。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetTop / SetIron / SetPassage）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再有限性检查、再顺序拒绝）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：28 / 0.2 / 950 本身不判 rickety / gritty / cramped（严格小于），测试各覆盖边界值不命中。
- 钳后值再判标志：如 A top=10 先钳到 18，18<28 仍记 rickety；标志判定基于钳后存储值，与参考件 ashened 口径一致。
- Failed 之后：任何事件只计 rejected、不改快照；B 的 NaN 校验先于顺序拒绝校验，非法输入不被误记为空态拒入。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats 类名用大写驼峰（如 `ShelfMensa3Host`），事件 / 标记 / 阶段用包名小写驼峰前缀（如 `Shelfmensa3Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：55 条 @Test 未在本机执行，断言基准值已用公式复算，但运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfmensa3/`、`/home/user/host-backup/inkpalesienna/`、`/home/user/host-backup/readingandron2/`，各含三件 main；对应测试件在 `*-test/` 目录（`shelfmensa3-test/`、`inkpalesienna-test/`、`readingandron2-test/`）。
- 本报告同份备份：`/home/user/host-backup/写码-W604-批单-shelfmensa3-inkpalesienna-readingandron2-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 rickety、C 的 cramped（B 的 gritty 同理）由第二字段决定；首字段刚设、第二字段仍为默认 0 时不得误判。已用 `topSet` / `ironSet` / `passageSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现一次，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。

---

域: core/host/{shelfmensa3,inkpalesienna,readingandron2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W604 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0

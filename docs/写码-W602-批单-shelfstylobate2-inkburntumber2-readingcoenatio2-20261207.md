# 写码 · W602 批单：shelfstylobate2 / inkburntumber2 / readingcoenatio2（2026-12-07）

## 一、范围

- 任务编号：W602；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfstylobate2/`：柱础台（stylobate），按柱数与基座宽算承压感、是否浅埋。
- 包 B `core/src/main/java/io/legado/app/core/host/inkburntumber2/`：熟赭土（burnt umber），按焙烧与锰比算太妃调、是否发灰。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcoenatio2/`：餐厅（coenatio），按桌数与庭院宽算宴饮感、是否穿风。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI）。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfstylobate2（Host：`ShelfStylobate2Host.kt`）

- 判据① columns 钳到 [2,12]，越界计 clamped：常量 `COL_MIN=2`（:26）、`COL_MAX=12`（:29）；落地 `onSetColumns`（:96）。
- 判据② baseMm 钳到 [200,1100]，越界计 clamped；未设柱数时 SetBase 拒入：常量 `BASE_MIN=200`（:32）、`BASE_MAX=1100`（:35）；落地 `onSetBase`（:120），顺序拒绝守卫在同函数前部。
- 判据③ footing = min(1, 柱数/12×0.4 + 基座宽/1100×0.6)，钳到 [0,1]：`footingOf`（:169），权重 `WEIGHT_COL=0.4f`（:41）、`WEIGHT_BASE=0.6f`（:44）。
- 判据④ baseMm < 300 判 shallow（300 不判）：`shallowOf`（:177），阈值 `SHALLOW_BELOW=300`（:38）。
- 判据⑤ 同柱数 / 同基座宽重复下发幂等，计 idempotent：`onSetColumns` 幂等早退（:105 区）、`onSetBase` 幂等早退（:131 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / shallow）/ Empty（未设柱数）/ Failed：`refreshStage`（:179）。
- 类型名：`Stylobate2Spec(columns: Int, baseMm: Int)`、`Stylobate2State(spec, footing: Float, shallow: Boolean)`、事件 `Shelfstylobate2Event.SetColumns(n:Int)/SetBase(mm:Int)/Reset`、标记 `Shelfstylobate2Mark{PLAIN,CLAMPED,SHALLOW,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Shelfstylobate2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：12/1100 → 1.0；2/200 → 0.0667+0.1091=0.1758（±1e-3）；6/700 → 0.2+0.3818=0.5818（±1e-3）；base280 浅、300 不浅。

### 包 B inkburntumber2（Host：`InkBurntumber2Host.kt`）

- 判据① roast 钳到 [0,20]，越界计 clamped：常量 `ROAST_MIN=0`（:26）、`ROAST_MAX=20`（:29）；落地 `onSetRoast`（:96）。
- 判据② manganeseRatio 钳到 [0,1]，越界计 clamped；未设焙烧时 SetManganese 拒入：常量 `MANG_MIN=0f`（:32）、`MANG_MAX=1f`（:35）；落地 `onSetManganese`（:120）。
- 判据③ toffee = min(1, 焙烧/20×0.65 + 锰比×0.35)，钳到 [0,1]：`toffeeOf`（:173），权重 `WEIGHT_ROAST=0.65f`（:41）、`WEIGHT_MANG=0.35f`（:44）。
- 判据④ manganeseRatio < 0.2 判 ashy（0.2 不判）：`ashyOf`（:181），阈值 `ASHY_BELOW=0.2f`（:38）。
- 判据⑤ 非有限浮点（NaN / ±Inf）落 Failed 计 INVALID：`onSetManganese` 内 `isNaN() || isInfinite()` 分支（:124–126）。
- 判据⑥ 同焙烧 / 同锰比重复下发幂等；四态 Ready / Degraded / Empty / Failed：`refreshStage`（:183）。
- 类型名：`Burntumber2Spec(roast: Int, manganeseRatio: Float)`、`Burntumber2State(spec, toffee: Float, ashy: Boolean)`、事件 `Inkburntumber2Event.SetRoast(n:Int)/SetManganese(v:Float)/Reset`、标记 `Inkburntumber2Mark{PLAIN,CLAMPED,ASHY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Inkburntumber2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：20/1 → 1.0；0/0 → 0.0；10/0.5 → 0.325+0.175=0.5；manganese0.15 灰、0.2 不灰。

### 包 C readingcoenatio2（Host：`ReadingCoenatio2Host.kt`）

- 判据① tables 钳到 [2,14]，越界计 clamped：常量 `TABLE_MIN=2`（:26）、`TABLE_MAX=14`（:29）；落地 `onSetTables`（:96）。
- 判据② courtMm 钳到 [1200,5200]，越界计 clamped；未设桌数时 SetCourt 拒入：常量 `COURT_MIN=1200`（:32）、`COURT_MAX=5200`（:35）；落地 `onSetCourt`（:120）。
- 判据③ convivial = min(1, 桌数/14×0.5 + 庭院宽/5200×0.5)，钳到 [0,1]：`convivialOf`（:169），权重 `WEIGHT_TABLE=0.5f`（:41）、`WEIGHT_COURT=0.5f`（:44）。
- 判据④ courtMm < 1800 判 drafty（1800 不判）：`draftyOf`（:177），阈值 `DRAFTY_BELOW=1800`（:38）。
- 判据⑤ 同桌数 / 同庭院宽重复下发幂等；四态 Ready / Degraded / Empty / Failed：`refreshStage`（:179）。
- 类型名：`Coenatio2Spec(tables: Int, courtMm: Int)`、`Coenatio2State(spec, convivial: Float, drafty: Boolean)`、事件 `Readingcoenatio2Event.SetTables(n:Int)/SetCourt(mm:Int)/Reset`、标记 `Readingcoenatio2Mark{PLAIN,CLAMPED,DRAFTY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Readingcoenatio2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：14/5200 → 1.0；2/1200 → 0.0714+0.1154=0.1868（±1e-3）；7/3200 → 0.25+0.3077=0.5577（±1e-3）；court1600 穿、1800 不穿。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=shallowCount，B=ashyCount，C=draftyCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（脚本 `/tmp/w602_gate.sh`，12 个显式路径，无 glob）

- L1 路径层：声明 12 条路径，去重后 12 条，重复路径数 0。
- L2 类型名层：跨三包 class / interface / enum / object 名去重比对，无跨包重名。
- L3 import 层：无包内重复 import；命中的自有包 import 34 条全部指向本包子包，无跨 host 子包引用；org.junit 四条断言/测试注解在三个测试件各出现一次，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应——
  - A：fields=[clampedCount, eventTotal, idempotentCount, rejectedCount, shallowCount, successCount]，keys 同序同集。
  - B：fields=[ashyCount, clampedCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
  - C：fields=[clampedCount, draftyCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 Top 为闭合括号、`@Test`、Host 构造、`return publish()`、`private set`、`refreshStage()` 等样板行，无大段业务代码复制。

## 四、四闸末行原文（目录级口径）

- 闸1 路径闸末行：`missing=0 empty=0`（闸内：`files_declared=12`、`unique_paths=12`）。
- 闸2 依赖闸末行：`non_junit_non_stdlib_imports=34`（闸内：`forbidden_hits=0`、`import_lines=46`；34 条均为同包显式 import，已逐条核对非跨包）。
- 闸3 契约闸末行：`placeholder_assertions=core/src/main/java/io/legado/app/core/host/inkburntumber2/InkBurntumber2Host.kt:125:            fail("锰比含非有限浮点值：$raw")`——此行为 Host 私有 `fail()` 助手调用，main 件无 org.junit import，非 junit `fail(` 占位断言；闸内 @Test 数 17 / 17 / 18，@Ignore 全 0。
- 闸4 红线闸末行：`minByOrNull=none`（闸内：Stats 无手写 copy/equals/hashCode/toString；`Reset` 数据对象无括号，命中行均为 `onReset()` 方法定义与 `is ...Reset ->` 分支，非 `Reset()` 实例化）。
- 脚本汇总末行：`GATE_DONE bad=0`。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetBase / SetManganese / SetCourt）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再有限性检查、再顺序拒绝）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：300 / 0.2 / 1800 本身不判 shallow / ashy / drafty（严格小于），测试各覆盖边界值不命中。
- 钳后值再判标志：如 A base=100 先钳到 200，200<300 仍记 shallow；标志判定基于钳后存储值，与参考件 ashened 口径一致。
- Failed 之后：任何事件只计 rejected、不改快照；NaN 校验先于顺序拒绝校验，非法输入不被误记为空态拒入。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats 类名用大写驼峰（如 `ShelfStylobate2Host`），事件 / 标记 / 阶段用包名小写驼峰前缀（如 `Shelfstylobate2Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：52 条 @Test 未在本机执行，断言基准值已用公式复算，但运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfstylobate2/`、`/home/user/host-backup/inkburntumber2/`、`/home/user/host-backup/readingcoenatio2/`，各含三件 main 与 `test/` 子目录一件测试。
- 本报告同份备份：`/home/user/host-backup/写码-W602-批单-shelfstylobate2-inkburntumber2-readingcoenatio2-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 shallow、C 的 drafty（B 的 ashy 同理）由第二字段决定；首字段刚设、第二字段仍为默认 0 时不得误判。已用 `baseSet` / `courtSet` / `manganeseSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现一次，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。

---

域: core/host/{shelfstylobate2,inkburntumber2,readingcoenatio2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W602 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0

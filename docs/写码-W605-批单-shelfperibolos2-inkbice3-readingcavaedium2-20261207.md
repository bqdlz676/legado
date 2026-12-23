# 写码 · W605 批单：shelfperibolos2 / inkbice3 / readingcavaedium2（2026-12-07）

## 一、范围

- 任务编号：W605；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfperibolos2/`：围院（peribolos），按墙数与院深算围合感、是否敞口。
- 包 B `core/src/main/java/io/legado/app/core/host/inkbice3/`：石绿蓝（bice），按研度与石青比算天青调、是否粗砺。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcavaedium2/`：中庭（cavaedium），按天井数与屋面宽算中庭感、是否渗漏。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本，未做无参数 `git status`；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI），临时脚本写 /tmp，未删 index.lock，同时仅一个 python 进程。
- 行数：A 包 522 行（Model 75 / Host 219 / Stats 36 / Test 192）；B 包 533 行（Model 75 / Host 225 / Stats 39 / Test 194）；C 包 522 行（Model 75 / Host 219 / Stats 36 / Test 192）；合计 1577 行。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfperibolos2（Host：`ShelfPeribolos2Host.kt`）

- 判据① walls 钳到 [2,12]，越界计 clamped：常量 `WALLS_MIN=2`（:28）、`WALLS_MAX=12`（:31）；落地 `onSetWalls`（:101）。
- 判据② courtMm 钳到 [1000,5000]，越界计 clamped；未设墙数时 SetCourt 拒入：常量 `COURT_MIN=1000`（:34）、`COURT_MAX=5000`（:37）；落地 `onSetCourt`（:127），顺序拒绝守卫在同函数前部（:132）。
- 判据③ enclosure = min(1, 墙数/12×0.5 + 院深/5000×0.5)，钳到 [0,1]：`enclosureOf`（:167），权重 `WEIGHT_WALLS=0.5f`（:43）、`WEIGHT_COURT=0.5f`（:46），满量程 `WALLS_FULL=12f`（:49）、`COURT_FULL=5000f`（:52）。
- 判据④ courtMm > 4200 判 open（4200 不判）：`openOf`（:175），阈值 `OPEN_ABOVE=4200`（:40）。
- 判据⑤ 同墙数 / 同院深重复下发幂等，计 idempotent：`onSetWalls` 幂等早退（:107 区）、`onSetCourt` 幂等早退（:139 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / open）/ Empty（未设墙数）/ Failed：`refreshStage`（:188）。
- 类型名：`Peribolos2Spec(walls: Int, courtMm: Int)`、`Peribolos2State(spec, enclosure: Float, open: Boolean)`、事件 `Shelfperibolos2Event.SetWalls(n:Int)/SetCourt(mm:Int)/Reset`、标记 `ShelfPeribolos2Mark{PLAIN,CLAMPED,OPEN,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ShelfPeribolos2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：12/5000 → 1.0；2/1000 → 0.0833+0.1=0.1833（±1e-3）；7/3000 → 0.2917+0.3=0.5917（±1e-3）；court4400 敞、4200 不敞。

### 包 B inkbice3（Host：`InkBice3Host.kt`）

- 判据① grind 钳到 [0,20]，越界计 clamped：常量 `GRIND_MIN=0`（:29）、`GRIND_MAX=20`（:32）；落地 `onSetGrind`（:99）。
- 判据② azuriteRatio 钳到 [0,1]，非有限浮点进 Failed 计 invalid；未设研度时 SetAzurite 拒入：常量 `AZURITE_MIN=0f`（:35）、`AZURITE_MAX=1f`（:38）；落地 `onSetAzurite`（:133），顺序拒绝守卫在同函数前部（:138），NaN/Inf 分支在（:142）。
- 判据③ cerulean = min(1, 研度/20×0.6 + 石青比×0.4)，钳到 [0,1]：`ceruleanOf`（:169），权重 `WEIGHT_GRIND=0.6f`（:44）、`WEIGHT_AZURITE=0.4f`（:47），满量程 `GRIND_FULL=20f`（:50）。
- 判据④ grind < 6 判 coarse（6 不判）：`coarseOf`（:177），阈值 `COARSE_BELOW=6`（:41）。
- 判据⑤ 同研度 / 同石青比重复下发幂等；四态 Ready / Degraded（clamped / coarse）/ Empty（未设研度）/ Failed：`refreshStage`（:193）。
- 类型名：`Bice3Spec(grind: Int, azuriteRatio: Float)`、`Bice3State(spec, cerulean: Float, coarse: Boolean)`、事件 `Inkbice3Event.SetGrind(n:Int)/SetAzurite(v:Float)/Reset`、标记 `InkBice3Mark{PLAIN,CLAMPED,COARSE,IDEMPOTENT,REJECTED,INVALID}`、阶段 `InkBice3Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：20/1 → 1.0；0/0 → 0.0；10/0.5 → 0.3+0.2=0.5；grind5 粗、6 不粗。

### 包 C readingcavaedium2（Host：`ReadingCavaedium2Host.kt`）

- 判据① impluvia 钳到 [1,6]，越界计 clamped：常量 `IMPLUVIA_MIN=1`（:28）、`IMPLUVIA_MAX=6`（:31）；落地 `onSetImpluvia`（:101）。
- 判据② roofMm 钳到 [2000,8000]，越界计 clamped；未设天井时 SetRoof 拒入：常量 `ROOF_MIN=2000`（:34）、`ROOF_MAX=8000`（:37）；落地 `onSetRoof`（:127），顺序拒绝守卫在同函数前部（:132）。
- 判据③ atrium = min(1, 天井数/6×0.4 + 屋面宽/8000×0.6)，钳到 [0,1]：`atriumOf`（:167），权重 `WEIGHT_IMPLUVIA=0.4f`（:43）、`WEIGHT_ROOF=0.6f`（:46），满量程 `IMPLUVIA_FULL=6f`（:49）、`ROOF_FULL=8000f`（:52）。
- 判据④ roofMm < 3000 判 leaky（3000 不判）：`leakyOf`（:175），阈值 `LEAKY_BELOW=3000`（:40）。
- 判据⑤ 同天井数 / 同屋面宽重复下发幂等：`onSetImpluvia` 幂等早退（:107 区）、`onSetRoof` 幂等早退（:139 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / leaky）/ Empty（未设天井）/ Failed：`refreshStage`（:188）。
- 类型名：`Cavaedium2Spec(impluvia: Int, roofMm: Int)`、`Cavaedium2State(spec, atrium: Float, leaky: Boolean)`、事件 `Readingcavaedium2Event.SetImpluvia(n:Int)/SetRoof(mm:Int)/Reset`、标记 `ReadingCavaedium2Mark{PLAIN,CLAMPED,LEAKY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ReadingCavaedium2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：6/8000 → 1.0；1/2000 → 0.0667+0.15=0.2167（±1e-3）；3/5000 → 0.2+0.375=0.575（±1e-3）；roof2800 漏、3000 不漏。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=openCount，B=coarseCount 另含 invalidCount，C=leakyCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（脚本 `/tmp/w605_check.py`，12 个显式路径，无 glob）

- L1 路径层：声明 12 条路径，去重后 12 条，missing=0、empty=0，重复路径数 0。
- L2 类型名层：跨三包 class / interface / enum / object 名去重比对，无跨包重名（重复类型名集合=[]）。
- L3 import 层：包内重复 import=0；违禁依赖（android / androidx / java.io / java.nio / 系统时钟 currentTimeMillis / nanoTime）forbidden_hits=0；自有包 import 全部指向本包子包，无跨 host 子包引用；org.junit 断言/测试注解在三个测试件各出现一次，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应——
  - A：fields=[clampedCount, eventTotal, idempotentCount, openCount, rejectedCount, successCount]，keys 同序同集。
  - B：fields=[clampedCount, coarseCount, eventTotal, idempotentCount, invalidCount, rejectedCount, successCount]，keys 同序同集。
  - C：fields=[clampedCount, eventTotal, idempotentCount, leakyCount, rejectedCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 Top 为闭合括号 `}`、`@Test`、`val h = XxxHost()` 等样板行，无大段业务代码复制；测试方法名类内无重复。

## 四、四闸末行原文（目录级口径）

- 闸1 依赖闸末行：`forbidden_import=0 forbidden_body_token=0 cross_host_import=0 app_pkg_import=0`。
- 闸2 占位闸末行：`ignore_total=0 placeholder_assertions=[]`（无 `@Ignore`，无 `assertTrue(true)` / `assertFalse(false)` / `assertEquals(0,0)` 占位断言）。
- 闸3 契约闸末行：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`（每包 ≥14，测试类名与 main Host 类名逐字对应）。
- 闸4 红线闸末行：`handwritten_override=[] minByOrNull_pair=0 Reset_paren=0`；`data object Reset` 不带括号，全单 `Event.Reset(` 命中 0 处，grep 命中的 `onReset()` 均为方法定义与分发分支调用。
- 脚本汇总：L1/L2/L3/L4/GATE3/GATE4 全部干净；真实红线（Stats 手写覆写、minByOrNull 返回 Pair、Reset 实例化带括号、跨包 import、平台依赖）命中均为 0。脚本末行：`GATE: PASS（四闸全过，五层查重无重复）`。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetCourt / SetAzurite / SetRoof）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再顺序拒绝、再有限性检查之后落 Failed）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：4200 / 6 / 3000 本身不判 open / coarse / leaky（严格大于或严格小于），测试各覆盖边界值不命中。
- 钳后值再判标志：标志判定基于钳后存储值；如 A 院深 600 先钳到 1000，1000>4200 不记 open，与参考件 ashened 口径一致。
- Failed 之后：任何事件只计 rejected、不改快照；B 的 NaN 校验先于顺序拒绝校验，非法输入不被误记为空态拒入。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径；钳到同一上/下界后再下发越界值走幂等早退（A walls 16→12、再 15→12 用例覆盖）。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats 类名用大写驼峰（如 `ShelfPeribolos2Host`），事件 / 标记 / 阶段用包名小写驼峰前缀（如 `Shelfperibolos2Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：54 条 @Test 未在本机执行，断言基准值已用公式复算，但运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfperibolos2/`、`/home/user/host-backup/inkbice3/`、`/home/user/host-backup/readingcavaedium2/`，各含三件 main；对应测试件在 `*-test/` 目录（`shelfperibolos2-test/`、`inkbice3-test/`、`readingcavaedium2-test/`）。
- 本报告同份备份：`/home/user/host-backup/写码-W605-批单-shelfperibolos2-inkbice3-readingcavaedium2-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 open、C 的 leaky 由第二字段决定；首字段刚设、第二字段仍为默认值时不得误判。已用 `courtSet` / `roofSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例；B 的 coarse 只由 grind 自身判定，不受此守卫影响。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现一次，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。

---

域: core/host/{shelfperibolos2,inkbice3,readingcavaedium2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W605 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0

# 写码 · W606 批单：shelfcrepidoma3 / inkindigo3 / readingscriptorium3（2026-12-07）

## 一、范围

- 任务编号：W606；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfcrepidoma3/`：台基层（crepidoma），按层数与基座厚算承托感、是否缺损。
- 包 B `core/src/main/java/io/legado/app/core/host/inkindigo3/`：靛蓝（indigo），按缸数与靛比算牛仔调、是否花斑。
- 包 C `core/src/main/java/io/legado/app/core/host/readingscriptorium3/`：缮写室（scriptorium），按案数与窗宽算明亮感、是否昏暗。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本，未做无参数 `git status`；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI），临时脚本写 /tmp，未删 index.lock，同时仅一个 python 进程。
- 行数：A 包 522 行（Model 75 / Host 219 / Stats 36 / Test 192）；B 包 532 行（Model 75 / Host 223 / Stats 39 / Test 195）；C 包 522 行（Model 75 / Host 219 / Stats 36 / Test 192）；合计 1576 行。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfcrepidoma3（Host：`ShelfCrepidoma3Host.kt`）

- 判据① courses 钳到 [1,8]，越界计 clamped：常量 `COURSES_MIN=1`（:28）、`COURSES_MAX=8`（:31）；落地 `onSetCourses`（:101）。
- 判据② plinthMm 钳到 [180,1000]，越界计 clamped；未设层数时 SetPlinth 拒入：常量 `PLINTH_MIN=180`（:34）、`PLINTH_MAX=1000`（:37）；落地 `onSetPlinth`（:127），顺序拒绝守卫在同函数前部（:132）。
- 判据③ footing = min(1, 层数/8×0.45 + 基座厚/1000×0.55)，钳到 [0,1]：`footingOf`（:167），权重 `WEIGHT_COURSES=0.45f`（:43）、`WEIGHT_PLINTH=0.55f`（:46），满量程 `COURSES_FULL=8f`（:49）、`PLINTH_FULL=1000f`（:52）。
- 判据④ plinthMm < 260 判 chipped（260 不判）：`chippedOf`（:175），阈值 `CHIPPED_BELOW=260`（:40）。
- 判据⑤ 同层数 / 同基座厚重复下发幂等，计 idempotent：`onSetCourses` 幂等早退（:109 区）、`onSetPlinth` 幂等早退（:139 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / chipped）/ Empty（未设层数）/ Failed：`refreshStage`（:188）。
- 类型名：`Crepidoma3Spec(courses: Int, plinthMm: Int)`、`Crepidoma3State(spec, footing: Float, chipped: Boolean)`、事件 `Shelfcrepidoma3Event.SetCourses(n:Int)/SetPlinth(mm:Int)/Reset`、标记 `ShelfCrepidoma3Mark{PLAIN,CLAMPED,CHIPPED,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ShelfCrepidoma3Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：8/1000 → 1.0；1/180 → 0.0563+0.099=0.1553（±1e-3，复算 0.15525）；4/590 → 0.225+0.3245=0.5495（±1e-3）；plinth240 缺、260 不缺。

### 包 B inkindigo3（Host：`InkIndigo3Host.kt`）

- 判据① vat 钳到 [0,22]，越界计 clamped：常量 `VAT_MIN=0`（:29）、`VAT_MAX=22`（:32）；落地 `onSetVat`（:99）。
- 判据② indigoRatio 钳到 [0,1]，非有限浮点进 Failed 计 invalid；未设缸数时 SetIndigo 拒入：常量 `INDIGO_MIN=0f`（:35）、`INDIGO_MAX=1f`（:38）；落地 `onSetIndigo`（:125），顺序拒绝守卫在同函数前部（:130），NaN/Inf 分支在（:134），invalid 计数在 `fail`（:212）。
- 判据③ denim = min(1, 缸数/22×0.65 + 靛比×0.35)，钳到 [0,1]：`denimOf`（:170），权重 `WEIGHT_VAT=0.65f`（:44）、`WEIGHT_INDIGO=0.35f`（:47），满量程 `VAT_FULL=22f`（:50）。
- 判据④ indigoRatio < 0.26f 判 uneven（0.26 不判）：`unevenOf`（:178），阈值 `UNEVEN_BELOW=0.26f`（:41）。
- 判据⑤ 同缸数 / 同靛比重复下发幂等；四态 Ready / Degraded（clamped / uneven）/ Empty（未设缸数）/ Failed：`refreshStage`（:191）。
- 类型名：`Indigo3Spec(vat: Int, indigoRatio: Float)`、`Indigo3State(spec, denim: Float, uneven: Boolean)`、事件 `Inkindigo3Event.SetVat(n:Int)/SetIndigo(v:Float)/Reset`、标记 `InkIndigo3Mark{PLAIN,CLAMPED,UNEVEN,IDEMPOTENT,REJECTED,INVALID}`、阶段 `InkIndigo3Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：22/1 → 1.0；0/0 → 0.0；11/0.5 → 0.325+0.175=0.5；indigo0.2 花、0.26 不花。

### 包 C readingscriptorium3（Host：`ReadingScriptorium3Host.kt`）

- 判据① desks 钳到 [2,12]，越界计 clamped：常量 `DESKS_MIN=2`（:28）、`DESKS_MAX=12`（:31）；落地 `onSetDesks`（:101）。
- 判据② windowMm 钳到 [600,3600]，越界计 clamped；未设案数时 SetWindow 拒入：常量 `WINDOW_MIN=600`（:34）、`WINDOW_MAX=3600`（:37）；落地 `onSetWindow`（:127），顺序拒绝守卫在同函数前部（:132）。
- 判据③ clarity = min(1, 案数/12×0.4 + 窗宽/3600×0.6)，钳到 [0,1]：`clarityOf`（:167），权重 `WEIGHT_DESKS=0.4f`（:43）、`WEIGHT_WINDOW=0.6f`（:46），满量程 `DESKS_FULL=12f`（:49）、`WINDOW_FULL=3600f`（:52）。
- 判据④ windowMm < 1000 判 dim（1000 不判）：`dimOf`（:175），阈值 `DIM_BELOW=1000`（:40）。
- 判据⑤ 同案数 / 同窗宽重复下发幂等：`onSetDesks` 幂等早退（:109 区）、`onSetWindow` 幂等早退（:139 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / dim）/ Empty（未设案数）/ Failed：`refreshStage`（:188）。
- 类型名：`Scriptorium3Spec(desks: Int, windowMm: Int)`、`Scriptorium3State(spec, clarity: Float, dim: Boolean)`、事件 `Readingscriptorium3Event.SetDesks(n:Int)/SetWindow(mm:Int)/Reset`、标记 `ReadingScriptorium3Mark{PLAIN,CLAMPED,DIM,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ReadingScriptorium3Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：12/3600 → 1.0；2/600 → 0.0667+0.1=0.1667（±1e-3，复算 0.166667）；6/2100 → 0.2+0.35=0.55；window900 暗、1000 不暗。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=chippedCount，B=unevenCount 另含 invalidCount，C=dimCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（脚本 `/tmp/w606_check.py`，12 个显式路径，无 glob）

- L1 路径层：declared=12、unique=12、missing=0、empty=0、dup_paths=0。
- L2 类型名层：per_pkg=7/7/7，跨三包 class / interface / enum / object 名去重比对，cross_dup=[]（无跨包重名）。
- L3 import 层：dup_import=0；forbidden_import=0、forbidden_body=0（android / androidx / java.io / java.nio / currentTimeMillis / nanoTime 均未命中）；cross_host=0（自有包 import 全部指向本包子包，无跨 host 子包引用）；app_pkg=0；org.junit import 三个测试件各 4 条，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应，match=True——
  - A：fields=[eventTotal, rejectedCount, clampedCount, chippedCount, idempotentCount, successCount]，keys 同序同集。
  - B：fields=[eventTotal, rejectedCount, invalidCount, clampedCount, unevenCount, idempotentCount, successCount]，keys 同序同集。
  - C：fields=[eventTotal, rejectedCount, clampedCount, dimCount, idempotentCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 cross_file_shared_lines=68，Top 为闭合括号 `}`(12)、`)`(9)、三包 `package ...` 声明行，无大段业务代码复制；测试方法名类内无重复（18/18/18，dup=0）。

## 四、四闸末行原文（目录级口径）

- 闸1 依赖闸末行：`forbidden_import=0 forbidden_body_token=0 cross_host_import=0 app_pkg_import=0`。
- 闸2 占位闸末行：`ignore_total=0 placeholder_assertions=[]`（无 `@Ignore`，无 `assertTrue(true)` / `assertFalse(false)` / `assertEquals(0,0)` 占位断言）。
- 闸3 契约闸末行：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`（每包 ≥14，测试类名与 main Host 类名逐字对应）。
- 闸4 红线闸末行：`handwritten_override=[] minByOrNull_pair=0 Reset_paren=0`；`data object Reset` 不带括号，全单 `Event.Reset(` 命中 0 处。
- 脚本汇总：L1/L2/L3/L4/GATE3/GATE4 全部干净；真实红线（Stats 手写覆写、minByOrNull 返回 Pair、Reset 实例化带括号、跨包 import、平台依赖）命中均为 0。脚本末行：`GATE: PASS（四闸全过，五层查重无重复）`。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetPlinth / SetIndigo / SetWindow）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再顺序拒绝、再有限性检查之后落 Failed）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：260 / 0.26 / 1000 本身不判 chipped / uneven / dim（严格小于），测试各覆盖边界值不命中。
- 钳后值再判标志：标志判定基于钳后存储值；A 基座厚 100 先钳到 180，180<260 仍记 chipped；C 窗宽 500 先钳到 600，600<1000 仍记 dim，测试各有专例。
- Failed 之后：任何事件只计 rejected、不改快照；B 的 NaN 校验位于顺序拒绝守卫之后，空态下发非法靛比先记 rejected，不误记 invalid。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径；钳到同一上/下界后再下发越界值走幂等早退。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats 类名用大写驼峰（如 `ShelfCrepidoma3Host`），事件 / 标记 / 阶段用包名小写驼峰前缀（如 `Shelfcrepidoma3Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：54 条 @Test 未在本机执行，断言基准值已用公式复算（0.15525 / 0.5495 / 0.5 / 0.166667 / 0.55），运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfcrepidoma3/`、`/home/user/host-backup/inkindigo3/`、`/home/user/host-backup/readingscriptorium3/`，各含三件 main；对应测试件在 `*-test/` 目录（`shelfcrepidoma3-test/`、`inkindigo3-test/`、`readingscriptorium3-test/`）。
- 本报告同份备份：`/home/user/host-backup/写码-W606-批单-shelfcrepidoma3-inkindigo3-readingscriptorium3-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 chipped、C 的 dim 由第二字段决定；首字段刚设、第二字段仍为默认值时不得误判。已用 `plinthSet` / `windowSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例；B 的 uneven 只由靛比自身判定，同设 `indigoSet` 守卫。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现 4 条，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。
- [观察] B 的 NaN/Inf 校验排在空态顺序拒绝之后：空态（vat 未设）下发非有限靛比按 rejected 收口，不进 Failed；该顺序与参考件 inkbice3 一致，CI 若要求非法输入优先判 invalid，需在接线侧先保证首字段已设。

---

域: core/host/{shelfcrepidoma3,inkindigo3,readingscriptorium3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W606 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0

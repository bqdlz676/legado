# 写码 · W603 批单：shelfprothyrum2 / inklogwood2 / readingthermae2（2026-12-07）

## 一、范围

- 任务编号：W603；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfprothyrum2/`：门廊（prothyrum），按柱数与雨棚宽算门庭感、是否光秃。
- 包 B `core/src/main/java/io/legado/app/core/host/inklogwood2/`：苏木（logwood），按木片与苏木红比算酒红调、是否浮粉。
- 包 C `core/src/main/java/io/legado/app/core/host/readingthermae2/`：浴场（thermae），按池数与厅宽算氤氲感、是否寒冷。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本，未做无参数 `git status`；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI）。
- 行数：A 包 509 行（Model 72 / Host 207 / Stats 35 / Test 195）；B 包 522 行（Model 72 / Host 211 / Stats 35 / Test 204）；C 包 509 行（Model 72 / Host 207 / Stats 35 / Test 195）；合计 1540 行。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfprothyrum2（Host：`ShelfProthyrum2Host.kt`）

- 判据① posts 钳到 [2,10]，越界计 clamped：常量 `POST_MIN=2`（:26）、`POST_MAX=10`（:29）；落地 `onSetPosts`（:96）。
- 判据② canopyMm 钳到 [300,1600]，越界计 clamped；未设柱数时 SetCanopy 拒入：常量 `CANOPY_MIN=300`（:32）、`CANOPY_MAX=1600`（:35）；落地 `onSetCanopy`（:120），顺序拒绝守卫在同函数前部。
- 判据③ portal = min(1, 柱数/10×0.45 + 雨棚宽/1600×0.55)，钳到 [0,1]：`portalOf`（:169），权重 `WEIGHT_POST=0.45f`（:41）、`WEIGHT_CANOPY=0.55f`（:44）。
- 判据④ canopyMm < 500 判 bare（500 不判）：`bareOf`（:177），阈值 `BARE_BELOW=500`（:38）。
- 判据⑤ 同柱数 / 同雨棚宽重复下发幂等，计 idempotent：`onSetPosts` 幂等早退（:105 区）、`onSetCanopy` 幂等早退（:128 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / bare）/ Empty（未设柱数）/ Failed：`refreshStage`（:179）。
- 类型名：`Prothyrum2Spec(posts: Int, canopyMm: Int)`、`Prothyrum2State(spec, portal: Float, bare: Boolean)`、事件 `Shelfprothyrum2Event.SetPosts(n:Int)/SetCanopy(mm:Int)/Reset`、标记 `Shelfprothyrum2Mark{PLAIN,CLAMPED,BARE,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Shelfprothyrum2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：10/1600 → 1.0；2/300 → 0.09+0.1031=0.1931（±1e-3）；6/950 → 0.27+0.3266=0.5966（±1e-3）；canopy450 光、500 不光。

### 包 B inklogwood2（Host：`InkLogwood2Host.kt`）

- 判据① chips 钳到 [0,16]，越界计 clamped：常量 `CHIPS_MIN=0`（:26）、`CHIPS_MAX=16`（:29）；落地 `onSetChips`（:96）。
- 判据② hematinRatio 钳到 [0,1]，越界计 clamped；未设木片时 SetHematin 拒入：常量 `HEM_MIN=0f`（:32）、`HEM_MAX=1f`（:35）；落地 `onSetHematin`（:120）。
- 判据③ maroon = min(1, 木片/16×0.6 + 红比×0.4)，钳到 [0,1]：`maroonOf`（:173），权重 `WEIGHT_CHIPS=0.6f`（:41）、`WEIGHT_HEM=0.4f`（:44）。
- 判据④ hematinRatio < 0.24 判 chalky（0.24 不判）：`chalkyOf`（:181），阈值 `CHALKY_BELOW=0.24f`（:38）。
- 判据⑤ 非有限浮点（NaN / ±Inf）落 Failed 计 INVALID：`onSetHematin` 内 `isNaN() || isInfinite()` 分支（:124–126）。
- 判据⑥ 同木片 / 同红比重复下发幂等；四态 Ready / Degraded / Empty / Failed：`refreshStage`（:183）。
- 类型名：`Logwood2Spec(chips: Int, hematinRatio: Float)`、`Logwood2State(spec, maroon: Float, chalky: Boolean)`、事件 `Inklogwood2Event.SetChips(n:Int)/SetHematin(v:Float)/Reset`、标记 `Inklogwood2Mark{PLAIN,CLAMPED,CHALKY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Inklogwood2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：16/1 → 1.0；0/0 → 0.0；8/0.5 → 0.3+0.2=0.5；hematin0.2 粉、0.24 不粉。

### 包 C readingthermae2（Host：`ReadingThermae2Host.kt`）

- 判据① pools 钳到 [2,8]，越界计 clamped：常量 `POOL_MIN=2`（:26）、`POOL_MAX=8`（:29）；落地 `onSetPools`（:96）。
- 判据② hallMm 钳到 [1500,7000]，越界计 clamped；未设池数时 SetHall 拒入：常量 `HALL_MIN=1500`（:32）、`HALL_MAX=7000`（:35）；落地 `onSetHall`（:120），顺序拒绝守卫在同函数前部。
- 判据③ steam = min(1, 池数/8×0.4 + 厅宽/7000×0.6)，钳到 [0,1]：`steamOf`（:169），权重 `WEIGHT_POOL=0.4f`（:41）、`WEIGHT_HALL=0.6f`（:44）。
- 判据④ hallMm < 2200 判 chilly（2200 不判）：`chillyOf`（:177），阈值 `CHILLY_BELOW=2200`（:38）。
- 判据⑤ 同池数 / 同厅宽重复下发幂等：`onSetPools` 幂等早退（:105 区）、`onSetHall` 幂等早退（:128 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / chilly）/ Empty（未设池数）/ Failed：`refreshStage`（:179）。
- 类型名：`Thermae2Spec(pools: Int, hallMm: Int)`、`Thermae2State(spec, steam: Float, chilly: Boolean)`、事件 `Readingthermae2Event.SetPools(n:Int)/SetHall(mm:Int)/Reset`、标记 `Readingthermae2Mark{PLAIN,CLAMPED,CHILLY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `Readingthermae2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：8/7000 → 1.0；2/1500 → 0.1+0.1286=0.2286（±1e-3）；5/4250 → 0.25+0.3643=0.6143（±1e-3）；hall2000 冷、2200 不冷。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=bareCount，B=chalkyCount，C=chillyCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（脚本 `/tmp/w603_gate.sh`，12 个显式路径，无 glob）

- L1 路径层：声明 12 条路径，去重后 12 条，missing=0、empty=0，重复路径数 0。
- L2 类型名层：跨三包 class / interface / enum / object 名去重比对，无跨包重名（`cross_package_dup_names=[]`）。
- L3 import 层：import_lines=48，包内重复 import=0；违禁依赖（android / androidx / java.io / java.nio / 系统时钟）forbidden_hits=0；自有包 import 36 条全部指向本包子包，无跨 host 子包引用；org.junit 断言/测试注解在三个测试件各出现一次，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应——
  - A：fields=[bareCount, clampedCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
  - B：fields=[chalkyCount, clampedCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
  - C：fields=[chillyCount, clampedCount, eventTotal, idempotentCount, rejectedCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 Top 为闭合括号 `}`、`)`、`package` 声明、`) {` 等样板行，无大段业务代码复制。

## 四、四闸末行原文（目录级口径）

- 闸1 路径闸末行：`L1 files_declared=12 unique_paths=12 missing=0 empty=0`。
- 闸2 依赖闸末行：`L3 import_lines=48 duplicate_import_in_file=0 forbidden_hits=0 non_junit_non_stdlib=36`（36 条均为同包显式 import，已逐条核对非跨包）。
- 闸3 契约闸末行：`GATE3 test_total=55 ignore_total=0 placeholder_assertions=[]`（闸内 @Test 数 18 / 19 / 18，@Ignore 全 0，无 junit `fail(` / `assertTrue(true)` / `assertFalse(false)` 占位断言）。
- 闸4 红线闸末行：`GATE4 minByOrNull=0 handwritten_override=[] reset_paren=[]`（Stats 无手写 copy/equals/hashCode/toString；`Reset` 数据对象无括号，命中行均为 `onReset()` 方法定义与 `is ...Reset ->` 分支，非 `Reset()` 实例化）。
- 脚本汇总末行：`GATE_DONE bad=0`。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetCanopy / SetHematin / SetHall）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再有限性检查、再顺序拒绝）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：500 / 0.24 / 2200 本身不判 bare / chalky / chilly（严格小于），测试各覆盖边界值不命中。
- 钳后值再判标志：如 A canopy=200 先钳到 300，300<500 仍记 bare；标志判定基于钳后存储值，与参考件 ashened 口径一致。
- Failed 之后：任何事件只计 rejected、不改快照；NaN 校验先于顺序拒绝校验，非法输入不被误记为空态拒入。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats 类名用大写驼峰（如 `ShelfProthyrum2Host`），事件 / 标记 / 阶段用包名小写驼峰前缀（如 `Shelfprothyrum2Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：55 条 @Test 未在本机执行，断言基准值已用公式复算，但运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfprothyrum2/`、`/home/user/host-backup/inklogwood2/`、`/home/user/host-backup/readingthermae2/`，各含三件 main；对应测试件在 `*-test/` 目录（`shelfprothyrum2-test/`、`inklogwood2-test/`、`readingthermae2-test/`）。
- 本报告同份备份：`/home/user/host-backup/写码-W603-批单-shelfprothyrum2-inklogwood2-readingthermae2-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 bare、C 的 chilly（B 的 chalky 同理）由第二字段决定；首字段刚设、第二字段仍为默认 0 时不得误判。已用 `canopySet` / `hallSet` / `hematinSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现一次，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。

---

域: core/host/{shelfprothyrum2,inklogwood2,readingthermae2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W603 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0

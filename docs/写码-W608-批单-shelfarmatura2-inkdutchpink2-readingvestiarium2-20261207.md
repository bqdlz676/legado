# 写码 · W608 批单：shelfarmatura2 / inkdutchpink2 / readingvestiarium2（2026-12-07）

## 一、范围

- 任务编号：W608；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfarmatura2/`：托臂（armatura），按托石数与柱头厚算支撑感、是否开裂。
- 包 B `core/src/main/java/io/legado/app/core/host/inkdutchpink2/`：荷兰粉（dutch pink），按粉份与色淀比算玫粉调、是否粗糙。
- 包 C `core/src/main/java/io/legado/app/core/host/readingvestiarium2/`：衣帽间（vestiarium），按挂钩数与长凳宽算收纳感、是否拥挤。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本，未做无参数 `git status`；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI），临时脚本写 /tmp，未删 index.lock，同时仅一个 python 进程。
- 行数：A 包 555 行（Model 72 / Host 252 / Stats 35 / Test 196）；B 包 546 行（Model 72 / Host 250 / Stats 35 / Test 189）；C 包 555 行（Model 72 / Host 252 / Stats 35 / Test 196）；合计 1656 行。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfarmatura2（Host：`ShelfArmatura2Host.kt`）

- 判据① corbels 钳到 [2, 10]，越界计 clamped：常量 `CORBELS_MIN=2`（:26）、`CORBELS_MAX=10`（:29）；落地 `onSetCorbels`（:111）。
- 判据② capitalMm 钳到 [80, 420]，越界计 clamped；未设托石数时 SetCapital 拒入：常量 `CAPITAL_MIN=80`（:32）、`CAPITAL_MAX=420`（:35）；落地 `onSetCapital`（:145），顺序拒绝守卫在同函数前部（:150）。
- 判据③ brace = min(1, 托石/10×0.5 + 柱头厚/420×0.5)，钳到 [0,1]：`recompute`（:184），权重 `WEIGHT_CORBELS=0.5f`（:41）、`WEIGHT_CAPITAL=0.5f`（:44），满量程 `CORBELS_NORM=10f`（:47）、`CAPITAL_NORM=420f`（:50）。
- 判据④ capitalMm < 130mm 判 cracked（130 不判）：`recompute` 内 `cracked = capital < CRACK_BELOW`（:200），阈值 `CRACK_BELOW=130`（:38）。
- 判据⑤ 同托石数 / 同柱头厚重复下发幂等，计 idempotent：`onSetCorbels` 幂等早退（:118 区）、`onSetCapital` 幂等早退（:156 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / cracked）/ Empty（未设托石数）/ Failed：`refreshStage`（:217）。
- 类型名：`Armatura2Spec(corbels: Int, capitalMm: Int)`、`Armatura2State(spec, brace: Float, cracked: Boolean)`、事件 `Shelfarmatura2Event.SetCorbels(n:Int)/SetCapital(mm:Int)/Reset`、标记 `ShelfArmatura2Mark{PLAIN,CLAMPED,CRACKED,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ShelfArmatura2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：10/420 → 1.0；2/80 → 0.1+0.0952=0.1952（±1e-3，复算 0.195238）；5/250 → 0.25+0.2976=0.5476（±1e-3，复算 0.547619）；capital120 裂、130 不裂。

### 包 B inkdutchpink2（Host：`InkDutchpink2Host.kt`）

- 判据① powder 钳到 [0, 17]，越界计 clamped：常量 `POWDER_MIN=0`（:27）、`POWDER_MAX=17`（:30）；落地 `onSetPowder`（:109）。
- 判据② lakesRatio 钳到 [0, 1]，非有限浮点进 Failed 计 INVALID；未设粉份时 SetLakes 拒入：常量 `LAKES_MIN=0f`（:33）、`LAKES_MAX=1f`（:36）；落地 `onSetLakes`（:143），NaN/Inf 分支在（:147），顺序拒绝守卫在（:152）。
- 判据③ rose = min(1, 粉份/17×0.6 + 色淀比×0.4)，钳到 [0,1]：`recompute`（:186），权重 `WEIGHT_POWDER=0.6f`（:42）、`WEIGHT_LAKES=0.4f`（:45），满量程 `POWDER_NORM=17f`（:48）。
- 判据④ lakesRatio < 0.22f 判 gritty（0.22 不判）：`recompute` 内 `gritty = lakes < GRITTY_BELOW`（:202），阈值 `GRITTY_BELOW=0.22f`（:39）。
- 判据⑤ 同粉份 / 同色淀比重复下发幂等；四态 Ready / Degraded（clamped / gritty）/ Empty（未设粉份）/ Failed：`refreshStage`（:219）。
- 类型名：`Dutchpink2Spec(powder: Int, lakesRatio: Float)`、`Dutchpink2State(spec, rose: Float, gritty: Boolean)`、事件 `Inkdutchpink2Event.SetPowder(n:Int)/SetLakes(v:Float)/Reset`、标记 `InkDutchpink2Mark{PLAIN,CLAMPED,GRITTY,IDEMPOTENT,REJECTED,INVALID}`、阶段 `InkDutchpink2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：17/1 → 1.0；0/0 → 0.0；8/0.5 → 0.2824+0.2=0.4824（±1e-3，复算 0.482353）；lakes0.18 粗、0.22 不粗。

### 包 C readingvestiarium2（Host：`ReadingVestiarium2Host.kt`）

- 判据① pegs 钳到 [4, 24]，越界计 clamped：常量 `PEGS_MIN=4`（:26）、`PEGS_MAX=24`（:29）；落地 `onSetPegs`（:111）。
- 判据② benchMm 钳到 [400, 2200]，越界计 clamped；未设挂钩数时 SetBench 拒入：常量 `BENCH_MIN=400`（:32）、`BENCH_MAX=2200`（:35）；落地 `onSetBench`（:145），顺序拒绝守卫在同函数前部（:150）。
- 判据③ wardrobe = min(1, 挂钩/24×0.45 + 长凳宽/2200×0.55)，钳到 [0,1]：`recompute`（:184），权重 `WEIGHT_PEGS=0.45f`（:41）、`WEIGHT_BENCH=0.55f`（:44），满量程 `PEGS_NORM=24f`（:47）、`BENCH_NORM=2200f`（:50）。
- 判据④ benchMm < 700mm 判 cluttered（700 不判）：`recompute` 内 `cluttered = bench < CLUTTER_BELOW`（:200），阈值 `CLUTTER_BELOW=700`（:38）。
- 判据⑤ 同挂钩数 / 同长凳宽重复下发幂等：`onSetPegs` 幂等早退（:119 区）、`onSetBench` 幂等早退（:158 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / cluttered）/ Empty（未设挂钩数）/ Failed：`refreshStage`（:217）。
- 类型名：`Vestiarium2Spec(pegs: Int, benchMm: Int)`、`Vestiarium2State(spec, wardrobe: Float, cluttered: Boolean)`、事件 `Readingvestiarium2Event.SetPegs(n:Int)/SetBench(mm:Int)/Reset`、标记 `ReadingVestiarium2Mark{PLAIN,CLAMPED,CLUTTERED,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ReadingVestiarium2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：24/2200 → 1.0；4/400 → 0.075+0.1=0.175（±1e-3，复算 0.175）；12/1100 → 0.225+0.275=0.5（±1e-3，复算 0.5）；bench600 乱、700 不乱。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=crackedCount，B=grittyCount，C=clutteredCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（命令 `python3 /tmp/w608_check.py`，12 个显式路径，无 glob；目录级口径，全仓口径留 CI）

- L1 路径层：declared=12、unique=12、missing=0、empty=0、dup_paths=0。
- L2 类型名层：三包七件套（Spec / State / Event / Mark / Stage / Stats + Host）全部就位，missing=[]；事件嵌套 data class 各 2 个；跨三包 class / interface / enum / object 名去重比对，cross_dup=[]（无跨包重名）。
- L3 import 层：forbidden_import=0、forbidden_body_token=0（android / androidx / java.io / java.nio / currentTimeMillis / nanoTime / SystemClock 均未命中）；cross_host_import=0（自有包 import 全部指向本包子包，无跨 host 子包引用）；app_pkg_import=0；org.junit import 三个测试件各 4 条，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应，match=True——
  - A：fields=[eventTotal, rejectedCount, clampedCount, crackedCount, idempotentCount, successCount]，keys 同序同集。
  - B：fields=[eventTotal, rejectedCount, clampedCount, grittyCount, idempotentCount, successCount]，keys 同序同集。
  - C：fields=[eventTotal, rejectedCount, clampedCount, clutteredCount, idempotentCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 cross_file_shared_lines=91，Top 为闭合括号 `}`(12)、`/**`(12)、`*/`(12)、`*`(9)、`)`(9)、`package io.legado.app.core.h…`(4) 等结构行，无大段业务公式复制；测试方法名类内无重复（18/18/18，dup=0）。

## 四、四闸末行原文（目录级口径）

- 闸1 依赖闸末行：`forbidden_import=0 forbidden_body_token=0 cross_host_import=0 app_pkg_import=0`。
- 闸2 占位闸末行：`ignore_total=0 placeholder_assertions=[]`（无 `@Ignore`，无 `assertTrue(true)` / `assertFalse(false)` / `assertEquals(0,0)` 占位断言）。
- 闸3 契约闸末行：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`（每包 ≥14，测试类名与 main Host 类名逐字对应）。
- 闸4 红线闸末行：`handwritten_override=[] minByOrNull_pair=0 Reset_paren=0`；`data object Reset` 不带括号，全单 `Event.Reset(` 命中 0 处。
- 脚本汇总：L1/L2/L3/L4/GATE3/GATE4 全部干净；真实红线（Stats 手写覆写、minByOrNull 返回 Pair、Reset 实例化带括号、跨包 import、平台依赖）命中均为 0。脚本末行：`GATE: PASS（四闸全过，五层查重无重复）`。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetCapital / SetLakes / SetBench）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再有限性检查、再空态顺序拒绝之后落 Failed）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：130mm / 0.22f / 700mm 本身不判 cracked / gritty / cluttered（严格小于），测试各覆盖边界值不命中。
- 钳后值再判标志：标志判定基于钳后存储值；A 柱头厚 50 先钳到 80，80<130 仍记 cracked；C 长凳宽 200 先钳到 400，400<700 仍记 cluttered，测试各有专例。
- Failed 之后：任何事件只计 rejected、不改快照；B 的 NaN 校验位于空态顺序拒绝守卫之前，空态下发非法色淀比按 Failed 收口（不进 rejected），与参考件 inkchromegreen4 一致。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径；钳到同一上/下界后再下发越界值走幂等早退。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats / Mark / Stage 类名用大写驼峰（如 `ShelfArmatura2Host`），事件用包名小写驼峰前缀（如 `Shelfarmatura2Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：54 条 @Test 未在本机执行，断言基准值已用公式复算（0.195238 / 0.547619 / 0.482353 / 0.175 / 0.5），运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfarmatura2/`、`/home/user/host-backup/inkdutchpink2/`、`/home/user/host-backup/readingvestiarium2/`，各含三件 main；对应测试件在 `*-test/` 目录（`shelfarmatura2-test/`、`inkdutchpink2-test/`、`readingvestiarium2-test/`）。
- 本报告同份备份：`/home/user/host-backup/写码-W608-批单-shelfarmatura2-inkdutchpink2-readingvestiarium2-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 cracked、C 的 cluttered 由第二字段决定；首字段刚设、第二字段仍为默认值时不得误判。已用 `capitalSet` / `benchSet` / `lakesSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例；B 的 gritty 只由色淀比自身判定，同设 `lakesSet` 守卫。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现 4 条，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。
- [观察] B 的 NaN/Inf 校验排在空态顺序拒绝之前：空态（powder 未设）下发非有限色淀比按 Failed 收口，不记 rejected；该顺序与参考件 inkchromegreen4 一致，CI 若要求非法输入优先判 invalid 以外的口径，需在接线侧先保证首字段已设。
- [复算] 派单基准值已逐条用公式复算：A 0.1952 / 0.5476、B 0.4824、C 0.175 / 0.5 与单测断言容差 1e-3 内一致，无口径差异留痕。

---

域: core/host/{shelfarmatura2,inkdutchpink2,readingvestiarium2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W608 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0

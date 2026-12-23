# 写码 · W607 批单：shelfvitta2 / inkchromegreen4 / readingbasilica3（2026-12-07）

## 一、范围

- 任务编号：W607；分支 `wip/q549-q553-20261129`；纯 JVM 内核，三包互不 import，仅用 kotlin 标准库 + org.junit。
- 新建 12 个文件（三包 × Model / Host / Stats + 每包一个 HostTest），未改动既有任何文件；避让 core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfvitta2/`：束带饰（vitta），按束数与带宽算匝感、是否散边。
- 包 B `core/src/main/java/io/legado/app/core/host/inkchromegreen4/`：铬绿（chrome green），按氧化份与铬比算墨绿调、是否花斑。
- 包 C `core/src/main/java/io/legado/app/core/host/readingbasilica3/`：巴西利卡（basilica），按后殿数与中殿宽算行进感、是否低矮。
- 环境事实：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 均未执行），未执行任何 git 写命令，未跑全仓 lint 主脚本，未做无参数 `git status`；四闸脚本只扫本单 12 个显式路径（目录级口径，全仓口径留 CI），临时脚本写 /tmp，未删 index.lock，同时仅一个 python 进程。
- 行数：A 包 551 行（Model 72 / Host 248 / Stats 35 / Test 196）；B 包 550 行（Model 75 / Host 250 / Stats 36 / Test 189）；C 包 551 行（Model 72 / Host 248 / Stats 35 / Test 196）；合计 1652 行。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfvitta2（Host：`ShelfVitta2Host.kt`）

- 判据① bands 钳到 [1,7]，越界计 clamped：常量 `BANDS_MIN=1`（:26）、`BANDS_MAX=7`（:29）；落地 `onSetBands`（:111）。
- 判据② ribbonMm 钳到 [10,70]，越界计 clamped；未设束数时 SetRibbon 拒入：常量 `RIBBON_MIN=10`（:32）、`RIBBON_MAX=70`（:35）；落地 `onSetRibbon`（:145），顺序拒绝守卫在同函数前部（:150）。
- 判据③ fillet = min(1, 束数/7×0.45 + 带宽/70×0.55)，钳到 [0,1]：`recompute`（:184），权重 `WEIGHT_BANDS=0.45f`（:41）、`WEIGHT_RIBBON=0.55f`（:44），满量程 `BANDS_NORM=7f`（:47）、`RIBBON_NORM=70f`（:50）。
- 判据④ ribbonMm < 20mm 判 frayed（20 不判）：`recompute` 内 `frayed = ribbon < FRAYED_BELOW`（:203），阈值 `FRAYED_BELOW=20`（:38）。
- 判据⑤ 同束数 / 同带宽重复下发幂等，计 idempotent：`onSetBands` 幂等早退（:119 区）、`onSetRibbon` 幂等早退（:158 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / frayed）/ Empty（未设束数）/ Failed：`refreshStage`（:217）。
- 类型名：`Vitta2Spec(bands: Int, ribbonMm: Int)`、`Vitta2State(spec, fillet: Float, frayed: Boolean)`、事件 `Shelfvitta2Event.SetBands(n:Int)/SetRibbon(mm:Int)/Reset`、标记 `ShelfVitta2Mark{PLAIN,CLAMPED,FRAYED,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ShelfVitta2Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：7/70 → 1.0；1/10 → 0.0643+0.0786=0.1429（±1e-3，复算 0.142857）；4/40 → 0.2571+0.3143=0.5714（±1e-3，复算 0.571429）；ribbon16 散、20 不散。

### 包 B inkchromegreen4（Host：`InkChromegreen4Host.kt`）

- 判据① oxide 钳到 [0,19]，越界计 clamped：常量 `OXIDE_MIN=0`（:27）、`OXIDE_MAX=19`（:30）；落地 `onSetOxide`（:109）。
- 判据② chromeRatio 钳到 [0,1]，非有限浮点进 Failed 计 invalid；未设氧化份时 SetChrome 拒入：常量 `CHROME_MIN=0f`（:33）、`CHROME_MAX=1f`（:36）；落地 `onSetChrome`（:143），NaN/Inf 分支在（:147），顺序拒绝守卫在（:152），invalid 计数在 `fail`（:236）。
- 判据③ bottle = min(1, 氧化份/19×0.6 + 铬比×0.4)，钳到 [0,1]：`recompute`（:186），权重 `WEIGHT_OXIDE=0.6f`（:42）、`WEIGHT_CHROME=0.4f`（:45），满量程 `OXIDE_NORM=19f`（:48）。
- 判据④ chromeRatio > 0.86f 判 speckled（0.86 不判）：`recompute` 内 `speckled = chrome > SPECKLED_ABOVE`（:204），阈值 `SPECKLED_ABOVE=0.86f`（:39）。
- 判据⑤ 同氧化份 / 同铬比重复下发幂等；四态 Ready / Degraded（clamped / speckled）/ Empty（未设氧化份）/ Failed：`refreshStage`（:219）。
- 类型名：`Chromegreen4Spec(oxide: Int, chromeRatio: Float)`、`Chromegreen4State(spec, bottle: Float, speckled: Boolean)`、事件 `Inkchromegreen4Event.SetOxide(n:Int)/SetChrome(v:Float)/Reset`、标记 `InkChromegreen4Mark{PLAIN,CLAMPED,SPECKLED,IDEMPOTENT,REJECTED,INVALID}`、阶段 `InkChromegreen4Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：19/1 → 1.0；0/0 → 0.0；8/0.5 → 0.2526+0.2=0.4526（±1e-3，复算 0.452632；9.5 非整入参未采用，19/2 非整亦未采用）；chrome0.9 斑、0.86 不斑。

### 包 C readingbasilica3（Host：`ReadingBasilica3Host.kt`）

- 判据① apses 钳到 [0,3]，越界计 clamped：常量 `APSES_MIN=0`（:26）、`APSES_MAX=3`（:29）；落地 `onSetApses`（:111）。
- 判据② naveMm 钳到 [8000,26000]，越界计 clamped；未设后殿数时 SetNave 拒入：常量 `NAVE_MIN=8000`（:32）、`NAVE_MAX=26000`（:35）；落地 `onSetNave`（:145），顺序拒绝守卫在同函数前部（:150）。
- 判据③ processional = min(1, 后殿/3×0.3 + 中殿宽/26000×0.7)，钳到 [0,1]：`recompute`（:184），权重 `WEIGHT_APSES=0.3f`（:41）、`WEIGHT_NAVE=0.7f`（:44），满量程 `APSES_NORM=3f`（:47）、`NAVE_NORM=26000f`（:50）。
- 判据④ naveMm < 11000mm 判 low（11000 不判）：`recompute` 内 `low = nave < LOW_BELOW`（:203），阈值 `LOW_BELOW=11000`（:38）。
- 判据⑤ 同后殿数 / 同中殿宽重复下发幂等：`onSetApses` 幂等早退（:119 区）、`onSetNave` 幂等早退（:158 区）。
- 判据⑥ 四态 Ready / Degraded（clamped / low）/ Empty（未设后殿数）/ Failed：`refreshStage`（:217）。
- 类型名：`Basilica3Spec(apses: Int, naveMm: Int)`、`Basilica3State(spec, processional: Float, low: Boolean)`、事件 `Readingbasilica3Event.SetApses(n:Int)/SetNave(mm:Int)/Reset`、标记 `ReadingBasilica3Mark{PLAIN,CLAMPED,LOW,IDEMPOTENT,REJECTED,INVALID}`、阶段 `ReadingBasilica3Stage{Ready,Degraded,Empty,Failed}`。
- 断言基准（公式复算一致，无差异）：3/26000 → 1.0；0/8000 → 0+0.2154=0.2154（±1e-3，复算 0.215385）；1/17000 → 0.1+0.4577=0.5577（±1e-3，复算 0.557692）；nave10000 低、11000 不低。

### 统计契约

- 三包 Stats 均为 data class，含 `snapshot(): Map<String,Int>` 与 `companion object { val Empty: XxxStats = XxxStats() }`；统计键统一为 eventTotal / rejectedCount / clampedCount / <flag>Count / idempotentCount / successCount（A=frayedCount，B=speckledCount，C=lowCount）。
- 钳制计数只在成功路径记一次；幂等早退路径不计 clamped、不计 success。

## 三、查重五层（脚本 `/tmp/w607_check.py`，12 个显式路径，无 glob）

- L1 路径层：declared=12、unique=12、missing=0、empty=0、dup_paths=0。
- L2 类型名层：per_pkg=6/6/6（Spec / State / Event / Mark / Stage + Stats，Host 为裸 `class` 未计入本正则）；跨三包 class / interface / enum / object 名去重比对，cross_dup=[]（无跨包重名）。
- L3 import 层：forbidden_import=0、forbidden_body_token=0（android / androidx / java.io / java.nio / currentTimeMillis / nanoTime / SystemClock 均未命中）；cross_host_import=0（自有包 import 全部指向本包子包，无跨 host 子包引用）；app_pkg_import=0；org.junit import 三个测试件各 4 条，属跨文件同构重复，非包内重复。
- L4 统计键层：三包字段集合与 snapshot 键集合一一对应，match=True——
  - A：fields=[eventTotal, rejectedCount, clampedCount, frayedCount, idempotentCount, successCount]，keys 同序同集。
  - B：fields=[eventTotal, rejectedCount, clampedCount, speckledCount, idempotentCount, successCount]，keys 同序同集。
  - C：fields=[eventTotal, rejectedCount, clampedCount, lowCount, idempotentCount, successCount]，keys 同序同集。
- L5 文本层：跨文件重复非空非注释非 import 行 cross_file_shared_lines=89，Top 为闭合括号 `}`(154)、`@Test`(54)、`return publish()`(18)、各包 Host 实例化行、`degraded = true`(12)、`recompute()`(6) 等结构行，无大段业务公式复制；测试方法名类内无重复（18/18/18，dup=0）。

## 四、四闸末行原文（目录级口径）

- 闸1 依赖闸末行：`forbidden_import=0 forbidden_body_token=0 cross_host_import=0 app_pkg_import=0`。
- 闸2 占位闸末行：`ignore_total=0 placeholder_assertions=[]`（无 `@Ignore`，无 `assertTrue(true)` / `assertFalse(false)` / `assertEquals(0,0)` 占位断言）。
- 闸3 契约闸末行：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`（每包 ≥14，测试类名与 main Host 类名逐字对应）。
- 闸4 红线闸末行：`handwritten_override=[] minByOrNull_pair=0 Reset_paren=0`；`data object Reset` 不带括号，全单 `Event.Reset(` 命中 0 处。
- 脚本汇总：L1/L2/L3/L4/GATE3/GATE4 全部干净；真实红线（Stats 手写覆写、minByOrNull 返回 Pair、Reset 实例化带括号、跨包 import、平台依赖）命中均为 0。脚本末行：`GATE: PASS（四闸全过，五层查重无重复）`。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响

- Reset 只清运行态（已设守卫位、degraded、reason、stage 回 Empty），累计 stats 不清零；与参考件口径一致，避免复位后打点断档。
- Empty 态下第二字段 setter（SetRibbon / SetChrome / SetNave）一律拒入并计 rejected，不写默认值、不触发标志判定。
- Degraded 为粘性态：一旦发生 clamped 或标志命中，后续常规事件不自动回 Ready，须 Reset 才清。

### 三阶影响

- 后续壳层接事件流时，`stats.snapshot()` 键名稳定，可直接做观测打点；三包同构便于批量接线。
- B 的 NaN/Inf 校验模式（先 Failed 检查、再有限性检查、再空态顺序拒绝之后落 Failed）可作为后续含 Float 入参 host 件的复用范式。

### 反例边界（≥3）

- 阈值等号边界：20mm / 0.86 / 11000mm 本身不判 frayed / speckled / low（严格小于 / 严格大于），测试各覆盖边界值不命中。
- 钳后值再判标志：标志判定基于钳后存储值；A 带宽 5 先钳到 10，10<20 仍记 frayed；C 中殿宽 4000 先钳到 8000，8000<11000 仍记 low，测试各有专例。
- Failed 之后：任何事件只计 rejected、不改快照；B 的 NaN 校验位于空态顺序拒绝守卫之前，空态下发非法铬比按 Failed 收口（不进 rejected），与参考件 inkchromegreen3 一致。
- 幂等边界：同值重复下发计 idempotent，successCount 不增、状态快照不变；不同值越界走钳制路径；钳到同一上/下界后再下发越界值走幂等早退。

### 认知成本

- 三包结构同构：Spec / State / Event / Mark / Stage / Host / Stats 七件套，新接手工程师读懂一件即可类推另两件；判据常量集中在 Host 的 private companion object，判定函数名与判据序号对应。
- 命名双轨：Host / Stats / Mark / Stage 类名用大写驼峰（如 `ShelfVitta2Host`），事件用包名小写驼峰前缀（如 `Shelfvitta2Event`），与既有 2 后缀兄弟包保持一致；接手时需注意这一既有约定，勿强行统一。

## 六、未验证项

- 编译未验证：本单禁本地编译，Kotlin 编译与类型检查只走云端 CI（green-next）。
- 单测未验证：54 条 @Test 未在本机执行，断言基准值已用公式复算（0.142857 / 0.571429 / 0.452632 / 0.215385 / 0.557692），运行期红绿待 CI。
- 全仓查重未做：四闸仅扫本单 12 个显式路径；全仓符号撞名、全仓 lint 口径留 CI。

## 七、交接

- 后续动作：云端 CI 跑 core 模块单测；若变红，先核钳制区间、阈值等号、Float/Double 混算三处高频坑。
- 备份位置：`/home/user/host-backup/shelfvitta2/`、`/home/user/host-backup/inkchromegreen4/`、`/home/user/host-backup/readingbasilica3/`，各含三件 main；对应测试件在 `*-test/` 目录（`shelfvitta2-test/`、`inkchromegreen4-test/`、`readingbasilica3-test/`）。
- 本报告同份备份：`/home/user/host-backup/写码-W607-批单-shelfvitta2-inkchromegreen4-readingbasilica3-20261207.md`。

## 八、新发现问题

- [已规避] W586 从属判定二阶教训复现风险：A 的 frayed、C 的 low 由第二字段决定；首字段刚设、第二字段仍为默认值时不得误判。已用 `ribbonSet` / `naveSet` 守卫，标志判读只在对应 setter 成功后回读，测试专列「首字段 alone 不命中标志」用例；B 的 speckled 只由铬比自身判定，同设 `chromeSet` 守卫。
- [留痕] A / C 的 Failed / INVALID 分支在当前 Int 入参下不可达：Host 保留私有 `fail()` 助手与 INVALID 枚举动作为三包契约对称；若 CI 将 unused private 告警升级为编译错误，后续需接入浮点入参或移除该私有方法，本单不擅自删。
- [观察] L3 查重列出的 org.junit 断言 import 在三个测试件各出现 4 条，是跨文件同构重复而非包内重复 import；自有包 import 已逐条核对无跨 host 包引用。
- [口径] 钳制计数只在成功路径记一次；幂等早退不累计 clamped / success，避免重复下发造成计数虚高。
- [观察] B 的 NaN/Inf 校验排在空态顺序拒绝之前：空态（oxide 未设）下发非有限铬比按 Failed 收口，不记 rejected；该顺序与参考件 inkchromegreen3 一致，CI 若要求非法输入优先判 invalid 以外的口径，需在接线侧先保证首字段已设。
- [复算] 派单基准值已逐条用公式复算：A 0.1429 / 0.5714、B 0.4526、C 0.2154 / 0.5577 与单测断言容差 1e-3 内一致，无口径差异留痕。

---

域: core/host/{shelfvitta2,inkchromegreen4,readingbasilica3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W607 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0

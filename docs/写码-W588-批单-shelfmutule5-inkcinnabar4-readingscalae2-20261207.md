# 写码批单 W-588：shelfmutule5 / inkcinnabar4 / readingscalae2

- 派单编号：W-588
- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 交付形态：纯 JVM，仅 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，不引 core/host 其他包。

## 一、范围

本单新建 3 个 host 子包，每包 4 件（Model / Host / Stats / HostTest），合计 12 文件、1575 行、45 条 `@Test`。

- 包 A `core/src/main/java/io/legado/app/core/host/shelfmutule5/`
  - `Shelfmutule5Model.kt`（Mutule5Spec / Mutule5State / Shelfmutule5Event / Shelfmutule5Mark / Shelfmutule5Stage）
  - `Shelfmutule5Host.kt`（Shelfmutule5Host）
  - `Shelfmutule5Stats.kt`（Shelfmutule5Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfmutule5/Shelfmutule5HostTest.kt`（14 条）
- 包 B `core/src/main/java/io/legado/app/core/host/inkcinnabar4/`
  - `Inkcinnabar4Model.kt`（Cinnabar4Spec / Cinnabar4State / Inkcinnabar4Event / Inkcinnabar4Mark / Inkcinnabar4Stage）
  - `Inkcinnabar4Host.kt`（Inkcinnabar4Host）
  - `Inkcinnabar4Stats.kt`（Inkcinnabar4Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkcinnabar4/Inkcinnabar4HostTest.kt`（17 条）
- 包 C `core/src/main/java/io/legado/app/core/host/readingscalae2/`
  - `Readingscalae2Model.kt`（Scalae2Spec / Scalae2State / Readingscalae2Event / Readingscalae2Mark / Readingscalae2Stage）
  - `Readingscalae2Host.kt`（Readingscalae2Host）
  - `Readingscalae2Stats.kt`（Readingscalae2Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingscalae2/Readingscalae2HostTest.kt`（14 条）

避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfmutule5（檐底托块：浮雕感 / 是否拥挤）

- 判据① blockMm 钳 [20, 140]，越界计 clamped：常量 `Shelfmutule5Host.kt:26`（BLOCK_MIN）、`:29`（BLOCK_MAX）；钳制发生在 `onSetBlock` `:120`。
- 判据② guttae 钳 [3, 18]，越界计 clamped：常量 `:38`（GUTTAE_MIN）、`:41`（GUTTAE_MAX）；钳制发生在 `onSetGuttae` `:157`。
- 判据③ relief = min(1, 托深/140×0.5 + 钉数/18×0.5)，再钳 [0,1]：`recomputeRelief` `Shelfmutule5Host.kt:199-205`。
- 判据④ guttae > 15 判 crowded（15 不判）：闸门 `:50`（CROWDED_ABOVE）；判定 `:179`（仅钉数 setter 回读）；计数 crowdedCount。
- 判据⑤ 同托深同钉数重复下发幂等，计 idempotent，不改状态：`onSetBlock` / `onSetGuttae` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / crowded）/ Empty（未设托深）/ Failed：`refreshStage`；未设托深时钉数上报被拒 `:162`。
- 断言基准（公式复算一致，无差异）：140/18 → 1.0；20/3 → 0.1547（0.0714+0.0833，±1e-3）；70/9 → 0.5（0.25+0.25）；钉数 16 挤、15 不挤。

### 包 B inkcinnabar4（朱砂：朱红调 / 是否焦暗）

- 判据① grade 钳 [0, 12]，越界计 clamped：常量 `Inkcinnabar4Host.kt:26`（GRADE_MIN）、`:29`（GRADE_MAX）。
- 判据② temper 钳 [0, 1]；NaN / ±Inf 落 Failed 计 INVALID：常量 `:38`（TEMPER_MIN）、`:41`（TEMPER_MAX）；非有限校验 `:162`。
- 判据③ vermilion = min(1, 品级/12×0.7 + 火候×0.3)，再钳 [0,1]：`recomputeVermilion` `Inkcinnabar4Host.kt:200-206`。
- 判据④ temper > 0.9f 判 burnt（0.9 不判）：闸门 `:47`（BURNT_ABOVE）；判定 `:180`（仅火候 setter 回读）；计数 burntCount。
- 判据⑤ 同品级同火候重复下发幂等：`onSetGrade` / `onSetTemper` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / burnt）/ Empty（未设品级）/ Failed：`refreshStage`；未设品级时火候上报被拒 `:159`。
- 断言基准（公式复算一致，无差异）：12/1 → 1.0；0/0 → 0.0；6/0.5 → 0.5（0.35+0.15）；火候 0.95 焦、0.9 不焦。

### 包 C readingscalae2（梯级：攀爬感 / 是否陡窄）

- 判据① risers 钳 [2, 18]，越界计 clamped：常量 `Readingscalae2Host.kt:26`（RISER_MIN）、`:29`（RISER_MAX）。
- 判据② treadMm 钳 [200, 500]，越界计 clamped：常量 `:38`（TREAD_MIN）、`:41`（TREAD_MAX）。
- 判据③ climb = min(1, 级数/18×0.45 + (500−踏面深)/300×0.55)，再钳 [0,1]：`recomputeClimb` `Readingscalae2Host.kt:200-206`。
- 判据④ treadMm < 280 判 steep（280 不判）：闸门 `:50`（STEEP_BELOW）；判定 `:180`（仅踏面 setter 回读）；计数 steepCount。
- 判据⑤ 同级数同踏面重复下发幂等：`onSetRisers` / `onSetTread` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / steep）/ Empty（未设级数）/ Failed：`refreshStage`；未设级数时踏面上报被拒 `:163`。
- 断言基准（公式复算一致，无差异）：18/200 → 1.0；2/500 → 0.05；10/350 → 0.525（0.25+0.275）；踏面 270 陡、280 不陡。

### 统计契约（三包统一）

- 统计键：eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount。
  - A flag = crowdedCount；B flag = burntCount；C flag = steepCount。
- 每件 Stats 为 `data class`，禁手写 copy/equals/hashCode/toString；含 `snapshot(): Map<String,Int>`；`companion object { val Empty: XxxStats = XxxStats() }`，companion 只放 Empty。
- 钳制计数只在成功路径记一次；INVALID 不计 rejectedCount，拒数只记空态 / Failed 下被挡回的动作。

## 三、查重五层（目录级口径，全仓口径留 CI）

- L1 文件名查重：filename_dup=0（12 个文件名互不重复）。
- L2 顶层类型名查重：type_dup=0（24 个 class/interface/enum/object 名跨三包唯一，逐个计数均为 1）。
- L3 统计键查重：stat_keys=aligned（三包六键同构，仅 flag 键随包不同：crowdedCount / burntCount / steepCount）。
- L4 事件类型名查重：event_dup=0（SetBlock/SetGuttae、SetGrade/SetTemper、SetRisers/SetTread、Reset 互不重名）。
- L5 import 路径查重：跨包 import=0；同包 Host 与 Test 重复引入同包类型各 2 次（12 个不同 import），属预期内重复（同一包内两处用到），不构成跨包冲突；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test。

## 四、四闸末行（目录级口径）

- 闸1 文件齐全：`file_presence=OK, total_files=12`
- 闸2 依赖红线：`dependency_redline=OK`（无 android/androidx/java.io/java.nio/系统时钟；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test；forbidden_hits=0）
- 闸3 契约口径：`contract=checked, ignore_absent=OK`（三包 Stats 均 data class、snapshot 六键、companion Empty；Reset 为 data object 且调用无括号；@Ignore=0；@Test 数 A=14 / B=17 / C=14，均 ≥11；手写覆盖 copy/equals/hashCode/toString=0）
- 闸4 隔离红线：`isolation=OK`（cross_package_import=0；三包互不 import，未引 core/host 其他子包）

自检脚本：`/tmp/w588_check.sh`；原始输出：`/tmp/w588_check.out`。本次未跑无参数 `git status`、未整仓 glob、未跑全仓 lint 主脚本、未编译、未执行任何 git 写命令、未删 index.lock。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响（直接改动的紧邻后果）

- Host 对外只暴露不可变 `state / stage / reason / lastMark / stats`，接线侧只能发事件、不能就地改值；状态迁移全部收口在 Host 内部。
- Reset 复位规格与降级标记，但不清累计统计，观测口径在复位前后保持连续；测试锁定「Reset 后 eventTotal / clampedCount 仍在」。
- 三包事件封闭集合（sealed interface）+ 枚举 Mark/Stage 与参考件 inkpalegreen、shelfnebris2 同构，壳层可按统一模式订阅打点。

### 三阶影响（向外推演的长期后果）

- 后续壳层若给某包新增入参字段，需同步 Stats 字段、snapshot 键与对应测试；三包互不 import，单包演进不会牵连另外两包。
- A / C 入参均为 Int，其 INVALID / Failed 分支为契约对齐保留、运行期不可达；后续若给 A / C 增加 Float 入参，必须先补 NaN / Inf 校验与对应测试，不能直接复用现有钳制路径。
- 统计 flag 键名随包不同（crowdedCount / burntCount / steepCount），上层看板聚合时需按包取键，勿写成通用 `<flag>Count` 占位。

### 反例与边界（≥3，逐条有迂回方案）

1. 阈值等值边界：crowded=15 不挤、burnt=0.9 不焦、steep=280 不陡——判定为严格大于 / 严格小于，三条等值用例已在测试锁定，防止把闸门写成闭区间。
2. 空数据边界：未设首字段（托深 / 品级 / 级数）时，第二字段上报被拒（rejectedCount+1），快照保持 Empty，不崩、不误算浮雕感 / 朱红调 / 攀爬感。
3. 非有限浮点边界（仅 B）：NaN 与 ±Inf 在钳制之前拦截，落 Failed 计 INVALID、写 reason；Failed 之后所有事件一律 REJECTED，不回读脏快照；NaN、+Inf 各有一条独立测试。
4. 双向越界钳制：低于下限、高于上限各走一条钳制路径；clamped 只在成功路径记一次，幂等早退不重复累计。
5. 幂等边界：两值齐备后重复下发同值，计 idempotent，状态与各 flag 计数均不变；首字段未设时不触发幂等判定。
6. 空次字段不误报（A / C）：首字段先到时次字段尚未配给，crowded / steep 保持 false，不拿钳制默认值参与从属判定；避免空数据把首件成品误标拥挤 / 陡窄（W586 首版踩过同类坑，已改为仅次字段 setter 回读 flag）。

### 认知成本评估

- 每包三件一测试，命名前缀统一（包名前缀 + Spec/State/Event/Mark/Stage/Host/Stats/HostTest）；常量收口在 Host 的 private companion object，判定公式集中在 recompute 私有方法。
- 状态机四态（Ready/Degraded/Empty/Failed）与既有参考件同构，接手者读懂一件即可类推三包；唯一需要留意的是 flag 计数键名随包变化，以及 B 包多出一条非有限浮点校验路径。

## 六、未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），编译结果待云端 CI。
- 单测：45 条测试未在本机执行，通过情况待 green-next 云端 JUnit。
- 全仓口径 lint / 全仓查重：本单自检为目录级口径，全仓扫描留 CI。
- 公式基准已用计算器独立复算，与派单基准值一致；运行期浮点误差以测试容差 1e-6f（低端用例 1e-3f）为准。

## 七、交接

- 新建 12 文件，main 9 件 + test 3 件；总行数 1575；测试 45 条；判废 0；对照组 0。
- 备份：`/home/user/host-backup/shelfmutule5/{main,test}`、`/home/user/host-backup/inkcinnabar4/{main,test}`、`/home/user/host-backup/readingscalae2/{main,test}`；本报告同份备份到 `/home/user/host-backup/`。
- 下一步：green-next 走云端 CI 编译 + JUnit；若变红，按最小改动修复并立刻 push，不等本单验收；修复后回补本报告未验证项。
- 跨模块提示：本单未改动排版引擎、目录导航与既有 host 包；若后续壳层需要把三包快照接入统一观测面板，先对齐六枚统计键口径。

## 八、新发现问题

- 状态：已记录 A / C 两包 `fail()` 私有方法运行期不可达，仅为 INVALID 契约对齐保留；若 CI 开启 -Werror，需评估未使用私有方法告警是否阻断编译。
- 状态：已记录 B 包火候 NaN/Inf 校验排在空态拒绝之后，空态下的非法输入先记 rejected、不覆盖 Failed 原因；顺序与参考件 inkazurite3 一致。
- 状态：已记录 A / C 包从属判定只在次字段 setter 回读；首字段先到时默认值不得参与 crowded / steep 判定，否则钳制下限默认值会误报（W586 同类教训已规避）。
- 状态：已记录三包公式一律使用 Float 字面量（0.5f/0.7f/0.3f/0.45f/0.55f）与显式 `toFloat()` 转换，未复用参考件历史 Int/Float 混算痕迹。
- 状态：已记录 B 包类型前缀对齐既有 inkcinnabar / inkcinnabar2 系列写法（`Inkcinnabar2Host` 式），落码为 `Inkcinnabar4Host / Inkcinnabar4Stats / Inkcinnabar4Mark / Inkcinnabar4Stage`；事件名沿用派单字面 `Inkcinnabar4Event`。若验收层按字面 `InkCinnabar4Host`（大写 C）检索，需以本报告口径为准统一改名。
- 状态：已记录本单未触碰系统时钟与任何 IO，后续接线若需要超时 / 缓存，应在壳层另设，不回流到 Host。

域: core/host/{shelfmutule5,inkcinnabar4,readingscalae2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W588 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

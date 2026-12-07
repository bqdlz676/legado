# 写码批单 W-585：readingpluteum / inkverdigris3 / shelfechinus2

- 派单编号：W-585
- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 交付形态：纯 JVM，仅 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，不引 core/host 其他包。

## 一、范围

本单新建 3 个 host 子包，每包 4 件（Model / Host / Stats / HostTest），合计 12 文件、1584 行、45 条 `@Test`。

- 包 A `core/src/main/java/io/legado/app/core/host/readingpluteum/`
  - `ReadingpluteumModel.kt`（PluteumSpec / PluteumState / ReadingpluteumEvent / ReadingpluteumMark / ReadingpluteumStage）
  - `ReadingpluteumHost.kt`（ReadingpluteumHost）
  - `ReadingpluteumStats.kt`（ReadingpluteumStats）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingpluteum/ReadingpluteumHostTest.kt`（14 条）
- 包 B `core/src/main/java/io/legado/app/core/host/inkverdigris3/`
  - `Inkverdigris3Model.kt`（Verdigris3Spec / Verdigris3State / Inkverdigris3Event / Inkverdigris3Mark / Inkverdigris3Stage）
  - `Inkverdigris3Host.kt`（Inkverdigris3Host）
  - `Inkverdigris3Stats.kt`（Inkverdigris3Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkverdigris3/Inkverdigris3HostTest.kt`（17 条）
- 包 C `core/src/main/java/io/legado/app/core/host/shelfechinus2/`
  - `Shelfechinus2Model.kt`（Echinus2Spec / Echinus2State / Shelfechinus2Event / Shelfechinus2Mark / Shelfechinus2Stage）
  - `Shelfechinus2Host.kt`（Shelfechinus2Host）
  - `Shelfechinus2Stats.kt`（Shelfechinus2Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfechinus2/Shelfechinus2HostTest.kt`（14 条）

避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。

## 二、契约（判据 ↔ 文件:行）

### 包 A readingpluteum（书架隔板：承托度 / 是否过薄）

- 判据① depthMm 钳 [150, 600]，越界计 clamped：常量 `ReadingpluteumHost.kt:26`（DEPTH_MIN）、`:29`（DEPTH_MAX）；钳制发生在 `onSetDepth`。
- 判据② boardMm 钳 [8, 40]，越界计 clamped：常量 `ReadingpluteumHost.kt:38`（BOARD_MIN）、`:41`（BOARD_MAX）；钳制发生在 `onSetBoard`。
- 判据③ support = min(1, (600−进深)/450×0.4 + 板厚/40×0.6)，再钳 [0,1]：`recomputeSupport` `ReadingpluteumHost.kt:197-201`。
- 判据④ boardMm < 14 判 thin（14 不判）：闸门 `ReadingpluteumHost.kt:47`（THIN_GATE）；判定 `:136`、`:177`；计数 thinCount。
- 判据⑤ 同进深同板厚重复下发幂等，计 idempotent，不改状态：`onSetDepth` / `onSetBoard` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / thin）/ Empty（未设进深）/ Failed：`refreshStage` `ReadingpluteumHost.kt:222-228`；未设进深时板厚上报被拒 `:160`。
- 断言基准（公式复算一致，无差异）：150/40 → 1.0（0.4+0.6）；600/8 → 0.12；375/24 → 0.56（0.2+0.36）；板厚 13 薄、14 不薄。

### 包 B inkverdigris3（铜绿：绿调 / 是否结壳）

- 判据① tarnish 钳 [0, 24]，越界计 clamped：常量 `Inkverdigris3Host.kt:26`（TARNISH_MIN）、`:29`（TARNISH_MAX）。
- 判据② copperRatio 钳 [0, 1]；NaN / ±Inf 落 Failed 计 INVALID：常量 `:38`（COPPER_MIN）、`:41`（COPPER_MAX）；非有限校验 `:163-165`。
- 判据③ green = min(1, 锈龄/24×0.55 + 铜占比×0.45)，再钳 [0,1]：`recomputeGreen` `Inkverdigris3Host.kt:201-205`。
- 判据④ copperRatio > 0.8f 判 crusty（0.8 不判）：闸门 `:47`（CRUSTY_ABOVE）；判定 `:136`、`:181`；计数 crustyCount。
- 判据⑤ 同锈龄同铜比重复下发幂等：`onSetTarnish` / `onSetCopper` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / crusty）/ Empty（未设锈龄）/ Failed：`refreshStage` `:225-231`；未设锈龄时铜占比上报被拒 `:160`。
- 断言基准（公式复算一致，无差异）：24/1 → 1.0；0/0 → 0.0；12/0.5 → 0.5（0.275+0.225）；铜占比 0.85 结壳、0.8 不结壳。

### 包 C shelfechinus2（柱头垫：垫鼓度 / 是否膨鼓）

- 判据① lobes 钳 [4, 20]，越界计 clamped：常量 `Shelfechinus2Host.kt:26`（LOBE_MIN）、`:29`（LOBE_MAX）。
- 判据② flareMm 钳 [5, 90]，越界计 clamped：常量 `:38`（FLARE_MIN）、`:41`（FLARE_MAX）。
- 判据③ cushion = min(1, 瓣数/20×0.45 + 外张量/90×0.55)，再钳 [0,1]：`recomputeCushion` `Shelfechinus2Host.kt:200-204`。
- 判据④ flareMm > 70 判 bulbous（70 不判）：闸门 `:50`（BULBOUS_ABOVE）；判定 `:139`、`:180`；计数 bulbousCount。
- 判据⑤ 同瓣同张量重复下发幂等：`onSetLobes` / `onSetFlare` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / bulbous）/ Empty（未设瓣数）/ Failed：`refreshStage` `:225-231`；未设瓣数时外张量上报被拒 `:163`。
- 断言基准（公式复算一致，无差异）：20/90 → 1.0；4/5 → 0.1206（0.09+0.0306，±1e-3）；12/47 → 0.5572（0.27+0.2872，±1e-3）；外张量 75 鼓、70 不鼓。

### 统计契约（三包统一）

- 统计键：eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount。
  - A flag = thinCount；B flag = crustyCount；C flag = bulbousCount。
- 每件 Stats 为 `data class`，禁手写 copy/equals/hashCode/toString；含 `snapshot(): Map<String,Int>`；`companion object { val Empty: XxxStats = XxxStats() }`，companion 只放 Empty。
- 钳制计数只在成功路径记一次；INVALID 不计 rejectedCount，拒数只记空态 / Failed 下被挡回的动作。

## 三、查重五层（目录级口径，全仓口径留 CI）

- L1 文件名查重：filename_dup=0（12 个文件名互不重复）。
- L2 顶层类型名查重：type_dup=0（24 个 class/interface/enum/object 名跨三包唯一；初版脚本误把关键字当类型名，已修正解析后复核为 0）。
- L3 统计键查重：stat_keys=aligned（三包六键同构，仅 flag 键随包不同）。
- L4 事件类型名查重：event_dup=0（SetDepth/SetBoard、SetTarnish/SetCopper、SetLobes/SetFlare、Reset 互不重名）。
- L5 import 路径查重：跨包 import=0；同包 Host 与 Test 重复引入同包类型共 17 行，属预期内重复（同一包内两处用到），不构成跨包冲突。

## 四、四闸末行（目录级口径）

- 闸1 文件齐全：`file_presence=OK, total_files=12`
- 闸2 依赖红线：`dependency_redline=OK`（无 android/androidx/java.io/java.nio/系统时钟；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test）
- 闸3 契约口径：`contract=checked, ignore_absent=OK`（三包 Stats 均 data class、snapshot 六键、companion Empty；Reset 为 data object 且调用无括号；@Ignore=0；@Test 数 A=14 / B=17 / C=14，均 ≥11）
- 闸4 隔离红线：`isolation=OK`（三包互不 import，未引 core/host 其他子包）

自检脚本：`/tmp/w585_check.sh`；原始输出：`/tmp/w585_check.out`。本次未跑无参数 `git status`、未整仓 glob、未跑全仓 lint 主脚本、未编译、未执行任何 git 写命令、未删 index.lock。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响（直接改动的紧邻后果）

- Host 对外只暴露不可变 `state / stage / reason / lastMark / stats`，接线侧只能发事件、不能就地改值；状态迁移全部收口在 Host 内部。
- Reset 复位规格与降级标记，但不清累计统计，观测口径在复位前后保持连续；测试锁定「Reset 后 eventTotal / clampedCount 仍在」。
- 三包事件封闭集合（sealed interface）+ 枚举 Mark/Stage 与参考件 inkpalegreen、shelfechinus 同构，壳层可按统一模式订阅打点。

### 三阶影响（向外推演的长期后果）

- 后续壳层若给某包新增入参字段，需同步 Stats 字段、snapshot 键与对应测试；三包互不 import，单包演进不会牵连另外两包。
- A / C 入参均为 Int，其 INVALID / Failed 分支为契约对齐保留、运行期不可达；后续若给 A / C 增加 Float 入参，必须先补 NaN / Inf 校验与对应测试，不能直接复用现有钳制路径。
- 统计 flag 键名随包不同（thinCount / crustyCount / bulbousCount），上层看板聚合时需按包取键，勿写成通用 `<flag>Count` 占位。

### 反例与边界（≥3，逐条有迂回方案）

1. 阈值等值边界：thin=14 不薄、crusty=0.8 不结壳、bulbous=70 不鼓——判定为严格小于 / 严格大于，三条等值用例已在测试锁定，防止把闸门写成闭区间。
2. 空数据边界：未设首字段（进深 / 锈龄 / 瓣数）时，第二字段上报被拒（rejectedCount+1），快照保持 Empty，不崩、不误算承托度 / 绿调 / 垫鼓度。
3. 非有限浮点边界（仅 B）：NaN 与 ±Inf 在钳制之前拦截，落 Failed 计 INVALID、写 reason；Failed 之后所有事件一律 REJECTED，不回读脏快照。
4. 双向越界钳制：低于下限、高于上限各走一条钳制路径；clamped 只在成功路径记一次，幂等早退不重复累计。
5. 幂等边界：两值齐备后重复下发同值，计 idempotent，状态与各 flag 计数均不变；首字段未设时不触发幂等判定。

### 认知成本评估

- 每包三件一测试，命名前缀统一（包名前缀 + Spec/State/Event/Mark/Stage/Host/Stats/HostTest）；常量收口在 Host 的 private companion object，判定公式集中在 recompute 私有方法。
- 状态机四态（Ready/Degraded/Empty/Failed）与既有参考件同构，接手者读懂一件即可类推三包；唯一需要留意的是 flag 计数键名随包变化，以及 B 包多出一条非有限浮点校验路径。

## 六、未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），编译结果待云端 CI。
- 单测：45 条测试未在本机执行，通过情况待 green-next 云端 JUnit。
- 全仓口径 lint / 全仓查重：本单自检为目录级口径，全仓扫描留 CI。
- 公式基准已用 Python 独立复算，与派单基准值一致；运行期浮点误差以测试容差 1e-6f（C 包两条中点用例 1e-3f）为准。

## 七、交接

- 新建 12 文件，main 9 件 + test 3 件；总行数 1584；测试 45 条；判废 0；对照组 0。
- 备份：`/home/user/host-backup/readingpluteum/{main,test}`、`/home/user/host-backup/inkverdigris3/{main,test}`、`/home/user/host-backup/shelfechinus2/{main,test}`；本报告同份备份到 `/home/user/host-backup/`。
- 下一步：green-next 走云端 CI 编译 + JUnit；若变红，按最小改动修复并立刻 push，不等本单验收；修复后回补本报告未验证项。
- 跨模块提示：本单未改动排版引擎、目录导航与既有 host 包；若后续壳层需要把三包快照接入统一观测面板，先对齐六枚统计键口径。

## 八、新发现问题

- 状态：已记录 A / C 两包 `fail()` 私有方法运行期不可达，仅为 INVALID 契约对齐保留；若 CI 开启 -Werror，需评估未使用私有方法告警是否阻断编译。
- 状态：已记录 B 包铜占比 NaN/Inf 校验排在空态拒绝之后，空态下的非法输入不会覆盖 Failed 原因；顺序与参考件 shelfechinus 一致。
- 状态：已记录参考件 shelfechinus 历史写法存在 Int/Float 混算痕迹，本单三包一律使用 Float 字面量（1f/0.4f/0.6f/0.55f/0.45f/0.5f）与显式 `toFloat()` 转换，未复用其混算写法。
- 状态：已记录本单未触碰系统时钟与任何 IO，后续接线若需要超时 / 缓存，应在壳层另设，不回流到 Host。

域: core/host/{readingpluteum,inkverdigris3,shelfechinus2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W585 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

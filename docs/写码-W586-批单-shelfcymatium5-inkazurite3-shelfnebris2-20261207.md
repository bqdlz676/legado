# 写码批单 W-586：shelfcymatium5 / inkazurite3 / shelfnebris2

- 派单编号：W-586
- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 交付形态：纯 JVM，仅 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，不引 core/host 其他包。

## 一、范围

本单新建 3 个 host 子包，每包 4 件（Model / Host / Stats / HostTest），合计 12 文件、1577 行、45 条 `@Test`。

- 包 A `core/src/main/java/io/legado/app/core/host/shelfcymatium5/`
  - `Shelfcymatium5Model.kt`（Cymatium5Spec / Cymatium5State / Shelfcymatium5Event / Shelfcymatium5Mark / Shelfcymatium5Stage）
  - `Shelfcymatium5Host.kt`（Shelfcymatium5Host）
  - `Shelfcymatium5Stats.kt`（Shelfcymatium5Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfcymatium5/Shelfcymatium5HostTest.kt`（14 条）
- 包 B `core/src/main/java/io/legado/app/core/host/inkazurite3/`
  - `Inkazurite3Model.kt`（Azurite3Spec / Azurite3State / Inkazurite3Event / Inkazurite3Mark / Inkazurite3Stage）
  - `Inkazurite3Host.kt`（Inkazurite3Host）
  - `Inkazurite3Stats.kt`（Inkazurite3Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkazurite3/Inkazurite3HostTest.kt`（17 条）
- 包 C `core/src/main/java/io/legado/app/core/host/shelfnebris2/`
  - `ShelfNebris2Model.kt`（Nebris2Spec / Nebris2State / ShelfNebris2Event / ShelfNebris2Mark / ShelfNebris2Stage）
  - `ShelfNebris2Host.kt`（ShelfNebris2Host）
  - `ShelfNebris2Stats.kt`（ShelfNebris2Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfnebris2/ShelfNebris2HostTest.kt`（14 条）

避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfcymatium5（波状檐口：韵律感 / 是否过噪）

- 判据① waveMm 钳 [2, 30]，越界计 clamped：常量 `Shelfcymatium5Host.kt:26`（WAVE_MIN）、`:29`（WAVE_MAX）；钳制发生在 `onSetWave` `:120`。
- 判据② pitchMm 钳 [10, 120]，越界计 clamped：常量 `:38`（PITCH_MIN）、`:41`（PITCH_MAX）；钳制发生在 `onSetPitch` `:158`。
- 判据③ rhythm = min(1, 波幅/30×0.5 + (120−波长)/110×0.5)，再钳 [0,1]：`recomputeRhythm` `Shelfcymatium5Host.kt:200-204`。
- 判据④ waveMm > 24 判 noisy（24 不判）：闸门 `:50`（NOISY_ABOVE）；判定 `:139`、`:180`；计数 noisyCount。
- 判据⑤ 同波幅同波长重复下发幂等，计 idempotent，不改状态：`onSetWave` / `onSetPitch` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / noisy）/ Empty（未设波幅）/ Failed：`refreshStage`；未设波幅时波长上报被拒 `:163`。
- 断言基准（公式复算一致，无差异）：30/10 → 1.0；2/120 → 0.0333（±1e-3）；16/65 → 0.5167（0.2667+0.25）；波幅 25 噪、24 不噪。

### 包 B inkazurite3（石青：湛蓝调 / 是否浮粉）

- 判据① grit 钳 [0, 18]，越界计 clamped：常量 `Inkazurite3Host.kt:26`（GRIT_MIN）、`:29`（GRIT_MAX）。
- 判据② blueRatio 钳 [0, 1]；NaN / ±Inf 落 Failed 计 INVALID：常量 `:38`（BLUE_MIN）、`:41`（BLUE_MAX）；非有限校验 `:163-165`。
- 判据③ depthBlue = min(1, 研度/18×0.65 + 蓝比×0.35)，再钳 [0,1]：`recomputeDepthBlue` `Inkazurite3Host.kt:201-205`。
- 判据④ blueRatio > 0.88f 判 powdery（0.88 不判）：闸门 `:47`（POWDERY_ABOVE）；判定 `:136`、`:181`；计数 powderyCount。
- 判据⑤ 同研度同蓝比重复下发幂等：`onSetGrit` / `onSetBlue` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / powdery）/ Empty（未设研度）/ Failed：`refreshStage`；未设研度时蓝比上报被拒 `:160`。
- 断言基准（公式复算一致，无差异）：18/1 → 1.0；0/0 → 0.0；9/0.5 → 0.5（0.325+0.175）；蓝比 0.9 粉、0.88 不粉。

### 包 C shelfnebris2（兽皮饰：垂坠感 / 是否破碎）

- 判据① patch 钳 [1, 15]，越界计 clamped：常量 `ShelfNebris2Host.kt:26`（PATCH_MIN）、`:29`（PATCH_MAX）。
- 判据② spanMm 钳 [100, 900]，越界计 clamped：常量 `:38`（SPAN_MIN）、`:41`（SPAN_MAX）。
- 判据③ drape = min(1, 片数/15×0.6 + 展幅/900×0.4)，再钳 [0,1]：`recomputeDrape` `ShelfNebris2Host.kt:200-204`。
- 判据④ spanMm < 300 判 ragged（300 不判）：闸门 `:50`（RAGGED_BELOW）；判定 `:180`（仅展幅 setter 回读）；计数 raggedCount。
- 判据⑤ 同片数同展幅重复下发幂等：`onSetPatch` / `onSetSpan` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / ragged）/ Empty（未设片数）/ Failed：`refreshStage`；未设片数时展幅上报被拒 `:163`。
- 断言基准（公式复算一致，无差异）：15/900 → 1.0；1/100 → 0.0844（0.04+0.0444，±1e-3）；7/450 → 0.48（0.28+0.2）；展幅 250 破、300 不破。

### 统计契约（三包统一）

- 统计键：eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount。
  - A flag = noisyCount；B flag = powderyCount；C flag = raggedCount。
- 每件 Stats 为 `data class`，禁手写 copy/equals/hashCode/toString；含 `snapshot(): Map<String,Int>`；`companion object { val Empty: XxxStats = XxxStats() }`，companion 只放 Empty。
- 钳制计数只在成功路径记一次；INVALID 不计 rejectedCount，拒数只记空态 / Failed 下被挡回的动作。

## 三、查重五层（目录级口径，全仓口径留 CI）

- L1 文件名查重：filename_dup=0（12 个文件名互不重复）。
- L2 顶层类型名查重：type_dup=0（21 个 class/interface/enum/object 名跨三包唯一）。
- L3 统计键查重：stat_keys=aligned（三包六键同构，仅 flag 键随包不同：noisyCount / powderyCount / raggedCount）。
- L4 事件类型名查重：event_dup=0（SetWave/SetPitch、SetGrit/SetBlue、SetPatch/SetSpan、Reset 互不重名）。
- L5 import 路径查重：跨包 import=0；同包 Host 与 Test 重复引入同包类型共 33 行（21 个不同 import），属预期内重复（同一包内两处用到），不构成跨包冲突。

## 四、四闸末行（目录级口径）

- 闸1 文件齐全：`file_presence=OK, total_files=12`
- 闸2 依赖红线：`dependency_redline=OK`（无 android/androidx/java.io/java.nio/系统时钟；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test）
- 闸3 契约口径：`contract=checked, ignore_absent=OK`（三包 Stats 均 data class、snapshot 六键、companion Empty；Reset 为 data object 且调用无括号；@Ignore=0；@Test 数 A=14 / B=17 / C=14，均 ≥11）
- 闸4 隔离红线：`isolation=OK`（cross_package_import=0；三包互不 import，未引 core/host 其他子包）

自检脚本：`/tmp/w586_check.sh`；原始输出：`/tmp/w586_check.out`。本次未跑无参数 `git status`、未整仓 glob、未跑全仓 lint 主脚本、未编译、未执行任何 git 写命令、未删 index.lock。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响（直接改动的紧邻后果）

- Host 对外只暴露不可变 `state / stage / reason / lastMark / stats`，接线侧只能发事件、不能就地改值；状态迁移全部收口在 Host 内部。
- Reset 复位规格与降级标记，但不清累计统计，观测口径在复位前后保持连续；测试锁定「Reset 后 eventTotal / clampedCount 仍在」。
- 三包事件封闭集合（sealed interface）+ 枚举 Mark/Stage 与参考件 inkpalegreen、inkverdigris3 同构，壳层可按统一模式订阅打点。

### 三阶影响（向外推演的长期后果）

- 后续壳层若给某包新增入参字段，需同步 Stats 字段、snapshot 键与对应测试；三包互不 import，单包演进不会牵连另外两包。
- A / C 入参均为 Int，其 INVALID / Failed 分支为契约对齐保留、运行期不可达；后续若给 A / C 增加 Float 入参，必须先补 NaN / Inf 校验与对应测试，不能直接复用现有钳制路径。
- 统计 flag 键名随包不同（noisyCount / powderyCount / raggedCount），上层看板聚合时需按包取键，勿写成通用 `<flag>Count` 占位。

### 反例与边界（≥3，逐条有迂回方案）

1. 阈值等值边界：noisy=24 不噪、powdery=0.88 不粉、ragged=300 不破——判定为严格大于 / 严格小于，三条等值用例已在测试锁定，防止把闸门写成闭区间。
2. 空数据边界：未设首字段（波幅 / 研度 / 片数）时，第二字段上报被拒（rejectedCount+1），快照保持 Empty，不崩、不误算韵律感 / 湛蓝调 / 垂坠感。
3. 非有限浮点边界（仅 B）：NaN 与 ±Inf 在钳制之前拦截，落 Failed 计 INVALID、写 reason；Failed 之后所有事件一律 REJECTED，不回读脏快照。
4. 双向越界钳制：低于下限、高于上限各走一条钳制路径；clamped 只在成功路径记一次，幂等早退不重复累计。
5. 幂等边界：两值齐备后重复下发同值，计 idempotent，状态与各 flag 计数均不变；首字段未设时不触发幂等判定。
6. 空展幅不误报（C）：片数先到时展幅尚未配给，ragged 保持 false，不拿默认 100mm 参与破碎判定；避免空数据把首件成品误标破碎。

### 认知成本评估

- 每包三件一测试，命名前缀统一（包名前缀 + Spec/State/Event/Mark/Stage/Host/Stats/HostTest）；常量收口在 Host 的 private companion object，判定公式集中在 recompute 私有方法。
- 状态机四态（Ready/Degraded/Empty/Failed）与既有参考件同构，接手者读懂一件即可类推三包；唯一需要留意的是 flag 计数键名随包变化，以及 B 包多出一条非有限浮点校验路径。

## 六、未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），编译结果待云端 CI。
- 单测：45 条测试未在本机执行，通过情况待 green-next 云端 JUnit。
- 全仓口径 lint / 全仓查重：本单自检为目录级口径，全仓扫描留 CI。
- 公式基准已用计算器独立复算，与派单基准值一致；运行期浮点误差以测试容差 1e-6f（低 / 中点用例 1e-3f）为准。

## 七、交接

- 新建 12 文件，main 9 件 + test 3 件；总行数 1577；测试 45 条；判废 0；对照组 0。
- 备份：`/home/user/host-backup/shelfcymatium5/{main,test}`、`/home/user/host-backup/inkazurite3/{main,test}`、`/home/user/host-backup/shelfnebris2/{main,test}`；本报告同份备份到 `/home/user/host-backup/`。
- 下一步：green-next 走云端 CI 编译 + JUnit；若变红，按最小改动修复并立刻 push，不等本单验收；修复后回补本报告未验证项。
- 跨模块提示：本单未改动排版引擎、目录导航与既有 host 包；若后续壳层需要把三包快照接入统一观测面板，先对齐六枚统计键口径。

## 八、新发现问题

- 状态：已记录 A / C 两包 `fail()` 私有方法运行期不可达，仅为 INVALID 契约对齐保留；若 CI 开启 -Werror，需评估未使用私有方法告警是否阻断编译。
- 状态：已记录 B 包蓝比 NaN/Inf 校验排在空态拒绝之后，空态下的非法输入先记 rejected、不覆盖 Failed 原因；顺序与参考件 inkverdigris3 一致。
- 状态：已记录 C 包破碎判定只在展幅 setter 回读；片数先到时空展幅默认值不得参与 ragged 判定，否则 100mm 默认值会误报破碎（首版曾踩，已改为片数 setter 不回读 ragged）。
- 状态：已记录三包公式一律使用 Float 字面量（0.5f/0.65f/0.35f/0.6f/0.4f）与显式 `toFloat()` 转换，未复用参考件历史 Int/Float 混算痕迹。
- 状态：已记录本单未触碰系统时钟与任何 IO，后续接线若需要超时 / 缓存，应在壳层另设，不回流到 Host。

域: core/host/{shelfcymatium5,inkazurite3,shelfnebris2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W586 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

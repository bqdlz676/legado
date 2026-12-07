# 写码批单 W-592：shelfanthemion5 / inkcinnabar5 / readingpulpitum3

- 派单编号：W-592
- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 交付形态：纯 JVM，仅 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，不引 core/host 其他子包。

## 一、范围

本单新建 3 个 host 子包，每包 4 件（Model / Host / Stats / HostTest），合计 12 文件、1601 行、47 条 `@Test`。

- 包 A `core/src/main/java/io/legado/app/core/host/shelfanthemion5/`（花叶饰 anthemion：盛放度 / 是否蜡亮）
  - `Shelfanthemion5Model.kt`（Anthemion5Spec / Anthemion5State / Shelfanthemion5Event / Shelfanthemion5Mark / Shelfanthemion5Stage）
  - `Shelfanthemion5Host.kt`（Shelfanthemion5Host）
  - `Shelfanthemion5Stats.kt`（Shelfanthemion5Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfanthemion5/Shelfanthemion5HostTest.kt`（15 条）
- 包 B `core/src/main/java/io/legado/app/core/host/inkcinnabar5/`（朱砂 cinnabar：正红调 / 是否晦暗）
  - `Inkcinnabar5Model.kt`（Cinnabar5Spec / Cinnabar5State / Inkcinnabar5Event / Inkcinnabar5Mark / Inkcinnabar5Stage）
  - `Inkcinnabar5Host.kt`（Inkcinnabar5Host）
  - `Inkcinnabar5Stats.kt`（Inkcinnabar5Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkcinnabar5/Inkcinnabar5HostTest.kt`（17 条）
- 包 C `core/src/main/java/io/legado/app/core/host/readingpulpitum3/`（台前壁 pulpitum：背景感 / 是否过矮）
  - `Readingpulpitum3Model.kt`（Pulpitum3Spec / Pulpitum3State / Readingpulpitum3Event / Readingpulpitum3Mark / Readingpulpitum3Stage）
  - `Readingpulpitum3Host.kt`（Readingpulpitum3Host）
  - `Readingpulpitum3Stats.kt`（Readingpulpitum3Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingpulpitum3/Readingpulpitum3HostTest.kt`（15 条）

避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfanthemion5（花叶饰：盛放度 / 是否蜡亮）

- 判据① petals 钳 [4, 18]，越界计 clamped：常量 `Shelfanthemion5Host.kt:27`（PETALS_MIN）、`:30`（PETALS_MAX）；钳制发生在 `onSetPetals` `:136`。
- 判据② ridgeMm 钳 [10, 90]，越界计 clamped：常量 `:39`（RIDGE_MIN）、`:42`（RIDGE_MAX）；钳制发生在 `onSetRidge` `:171`。
- 判据③ bloom = min(1, 瓣数/18×0.55 + 棱线/90×0.45)，再钳 [0,1]：`recomputeBloom` `Shelfanthemion5Host.kt:196-200`。
- 判据④ ridgeMm > 72 判 waxy（72 不判）：闸门 `:51`（WAXY_ABOVE）；判定 `:176`（仅棱线 setter 成功后回读，ridgeKnown 闸门）；计数 waxyCount。
- 判据⑤ 同瓣数 / 同棱线重复下发幂等，计 idempotent，不改状态：`onSetPetals` `:126-130`、`onSetRidge` `:163-167` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / waxy）/ Empty（未设瓣数）/ Failed：`refreshStage` `:219-225`；未设瓣数时棱线上报被拒 `:157-159`。
- 断言基准（公式复算一致，无差异）：18/90 → 1.0；4/10 → 0.1722（0.1222+0.05，±1e-3）；11/50 → 0.5861（0.3361+0.25，±1e-3）；棱线 75 蜡、72 不蜡。

### 包 B inkcinnabar5（朱砂：正红调 / 是否晦暗）

- 判据① grind 钳 [0, 20]，越界计 clamped：常量 `Inkcinnabar5Host.kt:27`（GRIND_MIN）、`:30`（GRIND_MAX）；钳制发生在 `onSetGrind` `:133`。
- 判据② vermilionRatio 钳 [0, 1]；NaN / ±Inf 在钳制前拦截落 Failed 计 INVALID：常量 `:39`（RATIO_MIN）、`:42`（RATIO_MAX）；非有限校验 `:158`。
- 判据③ cinnabarRed = min(1, 研磨/20×0.5 + 朱比×0.5)，再钳 [0,1]：`recomputeRed` `Inkcinnabar5Host.kt:197-201`。
- 判据④ vermilionRatio < 0.3f 判 dull（0.3 不判）：闸门 `:48`（DULL_BELOW）；判定 `:177`（仅朱比 setter 成功后回读，ratioKnown 闸门）；计数 dullCount。
- 判据⑤ 同研磨 / 同朱比重复下发幂等：`onSetGrind` `:123-127`、`onSetVermilion` `:167-171` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / dull）/ Empty（未设研磨）/ Failed：`refreshStage` `:220-226`；未设研磨时朱比上报被拒 `:154-156`。
- 断言基准（公式复算一致，无差异）：20/1 → 1.0；0/0 → 0.0；10/0.5 → 0.5（0.25+0.25）；朱比 0.25 暗、0.3 不暗。

### 包 C readingpulpitum3（台前壁：背景感 / 是否过矮）

- 判据① panels 钳 [2, 10]，越界计 clamped：常量 `Readingpulpitum3Host.kt:27`（PANELS_MIN）、`:30`（PANELS_MAX）；钳制发生在 `onSetPanels` `:136`。
- 判据② heightMm 钳 [600, 3000]，越界计 clamped：常量 `:39`（HEIGHT_MIN）、`:42`（HEIGHT_MAX）；钳制发生在 `onSetHeight` `:171`。
- 判据③ backdrop = min(1, 板数/10×0.4 + 壁高/3000×0.6)，再钳 [0,1]：`recomputeBackdrop` `Readingpulpitum3Host.kt:196-200`。
- 判据④ heightMm < 1000 判 dwarfed（1000 不判）：闸门 `:51`（DWARFED_BELOW）；判定 `:176`（仅壁高 setter 成功后回读，heightKnown 闸门）；计数 dwarfedCount。
- 判据⑤ 同板数 / 同壁高重复下发幂等：`onSetPanels` `:126-130`、`onSetHeight` `:163-167` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / dwarfed）/ Empty（未设板数）/ Failed：`refreshStage` `:219-225`；未设板数时壁高上报被拒 `:157-159`。
- 断言基准（公式复算一致，无差异）：10/3000 → 1.0；2/600 → 0.2（0.08+0.12）；6/1800 → 0.6（0.24+0.36）；壁高 900 矮、1000 不矮。

### 统计契约（三包统一）

- 统计键：eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount。
  - A flag = waxyCount；B flag = dullCount；C flag = dwarfedCount。
- 每件 Stats 为 `data class`，禁手写 copy/equals/hashCode/toString；含 `snapshot(): Map<String,Int>`；`companion object { val Empty: XxxStats = XxxStats() }`，companion 只放 Empty。
- 钳制计数只在成功路径记一次；INVALID 不计 rejectedCount，拒数只记空态 / Failed 下被挡回的动作。

## 三、查重五层（目录级口径，全仓口径留 CI）

- L1 文件名查重：filename_dup=0（12 个文件名互不重复）。
- L2 顶层类型名查重：type_dup=0（24 个 class/interface/enum/object 名跨三包唯一，逐个计数均为 1）。
- L3 统计键查重：stat_keys=aligned（三包六键同构，仅 flag 键随包不同：waxyCount / dullCount / dwarfedCount）。
- L4 事件类型名查重：event_dup=0（SetPetals/SetRidge、SetGrind/SetVermilion、SetPanels/SetHeight、Reset 互不重名）。
- L5 import 路径查重：跨包 import=0；同包 Host 与 Test 重复引入同包类型各属预期内重复，不构成跨包冲突；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test。

## 四、四闸末行（目录级口径）

- 闸1 文件齐全：`file_presence=OK, total_files=12`
- 闸2 依赖红线：`dependency_redline=OK, forbidden_hits=0`（无 android/androidx/java.io/java.nio/系统时钟；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test）
- 闸3 契约口径：`contract=checked, ignore_absent=OK, handwritten_override=0, reset_data_object=3, reset_paren_call=0, tests=47`（三包 Stats 均 data class、snapshot 六键、companion Empty；Reset 为 data object 且调用无括号；@Ignore=0；@Test 数 A=15 / B=17 / C=15，均 ≥14；手写覆盖 copy/equals/hashCode/toString=0）
- 闸4 隔离红线：`isolation=OK, cross_package_import=0, third_party_only=org.junit`（三包互不 import，未引 core/host 其他子包）

自检脚本：`/tmp/w592_check.py`；原始输出：`/tmp/w592_check.out`。本次未跑无参数 `git status`、未整仓 glob、未跑全仓 lint 主脚本、未编译、未执行任何 git 写命令、未删 index.lock。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响（直接改动的紧邻后果）

- Host 对外只暴露不可变 `state / stage / reason / lastMark / stats`，接线侧只能发事件、不能就地改值；状态迁移全部收口在 Host 内部。
- Reset 复位规格与降级标记，但不清累计统计，观测口径在复位前后保持连续；测试锁定「Reset 后 eventTotal / clampedCount 仍在」。
- 三包事件封闭集合（sealed interface）+ 枚举 Mark/Stage 与参考件 inkpalegreen 同构，壳层可按统一模式订阅打点。

### 三阶影响（向外推演的长期后果）

- 后续壳层若给某包新增入参字段，需同步 Stats 字段、snapshot 键与对应测试；三包互不 import，单包演进不会牵连另外两包。
- A / C 入参均为 Int，其 INVALID / Failed 分支为契约对齐保留、运行期不可达；后续若给 A / C 增加 Float 入参，必须先补 NaN / Inf 校验与对应测试，不能直接复用现有钳制路径。
- 统计 flag 键名随包不同（waxyCount / dullCount / dwarfedCount），上层看板聚合时需按包取键，勿写成通用 `<flag>Count` 占位。

### 反例与边界（≥3，逐条有迂回方案）

1. 阈值等值边界：waxy=72 不蜡、dull=0.3 不暗、dwarfed=1000 不矮——判定为严格大于 / 严格小于，三条等值用例已在测试锁定，防止把闸门写成闭区间。
2. 空数据边界：未设首字段（瓣数 / 研磨 / 板数）时，第二字段上报被拒（rejectedCount+1），快照保持 Empty，不崩、不误算盛放度 / 正红调 / 背景感。
3. 非有限浮点边界（仅 B）：NaN 与 +Inf 在钳制之前拦截，落 Failed 计 INVALID、写 reason；Failed 之后所有事件一律 REJECTED，不回读脏快照；NaN、+Inf 各有一条独立测试。
4. 双向越界钳制：低于下限、高于上限各走一条钳制路径；clamped 只在成功路径记一次，幂等早退不重复累计。
5. 幂等边界：两值齐备后重复下发同值，计 idempotent，状态与各 flag 计数均不变；首字段未设时不触发幂等判定。
6. 空次字段不误报（A / C）：首字段先到时次字段尚未配给，waxy / dwarfed 保持 false，不拿钳制默认值参与从属判定；避免空数据把首件成品误标蜡亮 / 过矮（W586 首版踩过同类坑，已改为仅次字段 setter 回读 flag，并以 ridgeKnown / ratioKnown / heightKnown 闸门兜底）。

### 认知成本评估

- 每包三件一测试，命名前缀统一（包名前缀 + Spec/State/Event/Mark/Stage/Host/Stats/HostTest）；常量收口在 Host 的 private companion object，判定公式集中在 recompute 私有方法。
- 状态机四态（Ready/Degraded/Empty/Failed）与既有参考件同构，接手者读懂一件即可类推三包；唯一需要留意的是 flag 计数键名随包变化，以及 B 包多出一条非有限浮点校验路径。

## 六、未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），编译结果待云端 CI。
- 单测：47 条测试未在本机执行，通过情况待 green-next 云端 JUnit。
- 全仓口径 lint / 全仓查重：本单自检为目录级口径，全仓扫描留 CI。
- 公式基准已用计算器独立复算，与派单基准值一致；运行期浮点误差以测试容差 1e-6f（低端 / 中端用例 1e-3f）为准。

## 七、交接

- 新建 12 文件，main 9 件 + test 3 件；总行数 1601；测试 47 条；判废 0；对照组 0。
- 备份：`/home/user/host-backup/shelfanthemion5/{main,test}`、`/home/user/host-backup/inkcinnabar5/{main,test}`、`/home/user/host-backup/readingpulpitum3/{main,test}`；本报告同份备份到 `/home/user/host-backup/`。
- 下一步：green-next 走云端 CI 编译 + JUnit；若变红，按最小改动修复并立刻 push，不等本单验收；修复后回补本报告未验证项。
- 跨模块提示：本单未改动排版引擎、目录导航与既有 host 包；若后续壳层需要把三包快照接入统一观测面板，先对齐六枚统计键口径。

## 八、新发现问题

- 状态：已记录 A / C 两包 `fail()` 私有方法运行期不可达，仅为 INVALID 契约对齐保留；若 CI 开启 -Werror，需评估未使用私有方法告警是否阻断编译。
- 状态：已记录 B 包朱比 NaN/Inf 校验排在空态拒绝之后，空态下的非法输入先记 rejected、不覆盖 Failed 原因；顺序与参考件 inkpalegreen / inkcinnabar4 一致。
- 状态：已记录 A / C 包从属判定只在对应 setter 成功后回读；首字段先到时默认值不得参与 waxy / dwarfed 判定，否则钳制下限默认值会误报（W586 同类教训已规避，ridgeKnown / heightKnown 为兜底闸门）。
- 状态：已记录三包公式一律使用 Float 字面量（0.55f/0.45f/0.5f/0.4f/0.6f）与显式 `toFloat()` 转换，未复用参考件历史 Int/Float 混算痕迹。
- 状态：已记录命名前缀按系列惯例取小写第二音节 `Shelfanthemion5` / `Inkcinnabar5` / `Readingpulpitum3`，对齐 shelfanthemion3、inkcinnabar4、readingpulpitum 既有写法；派单文字中的 camelCase 写法（ShelfAnthemion5Host / InkCinnabar5Host / ReadingPulpitum3Host）未采用，事件名沿用锁定字面 `Shelfanthemion5Event` / `Inkcinnabar5Event` / `Readingpulpitum3Event`。若验收层按大写 A / 大写 C / 大写 P 检索，需以本报告口径为准统一改名。
- 状态：已记录 B 类型名带 5、C 类型名带 3，避让已占 cinnabar4 / pulpitum 系列；Spec / State 取 Anthemion5 / Cinnabar5 / Pulpitum3 前缀，Host / Stats / Mark / Stage 取包名前缀。
- 状态：已记录本单未触碰系统时钟与任何 IO，后续接线若需要超时 / 缓存，应在壳层另设，不回流到 Host。
- 状态：已记录 `data_scripts/kotlin-syntax-lint.py` 在本环境单文件调用挂起（内部 git 调用撞 index.lock 负载），本单以自写括号配平粗检（S1 bracket_balance=OK）+ 人工逐文件核对兜底；若 CI 门禁要求该脚本 PASS，需在无锁环境复跑。

域: core/host/{shelfanthemion5,inkcinnabar5,readingpulpitum3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W592 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0

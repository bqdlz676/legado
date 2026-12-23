# 写码批单 W-589：shelfcavetto3 / inkcobalt3 / readingperistylium3

- 派单编号：W-589
- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 交付形态：纯 JVM，仅 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，不引 core/host 其他包。

## 一、范围

本单新建 3 个 host 子包，每包 4 件（Model / Host / Stats / HostTest），合计 12 文件、1574 行、45 条 `@Test`。

- 包 A `core/src/main/java/io/legado/app/core/host/shelfcavetto3/`
  - `Shelfcavetto3Model.kt`（Cavetto3Spec / Cavetto3State / Shelfcavetto3Event / Shelfcavetto3Mark / Shelfcavetto3Stage）
  - `Shelfcavetto3Host.kt`（Shelfcavetto3Host）
  - `Shelfcavetto3Stats.kt`（Shelfcavetto3Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelfcavetto3/Shelfcavetto3HostTest.kt`（14 条）
- 包 B `core/src/main/java/io/legado/app/core/host/inkcobalt3/`
  - `Inkcobalt3Model.kt`（Cobalt3Spec / Cobalt3State / Inkcobalt3Event / Inkcobalt3Mark / Inkcobalt3Stage）
  - `Inkcobalt3Host.kt`（Inkcobalt3Host）
  - `Inkcobalt3Stats.kt`（Inkcobalt3Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkcobalt3/Inkcobalt3HostTest.kt`（17 条）
- 包 C `core/src/main/java/io/legado/app/core/host/readingperistylium3/`
  - `Readingperistylium3Model.kt`（Peristylium3Spec / Peristylium3State / Readingperistylium3Event / Readingperistylium3Mark / Readingperistylium3Stage）
  - `Readingperistylium3Host.kt`（Readingperistylium3Host）
  - `Readingperistylium3Stats.kt`（Readingperistylium3Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingperistylium3/Readingperistylium3HostTest.kt`（14 条）

避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelfcavetto3（凹圆线脚：轮廓感 / 是否薄刃）

- 判据① hollowMm 钳 [10, 90]，越界计 clamped：常量 `Shelfcavetto3Host.kt:26`（HOLLOW_MIN）、`:29`（HOLLOW_MAX）；钳制发生在 `onSetHollow` `:120`，`coerceIn` `:134`。
- 判据② thicknessMm 钳 [5, 45]，越界计 clamped：常量 `:38`（THICK_MIN）、`:41`（THICK_MAX）；钳制发生在 `onSetThickness` `:157`，`coerceIn` `:174`。
- 判据③ contour = min(1, 凹深/90×0.6 + 厚度/45×0.4)，再钳 [0,1]：`recomputeContour` `Shelfcavetto3Host.kt:199-204`；权重 `:35`（0.6f）、`:47`（0.4f）；基准 `:32`（90f）、`:44`（45f）。
- 判据④ thicknessMm < 12 判 knifeEdge（12 不判）：闸门 `:50`（KNIFE_EDGE_BELOW）；判定 `:179`（仅厚度 setter 回读）；计数 knifeEdgeCount。
- 判据⑤ 同凹深同厚度重复下发幂等，计 idempotent，不改状态：`onSetHollow` / `onSetThickness` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / knifeEdge）/ Empty（未设凹深）/ Failed：`refreshStage` `:222-231`；未设凹深时厚度上报被拒 `:162`；Empty 判定 `:227`。
- 断言基准（计算器独立复算一致，无差异）：90/45 → 1.0；10/5 → 0.1111（0.0667+0.0444，±1e-3）；50/25 → 0.5556（0.3333+0.2222，±1e-3）；厚度 11 薄刃、12 不薄。

### 包 B inkcobalt3（钴蓝：宝蓝调 / 是否花斑）

- 判据① frit 钳 [0, 16]，越界计 clamped：常量 `Inkcobalt3Host.kt:26`（FRIT_MIN）、`:29`（FRIT_MAX）；钳制发生在 `onSetFrit` `:117`，`coerceIn` `:131`。
- 判据② cobaltRatio 钳 [0, 1]；NaN / ±Inf 落 Failed 计 INVALID：常量 `:38`（COBALT_MIN）、`:41`（COBALT_MAX）；非有限校验 `:162`；`coerceIn` `:175`。
- 判据③ royalBlue = min(1, 熔块/16×0.55 + 钴比×0.45)，再钳 [0,1]：`recomputeRoyalBlue` `Inkcobalt3Host.kt:200-204`；权重 `:35`（0.55f）、`:44`（0.45f）。
- 判据④ cobaltRatio > 0.92f 判 streaky（0.92 不判）：闸门 `:47`（STREAKY_ABOVE）；判定 `:180`（仅钴比 setter 回读）；计数 streakyCount。
- 判据⑤ 同熔块同钴比重复下发幂等：`onSetFrit` / `onSetCobalt` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / streaky）/ Empty（未设熔块）/ Failed：`refreshStage` `:223-232`；未设熔块时钴比上报被拒 `:159`；Empty 判定 `:228`。
- 断言基准（计算器独立复算一致，无差异）：16/1 → 1.0；0/0 → 0.0；8/0.5 → 0.5（0.275+0.225）；钴比 0.95 花斑、0.92 不花。

### 包 C readingperistylium3（列柱回廊：围合度 / 是否局促）

- 判据① columns 钳 [4, 28]，越界计 clamped：常量 `Readingperistylium3Host.kt:26`（COL_MIN）、`:29`（COL_MAX）；钳制发生在 `onSetColumns` `:120`，`coerceIn` `:134`。
- 判据② walkMm 钳 [900, 3000]，越界计 clamped：常量 `:38`（WALK_MIN）、`:41`（WALK_MAX）；钳制发生在 `onSetWalk` `:157`，`coerceIn` `:174`。
- 判据③ bound = min(1, 柱数/28×0.45 + 回廊宽/3000×0.55)，再钳 [0,1]：`recomputeBound` `Readingperistylium3Host.kt:199-203`；权重 `:35`（0.45f）、`:47`（0.55f）。
- 判据④ walkMm < 1200 判 cramped（1200 不判）：闸门 `:50`（CRAMPED_BELOW）；判定 `:179`（仅回廊宽 setter 回读）；计数 crampedCount。
- 判据⑤ 同柱数同回廊宽重复下发幂等：`onSetColumns` / `onSetWalk` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设柱数）/ Failed：`refreshStage` `:222-231`；未设柱数时回廊宽上报被拒 `:162`；Empty 判定 `:227`。
- 断言基准（计算器独立复算一致，无差异）：28/3000 → 1.0；4/900 → 0.2293（0.0643+0.165，±1e-3）；16/1950 → 0.6146（0.2571+0.3575，±1e-3）；回廊宽 1100 局促、1200 不局促。

### 统计契约（三包统一）

- 统计键：eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount。
  - A flag = knifeEdgeCount；B flag = streakyCount；C flag = crampedCount。
- 每件 Stats 为 `data class`，禁手写 copy/equals/hashCode/toString；含 `snapshot(): Map<String,Int>`；`companion object { val Empty: XxxStats = XxxStats() }`，companion 只放 Empty。
- 钳制计数只在成功路径记一次；INVALID 不计 rejectedCount，拒数只记空态 / Failed 下被挡回的动作。

## 三、查重五层（目录级口径，全仓口径留 CI）

自检脚本：`/tmp/w589_check.sh`；原始输出：`/tmp/w589_check.out`。脚本内 12 个文件全部为显式路径，无 glob 全仓枚举。

- L1 文件名查重：`filename_dup=0`（12 个文件名互不重复）。
- L2 顶层类型名查重：`type_dup_check_done`，无重复行（24 个 class/interface/enum 名跨三包唯一，逐个计数均为 1）。
- L3 统计键查重：stat_keys=aligned（三包六键同构，仅 flag 键随包不同：knifeEdgeCount / streakyCount / crampedCount）。
- L4 事件类型名查重：`event_dup_check_done`，Set* 跨包唯一（SetHollow/SetThickness、SetFrit/SetCobalt、SetColumns/SetWalk）；Reset 三包各一，属 sealed 契约约定，不构成冲突。
- L5 import 路径查重：`cross_package_import=0`；同包 Host 与 Test 重复引入同包类型各 2 次（12 个不同 import），属预期内重复；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test。

## 四、四闸末行（目录级口径）

- 闸1 文件齐全：`file_presence=OK, total_files=12`
- 闸2 依赖红线：`dependency_redline=OK`（`forbidden_hits=0`；无 android/androidx/java.io/java.nio/系统时钟；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test）
- 闸3 契约口径：`contract=checked, ignore_absent=OK`（三包 Stats 均 data class、snapshot 六键、companion Empty；Reset 为 data object 且调用无括号；`@Ignore=0`；`@Test` 数 A=14 / B=17 / C=14，均 ≥11；手写覆盖 copy/equals/hashCode/toString=0）
- 闸4 隔离红线：`isolation=OK`（`cross_package_import=0`；三包互不 import，未引 core/host 其他子包）

本次未跑无参数 `git status`、未整仓 glob、未跑全仓 lint 主脚本、未编译、未执行任何 git 写命令、未删 index.lock。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响（直接改动的紧邻后果）

- Host 对外只暴露不可变 `state / stage / reason / lastMark / stats`，接线侧只能发事件、不能就地改值；状态迁移全部收口在 Host 内部。
- Reset 复位规格与降级标记，但不清累计统计，观测口径在复位前后保持连续；测试锁定「Reset 后 eventTotal / clampedCount 仍在」。
- 三包事件封闭集合（sealed interface）+ 枚举 Mark/Stage 与参考件 inkpalegreen、shelfmutule5、inkcinnabar4 同构，壳层可按统一模式订阅打点。

### 三阶影响（向外推演的长期后果）

- 后续壳层若给某包新增入参字段，需同步 Stats 字段、snapshot 键与对应测试；三包互不 import，单包演进不会牵连另外两包。
- A / C 入参均为 Int，其 INVALID / Failed 分支为契约对齐保留、运行期不可达；后续若给 A / C 增加 Float 入参，必须先补 NaN / Inf 校验与对应测试，不能直接复用现有钳制路径。
- 统计 flag 键名随包不同（knifeEdgeCount / streakyCount / crampedCount），上层看板聚合时需按包取键，勿写成通用 `<flag>Count` 占位。

### 反例与边界（≥3，逐条有迂回方案）

1. 阈值等值边界：knifeEdge=12 不判、streaky=0.92 不判、cramped=1200 不判——判定为严格小于 / 严格大于，三条等值用例已在测试锁定，防止把闸门写成闭区间。
2. 空数据边界：未设首字段（凹深 / 熔块 / 柱数）时，第二字段上报被拒（rejectedCount+1），快照保持 Empty，不崩、不误算轮廓感 / 宝蓝调 / 围合度。
3. 非有限浮点边界（仅 B）：NaN 与 +Inf 在钳制之前拦截，落 Failed 计 INVALID、写 reason；Failed 之后所有事件一律 REJECTED，不回读脏快照；NaN、+Inf 各有一条独立测试。
4. 双向越界钳制：低于下限、高于上限各走一条钳制路径；clamped 只在成功路径记一次，幂等早退不重复累计。
5. 幂等边界：两值齐备后重复下发同值，计 idempotent，状态与各 flag 计数均不变；首字段未设时不触发幂等判定。
6. 空次字段不误报（A / C）：首字段先到时次字段尚未配给，knifeEdge / cramped 保持 false，不拿钳制默认值参与从属判定；避免空数据把首件成品误标薄刃 / 局促（W586 首版踩过同类坑，已改为仅次字段 setter 回读 flag）。

### 认知成本评估

- 每包三件一测试，命名前缀统一（包名前缀 + Spec/State/Event/Mark/Stage/Host/Stats/HostTest）；常量收口在 Host 的 private companion object，判定公式集中在 recompute 私有方法。
- 状态机四态（Ready/Degraded/Empty/Failed）与既有参考件同构，接手者读懂一件即可类推三包；唯一需要留意的是 flag 计数键名随包变化，以及 B 包多出一条非有限浮点校验路径。

## 六、未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），编译结果待云端 CI。
- 单测：45 条测试未在本机执行，通过情况待 green-next 云端 JUnit。
- 全仓口径 lint / 全仓查重：本单自检为目录级口径，全仓扫描留 CI。
- 公式基准已用计算器独立复算，与派单基准值一致；运行期浮点误差以测试容差 1e-6f（低端用例 1e-3f）为准。

## 七、交接

- 新建 12 文件，main 9 件 + test 3 件；总行数 1574；测试 45 条（A=14 / B=17 / C=14）；判废 0；对照组 0。
- 备份：`/home/user/host-backup/shelfcavetto3/{main,test}`、`/home/user/host-backup/inkcobalt3/{main,test}`、`/home/user/host-backup/readingperistylium3/{main,test}`；本报告同份备份到 `/home/user/host-backup/`。
- 下一步：green-next 走云端 CI 编译 + JUnit；若变红，按最小改动修复并立刻 push，不等本单验收；修复后回补本报告未验证项。
- 跨模块提示：本单未改动排版引擎、目录导航与既有 host 包；若后续壳层需要把三包快照接入统一观测面板，先对齐六枚统计键口径。

## 八、新发现问题

- 状态：已记录 A / C 两包 `fail()` 私有方法运行期不可达，仅为 INVALID 契约对齐保留；若 CI 开启 -Werror，需评估未使用私有方法告警是否阻断编译。
- 状态：已记录 B 包钴比 NaN/Inf 校验排在空态拒绝之后，空态下的非法输入先记 rejected、不覆盖 Failed 原因；顺序与参考件 inkcinnabar4、inkazurite3 一致。
- 状态：已记录三包从属判定只在次字段 setter 回读；首字段先到时默认值不得参与 knifeEdge / streaky / cramped 判定，否则钳制下限默认值会误报（W586 同类教训已规避）。
- 状态：已记录命名前缀口径——派单字面写作 `InkCobalt3Host` / `ReadingPeristylium3Host`，落码按仓库同族「小写二段」约定为 `Inkcobalt3Host` / `Readingperistylium3Host`（对齐 Inkazurite3Host、Inkcinnabar4Host、Readingscalae2Host 与已占 ReadingperistyliumHost）；若验收层按大写字面检索，需以本报告口径为准统一改名。
- 状态：已记录三包公式一律使用 Float 字面量（0.6f/0.4f/0.55f/0.45f/0.45f/0.55f）与显式 `toFloat()` 转换，未复用参考件历史 Int/Float 混算痕迹。
- 状态：已记录本单未触碰系统时钟与任何 IO，后续接线若需要超时 / 缓存，应在壳层另设，不回流到 Host。
- 状态：已记录 L4 查重仅比对 Set* 事件名；`Reset` 在三个 sealed interface 内各声明一次，属契约约定的同名封闭成员，跨包不构成类型冲突。

域: core/host/{shelfcavetto3,inkcobalt3,readingperistylium3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W589 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

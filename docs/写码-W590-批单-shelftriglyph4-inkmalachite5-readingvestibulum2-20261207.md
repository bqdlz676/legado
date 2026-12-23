# 写码批单 W-590：shelftriglyph4 / inkmalachite5 / readingvestibulum2

- 派单编号：W-590
- 日期：2026-12-07
- 分支：wip/q549-q553-20261129
- 交付形态：纯 JVM，仅 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；三包互不 import，不引 core/host 其他包。

## 一、范围

本单新建 3 个 host 子包，每包 4 件（Model / Host / Stats / HostTest），合计 12 文件、1401 行、38 条 `@Test`。

- 包 A `core/src/main/java/io/legado/app/core/host/shelftriglyph4/`（三竖槽饰 triglyph：节奏感 / 是否拥挤）
  - `Shelftriglyph4Model.kt`（Triglyph4Spec / Triglyph4State / Shelftriglyph4Event / Shelftriglyph4Mark / Shelftriglyph4Stage）
  - `Shelftriglyph4Host.kt`（Shelftriglyph4Host）
  - `Shelftriglyph4Stats.kt`（Shelftriglyph4Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/shelftriglyph4/Shelftriglyph4HostTest.kt`（12 条）
- 包 B `core/src/main/java/io/legado/app/core/host/inkmalachite5/`（石绿 malachite：苍翠调 / 是否显纹）
  - `Inkmalachite5Model.kt`（Malachite5Spec / Malachite5State / Inkmalachite5Event / Inkmalachite5Mark / Inkmalachite5Stage）
  - `Inkmalachite5Host.kt`（Inkmalachite5Host）
  - `Inkmalachite5Stats.kt`（Inkmalachite5Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/inkmalachite5/Inkmalachite5HostTest.kt`（14 条）
- 包 C `core/src/main/java/io/legado/app/core/host/readingvestibulum2/`（前庭 vestibulum：过渡感 / 是否狭窄）
  - `Readingvestibulum2Model.kt`（Vestibulum2Spec / Vestibulum2State / Readingvestibulum2Event / Readingvestibulum2Mark / Readingvestibulum2Stage）
  - `Readingvestibulum2Host.kt`（Readingvestibulum2Host）
  - `Readingvestibulum2Stats.kt`（Readingvestibulum2Stats）
  - 测试 `core/src/test/java/io/legado/app/core/host/readingvestibulum2/Readingvestibulum2HostTest.kt`（12 条）

避让区：core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs/*（本报告除外）。

## 二、契约（判据 ↔ 文件:行）

### 包 A shelftriglyph4（三竖槽饰：节奏感 / 是否拥挤）

- 判据① grooves 钳 [2, 6]，越界计 clamped：常量 `Shelftriglyph4Host.kt:26`（GROOVES_MIN）、`:29`（GROOVES_MAX）；钳制发生在 `onSetGrooves` `:99`。
- 判据② glyphMm 钳 [30, 140]，越界计 clamped：常量 `:32`（GLYPH_MIN）、`:35`（GLYPH_MAX）；钳制发生在 `onSetGlyph` `:133`。
- 判据③ rhythm = min(1, 槽数/6×0.4 + 槽宽/140×0.6)，再钳 [0,1]：`rhythmOf` `Shelftriglyph4Host.kt:173-178`。
- 判据④ grooves > 5 判 crowded（5 不判）：闸门 `:38`（CROWDED_ABOVE）；判定 `:181`（仅槽数 setter 成功后回读，crowdSet 闸门）；计数 crowdedCount。
- 判据⑤ 同槽数 / 同槽宽重复下发幂等，计 idempotent，不改状态：`onSetGrooves` / `onSetGlyph` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / crowded）/ Empty（未设槽数）/ Failed：`refreshStage` `:185-191`；未设槽数时槽宽上报被拒 `:137-138`。
- 断言基准（公式复算一致，无差异）：6/140 → 1.0；2/30 → 0.2619（0.1333+0.1286，±1e-3）；4/85 → 0.631（0.2667+0.3643，±1e-3）；槽数 6 挤、5 不挤。

### 包 B inkmalachite5（石绿：苍翠调 / 是否显纹）

- 判据① band 钳 [0, 14]，越界计 clamped：常量 `Inkmalachite5Host.kt:26`（BAND_MIN）、`:29`（BAND_MAX）；钳制发生在 `onSetBand` `:99`。
- 判据② greenRatio 钳 [0, 1]；NaN / ±Inf 在钳制前拦截落 Failed 计 INVALID：常量 `:32`（GREEN_MIN）、`:35`（GREEN_MAX）；非有限校验 `:140`。
- 判据③ verdant = min(1, 条带/14×0.6 + 绿比×0.4)，再钳 [0,1]：`verdantOf` `Inkmalachite5Host.kt:177-183`。
- 判据④ band >= 12 判 banded（11 不判）：闸门 `:38`（BANDED_AT）；判定 `:185`（仅条带 setter 成功后回读，bandedSet 闸门）；计数 bandedCount。
- 判据⑤ 同条带 / 同绿比重复下发幂等：`onSetBand` / `onSetGreen` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / banded）/ Empty（未设条带）/ Failed：`refreshStage` `:189-195`；未设条带时候绿比上报被拒 `:137-138`。
- 断言基准（公式复算一致，无差异）：14/1 → 1.0；0/0 → 0.0；7/0.5 → 0.5（0.3+0.2）；条带 12 纹、11 不纹。

### 包 C readingvestibulum2（前庭：过渡感 / 是否狭窄）

- 判据① depthMm 钳 [600, 4000]，越界计 clamped：常量 `Readingvestibulum2Host.kt:26`（DEPTH_MIN）、`:29`（DEPTH_MAX）；钳制发生在 `onSetDepth` `:99`。
- 判据② openingMm 钳 [400, 2400]，越界计 clamped：常量 `:32`（OPENING_MIN）、`:35`（OPENING_MAX）；钳制发生在 `onSetOpening` `:123`。
- 判据③ threshold = min(1, 进深/4000×0.5 + 门宽/2400×0.5)，再钳 [0,1]：`thresholdOf` `Readingvestibulum2Host.kt:173-179`。
- 判据④ openingMm < 700 判 narrow（700 不判）：闸门 `:38`（NARROW_BELOW）；判定 `:181`（仅门宽 setter 成功后回读，narrowSet 闸门）；计数 narrowCount。
- 判据⑤ 同进深 / 同门宽重复下发幂等：`onSetDepth` / `onSetOpening` 早退分支。
- 判据⑥ 四态 Ready / Degraded（clamped / narrow）/ Empty（未设进深）/ Failed：`refreshStage` `:185-191`；未设进深时门宽上报被拒 `:127-128`。
- 断言基准（公式复算一致，无差异）：4000/2400 → 1.0；600/400 → 0.1583（0.075+0.0833，±1e-3）；2300/1400 → 0.5792（0.2875+0.2917，±1e-3）；门宽 650 窄、700 不窄。

### 统计契约（三包统一）

- 统计键：eventTotal / rejectedCount / clampedCount / `<flag>Count` / idempotentCount / successCount。
  - A flag = crowdedCount；B flag = bandedCount；C flag = narrowCount。
- 每件 Stats 为 `data class`，禁手写 copy/equals/hashCode/toString；含 `snapshot(): Map<String,Int>`；`companion object { val Empty: XxxStats = XxxStats() }`，companion 只放 Empty。
- 钳制计数只在成功路径记一次；INVALID 不计 rejectedCount，拒数只记空态 / Failed 下被挡回的动作。

## 三、查重五层（目录级口径，全仓口径留 CI）

- L1 文件名查重：filename_dup=0（12 个文件名互不重复）。
- L2 顶层类型名查重：type_dup=0（24 个 class/interface/enum/object 名跨三包唯一，逐个计数均为 1）。
- L3 统计键查重：stat_keys=aligned（三包六键同构，仅 flag 键随包不同：crowdedCount / bandedCount / narrowCount）。
- L4 事件类型名查重：event_dup=0（SetGrooves/SetGlyph、SetBand/SetGreen、SetDepth/SetOpening、Reset 互不重名）。
- L5 import 路径查重：跨包 import=0；同包 Host 与 Test 重复引入同包类型各 2 次（属预期内重复，同一包内两处用到），不构成跨包冲突；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test。

## 四、四闸末行（目录级口径）

- 闸1 文件齐全：`file_presence=OK, total_files=12`
- 闸2 依赖红线：`dependency_redline=OK, forbidden_hits=0`（无 android/androidx/java.io/java.nio/系统时钟；第三方 import 仅 org.junit.Assert.* 与 org.junit.Test）
- 闸3 契约口径：`contract=checked, ignore_absent=OK, handwritten_override=0, reset_data_object=3, reset_paren_call=0, tests=38`（三包 Stats 均 data class、snapshot 六键、companion Empty；Reset 为 data object 且调用无括号；@Ignore=0；@Test 数 A=12 / B=14 / C=12，均 ≥11；手写覆盖 copy/equals/hashCode/toString=0）
- 闸4 隔离红线：`isolation=OK, cross_package_import=0, third_party_only=org.junit`（三包互不 import，未引 core/host 其他子包）

自检脚本：`/tmp/w590_check.sh`；原始输出：`/tmp/w590_check.out`。本次未跑无参数 `git status`、未整仓 glob、未跑全仓 lint 主脚本、未编译、未执行任何 git 写命令、未删 index.lock。

## 五、二阶三阶影响、反例边界与认知成本

### 二阶影响（直接改动的紧邻后果）

- Host 对外只暴露不可变 `state / stage / reason / lastMark / stats`，接线侧只能发事件、不能就地改值；状态迁移全部收口在 Host 内部。
- Reset 复位规格与降级标记，但不清累计统计，观测口径在复位前后保持连续；测试锁定「Reset 后 eventTotal / clampedCount 仍在」。
- 三包事件封闭集合（sealed interface）+ 枚举 Mark/Stage 与参考件 inkpalegreen 同构，壳层可按统一模式订阅打点。

### 三阶影响（向外推演的长期后果）

- 后续壳层若给某包新增入参字段，需同步 Stats 字段、snapshot 键与对应测试；三包互不 import，单包演进不会牵连另外两包。
- A / C 入参均为 Int，其 INVALID / Failed 分支为契约对齐保留、运行期不可达；后续若给 A / C 增加 Float 入参，必须先补 NaN / Inf 校验与对应测试，不能直接复用现有钳制路径。
- 统计 flag 键名随包不同（crowdedCount / bandedCount / narrowCount），上层看板聚合时需按包取键，勿写成通用 `<flag>Count` 占位。

### 反例与边界（≥3，逐条有迂回方案）

1. 阈值等值边界：crowded=5 不挤、banded=11 不纹、narrow=700 不窄——判定为严格大于 / 大于等于 / 严格小于，三条等值用例已在测试锁定，防止把闸门写成闭区间。
2. 空数据边界：未设首字段（槽数 / 条带 / 进深）时，第二字段上报被拒（rejectedCount+1），快照保持 Empty，不崩、不误算节奏感 / 苍翠调 / 过渡感。
3. 非有限浮点边界（仅 B）：NaN 与 +Inf 在钳制之前拦截，落 Failed 计 INVALID、写 reason；Failed 之后所有事件一律 REJECTED，不回读脏快照；NaN、+Inf 各有一条独立测试。
4. 双向越界钳制：低于下限、高于上限各走一条钳制路径；clamped 只在成功路径记一次，幂等早退不重复累计。
5. 幂等边界：两值齐备后重复下发同值，计 idempotent，状态与各 flag 计数均不变；首字段未设时不触发幂等判定。
6. 空次字段不误报（A / C）：首字段先到时次字段尚未配给，crowded / narrow 保持 false，不拿钳制默认值参与从属判定；避免空数据把首件成品误标拥挤 / 狭窄（W586 首版踩过同类坑，已改为仅次字段 setter 回读 flag，并以 crowdSet / narrowSet 闸门兜底）。

### 认知成本评估

- 每包三件一测试，命名前缀统一（包名前缀 + Spec/State/Event/Mark/Stage/Host/Stats/HostTest）；常量收口在 Host 的 private companion object，判定公式集中在 recompute 私有方法。
- 状态机四态（Ready/Degraded/Empty/Failed）与既有参考件同构，接手者读懂一件即可类推三包；唯一需要留意的是 flag 计数键名随包变化，以及 B 包多出一条非有限浮点校验路径。

## 六、未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），编译结果待云端 CI。
- 单测：38 条测试未在本机执行，通过情况待 green-next 云端 JUnit。
- 全仓口径 lint / 全仓查重：本单自检为目录级口径，全仓扫描留 CI。
- 公式基准已用计算器独立复算，与派单基准值一致；运行期浮点误差以测试容差 1e-6f（低端用例 1e-3f）为准。

## 七、交接

- 新建 12 文件，main 9 件 + test 3 件；总行数 1401；测试 38 条；判废 0；对照组 0。
- 备份：`/home/user/host-backup/shelftriglyph4/{main,test}`、`/home/user/host-backup/inkmalachite5/{main,test}`、`/home/user/host-backup/readingvestibulum2/{main,test}`；本报告同份备份到 `/home/user/host-backup/`。
- 下一步：green-next 走云端 CI 编译 + JUnit；若变红，按最小改动修复并立刻 push，不等本单验收；修复后回补本报告未验证项。
- 跨模块提示：本单未改动排版引擎、目录导航与既有 host 包；若后续壳层需要把三包快照接入统一观测面板，先对齐六枚统计键口径。

## 八、新发现问题

- 状态：已记录 A / C 两包 `fail()` 私有方法运行期不可达，仅为 INVALID 契约对齐保留；若 CI 开启 -Werror，需评估未使用私有方法告警是否阻断编译。
- 状态：已记录 B 包绿比 NaN/Inf 校验排在空态拒绝之后，空态下的非法输入先记 rejected、不覆盖 Failed 原因；顺序与参考件 inkpalegreen 一致。
- 状态：已记录 A / C 包从属判定只在对应 setter 成功后回读；首字段先到时默认值不得参与 crowded / narrow 判定，否则钳制下限默认值会误报（W586 同类教训已规避，crowdSet / narrowSet 为兜底闸门）。
- 状态：已记录三包公式一律使用 Float 字面量（0.4f/0.6f/0.5f）与显式 `toFloat()` 转换，未复用参考件历史 Int/Float 混算痕迹。
- 状态：已记录命名前缀统一为小写第二音节 `Inkmalachite5` / `Readingvestibulum2`，对齐既有 inkmalachite2、readingvestibulum 系列写法；派单文字中的 camelCase 写法（InkMalachite5 / ReadingVestibulum2）未采用，事件名沿用锁定字面 `Inkmalachite5Event` / `Readingvestibulum2Event`。若验收层按大写 M / 大写 V 检索，需以本报告口径为准统一改名。
- 状态：已记录 B 类型名带 5、C 类型名带 2，避让已占 malachite / vestibulum 系列；Spec / State 取 Malachite5 / Vestibulum2 前缀，Host / Stats / Mark / Stage 取包名前缀。
- 状态：已记录本单未触碰系统时钟与任何 IO，后续接线若需要超时 / 缓存，应在壳层另设，不回流到 Host。

域: core/host/{shelftriglyph4,inkmalachite5,readingvestibulum2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W590 | 新建 12 | 测试 38 条 | 判废 0 | 对照组 0

# 写码-W557 批单：shelfmoulding / inkcinnabar2 / readingcryptoporticus2

## §1 范围

- 派单 W557：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / 协程 / IO / 日志 / 时间 / 随机；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfmoulding/`：线脚（shelf moulding），按起线深度与线脚道数算起伏度，Plane 后越闸门判 Profiled。
- 包 B `core/src/main/java/io/legado/app/core/host/inkcinnabar2/`：朱砂墨（cinnabar），按汞料配比与油料配比算朱光明艳，Seal 后越闸门判 Sealed。`2` 后缀为既定同名消歧约定，与无后缀 `inkcinnabar` 包（纯度 / 研磨时长口径）互不 import。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcryptoporticus2/`：阅览室地下廊（cryptoporticus），按廊间总数与灯位亮度算辉光与已巡廊间数，走满判 Walked。`2` 后缀为消歧约定，与无后缀 `readingcryptoporticus` 包互不 import。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、docs 既有件）；未本地编译、未做任何 git 写操作、未联网。

### 开工前撞名核查（派单要求逐包跑 `git ls-files`）

- 命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`
- `shelfmoulding`：0 命中 → 保留原名。
- `inkcinnabar`：4 个跟踪文件命中（`InkcinnabarHost.kt` / `InkcinnabarModel.kt` / `InkcinnabarStats.kt` / `InkcinnabarHostTest.kt`）→ 按规则换后缀 `inkcinnabar2`；备用名 `inkcinnabar2` 复查 0 命中、目录开工前不存在。
- `readingcryptoporticus`：4 个跟踪文件命中 → 按规则换后缀 `readingcryptoporticus2`；备用名复查 0 命中、目录开工前不存在。
- 报告文件名沿用派单原名（shelfmoulding-inkcinnabar-readingcryptoporticus），实际落盘目录以上述换后缀为准。

### 件清单与物理行数

生产件：
1. `shelfmoulding/ShelfmouldingModel.kt`（87 行）：`MouldingSpec` / `MouldingState` / `MouldingEvent` / `MouldingMark` / `MouldingStage`。
2. `shelfmoulding/ShelfmouldingHost.kt`（254 行）：线脚状态机迁移器。
3. `shelfmoulding/ShelfmouldingStats.kt`（67 行）：计数只读快照 + `bump` / `merge` / `Empty` 兜底。
4. `inkcinnabar2/Inkcinnabar2Model.kt`（89 行）：`CinnabarSpec` / `CinnabarState` / `CinnabarEvent` / `CinnabarMark` / `CinnabarStage`。
5. `inkcinnabar2/Inkcinnabar2Host.kt`（259 行）：朱砂墨状态机迁移器。
6. `inkcinnabar2/Inkcinnabar2Stats.kt`（67 行）：计数只读快照 + `bump` / `merge` / `Empty` 兜底。
7. `readingcryptoporticus2/Readingcryptoporticus2Model.kt`（89 行）：`CryptoporticusSpec` / `CryptoporticusState` / `CryptoporticusEvent` / `CryptoporticusMark` / `CryptoporticusStage`。
8. `readingcryptoporticus2/Readingcryptoporticus2Host.kt`（215 行）：地下廊状态机迁移器。
9. `readingcryptoporticus2/Readingcryptoporticus2Stats.kt`（68 行）：计数只读快照 + `bump` / `merge` / `Empty` 兜底。

测试件：
10. `shelfmoulding/ShelfmouldingHostTest.kt`（170 行，16 @Test）。
11. `inkcinnabar2/Inkcinnabar2HostTest.kt`（172 行，16 @Test）。
12. `readingcryptoporticus2/Readingcryptoporticus2HostTest.kt`（182 行，17 @Test）。

合计 12 件，1719 物理行；测试 49 条（A 16、B 16、C 17）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfmoulding（Host：`core/src/main/java/io/legado/app/core/host/shelfmoulding/ShelfmouldingHost.kt`）

- ① profileDepth ∈ [0, 1]，越界钳回计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:24、27；钳制判定 Host.kt:125；`coerceIn` Host.kt:127。
- ② courseCount ∈ [1, 8]，越界钳回计 clamped：常量 `COURSE_MIN/COURSE_MAX` Host.kt:30、33；钳制判定 Host.kt:152；`coerceIn` Host.kt:154。
- ③ relief = min(1, depth×0.7 + courses×0.03)，钳到 [0,1]：`recomputeRelief()` Host.kt:212-214（权重 `DEPTH_WEIGHT` :36、道数单位 `COURSE_UNIT` :39、上限 `RELIEF_MAX` :42）。
- ④ Plane 后 relief > 0.6 判 Profiled（严格大于）：闸门 `PROFILED_GATE` Host.kt:45；`onPlane()` Host.kt:178；判定 `profiledFlag = relief > PROFILED_GATE` Host.kt:181；分支计数 Host.kt:184。
- ⑤ 同深度同道数同阶段再入幂等，relief 不变：留档 `rememberRaw()` Host.kt:225-227；比对 `isIdempotent()` Host.kt:218-222；分支 Host.kt:140-141、Host.kt:167-168。
- ⑥ 四态 Rough / Planed / Profiled / Reset 穷尽：`refreshStage()` Host.kt:231-237；Stage 枚举 Model.kt:82。
- 模型锚点：`MouldingSpec` Model.kt:23；`MouldingState` Model.kt:35；`MouldingEvent` Model.kt:42（`SetProfile` :45、`SetCourses` :48、`Plane` :51、`Reset` :54）；`MouldingMark` Model.kt:58。
- 统计锚点：`bump` Stats.kt:34；`merge` Stats.kt:44；`snapshot()` Stats.kt:54；`Empty` Stats.kt:65。

### 包 B inkcinnabar2（Host：`core/src/main/java/io/legado/app/core/host/inkcinnabar2/Inkcinnabar2Host.kt`）

- ① mercuryRatio ∈ [0, 1]，越界钳回计 clamped：常量 `MERCURY_MIN/MERCURY_MAX` Host.kt:24、27；钳制判定 Host.kt:125；`coerceIn` Host.kt:127。
- ② oilRatio ∈ [0, 1]，越界钳回计 clamped：常量 `OIL_MIN/OIL_MAX` Host.kt:30、33；钳制判定 Host.kt:157；`coerceIn` Host.kt:159。
- ③ vermilion = min(1, mercury×0.75 + oil×0.2)，钳到 [0,1]：`recomputeVermilion()` Host.kt:217-219（权重 `MERCURY_WEIGHT` :36、`OIL_WEIGHT` :39、上限 `VERMILION_MAX` :42）。
- ④ Seal 后 vermilion > 0.5 判 Sealed（严格大于）：闸门 `SEAL_GATE` Host.kt:45；`onSeal()` Host.kt:183；判定 `sealedFlag = vermilion > SEAL_GATE` Host.kt:185；分支计数 Host.kt:189。
- ⑤ 同汞同油同阶段再入幂等，vermilion 不变：留档 `rememberRaw()` Host.kt:230-232；比对 `isIdempotent()` Host.kt:223-227；分支 Host.kt:140-141、Host.kt:172-173。
- ⑥ 四态 Raw / Ground / Sealed / Reset 穷尽：`refreshStage()` Host.kt:236-242；Stage 枚举 Model.kt:84。
- 模型锚点：`CinnabarSpec` Model.kt:25；`CinnabarState` Model.kt:37；`CinnabarEvent` Model.kt:44（`SetMercury` :47、`SetOil` :50、`Seal` :53、`Reset` :56）；`CinnabarMark` Model.kt:60。
- 统计锚点：`bump` Stats.kt:34；`merge` Stats.kt:44；`snapshot()` Stats.kt:54；`Empty` Stats.kt:65。
- 消歧锚点：Model.kt:11-13 KDoc 注明本包与无后缀 `inkcinnabar` 包互不 import；无后缀包的 `CinnabarSpec`（purityRatio / grindMinutes 口径）与本包 `CinnabarSpec`（mercuryRatio / oilRatio 口径）分属两个包，不交叉引用。

### 包 C readingcryptoporticus2（Host：`core/src/main/java/io/legado/app/core/host/readingcryptoporticus2/Readingcryptoporticus2Host.kt`）

- ① bayCount ∈ [2, 40]，构造入参越界先钳：常量 `BAY_MIN/BAY_MAX` Host.kt:24、27；构造钳制 Host.kt:40（`baseBayCount`，运行期不变更）。
- ② lampLevel ∈ [0, 1]，越界钳回计 clamped：常量 `LAMP_MIN/LAMP_MAX` Host.kt:30、33；钳制判定 Host.kt:113；`coerceIn` Host.kt:115。
- ③ glow = lampLevel×0.9；Step 后 bays+1 封顶 bayCount：辉光折算 Host.kt:117（系数 `GLOW_FACTOR` :36）；Step 自增与封顶 Host.kt:147-159。
- ④ bays >= bayCount 判 Walked（含等号）：判定 `walkedFlag = bays >= baseBayCount` Host.kt:159；分支计数 Host.kt:161。
- ⑤ 同 l 再入 Light 辉光不变；满格再 Step 不变：Light 幂等比对 Host.kt:114；满格幂等分支 Host.kt:152-153；留档 `rememberRaw()` Host.kt:187-188。
- ⑥ 四态 Dark / Lit / Walked / Sealed 穷尽：`refreshStage()` Host.kt:192-198；Stage 枚举 Model.kt:84。
- 模型锚点：`CryptoporticusSpec` Model.kt:25；`CryptoporticusState` Model.kt:37；`CryptoporticusEvent` Model.kt:44（`Light` :47、`Darken` :50、`Step` :53、`Reset` :56）；`CryptoporticusMark` Model.kt:60。
- 统计锚点：`bump` Stats.kt:34；`merge` Stats.kt:44；`snapshot()` Stats.kt:55；`Empty` Stats.kt:66。
- 消歧锚点：Model.kt:11-13 KDoc 注明本包与无后缀 `readingcryptoporticus` 包互不 import；无后缀包的 `CryptoporticusSpec`（corridorLengthM / skylightCount 口径）与本包口径不同，分属两个包。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（A depth、B mercury/oil、C lamp）遇到 NaN / 无穷大直接 `invalidate()` 落 INVALID 并计 rejected，不计 clamped；快照保持原值。
- 三包 Host 构造入参均为 `initial: XSpec`，构造时先把两维钳到合法区间作为基线；`Reset` 回到该基线 / 初始阶段，累计统计不清零。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；`merge` 逐字段相加，零元 `Empty`，满足结合律；`bump(Kind)` 返回新副本，本实例不变。
- 测试 import 的 Host 类名与 main 的 `class ShelfmouldingHost` / `class Inkcinnabar2Host` / `class Readingcryptoporticus2Host` 逐字一致；`Plane` / `Seal` / `Darken` / `Step` / `Reset` 以 `XxxEvent.Xxx`（不带括号）引用。
- 测试框架挂 org.junit（详见 §2A）；core 模块只声明 `libs.junit` 依赖，未声明 kotlin-test，故断言 API 用 JUnit4 的 `@Test` / `assertEquals` / `assertTrue` / `assertFalse`。

## §2A 测试框架订正

- 派单测试框架硬要求：禁止 `kotlin.test`；每个测试文件头部固定 `import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertTrue` / `import org.junit.Assert.assertFalse`；断言 `assertEquals(期望, 实际)`，期望在左；浮点近似 `assertEquals(期望, 实际, 1e-6f)`。
- 工程现实核对：`core/build.gradle:34` 仅 `testImplementation(libs.junit)`，无 kotlin-test 依赖；仓内 core 测试绝大多数用 org.junit。本批 3 个测试件全部 org.junit，未落盘 kotlin.test 版本。
- import 核对：三件头部 import 仅 `org.junit.Test` + `org.junit.Assert.assertEquals` / `assertTrue` / `assertFalse`；无 `kotlin.test`、无 `assertFailsWith`、无 `assertNull`。
- 断言顺序核对：逐条方法核对 `assertEquals(期望, 实际)`，期望在左、实际在右；无 `assertEquals(actual, expected)` 反序用例。三条 Stats 归并用例左参为计算期望（`h.stats.eventTotal * 2`），右参为实际（`merged.eventTotal`），顺序正确。
- 浮点近似：容差统一 `1e-6f`；布尔用 `assertTrue(...)` / `assertFalse(...)`，未引入异常断言。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfmoulding|inkcinnabar2|readingcryptoporticus2'`

```
core/src/main/java/io/legado/app/core/host/inkcinnabar2
core/src/main/java/io/legado/app/core/host/readingcryptoporticus2
core/src/main/java/io/legado/app/core/host/shelfmoulding
core/src/test/java/io/legado/app/core/host/inkcinnabar2
core/src/test/java/io/legado/app/core/host/readingcryptoporticus2
core/src/test/java/io/legado/app/core/host/shelfmoulding
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfmouldingHost\|class Inkcinnabar2Host\|class Readingcryptoporticus2Host\|data class MouldingSpec\|data class CinnabarSpec\|data class CryptoporticusSpec\|class ShelfmouldingStats\|class Inkcinnabar2Stats\|class Readingcryptoporticus2Stats\|class ShelfmouldingHostTest\|class Inkcinnabar2HostTest\|class Readingcryptoporticus2HostTest' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkcinnabar2/Inkcinnabar2Host.kt:20:class Inkcinnabar2Host(initial: CinnabarSpec) {
core/src/main/java/io/legado/app/core/host/inkcinnabar2/Inkcinnabar2Model.kt:25:data class CinnabarSpec(
core/src/main/java/io/legado/app/core/host/inkcinnabar2/Inkcinnabar2Stats.kt:14:data class Inkcinnabar2Stats(
core/src/main/java/io/legado/app/core/host/readingcryptoporticus2/Readingcryptoporticus2Host.kt:20:class Readingcryptoporticus2Host(initial: CryptoporticusSpec) {
core/src/main/java/io/legado/app/core/host/readingcryptoporticus2/Readingcryptoporticus2Model.kt:25:data class CryptoporticusSpec(
core/src/main/java/io/legado/app/core/host/readingcryptoporticus2/Readingcryptoporticus2Stats.kt:14:data class Readingcryptoporticus2Stats(
core/src/main/java/io/legado/app/core/host/shelfmoulding/ShelfmouldingHost.kt:20:class ShelfmouldingHost(initial: MouldingSpec) {
core/src/main/java/io/legado/app/core/host/shelfmoulding/ShelfmouldingModel.kt:23:data class MouldingSpec(
core/src/main/java/io/legado/app/core/host/shelfmoulding/ShelfmouldingStats.kt:14:data class ShelfmouldingStats(
core/src/test/java/io/legado/app/core/host/inkcinnabar2/Inkcinnabar2HostTest.kt:12:class Inkcinnabar2HostTest {
core/src/test/java/io/legado/app/core/host/readingcryptoporticus2/Readingcryptoporticus2HostTest.kt:12:class Readingcryptoporticus2HostTest {
core/src/test/java/io/legado/app/core/host/shelfmoulding/ShelfmouldingHostTest.kt:12:class ShelfmouldingHostTest {
```

本单 Host / Stats / Test 类名命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'Shelfmoulding\|Inkcinnabar2\|Readingcryptoporticus2\|MouldingSpec\|MouldingState\|MouldingEvent\|MouldingMark\|MouldingStage' core/src app/src | grep -v 'host/shelfmoulding/'`

```
本包独有前缀（Shelfmoulding / Inkcinnabar2 / Readingcryptoporticus2 / Moulding*）在三包目录之外 0 命中。
```

补充：`CinnabarSpec` / `CinnabarState` / `CryptoporticusSpec` / `CryptoporticusState` 在无后缀 `inkcinnabar`、`readingcryptoporticus` 两个既有包内各有同名声明，引用的是各自包内符号；本三包 main 源码 import 仅 `kotlin.math.min`，未跨包 import 既有包符号，不属编译错。接线时禁止跨包 import，消歧要求已写入 B / C 包 Model KDoc。

4. HEAD 跟踪层：`git ls-files "core/src/*/java/io/legado/app/core/host/shelfmoulding/*" "core/src/*/java/io/legado/app/core/host/inkcinnabar2/*" "core/src/*/java/io/legado/app/core/host/readingcryptoporticus2/*"`

```
（0 行，新件尚未入索引；本单不做 git 写操作，由调度统一入库）
```

补充：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfmoulding/|host/inkcinnabar2/|host/readingcryptoporticus2/|Shelfmoulding|Inkcinnabar2|Readingcryptoporticus2'` 同样 0 行（rc=1）。

5. green 分支层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -E 'host/shelfmoulding/|host/inkcinnabar2/|host/readingcryptoporticus2/|Shelfmoulding|Inkcinnabar2|Readingcryptoporticus2'`

```
（0 行，rc=1）
```

`origin/wip/q549-q553-20261129` 分支存在，命中为 0 属真无重复，非分支缺失空判。

落盘核验：工作树有并发线在跑 git add/commit/push，`git status --porcelain` 被索引操作拖到超时（RC=124，输出空）；本单改用文件系统直查兜底——`find core/src -type f \( -path '*host/shelfmoulding/*' -o -path '*host/inkcinnabar2/*' -o -path '*host/readingcryptoporticus2/*' \) -name '*.kt'` 列出 12 件（main 9 + test 3），与清单逐字一致；`git ls-files` 只读查询返回空，符合新件未入索引状态。并发线改动可见于 porcelain / 工作树，但均不属本单，未触碰、未提交、未回滚。

## §4 四闸末行原文

1. `python3 /tmp/w557_lint.py`（逐文件纯函数驱动，调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S5/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——按派单提示改逐文件驱动，12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。全仓主流程本轮未跑：`MAIN_LINT_RC=124`（已知超时口径，表依赖分支 `check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility` 留云端 CI）。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4249 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. `python3 data_scripts/check-orphan-entries.py --list`

```
ORPHAN_RC=124（全仓建表超时，本轮未取到清单输出）
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围，此 PASS 近乎空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND：Host 物理 215-259、Test 物理 170-182；Model 物理 87-89、Stats 物理 67-68（名义预算 Model ~75 / Stats ~35，超出部分为派单硬性要求的 `bump` / `merge` monoid 算子与逐条判据 KDoc，有效行 Host 142-171、Test 145-158，均落在 light/test 档内；行数只报不拦，未为压行数砍逻辑）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 坏标记 / 完成态粘性：A 的 Profiled、B 的 Sealed、C 的 Walked 一旦成立，阶段在后续参数回到良好区间时不会自动翻回 Rough/Raw/Dark，须靠对应 Set 事件（清划线脚 / 重新配比 / 重新点灯）或 Reset 翻态。二阶影响：上层若把完成标当「当前仍坏」展示，会看到恢复后仍挂标；接线单需提供显式复位或重测入口。
- 幂等比对用落定阶段：三包都留档「上一条事件处置后的 stage」，同参同 stage 再入才计 idempotent；跨阶段重交同参数不算幂等，会走正常迁移。三阶影响：统计口径里 clamped / 坏标记 / idempotent 互斥，观测打点不可相加解读为三类独立事件。
- 非有限输入落 INVALID 后动作不再推进：三包浮点入口遇 NaN / 无穷大直接 `invalidate()`，快照保持原值；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：INVALID 不是四态之一，阶段保持原值，只有 `reason` 与 `lastMark` 记录；接线侧读取时须区分「阶段未变」与「终态拒收」。
- 构造基线钳制：三包构造入参越界先钳到合法区间，`Reset` 回到该基线；后续事件不再回读原始越界值。三阶影响：若接线侧把构造参数当「用户原始输入」展示，会看到钳后值，需自行保留原始稿。
- C 包廊间总数运行期不变更：`bayCount` 来自构造入参，无对应 Set 事件；后续若要支持运行期改总数，须先补事件再激活钳制分支，不要直接复用 Light 事件的亮度钳制路径。
- Stats monoid 可并发归并：`merge` 逐字段整数相加、结合律成立，后续多实例并行打点后汇总不会丢计数；但 `bump` 返回新副本，Host 内部以 `stats = stats.bump(...)` 替换，不可在外部实例上就地改字段。

### 反例边界（≥3）

1. 阈值严格不等：A「relief > 0.6」、B「vermilion > 0.5」为严格大于，贴边值（相等）不判坏；C「bays >= bayCount」含等号，恰好走满即判 Walked。测试分别锁定 A 双侧近闸、B 双侧近闸、C 恰好满格；若未来把比较改成 `≥` / `≤` / 不等号翻转，这些边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 深度 [0,1] / 道数 [1,8]，B 汞料 [0,1] / 油料 [0,1]，C 廊间 [2,40] / 亮度 [0,1]。
3. 同参再入不推迁移：A 重复 SetProfile 同深度 relief 不变、B 重复 SetMercury 同配比 vermilion 不变、C 重复 Light 同 l 辉光不变；测试各一条锁定 idempotent 计数与快照值不变。C 另锁满格再 Step 不变。
4. Reset 保留累计统计：复位回初始阶段，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
5. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 relief / vermilion / glow 只在测试里以 1e-6f 容差断言，不做严格等值。
6. 钳制不豁免坏标记：参数被钳回后仍按钳后值参与坏标记判定；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免。
7. 无 null 入口：三包 Spec / State 字段均为非空基本类型，不存在 null 兜底路径；派单边界清单里的「null 兜底」在本批由 NaN / 无穷大 INVALID 路径承担非法输入收口，若后续加可空字段须先补 null 判空再激活 REJECTED 分支。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → 非法输入拒入 → 钳制 → 幂等比对 → 迁移计算 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfmoulding / inkcinnabar2 / readingcryptoporticus2`，包内领域前缀为 `Moulding / Cinnabar / Cryptoporticus`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `profiledCount`、B `sealedCount`、C `walkedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。
- B / C 包 `2` 后缀是消歧约定不是版本号：后续新增第三版应继续递增后缀，不得复用无后缀包名；跨包引用前先查 §3 第 3 层符号表。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 49 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。
- 测试框架已按 §2A 订正为 org.junit；JUnit4 运行期红绿与 49 条断言期望值待云端 `testAppDebugUnitTest` 验证，断言顺序与容差已在本地逐条核对。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfmouldingHost` / `Inkcinnabar2Host` / `Readingcryptoporticus2Host`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats` / `snapshot()`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名；`merge` 可用于多实例归并，`bump` 不可外部就地改字段。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 包无运行期改廊间总数事件；B / C 包后缀消歧约定见 §5 认知成本段。

## §8 新发现问题

- 派单 Test 条款禁 `kotlin.test`、固定 org.junit 头部 import：工程现实 core 只挂 JUnit4，本批 3 件全 org.junit，断言顺序与 1e-6f 容差已核对。｜处置：已处置。
- Stats 名义预算 ~35 行，本批 67-68 行：派单硬性要求 `bump` / `merge` monoid 算子与结合律 KDoc，体量必然上浮。｜处置：已处置（有效行 45-46 仍在 light 档内，预算闸只报不拦；未为压行数删算子或 KDoc）。
- 三包非法输入收口为 INVALID 标记而非独立 Failed 态：派单四态枚举未给 Failed，NaN / 无穷大不占阶段位。｜处置：已处置（`reason` + `lastMark=INVALID` 记录，阶段保持原值；后续若要终态拒收须先扩 Stage 枚举）。
- lint 脚本全仓建声明表在满槽并发下前台易超时：本轮逐文件 S1/S2/S3/S4/S5/S6/S7 + 超档纯函数复核返回 PURE-PASS，主流程 `MAIN_LINT_RC=124` 未撞跑；orphan 闸同样 `ORPHAN_RC=124`。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 工作树并发线改动可见：`git status --porcelain` 被并发 git add/commit/push 的索引操作拖到超时，本单落盘核验改走文件系统 `find` + 只读 `git ls-files`；并发线改动不属本单，未 add / commit / push，未读取他人改动内容。｜处置：已处置（§3 落盘核验段已注明边界，入库由调度统一处理）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。

域: core/host/{shelfmoulding,inkcinnabar2,readingcryptoporticus2}
未验证: 编译+单测，待云端 CI
state: 待验

RECEIPT: W557 | 新建 12 | 测试 49 条 | 判废 0 | 对照组 0

CI: 待云端（本地禁编译）

OUT: docs/写码-W557-批单-shelfmoulding-inkcinnabar-readingcryptoporticus-20261206.md

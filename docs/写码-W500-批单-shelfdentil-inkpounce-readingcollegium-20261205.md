# 写码 W-500 · 批单一单三包（书架齿饰 / 墨扑粉 / 阅读学人共读厅）

> 仓库根 `legado/`，分支 `wip/q549-q553-20261129`。本单只写纯 JVM 状态机，不碰排版、渲染与平台类型。

## 1. 范围

新建 12 个纯 Kotlin 文件，三包互不 import，仅用 kotlin 标准库（含 `kotlin.math.min`）与 `org.junit`；禁 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟。

- 包 A `core/src/main/java/io/legado/app/core/host/shelfdentil/`：`ShelfdentilModel.kt`、`ShelfdentilHost.kt`、`ShelfdentilStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfdentil/ShelfdentilHostTest.kt`（18 条 @Test）。
- 包 B `core/src/main/java/io/legado/app/core/host/inkpounce/`：`InkpounceModel.kt`、`InkpounceHost.kt`、`InkpounceStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/inkpounce/InkpounceHostTest.kt`（17 条 @Test）。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcollegium/`：`ReadingcollegiumModel.kt`、`ReadingcollegiumHost.kt`、`ReadingcollegiumStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readingcollegium/ReadingcollegiumHostTest.kt`（15 条 @Test）。

合计物理行 1614；单文件最大 248 行（≤600 硬约束）；@Test 合计 50 条（每包 ≥11）；无 `@Ignore`，无占位断言；Float 断言均带 1e-4 容差。

## 2. 契约（判据 ↔ 文件:行）

### 包 A · shelfdentil（齿饰：齿数 + 国际距 → 匀称度 rhythm / 崩齿 chipped）

| 判据 | 落点 |
| --- | --- |
| ① dentilCount 钳 [4,64]，越界计 clamped | `ShelfdentilHost.kt:21,24`（常量）；`:126` 越界判定，`:127` `coerceIn`，`:136` clampedCount |
| ② gapMm 钳 [2,30]，越界计 clamped | `ShelfdentilHost.kt:30,33`；`:168` 越界判定，`:169` `coerceIn`，`:177` clampedCount |
| ③ rhythm = min(1, 齿数/64×0.5 + (1-间距/30)×0.5)，钳 [0,1] | `ShelfdentilHost.kt:193-197`（`recomputeRhythm`）；权重常量 `:39,42`，基准 `:27,36` |
| ④ rhythm < 0.25 → chipped=true 计 chipped | 闸门 `:48`；齿数事件回读 `:133`；间距事件置位 `:173`，chippedCount `:182` |
| ⑤ 同齿数同间距幂等计 idempotent | 齿数事件 `:119`；间距事件 `:161`；idempotentCount `:121,:163` |
| ⑥ Ready / Degraded(clamped/chipped) / Empty(未设齿数) / Failed | 阶段迁移 `:220-223`；Empty 口径 `:155`；枚举 `ShelfdentilModel.kt:67-72` |

### 包 B · inkpounce（扑粉：松烟粉量 + 筛目数 → 覆盖度 evenness / 结块 clumped）

| 判据 | 落点 |
| --- | --- |
| ① sootPowderG 钳 [0,40]，越界计 clamped | `InkpounceHost.kt:21,24`；`:130` 判定，`:131` `coerceIn`，`:140` clampedCount |
| ② meshCount 钳 [40,400]，越界计 clamped | `InkpounceHost.kt:30,33`；`:168` 判定，`:169` `coerceIn`，`:177` clampedCount |
| ③ evenness = min(1, 粉量/40×0.4 + 目数/400×0.6)，钳 [0,1] | `InkpounceHost.kt:193-197`；权重 `:39,42`，基准 `:27,36` |
| ④ meshCount < 80 → clumped=true 计 clumped | 闸门 `:48`；粉量事件回读 `:137`；目数事件置位 `:173`，clumpedCount `:182` |
| ⑤ 同粉量同目数幂等计 idempotent | 粉量事件 `:123`；目数事件 `:161`；idempotentCount `:125,:163` |
| ⑥ Ready / Degraded(clamped/clumped) / Empty(未设粉量) / Failed | 阶段迁移 `:220-223`；Empty 口径 `:155`；枚举 `InkpounceModel.kt:67-72` |

### 包 C · readingcollegium（共读厅：座圈数 + 议题册数 → 热度 liveliness / 喧闹 noisy）

| 判据 | 落点 |
| --- | --- |
| ① seatRingCount 钳 [1,12]，越界计 clamped | `ReadingcollegiumHost.kt:24,27`；`:129` 判定，`:130` `coerceIn`，`:139` clampedCount |
| ② topicVolumeCount 钳 [1,60]，越界计 clamped | `ReadingcollegiumHost.kt:33,36`；`:167` 判定，`:168` `coerceIn`，`:176` clampedCount |
| ③ liveliness = min(1, 座圈/12×0.5 + 册数/60×0.5)，钳 [0,1] | `ReadingcollegiumHost.kt:192-196`；权重 `:42,45`，基准 `:30,39` |
| ④ liveliness > 0.9 → noisy=true 计 noisy | 闸门 `:51`；座圈事件回读 `:136`；册数事件置位 `:172`，noisyCount `:181` |
| ⑤ 同座圈同册数幂等计 idempotent | 座圈事件 `:122`；册数事件 `:160`；idempotentCount `:124,:162` |
| ⑥ Ready / Degraded(clamped/noisy) / Empty(未设座圈) / Failed(保留终态) | 阶段迁移 `:219-222`；Empty 口径 `:154`；枚举 `ReadingcollegiumModel.kt:67-72` |

统计件契约：三包 Stats 均为 `data class`，`snapshot(): Map<String,Int>`，`companion object { val Empty: XxxStats = XxxStats() }`；未手写 `copy/equals/hashCode/toString`。统计键：`eventTotal / rejectedCount / clampedCount / <降级词>Count / idempotentCount / successCount`。

## 3. 查重五层

- L1 目录名：`find core app -type d | grep -iE 'shelfdentil|inkpounce|readingcollegium'`
  输出仅本批六个新目录（main/test 各三），无同名既有目录。
- L2 类/接口/枚举声明：`grep -rnE 'class (ShelfdentilHost|InkpounceHost|ReadingcollegiumHost)|data class (DentilSpec|DentilState|PounceSpec|PounceState|CollegiumSpec|CollegiumState)|sealed interface (ShelfdentilEvent|InkpounceEvent|ReadingcollegiumEvent)|enum class (ShelfdentilMark|ShelfdentilStage|InkpounceMark|InkpounceStage|ReadingcollegiumMark|ReadingcollegiumStage)|class (ShelfdentilStats|InkpounceStats|ReadingcollegiumStats)' core/src app/src`
  24 条命中全部落在本批 12 个新文件内，无既有同名声明。
- L3 裸符号外引：`grep -rnE 'DentilSpec|DentilState|Shelfdentil|PounceSpec|PounceState|Inkpounce|CollegiumSpec|CollegiumState|Readingcollegium' core/src app/src | grep -vE 'host/(shelfdentil|inkpounce|readingcollegium)/'`
  输出：`L3-NONE-OUTSIDE`（新符号在本批目录之外零引用）。
- L4 HEAD 基线：`git ls-tree -r --name-only HEAD | grep -iE 'shelfdentil|inkpounce|readingcollegium'` → `HEAD-NONE`。
- L5 origin/green：`git ls-tree -r --name-only origin/green | grep -iE 'shelfdentil|inkpounce|readingcollegium'` → `GREEN-NONE`。

备注：`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2` 及 `help/{artifact,bubble}` 等避让区未触碰；无同名 FQN 碰撞。

## 4. 四闸末行

- 闸 1 `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`
  首跑 120s 超时 `RC=124`（慢盘全仓 5881 个 .kt，单 glob 实测 87.92s，符合派单提示的满槽超时预判）；放宽到 290s 复跑末行：`KOTLIN-LINT: PASS（12 个文件）`，`RC=0`。
  兜底复核（逐文件驱动，仅跑不依赖全仓索引的 S1 配平 / S2 条件尾逗号 / S3 模板粘汉字 / S5 内联 hex / S6 内部 import / S9 仅样式参数 / S4 超大行 / S8b 单位扩展）末行：`W500-S1S2-RECHECK: PASS（12 个文件，跳过 S7/S8 全仓索引项）`，`RC=0`。S7 可见性、S8 同包出处按人工同包声明核对：三包符号均同包声明，import 仅 `kotlin.math.min` 与 `org.junit.*`。
- 闸 2 `python3 data_scripts/check-core-purity.py`
  末行：`✓ core 纯净：3559 个 .kt 无平台/androidx 与 ui 反向依赖`，`RC=0`。
- 闸 3 `python3 data_scripts/check-orphan-entries.py --list`
  末行：`扫描声明 19 个；无外部引用 0 个：`，`RC=0`。（默认根为 astro/ 与 host/Sky*，本批三包不在默认根内；新 Host 尚无生产调用方，属未接线常态，见未验证项。）
- 闸 4 `python3 data_scripts/check-line-budget.py <12 文件>`
  末行：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，`RC=0`；12 件全部 IN-BAND。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 二阶影响
- 三包状态机互不 import，后续接线层只能发事件、读 `state` / `stats` 快照，内部可变字段均 `private set`，不存在绕开 `dispatch` 直改状态的通道。
- 降级标记 `degraded` 粘滞：一旦发生 clamped / 降级词事件即置位，只有 `Reset` 清；后续合规输入不会让阶段从 Degraded 回弹 Ready，上层降级提示不会闪烁。

### 三阶影响
- `snapshot()` 键名稳定，观测打点可长期依赖；新增统计字段只能向后追加，不改名。
- Empty 口径以「首条主参数（齿数 / 粉量 / 座圈）是否已知」为准，次参数先到一律 REJECTED 并保持 Empty；这一口径会被后续聚合层复用，跨包拼状态时不可互换主次参数。
- 幂等比对用原始上报值：钳制后同值重复上报计 idempotent 而非 success，不重复累计钳制 / 降级计数，统计口径不会被重复点击放大。

### 反例边界（≥3，均有对应测试）
1. 闸门临界方向：A `rhythm == 0.25` 不崩齿（严格 `<`，见 `ShelfdentilHostTest.kt` `rhythm exactly quarter does not chip`）；B `mesh == 80` 不结块（严格 `<`，见 `mesh below eighty clumps but mesh eighty does not`）；C `liveliness == 0.9` 不喧闹（严格 `>`，见 `liveliness exactly nine tenths does not get noisy`）。
2. 钳制后仍可触发降级词：B `mesh=30` 钳到 40，40 仍 `<80` 照样结块（`clamped low mesh still clumps after clamp`）；同一条事件主标记只记一个，clampedCount 与 clumpedCount 分别累计，不双记主标记。
3. 空数据不误报：次参数未设前，主参数事件回读的降级词标记保持 false（chipped/clumped/noisy 均要求对应次参数 known 才置位），避免空态误报降级。
4. 非有限浮点进 Failed：A 间距、B 粉量为 NaN / ±Inf 时进 Failed，后续事件一律 REJECTED；C 双 Int 无非有限通道（见未验证项）。

### 认知成本
- 三包同构模板：`Model(Spec/State/Event/Mark/Stage) → Host(迁移) → Stats(观测) → Test(判据)`，接手者读懂一包即可类推另两包；主件 247-248 行、测试 168-194 行。
- 无继承、无反射、无平台类型、无系统时钟；私有常量收口在 Host 的 `private companion object`；命名参数与 data class 字段逐字一致。
- 唯一需要额外留意：C 包 Failed 终态与 INVALID 标记为对称保留位，当前事件集不触发；其余两包 Failed 由非有限浮点触发。

## 6. 未验证项

- 编译 + 单测未在本地运行（禁本地编译 / 禁跑 gradlew/javac/kotlinc），待 green-next 云端 CI 出绿；本批 50 条 @Test 未实际执行过。
- 包 C `ReadingcollegiumHost` 的 Failed / INVALID 通道：双 Int 输入无 NaN / Inf，当前事件集不可达；`fail()` 为保留收口，无测试覆盖该分支。
- 闸 3 孤儿扫描默认根未覆盖本三包目录；三个新 Host 暂无生产调用方，接线后需复核是否为孤儿入口。
- Stats `copy(...)` 由 data class 生成，未手写；其生成行为待编译器确认。

## 7. 交接

- 接线侧后续按需 `new ShelfdentilHost() / InkpounceHost() / ReadingcollegiumHost()`，调 `dispatch(event)`，消费 `state` 快照与 `stats.snapshot()`；事件封闭集合已收口，新增动作需扩 sealed interface 并补分支。
- 观测键名：`eventTotal`、`rejectedCount`、`clampedCount`、`chippedCount|clumpedCount|noisyCount`、`idempotentCount`、`successCount`。
- 本批未顺手优化其他模块；避让区（core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、ForceLayout.kt、assets/*）一律未改；docs 下仅新增本 W500 报告，未改动既有文档。

## 8. 新发现问题

- 已处置：W500 三目录在 main 与 test 下均不存在，HEAD 与 origin/green 无同名文件，全仓裸符号零外引，无撞名风险。
- 已入队：`kotlin-syntax-lint.py` 在慢盘全仓 glob（5881 个 .kt）下 120s 内 rc=124；本次放宽超时至 290s 后 PASS，后续满槽并发派单宜逐文件驱动或预先调 S1/S2 配平函数复核。
- 待裁：包 C 双 Int 输入无非有限通道，Failed 终态与 INVALID 标记为对称保留；是否后续补 `DataMissing` / 非法整数事件通道，待主控裁定。
- 已处置：本批 12 文件未引入 android / androidx / java.io / java.nio / 系统时钟，core-purity 闸 RC=0。
- 已入队：闸 3 孤儿机检默认根（astro/、host/Sky*）不含本批 host 子包族，三包新 Host 接线前不会被该闸覆盖，建议后续把 core/host 新族纳入扫描根。

---

域: core/host/{shelfdentil,inkpounce,readingcollegium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W500 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0

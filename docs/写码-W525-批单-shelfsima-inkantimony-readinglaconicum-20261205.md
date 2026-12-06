# 写码报告 W-525 · 批单一单三包（宿主状态机三件 ×3）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfsima,inkantimony,readinglaconicum}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfsima/`：`ShelfsimaModel.kt`（75 行）、`ShelfsimaHost.kt`（237 行）、`ShelfsimaStats.kt`（39 行）；测试 `core/src/test/java/io/legado/app/core/host/shelfsima/ShelfsimaHostTest.kt`（172 行，16 例）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkantimony/`：`InkantimonyModel.kt`（75 行）、`InkantimonyHost.kt`（227 行）、`InkantimonyStats.kt`（39 行）；测试 `core/src/test/java/io/legado/app/core/host/inkantimony/InkantimonyHostTest.kt`（163 行，15 例）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readinglaconicum/`：`ReadinglaconicumModel.kt`（75 行）、`ReadinglaconicumHost.kt`（225 行）、`ReadinglaconicumStats.kt`（39 行）；测试 `core/src/test/java/io/legado/app/core/host/readinglaconicum/ReadinglaconicumHostTest.kt`（152 行，14 例）。
- 12 件物理行合计 1518 行；单文件均 ≤600 行。纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟 / 线程 / 随机数。
- 本单未碰 `core/host` 其他子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2`、`app/src/main/java/io/legado/app/help/*`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`；除本报告外未改 `docs/*`。

## 2. 三包契约（判据 ↔ 文件:行）

### 2.1 包 A · 反曲线脚 shelfsima（上凹弧深 / 过渡厚度 → 冠部收束 / 崩边）

公开签名：
- `data class SimaSpec(concaveDepthMm: Float, transitionMm: Float)`（ShelfsimaModel.kt:16）
- `data class SimaState(spec: SimaSpec, crowning: Float, chipped: Boolean)`（ShelfsimaModel.kt:28）
- `sealed interface ShelfsimaEvent`：`SetDepth(v)` / `SetTransition(v)` / `Reset`（ShelfsimaModel.kt:35）
- `enum class ShelfsimaMark`：`PLAIN / CLAMPED / CHIPPED / IDEMPOTENT / REJECTED / FAILED_INPUT`（ShelfsimaModel.kt:48）
- `enum class ShelfsimaStage`：`Ready / Degraded / Empty / Failed`（ShelfsimaModel.kt:70）
- `class ShelfsimaHost`：`dispatch(event): SimaState`；可读字段 `state / stage / reason / lastMark / stats`（ShelfsimaHost.kt:24、97）
- `data class ShelfsimaStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfsimaStats.kt:13、37）

判据落点：
- 判据 ①（concaveDepthMm 钳到 [3,45]，越界计 clamped）：ShelfsimaHost.kt:28 常量 `DEPTH_MIN/DEPTH_MAX`；ShelfsimaHost.kt:101 `onSetDepth`；ShelfsimaHost.kt:111 `coerceIn`。
- 判据 ②（transitionMm 钳到 [2,30]，越界计 clamped）：ShelfsimaHost.kt:34 常量 `TRANSITION_MIN/TRANSITION_MAX`；ShelfsimaHost.kt:140 `onSetTransition`；ShelfsimaHost.kt:154 `coerceIn`。
- 判据 ③（crowning = min(1, 弧深/45×0.6 + 过渡/30×0.4)，钳到 [0,1]）：ShelfsimaHost.kt:184 `recompute`；ShelfsimaHost.kt:187 `coerceIn(0f, CROWN_MAX)`。
- 判据 ④（concaveDepthMm > transitionMm×3 → chipped=true，计 chipped）：ShelfsimaHost.kt:43 倍率 `CHIPPED_RATIO`；ShelfsimaHost.kt:188 判定；ShelfsimaHost.kt:127 / 170 计数。
- 判据 ⑤（同 depth+transition 幂等，计 idempotent）：ShelfsimaHost.kt:114、157 幂等分支；不改状态、不重复计成功。
- 判据 ⑥（Ready / Degraded（有 clamped/chipped）/ Empty（未设弧深）/ Failed）：ShelfsimaHost.kt:205 `refreshStage`；ShelfsimaHost.kt:209 分支收口。

### 2.2 包 B · 锑黄墨 inkantimony（矿粉细度 / 烧成温度 → 金黄覆盖 / 析出）

公开签名：
- `data class AntimonySpec(powderMicron: Float, fireTempC: Int)`（InkantimonyModel.kt:16）
- `data class AntimonyState(spec: AntimonySpec, coverage: Float, exuded: Boolean)`（InkantimonyModel.kt:28）
- `sealed interface InkantimonyEvent`：`SetPowder(v)` / `SetTemp(t)` / `Reset`（InkantimonyModel.kt:35）
- `enum class InkantimonyMark`：`PLAIN / CLAMPED / EXUDED / IDEMPOTENT / REJECTED / FAILED_INPUT`（InkantimonyModel.kt:48）
- `enum class InkantimonyStage`：`Ready / Degraded / Empty / Failed`（InkantimonyModel.kt:70）
- `class InkantimonyHost`：`dispatch(event): AntimonyState`；可读字段 `state / stage / reason / lastMark / stats`（InkantimonyHost.kt:26、94）
- `data class InkantimonyStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkantimonyStats.kt:13、37）

判据落点：
- 判据 ①（powderMicron 钳到 [1,80]，越界计 clamped）：InkantimonyHost.kt:28 常量 `POWDER_MIN/POWDER_MAX`；InkantimonyHost.kt:98 `onSetPowder`；InkantimonyHost.kt:108 `coerceIn`。
- 判据 ②（fireTempC 钳到 [200,1100]，越界计 clamped）：InkantimonyHost.kt:34 常量 `TEMP_MIN/TEMP_MAX`；InkantimonyHost.kt:137 `onSetTemp`；InkantimonyHost.kt:147 `coerceIn`。
- 判据 ③（coverage = min(1, (80-细度)/79×0.5 + 温度/1100×0.5)，钳到 [0,1]）：InkantimonyHost.kt:176 `recompute`；InkantimonyHost.kt:178 `coerceIn(0f, COVER_MAX)`。
- 判据 ④（fireTempC > 900 → exuded=true，计 exuded）：InkantimonyHost.kt:43 阈值 `EXUDE_TEMP`；InkantimonyHost.kt:179 判定；InkantimonyHost.kt:124 / 162 计数。
- 判据 ⑤（同 powder+temp 幂等，计 idempotent）：InkantimonyHost.kt:111、150 幂等分支。
- 判据 ⑥（Ready / Degraded（有 clamped/exuded）/ Empty（未设粉末）/ Failed）：InkantimonyHost.kt:195 `refreshStage`；InkantimonyHost.kt:199 分支收口。

### 2.3 包 C · 阅读干蒸室 readinglaconicum（室温 / 热源数 → 书页干燥 / 焦脆）

公开签名：
- `data class LaconicumSpec(chamberTempC: Int, heatSourceCount: Int)`（ReadinglaconicumModel.kt:16）
- `data class LaconicumState(spec: LaconicumSpec, dryness: Float, brittle: Boolean)`（ReadinglaconicumModel.kt:28）
- `sealed interface ReadinglaconicumEvent`：`SetTemp(t)` / `SetSources(n)` / `Reset`（ReadinglaconicumModel.kt:35）
- `enum class ReadinglaconicumMark`：`PLAIN / CLAMPED / BRITTLE / IDEMPOTENT / REJECTED / FAILED_INPUT`（ReadinglaconicumModel.kt:48）
- `enum class ReadinglaconicumStage`：`Ready / Degraded / Empty / Failed`（ReadinglaconicumModel.kt:70）
- `class ReadinglaconicumHost`：`dispatch(event): LaconicumState`；可读字段 `state / stage / reason / lastMark / stats`（ReadinglaconicumHost.kt:28、96）
- `data class ReadinglaconicumStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadinglaconicumStats.kt:13、37）

判据落点：
- 判据 ①（chamberTempC 钳到 [20,120]，越界计 clamped）：ReadinglaconicumHost.kt:30 常量 `TEMP_MIN/TEMP_MAX`；ReadinglaconicumHost.kt:100 `onSetTemp`；ReadinglaconicumHost.kt:105 `coerceIn`。
- 判据 ②（heatSourceCount 钳到 [0,6]，越界计 clamped）：ReadinglaconicumHost.kt:36 常量 `SOURCES_MIN/SOURCES_MAX`；ReadinglaconicumHost.kt:134 `onSetSources`；ReadinglaconicumHost.kt:144 `coerceIn`。
- 判据 ③（dryness = min(1, (120-室温)/100×0.4 + 热源数/6×0.6)，钳到 [0,1]）：ReadinglaconicumHost.kt:173 `recompute`；ReadinglaconicumHost.kt:176 `coerceIn(0f, DRY_MAX)`。
- 判据 ④（chamberTempC > 85 → brittle=true，计 brittle）：ReadinglaconicumHost.kt:45 阈值 `BRITTLE_TEMP`；ReadinglaconicumHost.kt:177 判定；ReadinglaconicumHost.kt:121 / 159 计数。
- 判据 ⑤（同 temp+sources 幂等，计 idempotent）：ReadinglaconicumHost.kt:108、147 幂等分支。
- 判据 ⑥（Ready / Degraded（有 clamped/brittle）/ Empty（未设室温）/ Failed）：ReadinglaconicumHost.kt:193 `refreshStage`；ReadinglaconicumHost.kt:197 分支收口。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfsima|inkantimony|readinglaconicum'
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkantimony
core/src/main/java/io/legado/app/core/host/readinglaconicum
core/src/main/java/io/legado/app/core/host/shelfsima
core/src/test/java/io/legado/app/core/host/inkantimony
core/src/test/java/io/legado/app/core/host/readinglaconicum
core/src/test/java/io/legado/app/core/host/shelfsima
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class ShelfsimaHost\|class InkantimonyHost\|class ReadinglaconicumHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkantimony/InkantimonyHost.kt:24:class InkantimonyHost {
core/src/main/java/io/legado/app/core/host/readinglaconicum/ReadinglaconicumHost.kt:26:class ReadinglaconicumHost {
core/src/main/java/io/legado/app/core/host/shelfsima/ShelfsimaHost.kt:24:class ShelfsimaHost {
core/src/test/java/io/legado/app/core/host/inkantimony/InkantimonyHostTest.kt:16:class InkantimonyHostTest {
core/src/test/java/io/legado/app/core/host/readinglaconicum/ReadinglaconicumHostTest.kt:16:class ReadinglaconicumHostTest {
core/src/test/java/io/legado/app/core/host/shelfsima/ShelfsimaHostTest.kt:16:class ShelfsimaHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SimaSpec|SimaState|ShelfsimaEvent|ShelfsimaMark|ShelfsimaStage|ShelfsimaHost|ShelfsimaStats|AntimonySpec|AntimonyState|InkantimonyEvent|InkantimonyMark|InkantimonyStage|InkantimonyHost|InkantimonyStats|LaconicumSpec|LaconicumState|ReadinglaconicumEvent|ReadinglaconicumMark|ReadinglaconicumStage|ReadinglaconicumHost|ReadinglaconicumStats)\b' core/src app/src | grep -vE 'core/src/(main|test)/java/io/legado/app/core/host/(shelfsima|inkantimony|readinglaconicum)/'
```
输出：无命中（退出码 1）。本单三包目录之外，core/src 与 app/src 均无同名简单类型。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'shelfsima|inkantimony|readinglaconicum'
```
输出：无命中（退出码 1）。本单 12 个文件 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'shelfsima|inkantimony|readinglaconicum'
```
输出：无命中（退出码 1）。本单三包路径在远支 0 行。

## 4. 四闸末行原文

### 闸 1 · 语法级预检（kotlin-syntax-lint）

- 全量脚本 `python3 data_scripts/kotlin-syntax-lint.py <files>` 在本仓并发负载下复现 rc=124 超时（脚本内 S7/S8 依赖全仓 glob 收集声明表，单文件驱动同样挂在该段）。按派单提示改为逐文件驱动 S1/S2/S4 纯函数复核（另带 S6 internal import、S3 style-only-params），驱动脚本落 `/tmp/fast_lint_w525.py`（临时脚本，不入仓）。
- 逐文件复核命令：
```
python3 /tmp/fast_lint_w525.py
```
末行原文：
```
FAST-LINT S1/S2/S4+S6/S3: PASS（12 个文件）
```
- 如实说明：S7（可见性传递）、S8（符号出处 / 包归属）两条依赖全仓扫描的机检本地未复跑，随云端 CI 全量 lint 确认；本单未据此谎报全量 PASS。

### 闸 2 · core 纯净度

命令：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3853 个 .kt 无平台/androidx 与 ui 反向依赖
```

### 闸 3 · 孤儿入口清单

命令：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根不含 `core/host` 新子目录；本单三包公开符号暂无生产调用方，待壳层接线（见 §7 交接）。

### 闸 4 · 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND，物理行最高 237（ShelfsimaHost.kt）。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SimaState` / `AntimonyState` / `LaconicumState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。Stats 七字段在三包同构（eventTotal / rejectedCount / failedCount / clampedCount / 特征计数 / idempotentCount / successCount），后续若出第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类。
- 三阶后果：阈值与系数全部集中在 Host 私有 companion（钳制边界、饱和上限、触发倍率 / 温度阈值），日后调参只改常量、不动迁移逻辑；命名前缀（Sima*/Antimony*/Laconicum*）跨包引用时须显式 FQN，避免与既有 host 包简单类型撞名。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：未设弧深 / 矿粉 / 室温一律落 `Empty`，不抛异常；第二字段先于第一字段发送（先设过渡厚度 / 温度 / 热源数）被拒入，快照保持空态，记 `rejectedCount`，不产生半成品规格。
2. 双向越界钳制：低于下限与高于上限各钳到对应边界，钳制只在成功路径记一次 `clampedCount`；钳后值立即参与公式重算与特征判定。
3. 非有限浮点：包 A 弧深 / 过渡厚度、包 B 矿粉细度收到 `NaN` / `±Infinity` 时进 `Failed` 终端，后续事件一律拒入；快照内不出现 NaN，`reason` 携带可读原因。
4. 幂等：同一归一化配对连发，状态不漂移、不重复计成功，只记 `idempotentCount`，`lastMark = IDEMPOTENT`。
5. 极端配比：满配输入（弧深 45 / 过渡 30、矿粉 1 / 温度 1100、室温 20 / 热源 6）收束度 / 覆盖度 / 干燥度饱和到 1.0；低温满热源干燥度同样封顶 1.0，不越界。
6. 降级锁存：发生过 clamped / chipped / exuded / brittle 后保持 `Degraded`，只有 `Reset` 才清降级位；Reset 不清累计统计（eventTotal 等保留）。

### 5.3 认知成本

- 每包三件套：Model（Spec / State / Event / Mark / Stage）、Host（迁移器）、Stats（只读累计）；上手主线只有一条「事件进、快照出」。
- Stats 中 `failedCount` 在包 C 恒为 0，是对齐三包统计契约的保留字段位，不是漏实现；`rejectedCount` 口径为空态 / Failed 下被挡回的动作，与钳制、特征计数互不重叠。
- 同包内裸引用 Model 类型无需显式 import；跨包引用本包符号须走全限定名。Host 私有 companion 只放阈值常量，不嵌套类型。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test`（16 + 15 + 14）未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理独立重算每条判据。断言中的参考值（0.6 收束度、0.48044 覆盖度、0.54 干燥度、满配饱和 1.0）为参考实现口径，不作单测通过凭证。
- S7 可见性 / S8 符号出处与包归属机检：依赖全仓 glob，本地未复跑，随 CI 全量 lint 确认。
- 壳层接线：三包公开状态机暂无生产调用方，地图 / 阅读页对应控件尚未接线，不在本单。
- 未执行任何 git 写操作：未 add / commit / push / stash / checkout / restore。

## 7. 交接

- 待壳层接线：`ShelfsimaHost` / `InkantimonyHost` / `ReadinglaconicumHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为角线工艺域、墨色烧制域、干蒸温控域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。
- 同名类型口径：3.3 符号层已确认本单简单类型在 core/host 其他包与 app/src 无同名；后续若两路口径需要合并，应按 FQN 核对，本单未改任何既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 新发现问题

- 观察项（待裁）：`check-orphan-entries.py` 默认扫描根不含 `core/host` 新子目录，本单三包公开符号零外部引用也不会被闸报出；是否在闸配置补 host 根目录，交主控裁决。
- 观察项（已入队）：readinglaconicum 两个入参均为 Int，契约事件集不存在非有限浮点入口，`Failed` 分支保留但公开事件不可达，`failedCount` 恒 0；待后续若扩展 Float 入参，再接对应触发路径，当前不补死代码分支。
- 观察项（已处置）：shelfsima 在过渡厚度未设前由 `transitionSet` 守卫，避免默认 0 被 `深度 > 过渡×3` 误判崩边；该边界已写入 Host KDoc 与 `fresh host starts empty` 等测试，复核无遗漏。

## 9. 回执

域: core/host/{shelfsima,inkantimony,readinglaconicum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W525 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

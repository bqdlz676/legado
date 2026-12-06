# 写码报告 W-533 · 批单一单三包（宿主状态机三件 ×3）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfbalteus,inkmiltos,readingcrypta}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfbalteus/`：`ShelfbalteusModel.kt`（72 行）、`ShelfbalteusHost.kt`（258 行）、`ShelfbalteusStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/shelfbalteus/ShelfbalteusHostTest.kt`（171 行，16 例）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkmiltos/`：`InkmiltosModel.kt`（72 行）、`InkmiltosHost.kt`（255 行）、`InkmiltosStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/inkmiltos/InkmiltosHostTest.kt`（170 行，16 例）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingcrypta/`：`ReadingcryptaModel.kt`（72 行）、`ReadingcryptaHost.kt`（257 行）、`ReadingcryptaStats.kt`（38 行）；测试 `core/src/test/java/io/legado/app/core/host/readingcrypta/ReadingcryptaHostTest.kt`（169 行，16 例）。
- 12 件物理行合计 1610 行；单文件均 ≤600 行（最高 258 行）。纯 JVM：仅用 kotlin 标准库（`kotlin.math.min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟 / 线程 / 随机数。
- 本单未碰 `core/host` 其他子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2`、`app/src/main/java/io/legado/app/help/*`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`；除本报告外未改 `docs/*`。未执行任何 git 写操作。

## 2. 三包契约（判据 ↔ 文件:行）

### 2.1 包 A · 腰线 shelfbalteus（腰高 / 分段接缝数 → 横向束腰 / 错台）

公开签名：
- `data class BalteusSpec(waistHeightMm: Float, jointCount: Int)`（ShelfbalteusModel.kt:14）
- `data class BalteusState(spec: BalteusSpec, cinch: Float, stepped: Boolean)`（ShelfbalteusModel.kt:26）
- `sealed interface ShelfbalteusEvent`：`SetWaist(v)` / `SetJoints(n)` / `Reset`（ShelfbalteusModel.kt:33）
- `enum class ShelfbalteusMark`：`PLAIN / CLAMPED / STEPPED / IDEMPOTENT / REJECTED / INVALID`（ShelfbalteusModel.kt:46）
- `enum class ShelfbalteusStage`：`Ready / Degraded / Empty / Failed`（ShelfbalteusModel.kt:67）
- `class ShelfbalteusHost`：`dispatch(event): BalteusState`；可读字段 `state / stage / reason / lastMark / stats`（ShelfbalteusHost.kt:24、67、79、107）
- `data class ShelfbalteusStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfbalteusStats.kt:13、24、36）

判据落点：
- 判据 ①（waistHeightMm 钳到 [8,160]，越界计 clamped）：ShelfbalteusHost.kt:28-31 常量 `WAIST_MIN/WAIST_MAX`；ShelfbalteusHost.kt:116 `onSetWaist`；ShelfbalteusHost.kt:134 `coerceIn`。
- 判据 ②（jointCount 钳到 [1,20]，越界计 clamped）：ShelfbalteusHost.kt:34-37 常量 `JOINT_MIN/JOINT_MAX`；ShelfbalteusHost.kt:158 `onSetJoints`；ShelfbalteusHost.kt:175 `coerceIn`。
- 判据 ③（cinch = min(1, 腰高/160×0.6 + 接缝数/20×0.4)，钳到 [0,1]）：ShelfbalteusHost.kt:214 `recompute`；ShelfbalteusHost.kt:217 `coerceIn(0f, CINCH_MAX)`。
- 判据 ④（jointCount % 3 == 0 → stepped=true，计 stepped）：ShelfbalteusHost.kt:55 取模除数 `STEP_MOD`；ShelfbalteusHost.kt:221 `isStepped`；ShelfbalteusHost.kt:188 计数（接缝数事件归属维度）；ShelfbalteusHost.kt:147 腰高事件只回读标记。
- 判据 ⑤（同腰高同接缝幂等，计 idempotent）：ShelfbalteusHost.kt:126、167 幂等早退分支；不改状态、不重复计成功。
- 判据 ⑥（Ready / Degraded（clamped / stepped）/ Empty（未设腰高）/ Failed）：ShelfbalteusHost.kt:225 `refreshStage`；ShelfbalteusHost.kt:229 分支收口。

### 2.2 包 B · 红赭 inkmiltos（含铁量 / 煅烧时长 → 砖红沉稳 / 发暗）

公开签名：
- `data class MiltosSpec(hematiteRatio: Float, calcineMinutes: Int)`（InkmiltosModel.kt:14）
- `data class MiltosState(spec: MiltosSpec, brickRed: Float, dimmed: Boolean)`（InkmiltosModel.kt:26）
- `sealed interface InkmiltosEvent`：`SetHematite(v)` / `SetMinutes(m)` / `Reset`（InkmiltosModel.kt:33）
- `enum class InkmiltosMark`：`PLAIN / CLAMPED / DIMMED / IDEMPOTENT / REJECTED / INVALID`（InkmiltosModel.kt:46）
- `enum class InkmiltosStage`：`Ready / Degraded / Empty / Failed`（InkmiltosModel.kt:67）
- `class InkmiltosHost`：`dispatch(event): MiltosState`；可读字段 `state / stage / reason / lastMark / stats`（InkmiltosHost.kt:24、64、76、104）
- `data class InkmiltosStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkmiltosStats.kt:13、24、36）

判据落点：
- 判据 ①（hematiteRatio 钳到 [0,1]，越界计 clamped）：InkmiltosHost.kt:28-31 常量 `RATIO_MIN/RATIO_MAX`；InkmiltosHost.kt:113 `onSetHematite`；InkmiltosHost.kt:131 `coerceIn`。
- 判据 ②（calcineMinutes 钳到 [0,180]，越界计 clamped）：InkmiltosHost.kt:34-37 常量 `MINUTES_MIN/MINUTES_MAX`；InkmiltosHost.kt:155 `onSetMinutes`；InkmiltosHost.kt:172 `coerceIn`。
- 判据 ③（brickRed = min(1, 比例×0.7 + 时长/180×0.3)，钳到 [0,1]）：InkmiltosHost.kt:211 `recompute`；InkmiltosHost.kt:214 `coerceIn(0f, RED_MAX)`。
- 判据 ④（calcineMinutes > 140 → dimmed=true，计 dimmed）：InkmiltosHost.kt:52 阈值 `DIM_GATE`；InkmiltosHost.kt:218 `isDimmed`；InkmiltosHost.kt:185 计数（时长事件归属维度）；InkmiltosHost.kt:144 比例事件只回读标记。
- 判据 ⑤（同比例同时长幂等，计 idempotent）：InkmiltosHost.kt:122、163 幂等早退分支。
- 判据 ⑥（Ready / Degraded（clamped / dimmed）/ Empty（未设含铁量）/ Failed）：InkmiltosHost.kt:222 `refreshStage`；InkmiltosHost.kt:226 分支收口。

### 2.3 包 C · 阅读地窖 readingcrypta（拱跨 / 柱距 → 静读幽深 / 渗水）

公开签名：
- `data class CryptaSpec(vaultSpanMm: Int, columnPitchMm: Int)`（ReadingcryptaModel.kt:14）
- `data class CryptaState(spec: CryptaSpec, seclusion: Float, seepage: Boolean)`（ReadingcryptaModel.kt:26）
- `sealed interface ReadingcryptaEvent`：`SetSpan(n)` / `SetPitch(n)` / `Reset`（ReadingcryptaModel.kt:33）
- `enum class ReadingcryptaMark`：`PLAIN / CLAMPED / SEEPAGE / IDEMPOTENT / REJECTED / INVALID`（ReadingcryptaModel.kt:46）
- `enum class ReadingcryptaStage`：`Ready / Degraded / Empty / Failed`（ReadingcryptaModel.kt:67）
- `class ReadingcryptaHost`：`dispatch(event): CryptaState`；可读字段 `state / stage / reason / lastMark / stats`（ReadingcryptaHost.kt:27、70、82、110）
- `data class ReadingcryptaStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingcryptaStats.kt:13、24、36）

判据落点：
- 判据 ①（vaultSpanMm 钳到 [1200,8000]，越界计 clamped）：ReadingcryptaHost.kt:31-34 常量 `SPAN_MIN/SPAN_MAX`；ReadingcryptaHost.kt:119 `onSetSpan`；ReadingcryptaHost.kt:133 `coerceIn`。
- 判据 ②（columnPitchMm 钳到 [800,6000]，越界计 clamped）：ReadingcryptaHost.kt:37-40 常量 `PITCH_MIN/PITCH_MAX`；ReadingcryptaHost.kt:157 `onSetPitch`；ReadingcryptaHost.kt:174 `coerceIn`。
- 判据 ③（seclusion = min(1, 拱跨/8000×0.5 + (6000−柱距)/5200×0.5)，钳到 [0,1]）：ReadingcryptaHost.kt:213 `recompute`；ReadingcryptaHost.kt:216 `coerceIn(0f, SECLUSION_MAX)`。
- 判据 ④（columnPitchMm > 5000 → seepage=true，计 seepage）：ReadingcryptaHost.kt:58 阈值 `SEEP_GATE`；ReadingcryptaHost.kt:220 `isSeepage`；ReadingcryptaHost.kt:187 计数（柱距事件归属维度）；ReadingcryptaHost.kt:146 拱跨事件只回读标记。
- 判据 ⑤（同拱跨同柱距幂等，计 idempotent）：ReadingcryptaHost.kt:126、165 幂等早退分支。
- 判据 ⑥（Ready / Degraded（clamped / seepage）/ Empty（未设拱跨）/ Failed）：ReadingcryptaHost.kt:224 `refreshStage`；ReadingcryptaHost.kt:228 分支收口。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfbalteus|inkmiltos|readingcrypta'
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkmiltos
core/src/main/java/io/legado/app/core/host/readingcrypta
core/src/main/java/io/legado/app/core/host/shelfbalteus
core/src/test/java/io/legado/app/core/host/inkmiltos
core/src/test/java/io/legado/app/core/host/readingcrypta
core/src/test/java/io/legado/app/core/host/shelfbalteus
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class ShelfbalteusHost\|class InkmiltosHost\|class ReadingcryptaHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkmiltos/InkmiltosHost.kt:24:class InkmiltosHost {
core/src/main/java/io/legado/app/core/host/readingcrypta/ReadingcryptaHost.kt:27:class ReadingcryptaHost {
core/src/main/java/io/legado/app/core/host/shelfbalteus/ShelfbalteusHost.kt:24:class ShelfbalteusHost {
core/src/test/java/io/legado/app/core/host/inkmiltos/InkmiltosHostTest.kt:16:class InkmiltosHostTest {
core/src/test/java/io/legado/app/core/host/readingcrypta/ReadingcryptaHostTest.kt:16:class ReadingcryptaHostTest {
core/src/test/java/io/legado/app/core/host/shelfbalteus/ShelfbalteusHostTest.kt:16:class ShelfbalteusHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(BalteusSpec|BalteusState|ShelfbalteusEvent|ShelfbalteusMark|ShelfbalteusStage|ShelfbalteusHost|ShelfbalteusStats|MiltosSpec|MiltosState|InkmiltosEvent|InkmiltosMark|InkmiltosStage|InkmiltosHost|InkmiltosStats|CryptaSpec|CryptaState|ReadingcryptaEvent|ReadingcryptaMark|ReadingcryptaStage|ReadingcryptaHost|ReadingcryptaStats)\b' core/src app/src | grep -vE 'core/src/(main|test)/java/io/legado/app/core/host/(shelfbalteus|inkmiltos|readingcrypta)/'
```
输出：无命中（退出码 1）。本单三包目录之外，core/src 与 app/src 均无同名简单类型。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'shelfbalteus|inkmiltos|readingcrypta'
```
输出：无命中（退出码 1）。本单 12 个文件 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'shelfbalteus|inkmiltos|readingcrypta'
```
输出：无命中（退出码 1）。本单三包路径在远支 0 行。

## 4. 四闸末行原文

### 闸 1 · 语法级预检（kotlin-syntax-lint）

- 全量脚本 `python3 data_scripts/kotlin-syntax-lint.py <files>` 在本仓并发负载下复现 rc=124 超时（脚本内 S7/S8 依赖全仓 glob 收集声明表，单文件驱动同样挂在该段）。按派单提示改为逐文件驱动 S1/S2/S4 纯函数复核（另带 S6 internal import、S3 style-only-params），驱动脚本落 `/tmp/fast_lint_w533.py`（临时脚本，不入仓）。
- 逐文件复核命令：
```
python3 /tmp/fast_lint_w533.py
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
✓ core 纯净：3940 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件全部 IN-BAND，物理行最高 258（ShelfbalteusHost.kt）；行预算闸只报不拦，本单无超档。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`BalteusState` / `MiltosState` / `CryptaState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。Stats 七字段在三包同构（eventTotal / rejectedCount / failedCount / clampedCount / 特征计数 / idempotentCount / successCount），后续若出第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类。
- 三阶后果：阈值与系数全部集中在 Host 私有 companion（钳制边界、饱和上限、触发阈值 / 权重），日后调参只改常量、不动迁移逻辑；命名前缀（Balteus*/Miltos*/Crypta*）跨包引用时须显式 FQN，避免与既有 host 包简单类型撞名。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：未设腰高 / 含铁量 / 拱跨一律落 `Empty`，不抛异常；第二字段先于第一字段发送（先设接缝数 / 时长 / 柱距）被拒入，快照保持空态，记 `rejectedCount`，不产生半成品规格。
2. 双向越界钳制：低于下限与高于上限各钳到对应边界，钳制只在成功路径记一次 `clampedCount`；钳后值立即参与公式重算与特征判定。
3. 非有限浮点：包 A 腰高、包 B 含铁量比例收到 `NaN` / `±Infinity` 时进 `Failed` 终端，后续事件一律拒入；快照内不出现 NaN，`reason` 携带可读原因；`Reset` 可从 Failed 退回 Empty。
4. 幂等：同一归一化配对连发，状态不漂移、不重复计成功，只记 `idempotentCount`，`lastMark = IDEMPOTENT`；钳制后重复提交仍记 clamped，不误记 idempotent。
5. 极端配比：满配输入（腰高 160 / 20 缝、比例 1 / 180 分钟、8000 跨 / 800 距）束腰 / 沉稳 / 幽深饱和到 1.0；下限配比收束到最小正值（包 C 下限 0.075），不越界、不出现负归一值。
6. 降级锁存：发生过 clamped / stepped / dimmed / seepage 后保持 `Degraded`，只有 `Reset` 才清降级位；Reset 不清累计统计（eventTotal 等保留）。
7. 阈值边界：错台判定按钳制后接缝数取模（3 的倍数即错台）；发暗判定为严格大于 140（140 分钟不发暗）；渗水判定为严格大于 5000（5000mm 不渗水）。

### 5.3 认知成本

- 每包三件套：Model（Spec / State / Event / Mark / Stage）、Host（迁移器）、Stats（只读累计）；上手主线只有一条「事件进、快照出」。
- Stats 中 `failedCount` 在包 C 恒为 0（见 §8 观察项），是对齐三包统计契约的保留字段位，不是漏实现；`rejectedCount` 口径为空态 / Failed 下被挡回的动作，与钳制、特征计数互不重叠。
- 同包内裸引用 Model 类型无需显式 import；跨包引用本包符号须走全限定名。Host 私有 companion 只放阈值常量，不嵌套类型；伴生对象只放 `val Empty`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：48 条 `@Test`（16 + 16 + 16）未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理独立重算每条判据。断言中的参考值（0.5 束腰 / 0.5 沉稳 / 0.5 幽深、满配饱和 1.0、包 C 下限 0.075）为参考实现口径，不作单测通过凭证。
- S7 可见性 / S8 符号出处与包归属机检：依赖全仓 glob，本地未复跑，随 CI 全量 lint 确认。
- 壳层接线：三包公开状态机暂无生产调用方，地图 / 阅读页对应控件尚未接线，不在本单。
- 未执行任何 git 写操作：未 add / commit / push / stash / checkout / restore。

## 7. 交接

- 待壳层接线：`ShelfbalteusHost` / `InkmiltosHost` / `ReadingcryptaHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为腰线束腰域、红赭色域、地窖静读域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。
- 同名类型口径：3.3 符号层已确认本单简单类型在 core/host 其他包与 app/src 无同名；后续若两路口径需要合并，应按 FQN 核对，本单未改任何既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 新发现问题

- 观察项（待裁）：`check-orphan-entries.py` 默认扫描根不含 `core/host` 新子目录，本单三包公开符号零外部引用也不会被闸报出；是否在闸配置补 host 根目录，交主控裁决。
- 观察项（已入队）：readingcrypta 两个入参均为 Int，契约事件集不存在非有限浮点入口，`Failed` 分支与 `failedCount` 字段保留但公开事件不可达，`failedCount` 恒 0；待后续若扩展 Float 入参，再接对应触发路径，当前不补死代码分支。
- 观察项（已处置）：包 A 在接缝数未设前由 `waistKnown` 守卫，避免默认接缝数 1 被取模判定误判错台；包 B 时长事件、包 C 柱距事件在首字段未设前一律拒入，该边界已写入 Host KDoc 与 `second before first is rejected` 等测试，复核无遗漏。
- 观察项（已处置）：全仓并发负载下 kotlin-syntax-lint 全量脚本 rc=124 超时可复现，本单按既有约定降级为逐文件 S1/S2/S4 复核，S7/S8 留待 CI；未在本地谎报全量 PASS。

## 9. 回执

域: core/host/{shelfbalteus,inkmiltos,readingcrypta}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W533 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0

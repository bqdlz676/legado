# 写码报告 W-536 · 批单一单三包（宿主状态机三件 ×3）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfsele,inkboneash,readingdiarium}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 开工前已按 `git ls-files core/src/*/java/io/legado/app/core/host/<包名>/*` 三包各查一遍，零命中；目录在仓内任何源集下均不存在。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfsele/`：`ShelseleModel.kt`（72 行）、`ShelseleHost.kt`（248 行）、`ShelseleStats.kt`（35 行）；测试 `core/src/test/java/io/legado/app/core/host/shelfsele/ShelseleHostTest.kt`（178 行，16 例）。
  - 包 B `core/src/main/java/io/legado/app/core/host/inkboneash/`：`InkboneashModel.kt`（72 行）、`InkboneashHost.kt`（246 行）、`InkboneashStats.kt`（35 行）；测试 `core/src/test/java/io/legado/app/core/host/inkboneash/InkboneashHostTest.kt`（177 行，16 例）。
  - 包 C `core/src/main/java/io/legado/app/core/host/readingdiarium/`：`ReadingdiariumModel.kt`（72 行）、`ReadingdiariumHost.kt`（241 行）、`ReadingdiariumStats.kt`（35 行）；测试 `core/src/test/java/io/legado/app/core/host/readingdiarium/ReadingdiariumHostTest.kt`（168 行，15 例）。
- 12 件物理行合计 1579 行；单文件均 ≤600 行（最高 248 行）。纯 JVM：仅用 kotlin 标准库（`kotlin.math.min`）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟 / 线程 / 随机数。
- 本单未碰 `core/host` 其他子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`core/a2`、`app/src/main/java/io/legado/app/help/*`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`；除本报告外未改 `docs/*`。未执行任何 git 写操作。

## 2. 三包契约（判据 ↔ 文件:行）

### 2.1 包 A · 月牙饰 shelfsele（开口角 / 弧深 → 咬合节奏 / 失衡）

公开签名：
- `data class SeleSpec(openingAngleDeg: Int, arcDepthMm: Float)`（ShelseleModel.kt:14）
- `data class SeleState(spec: SeleSpec, bite: Float, lopsided: Boolean)`（ShelseleModel.kt:26）
- `sealed interface ShelseleEvent`：`SetAngle(n)` / `SetDepth(v)` / `Reset`（ShelseleModel.kt:33、36、39、42）
- `enum class ShelseleMark`：`PLAIN / CLAMPED / LOPSIDED / IDEMPOTENT / REJECTED / INVALID`（ShelseleModel.kt:46）
- `enum class ShelseleStage`：`Ready / Degraded / Empty / Failed`（ShelseleModel.kt:67）
- `class ShelseleHost`：`dispatch(event): SeleState`；可读字段 `state / stage / reason / lastMark / stats`（ShelseleHost.kt:52、60、64、68、72；入口 103）
- `data class ShelseleStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelseleStats.kt:22、33）

判据落点：
- 判据 ①（openingAngleDeg 钳到 [20,180]，越界计 clamped）：ShelseleHost.kt:21-24 常量 `ANGLE_MIN/ANGLE_MAX`；ShelseleHost.kt:112 `onSetAngle`；钳制在该分支 `coerceIn`。
- 判据 ②（arcDepthMm 钳到 [2,40]，越界计 clamped）：ShelseleHost.kt:30-33 常量 `DEPTH_MIN/DEPTH_MAX`；ShelseleHost.kt:152 `onSetDepth`；钳制在该分支 `coerceIn`。
- 判据 ③（bite = min(1, 开口角/180×0.5 + 弧深/40×0.5)，钳到 [0,1]）：ShelseleHost.kt:193 `recomputeBite`；ShelseleHost.kt:197 `coerceIn(0f, BITE_MAX)`。
- 判据 ④（openingAngleDeg > 140 → lopsided=true，计 lopsided）：ShelseleHost.kt:48 闸门 `LOPSIDED_GATE`；ShelseleHost.kt:133 开口角事件归属计数；ShelseleHost.kt:179 弧深事件只回读标记。
- 判据 ⑤（同角同深幂等，计 idempotent）：ShelseleHost.kt:120、164 幂等早退分支；不改状态、不重复计成功。
- 判据 ⑥（Ready / Degraded（clamped / lopsided）/ Empty（未设开口角）/ Failed）：ShelseleHost.kt:216 `refreshStage`；按 `!angleKnown → degraded → Ready` 收口。

### 2.2 包 B · 骨白 inkboneash（骨灰比例 / 胶量比例 → 暖白柔光 / 发黄）

公开签名：
- `data class BoneashSpec(ashRatio: Float, binderRatio: Float)`（InkboneashModel.kt:14）
- `data class BoneashState(spec: BoneashSpec, cream: Float, yellowed: Boolean)`（InkboneashModel.kt:26）
- `sealed interface InkboneashEvent`：`SetAsh(v)` / `SetBinder(v)` / `Reset`（InkboneashModel.kt:33、36、39、42）
- `enum class InkboneashMark`：`PLAIN / CLAMPED / YELLOWED / IDEMPOTENT / REJECTED / INVALID`（InkboneashModel.kt:46）
- `enum class InkboneashStage`：`Ready / Degraded / Empty / Failed`（InkboneashModel.kt:67）
- `class InkboneashHost`：`dispatch(event): BoneashState`；可读字段 `state / stage / reason / lastMark / stats`（InkboneashHost.kt:46、54、58、62、66；入口 97）
- `data class InkboneashStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkboneashStats.kt:22、33）

判据落点：
- 判据 ①（ashRatio 钳到 [0,1]，越界计 clamped）：InkboneashHost.kt:21-24 常量 `ASH_MIN/ASH_MAX`；InkboneashHost.kt:106 `onSetAsh`；钳制在该分支 `coerceIn`。
- 判据 ②（binderRatio 钳到 [0,1]，越界计 clamped）：InkboneashHost.kt:27-30 常量 `BINDER_MIN/BINDER_MAX`；InkboneashHost.kt:144 `onSetBinder`；钳制在该分支 `coerceIn`。
- 判据 ③（cream = min(1, 骨灰×0.6 + 胶量×0.4)，钳到 [0,1]）：InkboneashHost.kt:191 `recomputeCream`；InkboneashHost.kt:195 `coerceIn(0f, CREAM_MAX)`。
- 判据 ④（binderRatio > 0.75 → yellowed=true，计 yellowed）：InkboneashHost.kt:42 闸门 `YELLOW_GATE`；InkboneashHost.kt:171 胶量事件归属计数；InkboneashHost.kt:131 骨灰事件只回读标记。
- 判据 ⑤（同灰同胶幂等，计 idempotent）：InkboneashHost.kt:116、160 幂等早退分支。
- 判据 ⑥（Ready / Degraded（clamped / yellowed）/ Empty（未设骨灰）/ Failed）：InkboneashHost.kt:214 `refreshStage`；按 `!ashKnown → degraded → Ready` 收口。

### 2.3 包 C · 阅读日志房 readingdiarium（册数 / 编年跨度 → 检索脉络 / 断档）

公开签名：
- `data class DiariumSpec(journalCount: Int, yearSpan: Int)`（ReadingdiariumModel.kt:14）
- `data class DiariumState(spec: DiariumSpec, continuity: Float, gapped: Boolean)`（ReadingdiariumModel.kt:26）
- `sealed interface ReadingdiariumEvent`：`SetJournals(n)` / `SetSpan(y)` / `Reset`（ReadingdiariumModel.kt:33、36、39、42）
- `enum class ReadingdiariumMark`：`PLAIN / CLAMPED / GAPPED / IDEMPOTENT / REJECTED / INVALID`（ReadingdiariumModel.kt:46）
- `enum class ReadingdiariumStage`：`Ready / Degraded / Empty / Failed`（ReadingdiariumModel.kt:67）
- `class ReadingdiariumHost`：`dispatch(event): DiariumState`；可读字段 `state / stage / reason / lastMark / stats`（ReadingdiariumHost.kt:49、57、61、65、69；入口 100）
- `data class ReadingdiariumStats`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingdiariumStats.kt:22、33）

判据落点：
- 判据 ①（journalCount 钳到 [1,200]，越界计 clamped）：ReadingdiariumHost.kt:21-24 常量 `JOURNAL_MIN/JOURNAL_MAX`；ReadingdiariumHost.kt:109 `onSetJournals`；钳制在该分支 `coerceIn`。
- 判据 ②（yearSpan 钳到 [1,100]，越界计 clamped）：ReadingdiariumHost.kt:30-33 常量 `SPAN_MIN/SPAN_MAX`；ReadingdiariumHost.kt:143 `onSetSpan`；钳制在该分支 `coerceIn`。
- 判据 ③（continuity = min(1, 册数/200×0.6 + (100−跨度)/100×0.4)，钳到 [0,1]）：ReadingdiariumHost.kt:186 `recomputeContinuity`；ReadingdiariumHost.kt:190 `coerceIn(0f, CONTINUITY_MAX)`。
- 判据 ④（journalCount < yearSpan×2 → gapped=true，计 gapped）：ReadingdiariumHost.kt:166 跨度事件归属计数；ReadingdiariumHost.kt:130 册数事件只回读标记。
- 判据 ⑤（同册同跨幂等，计 idempotent）：ReadingdiariumHost.kt:116、156 幂等早退分支。
- 判据 ⑥（Ready / Degraded（clamped / gapped）/ Empty（未设册数）/ Failed）：ReadingdiariumHost.kt:209 `refreshStage`；按 `!journalsKnown → degraded → Ready` 收口。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfsele|inkboneash|readingdiarium'
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkboneash
core/src/main/java/io/legado/app/core/host/readingdiarium
core/src/main/java/io/legado/app/core/host/shelfsele
core/src/test/java/io/legado/app/core/host/inkboneash
core/src/test/java/io/legado/app/core/host/readingdiarium
core/src/test/java/io/legado/app/core/host/shelfsele
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rnE 'class ShelseleHost|class InkboneashHost|class ReadingdiariumHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkboneash/InkboneashHost.kt:17:class InkboneashHost {
core/src/main/java/io/legado/app/core/host/readingdiarium/ReadingdiariumHost.kt:17:class ReadingdiariumHost {
core/src/main/java/io/legado/app/core/host/shelfsele/ShelseleHost.kt:17:class ShelseleHost {
core/src/test/java/io/legado/app/core/host/inkboneash/InkboneashHostTest.kt:11:class InkboneashHostTest {
core/src/test/java/io/legado/app/core/host/readingdiarium/ReadingdiariumHostTest.kt:11:class ReadingdiariumHostTest {
core/src/test/java/io/legado/app/core/host/shelfsele/ShelseleHostTest.kt:11:class ShelseleHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SeleSpec|SeleState|ShelseleEvent|ShelseleMark|ShelseleStage|ShelseleHost|ShelseleStats|BoneashSpec|BoneashState|InkboneashEvent|InkboneashMark|InkboneashStage|InkboneashHost|InkboneashStats|DiariumSpec|DiariumState|ReadingdiariumEvent|ReadingdiariumMark|ReadingdiariumStage|ReadingdiariumHost|ReadingdiariumStats)\b' core/src app/src | grep -vE 'core/src/(main|test)/java/io/legado/app/core/host/(shelfsele|inkboneash|readingdiarium)/'
```
输出：无命中（退出码 1）。本单三包目录之外，core/src 与 app/src 均无同名简单类型。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'shelfsele|inkboneash|readingdiarium'
```
输出：无命中（退出码 1）。本单 12 个文件 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'shelfsele|inkboneash|readingdiarium'
```
输出：无命中（退出码 1）。本单三包路径在远支 0 行。

## 4. 四闸末行原文

### 闸 1 · 语法级预检（kotlin-syntax-lint）

- 全量脚本在本仓并发负载下复现 rc=124 超时风险（脚本内 S7/S8 依赖全仓 glob 收集声明表，单文件驱动同样挂在该段）。按派单提示改为逐文件驱动 S1/S2/S4 纯函数复核（另带 S6 internal import、S3 style-only-params），驱动脚本落 `/tmp/fast_lint_w536.py`（临时脚本，不入仓）。
- 逐文件复核命令：
```
python3 /tmp/fast_lint_w536.py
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
✓ core 纯净：3984 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件全部 IN-BAND，物理行最高 248（ShelseleHost.kt）；行预算闸只报不拦，本单无超档、无 OVER-HARD。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SeleState` / `BoneashState` / `DiariumState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。Stats 六字段在三包同构（eventTotal / rejectedCount / clampedCount / 特征计数 / idempotentCount / successCount），后续若出第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类。
- 三阶后果：阈值与系数全部集中在 Host 私有 companion（钳制边界、饱和上限、触发闸门 / 权重），日后调参只改常量、不动迁移逻辑；命名前缀（Sele*/Boneash*/Diarium*）跨包引用时须显式 FQN，避免与既有 host 包简单类型撞名。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：未设开口角 / 骨灰 / 册数一律落 `Empty`，不抛异常；第二字段先于第一字段发送（先设弧深 / 胶量 / 跨度）被拒入，快照保持空态，记 `rejectedCount`，不产生半成品规格。
2. 双向越界钳制：低于下限与高于上限各钳到对应边界，钳制只在成功路径记一次 `clampedCount`；钳后值立即参与公式重算与特征判定。
3. 非有限浮点：包 A 弧深、包 B 骨灰与胶量收到 `NaN` / `±Infinity` 时进 `Failed` 终端，后续事件一律拒入；快照内不出现 NaN，`reason` 携带可读原因；`Reset` 可从 Failed 退回 Empty。
4. 幂等：同一归一化配对连发，状态不漂移、不重复计成功，只记 `idempotentCount`，`lastMark = IDEMPOTENT`；钳制后重复提交仍记 clamped，不误记 idempotent；另一字段尚未设前重复首字段不算幂等。
5. 极端配比：满配输入（180 度 / 40mm、1 / 1、200 册 / 1 年）咬合 / 柔光 / 脉络饱和封顶到 1.0 以内；下限配比收束到最小正值，不越界、不出现负归一值。
6. 降级锁存：发生过 clamped / lopsided / yellowed / gapped 后保持 `Degraded`，只有 `Reset` 才清降级位；Reset 不清累计统计（eventTotal 等保留）。
7. 阈值边界：失衡严格大于 140（140 度不判）；发黄严格大于 0.75（0.75 不判）；断档严格小于跨度两倍（册数等于跨度两倍不断档）。

### 5.3 认知成本

- 每包三件套：Model（Spec / State / Event / Mark / Stage）、Host（迁移器）、Stats（只读累计）；上手主线只有一条「事件进、快照出」。
- `rejectedCount` 口径为空态 / Failed 下被挡回的动作，与钳制、特征计数互不重叠；特征计数只归属闸门所在事件，另一字段事件回读快照标记但不双计。
- 同包内裸引用 Model 类型无需显式 import；跨包引用本包符号须走全限定名。Host 私有 companion 只放阈值常量，不嵌套类型；伴生对象只放 `val Empty`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：47 条 `@Test`（16 + 16 + 15）未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理独立重算每条判据。断言中的参考值（0.5 咬合 / 0.5 柔光 / 0.5 脉络、满配饱和 1.0、包 C 满配 0.996 以上）为参考实现口径，不作单测通过凭证。
- S7 可见性 / S8 符号出处与包归属机检：依赖全仓 glob，本地未复跑，随 CI 全量 lint 确认。
- 壳层接线：三包公开状态机暂无生产调用方，地图 / 阅读页对应控件尚未接线，不在本单。
- 未执行任何 git 写操作：未 add / commit / push / stash / checkout / restore。

## 7. 交接

- 待壳层接线：`ShelseleHost` / `InkboneashHost` / `ReadingdiariumHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为月牙饰咬合域、骨白柔光域、日志房脉络域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。
- 同名类型口径：3.3 符号层已确认本单简单类型在 core/host 其他包与 app/src 无同名；后续若两路口径需要合并，应按 FQN 核对，本单未改任何既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 新发现问题

- 观察项（待裁）：`check-orphan-entries.py` 默认扫描根不含 `core/host` 新子目录，本单三包公开符号零外部引用也不会被闸报出；是否在闸配置补 host 根目录，交主控裁决。
- 观察项（已入队）：readingdiarium 两个入参均为 Int，契约事件集不存在非有限浮点入口，`Failed` 分支与 `INVALID` 标记保留以对齐四态契约，但公开事件不可达；待后续若扩展 Float 入参，再接对应触发路径，当前不补死代码分支。
- 观察项（已处置）：三包在首字段未设前由 `angleKnown` / `ashKnown` / `journalsKnown` 守卫，避免默认零值被特征闸门误判；第二字段先到一律拒入，该边界已写入 Host KDoc 与 `set second before first is rejected` 等测试，复核无遗漏。
- 观察项（已处置）：全仓并发负载下 kotlin-syntax-lint 全量脚本 rc=124 超时可复现，本单按既有约定降级为逐文件 S1/S2/S4 复核，S7/S8 留待 CI；未在本地谎报全量 PASS。
- 观察项（已修）：包 A 快照测试初稿把「另一字段未设前重复首字段」误记为幂等，已改为两字段齐备后的重复提交场景，与 Host 幂等口径（同角同深）逐字对齐。

## 9. 回执

域: core/host/{shelfsele,inkboneash,readingdiarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W536 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0

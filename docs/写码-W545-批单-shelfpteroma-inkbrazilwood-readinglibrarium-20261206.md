# 写码-W545-批单-shelfpteroma-inkbrazilwood-readinglibrarium-20261206

## 1 范围

- 一次性新建 12 个纯 JVM 文件：三包各 Model / Host / Stats / Test，三包互不 import，仅引用同包符号与 `org.junit`。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfpteroma/`（翼墙 pteroma）：`ShelfpteromaModel.kt` / `ShelfpteromaHost.kt` / `ShelfpteromaStats.kt`，测试 `core/src/test/java/.../shelfpteroma/ShelfpteromaHostTest.kt`。
- 包 B `core/src/main/java/io/legado/app/core/host/inkbrazilwood/`（巴西木红 brazilwood）：`InkbrazilwoodModel.kt` / `InkbrazilwoodHost.kt` / `InkbrazilwoodStats.kt`，测试 `InkbrazilwoodHostTest.kt`。
- 包 C `core/src/main/java/io/legado/app/core/host/readinglibrarium/`（书橱间 librarium）：`ReadinglibrariumModel.kt` / `ReadinglibrariumHost.kt` / `ReadinglibrariumStats.kt`，测试 `ReadinglibrariumHostTest.kt`。
- 物理行合计 1248 行；测试 41 条（A 14 / B 14 / C 13）；无 `@Ignore`、无占位断言、无 `kotlin.test`。
- 禁用项已核：无 `android` / `androidx` / `java.io` / `java.nio` / `java.util` / 系统时钟（`currentTimeMillis` / `nanoTime`）引用。

## 2 契约（判据 ↔ 文件:行）

### 包 A · shelfpteroma（翼墙段数 + 嵌板内缩 → 稳定度 / 鼓凸）

- 判据① wingBays 钳到 [1,24] 计 clamped：常量 `ShelfpteromaModel.kt:19,22`；钳制 `ShelfpteromaHost.kt:67`（`coerceIn(BAYS_MIN, BAYS_MAX)`）。
- 判据② panelInsetMm 钳到 [0,40] 计 clamped：常量 `ShelfpteromaModel.kt:25,28`；钳制 `ShelfpteromaHost.kt:92`。
- 判据③ stability = min(1f, bays/24f·0.5f + inset/40f·0.5f)，钳到 [0,1]：推导 `ShelfpteromaHost.kt:123-125`（`deriveStability`）。
- 判据④ inset < 4f 时 bulging=true 计 bulging：阈值 `ShelfpteromaModel.kt:31`；判定 `ShelfpteromaHost.kt:103`、阶段复用 `:135`、快照 `:150`。
- 判据⑤ 同 bays+inset 幂等计 idempotent：`ShelfpteromaHost.kt:71`（段数）、`:96`（内缩）；断言 `ShelfpteromaHostTest.kt` `判据5 重复相同段数计幂等`。
- 判据⑥ 四态 Ready / Degraded(有 clamped 或 bulging) / Empty(未设翼墙) / Failed：枚举 `ShelfpteromaModel.kt:34`；阶段迁移 `ShelfpteromaHost.kt:128`；断言 `ShelfpteromaHostTest.kt` 三条阶段用例（Empty / Ready / Degraded）。
- 统计件 `ShelfpteromaStats.kt:24` `snapshot(): Map<String,Int>`；`companion object` 仅 `val Empty: PteromaStats`。

### 包 B · inkbrazilwood（浸出浓度 + 媒染次数 → 绯红艳丽度 / 发褐）

- 判据① extractRatio 钳到 [0,1] 计 clamped：常量 `InkbrazilwoodModel.kt:19,22`；钳制 `InkbrazilwoodHost.kt:74`。
- 判据② mordantRounds 钳到 [0,8] 计 clamped：常量 `InkbrazilwoodModel.kt:25,28`；钳制 `InkbrazilwoodHost.kt:92`。
- 判据③ scarlet = min(1f, extract·0.7f + rounds/8f·0.3f)，钳到 [0,1]：推导 `InkbrazilwoodHost.kt:123-125`（`deriveScarlet`）。
- 判据④ rounds > 6 时 browned=true 计 browned：阈值 `InkbrazilwoodModel.kt:31`；判定 `InkbrazilwoodHost.kt:103`、阶段复用 `:135`、快照 `:150`。
- 判据⑤ 同 extract+mordant 幂等计 idempotent：`InkbrazilwoodHost.kt:78`（浓度）、`:96`（媒染）；断言 `InkbrazilwoodHostTest.kt` `判据5 重复相同浓度计幂等`。
- 判据⑥ 四态 Ready / Degraded(有 clamped 或 browned) / Empty(未设浸出) / Failed：枚举 `InkbrazilwoodModel.kt:34`；阶段迁移 `InkbrazilwoodHost.kt:128`；断言三条阶段用例。
- 统计件 `InkbrazilwoodStats.kt:24` `snapshot(): Map<String,Int>`；`companion object` 仅 `val Empty: BrazilwoodStats`。

### 包 C · readinglibrarium（橱格数 + 防潮轮次 → 保全度 / 霉变）

- 判据① cubbyCount 钳到 [1,160] 计 clamped：常量 `ReadinglibrariumModel.kt:19,22`；钳制 `ReadinglibrariumHost.kt:62`。
- 判据② dryRounds 钳到 [0,14] 计 clamped：常量 `ReadinglibrariumModel.kt:25,28`；钳制 `ReadinglibrariumHost.kt:80`。
- 判据③ preservation = min(1f, cubbies/160f·0.35f + dry/14f·0.65f)，钳到 [0,1]：推导 `ReadinglibrariumHost.kt:110-112`（`derivePreservation`）。
- 判据④ dryRounds < 2 时 mouldering=true 计 mouldering：阈值 `ReadinglibrariumModel.kt:31`；判定 `ReadinglibrariumHost.kt:91`、阶段复用 `:119`、快照 `:129`。
- 判据⑤ 同 cubbies+dry 幂等计 idempotent：`ReadinglibrariumHost.kt:66`（橱格）、`:84`（防潮）；断言 `ReadinglibrariumHostTest.kt` `判据5 重复相同橱格计幂等`。
- 判据⑥ 四态 Ready / Degraded(有 clamped 或 mouldering) / Empty(未设橱格) / Failed：枚举 `ReadinglibrariumModel.kt:34`；阶段迁移 `ReadinglibrariumHost.kt:115`；断言三条阶段用例。
- 统计件 `ReadinglibrariumStats.kt:24` `snapshot(): Map<String,Int>`；`companion object` 仅 `val Empty: LibrariumStats`。

## 3 查重五层（命令原文 + 输出，仅针对本单三包名）

- L1 目录层：`find core app -type d | grep -iE 'shelfpteroma|inkbrazilwood|readinglibrarium|pteroma|brazilwood|librarium'`
  - 输出：仅命中本单六个目录（main/test 各三），无既有目录同名。
- L2 类名层：`grep -rn 'class PteromaHost\|class BrazilwoodHost\|class LibrariumHost\|class PteromaSpec\|class BrazilwoodSpec\|class LibrariumSpec' core/src app/src`
  - 输出：六条定义全部落在本单三包内（Host:29、Spec:47），无第二处定义。
- L3 符号层：`grep -rnE 'Pteroma|Brazilwood|Librarium' core/src app/src | grep -vE 'host/(shelfpteroma|inkbrazilwood|readinglibrarium)/'`
  - 输出：exit=1，本单目录之外 0 命中。
- L4 已入库层：`git ls-tree -r --name-only HEAD | grep -iE 'shelfpteroma|inkbrazilwood|readinglibrarium|pteroma|brazilwood|librarium'`
  - 输出：exit=1，HEAD 树 0 命中（本单尚未入库）。
- L5 远支层：`git ls-tree -r --name-only origin/green | grep -iE '...'`
  - 输出：`origin/green` 不存在，跳过远支比对（本机远端无该分支）。

## 4 四闸末行（目录级口径；行预算只报不拦）

- 闸一 core 纯净度 `check-core-purity.py`（main 三包 + test 三包逐目录）：
  - main 末行：`✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`（×3，RC=0）
  - test 末行：`✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖`（×3，RC=0）
- 闸二 孤儿公开入口 `check-orphan-entries.py --roots <三包 main> --globs <三前缀>`：
  - 末行：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`（RC=1）
  - 次末行：`  修法：接线（加调用方），或加白名单并写清「谁在用/为什么静态扫不到」`
  - 口径：本单为新建未接线段，18 个符号（每包 Host/Stage/Spec/State/Mark/Stats）在 `app/src/main` 暂无生产调用方，属待接线，非既有链路误判。
- 闸三 行数预算 `check-line-budget.py <本单 12 文件>`：
  - 末行：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`（RC=0，12 件全 IN-BAND）
- 闸四 语法守卫（/tmp/w545_lint.py，复刻 S1 括号配平 / S2 条件尾逗号 / S4 模板粘连汉字，仅扫本单 12 件）：
  - 末行：`SYNTAX-LINT: PASS（S1/S2/S4 扫 12 件，0 处；目录级口径，全仓口径留 CI）`（RC=0）

## 5 二阶三阶影响、反例边界与认知成本

### 二阶影响（直接后果之外的第一层）

- 壳层将来按 `host.state` 取 `Spec` / 派生量（stability / scarlet / preservation）/ 布尔标记（bulging / browned / mouldering），Host 只产出不可变快照，不持有视图引用，可被多页面重复订阅。
- `Stats.snapshot()` 键名稳定（eventTotal / successCount / rejectedCount / clampedCount / 污损标记计数 / idempotentCount），后续观测打点可直接按键取值，无需再翻 Host 内部。
- 三包结构同构，第四包复用时只需替换常量区间、权重公式与污损阈值，Host 骨架可照搬。

### 三阶影响（对维护成本与长期演进）

- 钳制区间、阈值、权重全部上提为 Model 顶层 `const val`，调参不进 Host 分支；后续若改阈值只动 Model 一处。
- 派生量只走 Host 内唯一 `derive*` 方法，公式漂移可单测锁死；阶段判定 `deriveStage()` 单一出口，避免多处各判一遍。
- 潜在维护债：Degraded 采用「历史 clamped 持久化」口径，与既有 `backupsync` 一致；若产品要求「当前态降级、好转即回 Ready」，需另派单改判据。

### 反例与边界（≥3，均已兜住）

1. 钳制与幂等同事件叠加：越界值二次设定时，结果落在同一位 → 既记 clamped（原始值越界）又记 idempotent（结果相同）。口径：两类计数不互斥，分别记一次；测试覆盖重复同值支路。
2. Degraded 持久性：`clampedCount` 为历史累计，一旦钳制过，后续干净取值不再回 Ready；包内污损布尔为当前态。反例：A 包先 `SetBays(99)`（钳制）再 `SetBays(12)`，阶段仍为 Degraded，符合既有口径。
3. 不可达枚举位：包 C 输入均为 Int、事件集不含失败支路，`Failed` 仅作为枚举契约位保留，当前无触发事件；A/B 的 NaN 支路落 Failed 并拒收后续常规事件，Reset 复位。
4. Reset 清状态不清统计：`bays/inset(extract/rounds, cubbies/dry)` 回空，`eventTotal` 等累计计数保留，与既有件一致；测试断言 eventTotal 不清零。
5. 空数据兜底：未设任一维度时快照用区间下界占位（段数 1 / 浓度 0 / 橱格 1），派生量 0、污损 false、Empty 态，不抛空指针。

### 认知成本评估

- 命名：包目录按英文俗名（shelfpteroma / inkbrazilwood / readinglibrarium），类前缀按实体（Pteroma / Brazilwood / Librarium），新工程师需一次对照目录名与类前缀；已在 Model KDoc 写明二者关系。
- 抽象层级：仅 Model（数据 + 常量 + 事件封闭集合）/ Host（迁移 + 推导）/ Stats（只读计数）三层，无继承、无泛型、无嵌套类；`companion object` 只放 `val Empty`。
- 可简化点：三包 Host 骨架近乎同构，后续若到第五、第六包可抽公共钳制/计数模板；本单按派单要求各自独立成件，不提前抽象。

## 6 未验证项

- 编译与单测未在本地执行（禁 gradlew / gradle / javac / kotlinc），待云端 CI green-next；测试框架 `org.junit` 已对照既有件核对。
- 孤儿闸 18 个未接线符号待壳层消费后复扫；本单未加白名单。
- 包 C `Failed` 阶段无触发事件，未写对应失败用例。
- 语法守卫仅跑本单 12 件目录级口径，全仓 S1–S8 口径留 CI；`origin/green` 远端分支不存在，远支查重未执行。
- 浮点断言用 1e-6f 容差，未做高精度边界比对。

## 7 交接

- 接线方：壳层持有 `XxxHost`，订阅 `state`（`spec` / 派生量 / 污损布尔 / `stage`），打点读 `stats.snapshot()`。
- 待办：CI 绿 → 取 artifact → 接线后复扫孤儿闸；若产品要求 Degraded 可回退，另派单调整 `deriveStage`。
- 本单不删不改任何既有件；12 件均为未跟踪新文件，未做 git 写操作。

## 8 新发现问题

- 已确认：`core/host` 既有 539 个子包，本单三包名及 Pteroma/Brazilwood/Librarium 前缀经五层查重 0 命中，无撞名。
- 待接线：18 个新公开符号在 `app/src/main` 零引用，孤儿闸判 FAIL；属新建未接线阶段产物，登记交接给壳层接线单。
- 保留：包 C `Failed` 枚举位当前不可达，后续若补充失败事件支路再补对应测试。
- 观察：本机处于过载熔断状态，全仓 `git status` 与全仓语法 lint 不可跑；本单所有闸口与查重均限定三包目录，未做全仓扫描。
- 记录：A/B 包 Float 输入的 NaN 已兜到 Failed；包 C 无 Float 字段，同类非法输入风险不存在。
- 待核对：仓内另存在一份同号 `RECEIPT: W545` 报告（`shelfacanthus/inklampblack/readingcalefactory`，52 条测试），本单三包与其零重叠；疑似并行批单复用了 W545 单号，交主控核对单号分配。

---

域: core/host/{shelfpteroma,inkbrazilwood,readinglibrarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W545 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0

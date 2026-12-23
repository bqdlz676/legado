# 写码报告 W-441 · 批单一单三包（犊皮衬 / 阅读子午 / 书扣）

## 1. 范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfvellum,readingmeridian,bookclasp}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；Model 与 Mark 各自声明。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfvellum/`：`ShelfvellumModel.kt`、`ShelfvellumHost.kt`、`ShelfvellumStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfvellum/ShelfvellumHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingmeridian/`：`ReadingmeridianModel.kt`、`ReadingmeridianHost.kt`、`ReadingmeridianStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readingmeridian/ReadingmeridianHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/bookclasp/`：`BookclaspModel.kt`、`BookclaspHost.kt`、`BookclaspStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/bookclasp/BookclaspHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（`System.currentTimeMillis()` / `SystemClock`）。
- 本单只写状态机：不写 Compose 渲染、不写持久化、不接壳层；未碰避让清单目录（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、help/artifact、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`）。
- 规模：12 文件合计 1315 物理行；`@Test` 合计 40 条（A 13 / B 13 / C 14），无 `@Ignore`、无占位断言；单文件最大 208 物理行（≤600 行预算）。

## 2. 三包契约

### 2.1 包 A · 犊皮衬（书架背衬质地折算）

公开签名：
- `data class VellumSpec(year: Int, lit: Boolean)`（ShelfvellumModel.kt:14）
- `data class VellumState(spec, yellowing: Float, rough: Float)`（ShelfvellumModel.kt:26）
- `sealed interface ShelfvellumEvent`：`SetYear(y)` / `SetLit(flag)` / `Reset`（ShelfvellumModel.kt:33-44）
- `enum class ShelfvellumMark { PLAIN, INVALID, DULLED, IDEMPOTENT, REJECTED }`（ShelfvellumModel.kt:46）
- `enum class ShelfvellumStage { Ready, Degraded, Empty, Failed }`（ShelfvellumModel.kt:64）
- `class ShelfvellumHost`：`dispatch(event): VellumState`；`state` / `stage` / `reason` / `lastMark` / `stats`（ShelfvellumHost.kt:43-59）
- `data class ShelfvellumStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ShelfvellumStats.kt:13、22、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（year ≤0 视为未知年代，按 2000 处理计 invalid）：Host.kt:100 `rawYear <= 0` 判定、Host.kt:153 `normalizeYear` 归一到 2000、Host.kt:104-106 计 `invalidCount`；Test.kt:45 `unknown year zero normalizes to two thousand and counts invalid`、Test.kt:56 `negative year also normalizes as unknown`。
- 判据②（yellowing = min(1, (2026-year)/200)，钳到 [0,1]）：Host.kt:156-159 `yellowingOf` 折算与 `coerceIn(0f, 1f)`；Test.kt:26 泛黄 0.63、Test.kt:64 古年钳 1.0、Test.kt:71 来年钳 0。
- 判据③（lit=false 时 rough 减 0.15 计 dulled）：Host.kt:130-133 `dulled` 判定与 `dulledCount`、Host.kt:162-165 `roughOf` 扣减；Test.kt:78 `lit false dulls rough and counts dulled`。
- 判据④（rough 基线 0.45，钳到 [0, 0.6]）：Host.kt:36-42 基线 / 扣减 / 上下限常量、Host.kt:162-165 `coerceIn(ROUGH_MIN, ROUGH_MAX)`；Test.kt:109 `rough stays within zero to sixty bounds`。
- 判据⑤（同 year+lit 重复下发幂等计 idempotent）：Host.kt:93-97 年代重复幂等、Host.kt:124-127 受光面重复幂等；Test.kt:89 `repeated identical year is idempotent`、Test.kt:100 `repeated identical lit is idempotent`。
- 判据⑥（四态 Ready / Degraded（invalid/dulled）/ Empty（未设年代）/ Failed）：Model.kt:64 枚举；Host.kt:167-174 `refreshStage` 分态；Test.kt:25 Empty、Test.kt:31 Degraded、Test.kt:35 Ready。Failed 分支无事件入口，按契约四态对称预留（同 chapterbadge 先例）。

### 2.2 包 B · 阅读子午（一天阅读节律档位）

公开签名：
- `data class MeridianSpec(hour: Int)`（ReadingmeridianModel.kt:13）
- `data class MeridianState(spec, band: String, intensity: Float)`（ReadingmeridianModel.kt:24）
- `sealed interface ReadingmeridianEvent`：`SetHour(h)` / `Reset`（ReadingmeridianModel.kt:31-38）
- `enum class ReadingmeridianMark { PLAIN, WRAPPED, INVALID, IDEMPOTENT, REJECTED }`（ReadingmeridianModel.kt:41）
- `enum class ReadingmeridianStage { Ready, Degraded, Empty, Failed }`（ReadingmeridianModel.kt:59）
- `class ReadingmeridianHost`：`dispatch(event): MeridianState`；`state` / `stage` / `reason` / `lastMark` / `stats`（ReadingmeridianHost.kt:43-59）
- `data class ReadingmeridianStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingmeridianStats.kt:13、22、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（hour 归一化到 [0,24)，越界取模回绕计 wrapped）：Host.kt:94 `rawHour < 0 || rawHour >= 24` 判定、Host.kt:132 `wrapHour` 补一圈取模、Host.kt:101-103 计 `wrappedCount`；Test.kt:80 `hour above twenty three wraps modulo`、Test.kt:91 `negative hour wraps around`。
- 判据②（band 四段：晨 5–11 / 昼 11–17 / 夕 17–21 / 夜 21–5，其他回落 "夜" 计 invalid）：Host.kt:135-158 `resolveBand` 四段与 else 回落、Host.kt:105-107 计 `invalidCount`；Test.kt:26 晨、Test.kt:35 昼、Test.kt:43 夕、Test.kt:51 夜。else 回落分支为防御性预留，取模后 0–23 必落四段。
- 判据③（intensity 晨 0.8 / 昼 0.6 / 夕 0.7 / 夜 0.35）：Host.kt:35-46 四段强度常量、Host.kt:136-157 分支落强度；Test.kt:26 0.8、Test.kt:35 0.6、Test.kt:43 0.7、Test.kt:51 0.35。
- 判据④（同 hour 幂等计 idempotent）：Host.kt:89-92 重复小时幂等；Test.kt:100 `repeated identical hour is idempotent`。
- 判据⑤（未设小时时 Empty 且 intensity 恒 0）：Host.kt:122-123 复位清强度、Host.kt:181-183 空态强度发 0；Test.kt:18 `fresh host starts empty with zero intensity`、Test.kt:111 `reset returns to empty with zero intensity`。
- 判据⑥（四态 Ready / Degraded（wrapped/invalid）/ Empty（未设小时）/ Failed）：Model.kt:59 枚举；Host.kt:163-170 `refreshStage` 分态；Test.kt:35 Ready、Test.kt:79 Degraded、Test.kt:25 Empty。Failed 分支无事件入口，按契约四态对称预留。

### 2.3 包 C · 书扣（函套金属扣合角度与顺畅度）

公开签名：
- `data class ClaspSpec(tongueMm: Float, tension: Float)`（BookclaspModel.kt:14）
- `data class ClaspState(spec, angleDeg: Float, smooth: Boolean)`（BookclaspModel.kt:26）
- `sealed interface BookclaspEvent`：`SetTongue(v)` / `SetTension(v)` / `Clasp` / `Reset`（BookclaspModel.kt:33-46）
- `enum class BookclaspMark { PLAIN, CLAMPED, STIFF, REJECTED, INVALID }`（BookclaspModel.kt:49）
- `enum class BookclaspStage { Ready, Degraded, Empty, Failed }`（BookclaspModel.kt:67）
- `class BookclaspHost`：`dispatch(event): ClaspState`；`state` / `stage` / `reason` / `lastMark` / `stats`（BookclaspHost.kt:43-59）
- `data class BookclaspStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BookclaspStats.kt:13、22、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（tongueMm 钳到 [4, 40] mm 计 clamped）：Host.kt:104 越界判定、Host.kt:105 `coerceIn(4f, 40f)`、Host.kt:107-109 计 `clampedCount`；Test.kt:44 `tongue below four clamps to four`、Test.kt:54 `tongue above forty clamps to forty`。
- 判据②（tension 钳到 [0, 1] 计 clamped）：Host.kt:125 越界判定、Host.kt:126 `coerceIn(0f, 1f)`、Host.kt:128-130 计 `clampedCount`；Test.kt:62 `tension below zero clamps to zero and above one clamps to one`。
- 判据③（angleDeg = 30 + tension×120，钳到 [30, 150]）：Host.kt:172-175 `angleOf` 折算与 `coerceIn(30f, 150f)`；Test.kt:35 角度 90、Test.kt:92 `angle spans base to full`（30 / 150）。
- 判据④（tension > 0.85 时 smooth=false 计 stiff）：Host.kt:50 阈值常量、Host.kt:127 `tension > STIFF_AT`、Host.kt:132-134 计 `stiffCount`、Host.kt:178 `smoothOf`；Test.kt:72 `high tension makes clasp stiff`、Test.kt:83 `tension at eighty five stays smooth`（严格大于）。
- 判据⑤（Clasp 未设扣舌被拒计 rejected）：Host.kt:148-152 未设扣舌驳回；Test.kt:102 `clasp before tongue is rejected and stays empty`。
- 判据⑥（四态 Ready / Degraded（clamped/stiff）/ Empty（未设扣舌）/ Failed）：Model.kt:67 枚举；Host.kt:180-187 `refreshStage` 分态；Test.kt:19 Empty、Test.kt:27 Ready、Test.kt:44 Degraded。非有限浮点（NaN / Infinite）输入落 Failed：Host.kt:100-102、Host.kt:121-123、Host.kt:197-201；Test.kt:120 `non finite tension fails the host`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
ls -d core/src/main/java/io/legado/app/core/host/{shelfvellum,readingmeridian,bookclasp} core/src/test/java/io/legado/app/core/host/{shelfvellum,readingmeridian,bookclasp}
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookclasp
core/src/main/java/io/legado/app/core/host/readingmeridian
core/src/main/java/io/legado/app/core/host/shelfvellum
core/src/test/java/io/legado/app/core/host/bookclasp
core/src/test/java/io/legado/app/core/host/readingmeridian
core/src/test/java/io/legado/app/core/host/shelfvellum
```
仅命中本单新建的三个 main 目录 + 三个 test 目录，无既有同名目录。

### 3.2 类型声明层

命令（ripgrep，`core/src` 全量，类型名 + 声明关键字）：
```
Grep -rnE "^(data class|class|object|enum class|sealed interface) (VellumSpec|VellumState|ShelfvellumEvent|ShelfvellumMark|ShelfvellumStage|ShelfvellumHost|ShelfvellumStats|MeridianSpec|MeridianState|ReadingmeridianEvent|ReadingmeridianMark|ReadingmeridianStage|ReadingmeridianHost|ReadingmeridianStats|ClaspSpec|ClaspState|BookclaspEvent|BookclaspMark|BookclaspStage|BookclaspHost|BookclaspStats)\b" core/src
```
输出：21 个类型名各恰好声明 1 次（每包 7 个），全部落在本单三包内；`app/src` 同名类型扫描 0 文件命中。同包内 class/object/enum 重名 `uniq -d` 为空（三包各自无重复声明）。

### 3.3 符号 / 复制块层

命令（Python 内联，剔除 package/import/注释/空行，统计 ≥2 文件共有代码行）：
```
python3 - <<'EOF'  # 三包 9 个 main + 3 个 test，跨文件重复有效行归类
EOF
```
输出：跨文件共有行全部是契约统一骨架——四态枚举条目（Ready/Degraded/Empty/Failed、PLAIN/CLAMPED/REJECTED/INVALID）、Stats `snapshot` 键名与 `companion object`、Host 的 `reject/refreshStage/degraded/private set` 样板；无任何判据业务分支被整段复制。三包语义（泛黄绒面 / 节律档位 / 扣合角度）各自独立。

### 3.4 已入库层（HEAD）

命令（只读）：
```
git ls-tree -r --name-only HEAD | grep -iE 'shelfvellum|readingmeridian|bookclasp'
```
输出 0 行（exit=1）：本单三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令（只读；`origin/green` 校验为 `a9e6ef930c57a001b617018aa03ba7d9f11caf20`）：
```
git ls-tree -r --name-only origin/green | grep -iE 'shelfvellum|readingmeridian|bookclasp'
```
输出 0 行（exit=1）：本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个新文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；未为过闸拆类或复制类。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py core
```
末行原文：
```
✓ core 纯净：2884 个 .kt 无平台/androidx 与 ui 反向依赖
```
Test 三包另以 import 行人工复核：仅同包 import + `org.junit`，无 android/androidx/java.io/java.nio/系统时钟。

3. 孤儿入口清单（默认口径）：
```
python3 data_scripts/check-orphan-entries.py
```
末行原文：
```
ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）
```
备注：孤儿闸默认扫描根为 globe astro/ 与 host/Sky*，不含本单三个新子目录。显式 `--roots` 扫三包 main 时 18 个公开符号暂无生产引用（未接线，见 §7 交接）；本单范围只写纯内核，壳层调用方不在本单。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个新文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件有效行均落 IN-BAND：Host 126/129/143，Model 28/26/29，Stats 21/21/19，Test 118/121/130。

## 5. 二阶三阶影响 + 反例边界

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`VellumState` / `MeridianState` / `ClaspState`）与事件封闭集合，Host 是纯迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：书架背衬质地视图接包 A，阅读节律时段推荐接包 B，函套书扣开合校验接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。Stats 为 data class 且计数字段带默认值，后续新增计数项对旧调用方二进制兼容。三阶后果：三包 Host/Model/Stats 三件套同构，后续第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；四态枚举与全仓 host 惯例沿用，未来若统一抽公共 Stage 接口可另立重构单，本单不提前抽象。
- 性能：三包均为单事件 O(1) 折算，无集合遍历、无热点；Stats 累计计数只做加法与一次 `mapOf` 快照。

### 5.2 反例与边界（逐条写兜底）

1. 包 A 年代边界：1900 年泛黄 0.63；1826 年满格 1.0；2026 年泛黄 0；晚于 2026 的年代折算为负，钳到 0，不出负泛黄。`year=0` 与负值同走未知年代通道，折算按 2000、发 `invalid`，不进钳制分支；被拒后年代仍为未设，stage 保持 Empty。`Reset` 清 degraded 标记与年代，但累计统计不清零（Host.kt:100-115、121-142）。
2. 包 A 受光面次序：未设年代前先 `SetLit` 允许落库，stage 仍按 Empty；随后补年代不再覆盖已存受光面。幂等口径：相邻两次下发归一后年代相同（或受光面相同）即计 idempotent，不重复计 success、不改状态；`Reset` 后幂等记录随状态一并清空（Host.kt:89-97、124-137）。
3. 包 B 小时回绕边界：负值按 `((h % 24) + 24) % 24` 补一圈，不残留负余数；`hour=30` 回绕到 6（晨），`hour=-1` 回绕到 23（夜）。四段边界 11→昼、17→夕、21→夜、5→晨，边界值归后一段。取模后 0–23 必落四段，else 回落分支为防御预留，不产生实测 invalid 样本（Host.kt:94-113、132-158）。
4. 包 B 幂等口径：以原始入参与当前归一化小时比对；越界回绕后的重复下发（如再次 30）当前实现按非幂等再走一次 wrapped 分支——若产品要求「回绕后同值也算幂等」，接线单把比对键改成归一化小时即可，改动只在 `onSetHour` 一处（Host.kt:89-92）。
5. 包 C 钳制双向：扣舌 1mm 钳 4、80mm 钳 40；张力 -0.2 钳 0、1.4 钳 1；钳制计数只在成功落盘路径计一次，拒入 / 复位路径不重算派生快照，避免同一份规格被重复累计 clamped。张力 0.85 整保持顺畅（卡滞为严格 >0.85），0.9 才判 stiff（Host.kt:104-113、125-142）。
6. 包 C 非有限输入：扣舌 / 张力含 NaN 或无穷大直接落 Failed，后续事件一律走 `reject()`，不把非有限值带进钳制区间；`reason` 记录具体字段与原值（Host.kt:100-102、121-123、197-201、107-110）。
7. 统计累计口径：Stats 是只读累计快照，`Reset` 清状态不清累计计数；`Empty` 基线与实测快照不同对象，测试按全零集合断言防别名。三包 Stats 字段按本包取子集，包 A 无 clamped/stiff 支路、包 B 无 clamped/stiff 支路、包 C 无 invalid/idempotent 支路，接线读 Stats 时勿误读为「应有非零值」。

### 5.3 认知成本

- 本单延续既有 Host / Model / Stats / Event / Mark / Stage 六件套口径；三包枚举各自独立声明，前缀区分（Shelfvellum* / Readingmeridian* / Bookclasp*），接手者可对照同仓 `readingbell`、`chapterbadge` 包。
- 命名澄清：包 A 语义是「年代 + 受光面 → 泛黄 / 绒面」；包 B 语义是「小时 → 节律档位 / 强度」；包 C 语义是「扣舌 + 张力 → 角度 / 顺畅」。三组词根（vellum/meridian/clasp）互不交叉，检索时按包名前缀定位。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；主线只有一条「事件进、快照出」。三包 Host 均不取系统时钟，派生值全部由事件入参算出，可测、可回放。

## 6. 未验证项

- 编译：未验证，待云端 CI。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存（禁本地编译）。
- 单测运行：40 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据与 `@Test` 数。
- 壳层接线：三包公开状态机暂无生产调用方，背衬质地视图 / 节律推荐 / 书扣开合尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfvellumHost` / `ReadingmeridianHost` / `BookclaspHost` 及各自 State/Stats 公开符号暂无外部引用；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。
- 观察项（非本单缺陷）：包 B 回绕后重复越界小时当前不算幂等，口径见 §5.2 第 4 条；若接线侧要求打断或延续幂等序列，改 `onSetHour` 比对键一处即可。
- 观察项：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 避让复核：本单未改既有 host 子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`help/artifact`、`.gitignore`、assets、`ForceLayout.kt` 与既有 docs。

## 8. 回执

域: core/host/{shelfvellum,readingmeridian,bookclasp}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W441 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0

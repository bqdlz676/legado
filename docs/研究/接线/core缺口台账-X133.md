# 接线 X133：core 主源缺口回捞 + 测试编译错核验台账

## 概览

- 交付引用：`refs/heads/integ/X133`（commit / tree sha 以 `git rev-parse refs/heads/integ/X133` 与 `git ls-tree` 为准）。
- 父提交（开工第一次 `git rev-parse main` 实测）：`fdea83cf6f03fc4f60dcc12e5e4dd7fdabf06cab`。
- 对照分支：`rescue/worktree-20261211` = `be945c3cef8fbbcb3c2862e01d20ae8981670853`；merge-base = `d84fad3f0d5854530884f490701e7467cf348c25`。
- 扫描口径：以 main 树为对象，解析 `core/src/main/` 下 7464 个源码文件的 package / import / 顶层声明，建立 main 声明索引；反向锚定 rescue 独有 2459 个文件的顶层声明，回找 main 同包引用与 KDoc `[链接]`；另扫 main 全部 2117 个测试源的 legado 导入，核对主源可解析性。
- 四个实数：缺口 **1** 个 / 已回捞 **1** 个 blob / 仍缺 **0** 个（rescue 也没有的主源件）/ 冲突 **558** 个（同路径异文，未选边）。
- 变更域：`core/src/main/` 新增回捞件 1 个；`core/src/test/` 按判定修订 5 个测试文件的引用名 / 限定符 / 括号（断言判据未放宽、未删测试）；`docs/研究/接线/` 本台账与冲突附录。未碰 `app/`、`ui/`、`data/`、`help/`、`res/`、`assets/`、`data_scripts/`，未改 main 已有主源件内容。
- 纪律：plumbing 临时索引建树——`read-tree main` 单树 → 按 blob 逐个 `update-index --cacheinfo` → `write-tree` → `commit-tree -p main` → `update-ref`；未 checkout / worktree / merge / reset / 仓库内 `rm`；未跑 gradle / javac / kotlinc；未动 `refs/heads/main`、未 push；未使用含 gitlink 的旧提交做三树合并。

## 一、缺口表（引用方 → 缺失类型 → 应在文件 → 行号 → 判定处置）

### G1 `ExplorefadeModel.kt:53` KDoc 引用 `ExplorefadeHost`，主源整件缺失

- 引用方：`core/src/main/java/io/legado/app/core/host/explorefade/ExplorefadeModel.kt` 第 53 行（KDoc `[ExplorefadeHost]`，行内注释「事件封闭集合：壳层发动作，淡入规则收口在 ExplorefadeHost」）。
- 缺失类型：`io.legado.app.core.host.explorefade.ExplorefadeHost`。
- 应在文件：`core/src/main/java/io/legado/app/core/host/explorefade/ExplorefadeHost.kt`。
- main 现状：同包仅有 `ExplorefadeModel.kt`；`ExplorefadeHost.kt`、`ExplorefadeStats.kt` 均不在 main 树。
- rescue 现状：`ExplorefadeHost.kt` 在 rescue 独有集内；文件内声明 `object ExplorefadeConstants` 与 `class ExplorefadeHost`。
- 判定：主源整件缺失，按 blob 逐字回捞。
- 依赖闭包核对：该件导入仅 `kotlin.math.max` / `kotlin.math.min`（标准库）；同包引用 `FadeResolution`、`FadeReason`、`FadeEvent` 均在 main 既有 `ExplorefadeModel.kt` 内声明；`ExplorefadeConstants` 与本件同文件；闭包一轮即闭合，无第二件待补。
- 注：rescue 同包另有的 `ExplorefadeStats.kt`（`class ExplorefadeStats` / `data class FadeSummary`）未被 main 任何文件引用，本单不回捞。

## 二、已回捞清单（含来源 blob，逐字未改写）

1. `core/src/main/java/io/legado/app/core/host/explorefade/ExplorefadeHost.kt`
   - 来源：`rescue/worktree-20261211:core/src/main/java/io/legado/app/core/host/explorefade/ExplorefadeHost.kt`
   - blob：`af72188748d2bae766f6df0748fd38a93d9ae7de`（100644，16102 字节）
   - 闭包：1 件即闭合；未手写、未改内容、未补 KDoc。

## 三、仍缺清单（rescue 也没有的主源件）

- 实数 **0**。反向锚定扫描中，main 主源引用而 rescue 主源同样无声明的类型，无整件缺失；未造桩类、未内联常量冒充整件。
- CI 测试侧报出的其余条目均非「主源整件缺失」，逐条判定见第四节。

## 四、CI 测试编译错逐条核验（错误原文 → 主源现状 → rescue 有无 → 判定 → 处置 → 落点行号）

### T1 `SummaryTest.kt` 13 处 `Unresolved reference 'DiffSummary'`（冲突，未选边）

- 错误原文：`core/src/test/java/io/legado/app/core/syncdeepen/SummaryTest.kt` 第 5、29、38、44、52、59、67、76、79、86、94、101、107 行，`Unresolved reference 'DiffSummary'`。
- 主源现状：`core/src/main/java/io/legado/app/core/syncdeepen/summary/DiffSummary.kt` 文件在 main 树内，但对象名被改为 `object DiffSummarizer`；`summarize(...)` 返回 `DiffSummaryResult`。
- rescue 有无：同路径 `DiffSummary.kt` 在 rescue 树内，对象名为 `object DiffSummary`；`DiffCategory.kt` / `DiffCounts.kt` / `DiffEntry.kt` 两边逐字一致。
- 差异摘要：同路径 55 行对 55 行，仅 1 行对象名差异（`-object DiffSummarizer {` / `+object DiffSummary {`，合并差异行 2 行）；其余内容逐字相同。
- 外部引用核对：main 主源全树无 `DiffSummarizer` 外部调用方（仅其自身声明处命中）；测试侧 13 处全部引用 `DiffSummary`。
- 判定：**同路径冲突，按红线不擅自选边**，交后续单裁决（回捞 rescue blob 把对象名改回 `DiffSummary`，或测试侧改引用 `DiffSummarizer`）。本单未覆盖该件、未改测试断言、未造桩。
- 落点：冲突附录 `core缺口台账-X133-冲突附录.json` 内 `syncdeepen/summary/DiffSummary.kt` 条目。

### T2 `Chronicle2Test.kt:138:37` `Unresolved reference 'Empty'`（测试引用路径少限定符）

- 错误原文：`core/src/test/java/io/legado/app/core/a2/chronicle2/Chronicle2Test.kt:138:37` `Unresolved reference 'Empty'`，原文 `assertEquals(ChronicleStats.Empty, snap)`。
- 主源现状：`core/src/main/java/io/legado/app/core/a2/chronicle2/ChronicleStats.kt` 内 `object ChronicleStats { data class Snapshot(...) { companion object { val Empty: Snapshot = ... } } class Recorder ... }`；`Empty` 是 `Snapshot` 伴生对象成员，挂在外层 `ChronicleStats` 上不可见。
- rescue 有无：rescue 无 `a2/chronicle2` 对应主源件（rescue `a2/` 主源目录为空）；无整件可回捞。
- 判定：测试引用路径写错（少写 `Snapshot` 限定符），主源已有该 case，非缺件。
- 处置：测试引用名改 `ChronicleStats.Snapshot.Empty`；断言 `assertEquals(..., snap)` 判据未放宽、未删测试。
- 落点行号：`Chronicle2Test.kt:138`。

### T3 `Data2Test.kt:153:32` `Unresolved reference 'Empty'`（测试引用路径少限定符）

- 错误原文：`core/src/test/java/io/legado/app/core/a2/data2/Data2Test.kt:153:32` `Unresolved reference 'Empty'`，原文 `assertEquals(DataStats.Empty, DataStats.Recorder().snapshot())`。
- 主源现状：`core/src/main/java/io/legado/app/core/a2/data2/DataStats.kt` 同型结构：`Empty` 位于 `Snapshot` 伴生对象内。
- rescue 有无：rescue 无 `a2/data2` 对应主源件。
- 判定：测试引用路径少 `Snapshot` 限定符；主源已有 case。
- 处置：改 `DataStats.Snapshot.Empty`；断言未放宽。
- 落点行号：`Data2Test.kt:153`。

### T4 `Importer2Test.kt:153:34` `Unresolved reference 'Empty'`（测试引用路径少限定符）

- 错误原文：`core/src/test/java/io/legado/app/core/a2/importer2/Importer2Test.kt:153:34` `Unresolved reference 'Empty'`，原文 `assertEquals(ImportStats.Empty, ImportStats.Recorder().snapshot())`。
- 主源现状：`core/src/main/java/io/legado/app/core/a2/importer2/ImportStats.kt` 同型结构：`Empty` 位于 `Snapshot` 伴生对象内。
- rescue 有无：rescue 无 `a2/importer2` 对应主源件。
- 判定：测试引用路径少 `Snapshot` 限定符；主源已有 case。
- 处置：改 `ImportStats.Snapshot.Empty`；断言未放宽。
- 落点行号：`Importer2Test.kt:153`。

### T5 `QuoteTimeFormatterTest.kt:22:31 / 32:35` `ofTotalMinutes` 未解析 + `OFFSET_MINUTES` 前向引用未初始化（测试引用名写错）

- 错误原文：`core/src/test/java/io/legado/app/core/quote/QuoteTimeFormatterTest.kt:22:31` 与 `32:35` `Unresolved reference 'ofTotalMinutes'`；另 `22:46` `Variable 'OFFSET_MINUTES' must be initialized`。
- 主源现状：`core/src/main/java/io/legado/app/core/quote/QuoteTimeFormatter.kt:63` 时区偏移用 `ZoneOffset.ofTotalSeconds(input.offsetMinutes * 60)`；`QuoteTimeState.kt:48/51` 提供 `MIN_OFFSET_MINUTES` / `MAX_OFFSET_MINUTES`。
- rescue 有无：rescue 主源无 `core/quote/` 包；`ofTotalMinutes` 在两边主源均无声明（JDK 核对：`java.time.ZoneOffset` 静态工厂仅 `of` / `ofHours` / `ofHoursMinutes` / `ofHoursMinutesSeconds` / `ofTotalSeconds`，无 `ofTotalMinutes`）。
- 判定：测试引用了不存在的 JDK 方法名，属测试引用名写错；主源 `QuoteTimeFormatter` 无需补函数。连带错误 `OFFSET_MINUTES must be initialized` 是属性前向引用：`referenceMillis` 初始化器引用了声明在其后的 `OFFSET_MINUTES`。
- 处置：两行 `ZoneOffset.ofTotalMinutes(OFFSET_MINUTES)` 改 `ZoneOffset.ofTotalSeconds(OFFSET_MINUTES * 60)`；`OFFSET_MINUTES` 属性声明上移至 `referenceMillis` 之前。全部断言文案 / 档位 / 键串判据未放宽。
- 落点行号：`QuoteTimeFormatterTest.kt:22`、`:32`；属性顺序调整同文件头部。

### T6 `Preset2Test.kt:61 / 72 / 73` `copy` 候选不适用 + `to` 类型推断失败（测试表达式括号缺失）

- 错误原文：`core/src/test/java/io/legado/app/core/a2/preset2/Preset2Test.kt:61/72/73` `Inapplicable candidate(s): fun copy(version: Int = ..., values: Map<String, String> = ...): PresetConfig`，同级 `to` `Cannot infer type`。
- 主源现状：`core/src/main/java/io/legado/app/core/a2/preset2/PresetModel.kt` `data class PresetConfig(val version: Int, val values: Map<String, String>)`；`copy(version, values)` 签名正常。
- rescue 有无：rescue 无 `a2/preset2` 主源件。
- 判定：Kotlin 优先级 `+` 高于 infix `to`，原表达式 `values + "s1" to "1"` 被错拆为 `(values + "s1") to "1"`，`Map + String` 无运算符导致 `copy` 候选不适用、`to` 类型推断失败；非主源签名问题。
- 处置：三处 Pair 补括号：`values + ("new" to "x")`、`values + ("s1" to "1")`、`values + ("s2" to "2")`；`Map.plus(Pair)` 为标准库运算符，迁移目标版本 / 键值断言未放宽。
- 落点行号：`Preset2Test.kt:61`、`:72`、`:73`。

## 五、冲突清单（同路径异文，只报不选边）

- 冲突总数 **558**（共有源码 7345 个中内容不同者）；完整路径、两边行数、差异行数、首条差异行摘要见附录 `core缺口台账-X133-冲突附录.json`。
- 本单唯一与缺口判定直接相关的冲突：`core/src/main/java/io/legado/app/core/syncdeepen/summary/DiffSummary.kt`（55/55 行，对象名 `DiffSummarizer` ↔ `DiffSummary`，详见 T1）。
- 差异行数 Top 10（路径 · 差异行数 · main/rescue 行数 · 首条差异行摘要）：
  1. `topic/satellite/ClockLab.kt` · 134 · 134/260 · 尾部括号段差异。
  2. `host/heatcell/HeatCellStats.kt` · 121 · 85/84 · `data class HeatCellStats(` 字段段差异。
  3. `host/readingperistylium/ReadingperistyliumHost.kt` · 110 · 252/248 · KDoc 口径行差异。
  4. `host/heatgrid/HeatGridStats.kt` · 107 · 76/75 · `data class HeatGridStats(` 字段段差异。
  5. `host/inkindigotine/InkindigotineHost.kt` · 107 · 254/249 · 判据⑤注释行差异。
  6. `host/readinglintel/ReadinglintelHost.kt` · 97 · 247/230 · 书高标记 KDoc 差异。
  7. `topic/satellite/SatelliteOrbit.kt` · 93 · 294/385 · 类头注释段差异。
  8. `host/inkrush/InkrushHost.kt` · 91 · 255/238 · 墨势上报 KDoc 差异。
  9. `host/readingatrium/ReadingatriumHost.kt` · 91 · 277/258 · 天窗比 KDoc 差异。
  10. `host/readinggazophylacium/ReadinggazophylaciumHost.kt` · 85 · 263/246 · 锁检次数 KDoc 差异。
- 其余 548 个冲突多为 Host / Stats 件的字段段、KDoc 与注释行分歧；本单一律未选边、未覆盖 main 侧 blob。

## 六、自证差异面结果

- 建树方式：临时索引 `read-tree fdea83cf6` 单树，仅对回捞件与指定测试件 `update-index --cacheinfo`；未做三树合并，未触碰 `data_scripts/_cache/dict-20261202/*` 的 gitlink。
- 回捞件 blob 直接取自 `git rev-parse 'rescue/worktree-20261211:<path>'`，未手写、未改写、未补 KDoc。
- 建树后 `git diff --stat fdea83cf6 <新树>` 输出随回执附报；新增文件应仅为 G1 回捞件、5 个测试修订件、本台账与冲突附录；main 已有主源件内容零改动。

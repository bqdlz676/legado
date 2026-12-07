# 写码 W657 · 批单三包：synonym · queryplan · ranker

- 单号 W657（检索扩展：同义词归一 / 查询规划 / 命中排序）｜落地 2026-12-07｜仓库根 `/home/user/Doubao/chats/38454122521460994/legado`
- 缺口：`docs/清点-功能面总账-20261207复算.md`「字典词典」行（旧 109 / 新 2278）、「查词历史」行（旧 12 / 新 2345），本轮无新包，补强缺口
- 范围：仅 `core/.../searchexpand/{synonym,queryplan,ranker}/` 三包；不改删既有件；纯 JVM，禁 android/androidx/java.io/java.time/协程/日志/随机/系统钟，时刻走入参；内置小样本常量，不读外部词表文件。

## §1 件头结论

- 新建 15 件：main 12（三包各 4）+ test 3；全新建，既有件零改动。
- 断言 104 处：SynonymTest 41、QueryPlanTest 35、RankerTest 28，每包 ≥11；无 `@Ignore`、无裸 `assertNotNull` 占位。
- 三包互相 import 命中 0；无平台 / androidx / ui 反向依赖；纯函数 + 不可变 data class，sealed 多态。
- 二阶/三阶：入口纯函数、出参只读回执；上限 / 门槛集中入参常量，空表、空白、null、负值、越界上限均显式兜底。判废 0，对照组 0。

## §2 查重记录

- 目录/类名/符号层：`searchexpand/{synonym,queryplan,ranker}` 新建；与既有 `dict/entry/{lookup,sense,trim}`、`dict/historyglue/{merge,fuzzy,evict}`、`search/orchestra/{merge,rank}` 逐个比对，无重名实现；`Trace` 简单名按 FQN 隔离（见 §DUP）。
- 查重仅在新建目录与 `core/src/.../dict`、`core/src/.../search/orchestra` 指定子包内执行；未全仓扫描、未跑 git 写操作。

## §3 三包契约

- synonym：`SynonymTerm(originalIndex,surface,sourceTag)`；`ExpandedVariant(normalized,aliases,reasons)`；`DroppedBlank(originalIndex,rawSurface)`；sealed `SynonymOutcome.{Expanded,Empty}`；`object SynonymExpander { fun expand(terms,expandLimit=6): SynonymOutcome }`（空白折叠 → 内置繁简/异体逐字归一 → 内置同义词挂接首见去重 → 单条别名上限截断留痕；≤0 回落默认 6 / 硬顶 12；条目按原始下标升序）；`SynonymStats`+`SynonymStatsRecorder`。
- queryplan：`PlanQuery(originalIndex,rawText,plannedAt:Long)`；`PlannedToken(originalIndex,text,position,kept,reason)`；`DroppedSlot(originalIndex,rawText)`；sealed `PlanOutcome.{Planned,PassAll,Empty}`；`object QueryPlanner { fun plan(query): PlanOutcome }`（CJK / 拉丁数字切分 → 内置小样本停用词剔除、拉丁小写折叠查表原形回传 → 剔除后无存活词回落全通过 `passAll`；仅标点落空态；位置保序）；`QueryPlanStats`+`QueryPlanStatsRecorder`。
- ranker：`RankCandidate(originalIndex,surface,hitPosition,matchLength)`；`RankedItem(originalIndex,surface,score,position,matchLength,rank)`；sealed `RankOutcome.{Ranked,Empty}`；`object HitRanker { fun rank(candidates): RankOutcome }`（负值钳 0；`score=词长×3+位次加分`，前 4 位每提前一位加 2；同分 → 词长降序 → 原始下标升序稳定兜底；并列分流计数留痕）；`RankerStats`+`RankerStatsRecorder`。

## §4 测试清单

- SynonymTest（41）：原样 exact、繁简折叠、异体折叠、同义词表序挂接、别名不含主词面、空白剔除留痕、全空白空态、空输入空态、别名截断留痕、负上限钳默认、超上限钳硬顶、下标保序、确定性、画像累计、混合链路。
- QueryPlanTest（35）：CJK/拉丁切分、CJK 停用词剔除、拉丁小写折叠原形回传、数字词元保留、正常规划分流、全停用词回落全通过、空白查询空态、纯标点空态、确定性、画像累计、保留/停用混合对齐。
- RankerTest（28）：靠前命中优先、头部加分计数、同分长度破并列、同分同长下标保序、负下标钳 0、负词长钳 0、空白剔除留痕、全空白空态、空输入空态、位次从 1 起、确定性、画像累计、混合链路。

## §DUP 同名符号 FQN 隔离

- `Trace` 三包各一，互不 import：`…searchexpand.synonym.Trace`、`…searchexpand.queryplan.Trace`、`…searchexpand.ranker.Trace`（与既有 `…dict.historyglue.{merge,fuzzy,evict}.Trace`、`…dict.entry.{lookup,sense,trim}.Trace` 亦 FQN 隔离）。
- 剔除留痕类型各包唯一名：`…synonym.DroppedBlank`、`…queryplan.DroppedSlot`；ranker 空白计数并入 `Trace.blankCount`，无同名槽位类型；其余符号包内唯一。

---

RECEIPT: W657 | 新建 15 | 测试 104 断言 | 判废 0 | 对照组 0
CI: 未跑（禁本地编译/gradlew/gradle/javac/kotlinc，单测未 JVM 实跑，待云端 green-next）
OUT: 无 APK（本单纯计算件，不出包）

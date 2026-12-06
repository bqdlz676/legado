# 写码 W621 · 批单三包：historyglue/merge · fuzzy · evict

- 单号 W621（查词历史：命中归并/模糊近词/淘汰召回）｜落地 2026-12-06｜仓库根 `/home/user/Doubao/chats/38454122521460994/legado`
- 缺口：`docs/清点-功能面总账-20261207复算.md`「查词历史」行（旧 12/新 2345，本轮无新包，补强缺口）
- 范围：仅 `core/.../dict/historyglue/` 三包；不改删既有件；纯 JVM，禁 android/androidx/java.io/java.time/协程/日志/随机/系统钟，时刻走入参。

## §1 件头结论

- 新建 15 件：main 12（三包各 4）+ test 3；全新建，既有件零改动。
- 断言 81 处：MergeTest 31、FuzzyTest 25、EvictTest 25，每包 ≥11；无 `@Ignore`、无裸 `assertNotNull` 占位。
- 三包互相 import 命中 0；无平台/androidx/ui 反向依赖；纯函数+不可变 data class，sealed 多态。
- 二阶/三阶：入口纯函数、出参只读回执；门槛/容量集中入参常量，空表/空白/负容量/越界门槛均显式兜底。判废 0，对照组 0。

## §2 查重记录

- 目录/类名/符号层：`historyglue/{merge,fuzzy,evict}` 新建；同既有 `char/`、`ci/`、`DictSenseRanker.kt`、`VocabReviewScheduler.kt` 及入口 `HistoryMerger.merge`、`FuzzyMatcher.recall`、`Evictor.evict` 逐个比对，无重名、无同签名实现。
- 查重仅在新建目录与 `core/src/.../dict` 指定子包内执行；未全仓扫描、未跑 git 写操作。

## §3 三包契约

- merge：`HistoryQuery(originalIndex, rawWord?, queriedAt)`；`MergedEntry(word,count,firstSeenAt,lastSeenAt,firstSeenWord)`；`Trace(droppedBlanks,duplicates)`；sealed `MergeOutcome.{Merged,Empty}`；`object HistoryMerger { fun merge(queries): MergeOutcome }`（同词合并、次数累加、时刻取早取晚、词面保首见、半角/全角空白折叠）；`MergeStats`+`MergeStatsRecorder`。
- fuzzy：`FuzzyTerm(word,frequency)`；`FuzzyHit(word,distance,frequency)`；`Trace(outOfThreshold,blankCandidates)`；sealed `FuzzyOutcome.{Hits,NoMatch}`；`object FuzzyMatcher { fun recall(query,terms,threshold=2): FuzzyOutcome }`（Levenshtein 门槛内召回；距离升序→词频降序→字典序升序；负门槛钳 0、超 `MAX_THRESHOLD=8` 钳上限；空查询/空词表空表留痕）；`FuzzyStats`+`FuzzyStatsRecorder`。
- evict：`HistorySlot(word,lastSeenAt,frequency)`；`EvictedSeed(word,lastSeenAt,frequency,trigger)`；`Trace(evicted,droppedBlanks)`；sealed `EvictOutcome.{Kept,Cleared,Empty}`；`object Evictor { fun evict(slots,capacity): EvictOutcome }`（LRU 留新汰旧；同刻先汰低频、同频汰字典序靠后者；被汰词留触发词；容量 ≤0 全汰不崩）；`EvictStats`+`EvictStatsRecorder`。

## §4 测试清单

- MergeTest（31）：同词累加、异词不并、时刻取早取晚、首见词面、全角折叠判同、空白/null 剔痕、全空白空态、重复留痕回源、首见时刻/下标次序、确定性、画像累计、混合链路。
- FuzzyTest（25）：门槛内召回、越界剔痕、三级排序、负门槛钳 0、超大门槛钳上限、空查询空表、空词表空态、距离基本值、空白候选剔除、同词面保最高频、负词频钳 0、确定性、画像累计。
- EvictTest（25）：LRU 留新、同刻汰低频、同频汰字典序靠后、种子带触发词、容量 0 全汰、负容量全汰留痕、空表空态、空白槽位剔痕、全空白空态、保留次序、充足容量全留、确定性、画像累计。

## §DUP 同名符号 FQN 隔离

- `Trace` 三包各一，互不 import：`…historyglue.merge.Trace`、`…historyglue.fuzzy.Trace`、`…historyglue.evict.Trace`；其余符号包内唯一。

---

RECEIPT: W621 | 新建 15 | 测试 81 断言 | 判废 0 | 对照组 0
CI: 未跑（禁本地编译/gradlew/gradle/javac/kotlinc，单测未 JVM 实跑，待云端 green-next）
OUT: 无 APK（本单纯计算件，不出包）

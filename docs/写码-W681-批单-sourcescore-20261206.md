# W681 批单 · 书源评分（指标归一 / 权重合成 / 达标排名）

## 一、缺口出处
- 总账：docs/清点-功能面总账-20261207复算.md 第 55 行「书源规则」面（378/598），规则面补强缺口。
- 批号 W681；主题：成功率/时延/章节完整度三项归一、权重合成与均权回退、同分稳定序与剔除留痕；全新建，未改 / 未删既有文件。

## 二、落盘清单（3 子包 × 4 件 main = 12，测试 3 件）
- metric（core/src/main/java/io/legado/app/core/sourcescore/metric/）：MetricSample.kt、MetricStats.kt、MetricScore.kt、MetricScorer.kt
- weigh（core/src/main/java/io/legado/app/core/sourcescore/weigh/）：WeightVector.kt、WeightScheme.kt、WeightedScore.kt、WeightCalculator.kt
- rank（core/src/main/java/io/legado/app/core/sourcescore/rank/）：SourceEntry.kt、RankReason.kt、RankReport.kt、SourceRanker.kt
- 测试（core/src/test/java/io/legado/app/core/sourcescore/）：MetricScorerTest.kt、WeightCalculatorTest.kt、SourceRankerTest.kt

## 三、口径与硬约束
- metric：成败比率 = 成功/(成功+失败)；时延按平均耗时分档（≤200ms=1.0、≤600=0.8、≤1200=0.5、≤3000=0.3、其余 0.1）；完整度 = 可用/总数；任一缺样本置中性 0.5 并标 neutral；负时延脏样本丢弃，超报章节夹紧。
- weigh：负权按 0 夹紧；权重和 >0 按和归一；全零 / 非有限回退均权各 1/3 并留痕；分项夹紧 0..1，非有限按 0，总分再夹紧。
- rank：空名 EMPTY_NAME、非有限分 INVALID_SCORE、低于阈值 BELOW_THRESHOLD；阈值边界含达标；入选总分降序，同分按源名升序，同名保入参先后（稳定序）。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；时间由 nowMs:Long 入参；浮点容差 1e-9 注释说明；测试只用 org.junit.Test + Assert.*；规则注释写明为什么 / 适用条件。

## 四、自测结论
- find/grep 确认 15 件全部落盘；main 无 import（仅 Kotlin 标准库）；测试仅 import 本包符号 + org.junit。
- 断言实调点（扣 import 行）：MetricScorerTest 27、WeightCalculatorTest 27、SourceRankerTest 23，合计 77；@Test 14 / 12 / 12。
- 纯度扫描：两侧无 android、androidx、java.io、java.time、coroutines、Logger、Random、系统钟、Date、Thread、println 命中；未引用 sourcedeepen / source / rulecheck；未跑 gradlew/gradle/javac/kotlinc，未做 git 写操作。

## DUP（同名 / 近名符号 FQN 隔离，禁跨包互相引用）
- DUP-1: metric.MetricSample ≡ sourcedeepen.stale.StaleRule（探测样本口径；本件可空缺项标 null，不读时钟）。
- DUP-2: metric.MetricStats ≡ source.rule.RuleStats（计数汇总；本件只聚三项指标原始计数）。
- DUP-3: metric.MetricScore ≡ recommend.score.RecommendationScorer 分项归一结果（0..1 分项；本件固定成功率/时延/完整度三项）。
- DUP-4: weigh.WeightVector / WeightScheme ≡ recommend.score.RecommendationScorer 权重注入口径（外部可配权重；本件多全零回退均权留痕）。
- DUP-5: weigh.WeightCalculator ≡ recommend.score.RecommendationScorer 加权合成（分项×权重求和；本件不吃候选模型）。
- DUP-6: rank.SourceEntry ≡ anomaly.AnomalySourceIndex.SourceEntry（嵌套类）、stats.rank.agg.BookStat（榜单记录）；rank.DroppedEntry ≡ cache.budget.evict.EvictOutcome.DroppedEntry、chapcache.evict.EvictReport.DroppedEntry（嵌套留痕条目）；均 FQN 隔离。
- DUP-7: rank.RankReason ≡ sourcedeepen.stale.Cause、source.rulecheck.field.FieldIssue（剔除/问题原因枚举）；SourceRanker ≡ stats.rank.order.RankOrder（排序兜底；本件总分降序+源名升序）。
- DUP-8: rank.RankReport ≡ source.merge.SourceReport、sourcedeepen.stale.StaleReport（回执留痕）。

## RECEIPT
W681 | 新建 15 | 测试 77 断言 | 判废 0 | 对照组 0
## CI
未触发：按规矩禁本地编译，云端 CI 待调度层触发；本批不占编译槽。

## OUT
- main 12 件 + test 3 件绝对路径见第二节；断言分布：metric 27 / weigh 27 / rank 23；批单：docs/写码-W681-批单-sourcescore-20261206.md。

# 写码 W650 · 批单 recommenddeepen 三包：similar / diversify / coldstart

## §1 范围与落地
- 单号 W650；落地 2026-12-07；仓库根 `legado/`；仅新建 `core/.../recommenddeepen/{similar,diversify,coldstart}/` 与 3 件 test，未删改既有件。
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 推荐面（旧已入库 2 / 新已入库 12，本轮已落 `core/recommend`，此为二次深化）；既有 `recommend/` 只读复用，未改。
- core 纯 JVM：时间入参 `nowMs:Long`，不读系统时钟；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/线程；测试只用 `org.junit.Test` + `org.junit.Assert.*`，浮点断言带容差。

## §2 三包契约
- `similar/`：`SimilarItem(id,author,category,tagWeights)` 空白 id 拒绝；`SimilarVector.normalize` 丢非正权重并折占比，全 0 / 空表返空表；`cosine` 模长为 0 给 0.0 不除零，结果钳 [0,1]；`SimilarMatcher.compare` 双侧有标签走加权余弦，任一缺标签降级作者 + 分类档案匹配（作者 0.6 / 分类 0.3 / 双合 0.9），双空字段不误判相等，无重合标 `NO_SIGNAL`。
- `diversify/`：`DiversifyItem(id,category,score)` 空白分类拒绝；`DiversifyCap(maxConsecutive≥1)`；`DiversifyReorder.reorder` 分数降序、同分 id 升序贪心，同类连续达上限让位并留痕 `DEFERRED_CAP`；严格档选不满触发放宽档解除上限兜底，留痕 `RELAXED_PICK`，候选全量落位不丢。
- `coldstart/`：`ColdItem(id,heat:Double?,freshMs,category)` 热度可空表缺失；`ColdScore.blend` 热度缺失落中性 0.5、越界钳 [0,1]，时间戳缺失 / 倒流新鲜度落中性，权重先归一、权重和 ≤0 退等权不除零；`ColdFallback.recommend` 按混合分降序排队，同 id 去重保首条并留痕 `DEDUPED`，limit ≤0 不截断。

## §3 测试清单
- `recommenddeepen/SimilarTest.kt`：36 断言；余弦同权 1.0 / 部分重合 / 无交集 0.0 / 全 0 不除零、归一占比和 1 与非正丢弃、降级三档重合、双空不误判、一侧缺标签、区间钳制。
- `recommenddeepen/DiversifyTest.kt`：26 断言；空输入留痕、上限 <1 拒绝、降序保持、同类让位、全同类放宽、候选不丢失、同分稳定序、KEPT 留痕、上限 2 段长、放宽计数与留痕一致、详情非空白。
- `recommenddeepen/ColdStartTest.kt`：29 断言；热度缺失中性分、实算混合、时间戳中性、热度越界钳制、去重保首条计数、混合分降序、limit 截断、空输入、权重归一、时间倒流、中性常量、同分稳定序、limit 0 不截断、全缺失不丢。

## §4 边界与未验证
- 空表、全 0 权重、空标签、双空档案字段、撞上限、选不满、热度缺失、时间戳缺失 / 倒流、权重和为 0、重复 id、limit 越界均有显式口径；无空白态与崩溃路径。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。
- 未接上层书架 / 检索真实流量；半衰期、权重默认值由接线层可调，本层不维护候选库与历史画像。

DUP: 与既有 `recommend/coldstart/ColdStartFiller`、`recommend/diversity/DiversityGate`、`recommend/score/RecommendationScorer`、`recommend/source/CandidateAggregator`、`recommend/suppress/ExposureSuppressor`、`recommend/NextReadSuggester` 并存对照，不删不改不判废；同名近义符号按 FQN 隔离——`similar.SimilarOutcome` / `diversify.DiversifyResult` / `coldstart.ColdResult`，`diversify.DiversifyReason` / `coldstart.ColdReason`，`diversify.DiversifyTraceEntry` / `coldstart.ColdTraceEntry`；测试 import 到子包级，不跨包引用。
RECEIPT: W650 | 新建 15 | 测试 91 断言（36/26/29）| 判废 0 | 对照组 0
CI: 待云端 CI 编译与单测；本单未 commit/push/add。
OUT: 12 main + 3 test 落 `core/src/main|test/java/io/legado/app/core/recommenddeepen/`。

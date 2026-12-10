package io.legado.app.core.host.regexpick

import java.util.regex.PatternSyntaxException

/**
 * 候选规则打分宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 打分口径：
 * - 样本为空或候选列表为空：进 Empty 态，榜单为空，不兜底成通配规则。
 * - 单条规则编译失败：捕获 [PatternSyntaxException] 后剔除该候选，不抛出；
 *   全部候选都编译失败才进 Failed 态。
 * - 得分 = 命中数 × [HIT_WEIGHT] + 命中总长度；只做整数运算。
 * - 榜单按得分降序，同分按标识升序兜底；榜首取榜单首条。
 * - 有候选被剔除但仍出榜首：Degraded；干净出榜首：Ready；全零命中：Empty。
 *
 * 收口取舍：编译失败只剔除该候选、不抛异常，全失败才落 Failed，保证部分脏规则不拖垮整榜；得分只做整数运算、命中数权重高于长度细粒度差异，避免浮点比较抖动；同分按标识升序兜底，同批两次排序顺序确定；空样本 / 空列表不兜底成通配规则，避免误命中。
 */
class RegexpickHost {

    private val recorder = RegexpickStatsRecorder()

    private var initialized = false
    private var degraded = false
    private var last = PickResult(
        ranked = emptyList(),
        best = zeroScore(),
        mark = PickMark.ALL_MISS,
        nowMs = 0L,
    )

    /** 投递一个打分事件，返回排序结果。 */
    fun accept(event: PickEvent): PickResult = when (event) {
        is PickEvent.Rank -> rank(event.rules, event.sample, event.nowMs)
        PickEvent.Reset -> onReset()
    }

    /** 对候选 [rules] 在样本 [sample] 上打分并降序排序。 */
    fun rank(rules: List<PickRule>, sample: String, nowMs: Long): PickResult {
        recorder.recordRanking()
        degraded = false
        if (sample.isEmpty() || rules.isEmpty()) {
            recorder.recordAllMiss()
            initialized = true
            last = PickResult(emptyList(), zeroScore(), PickMark.ALL_MISS, nowMs)
            return last
        }
        val scores = mutableListOf<PickScore>()
        var invalidCount = 0
        for (rule in rules) {
            recorder.recordCandidate()
            val regex = try {
                Regex(rule.pattern)
            } catch (e: PatternSyntaxException) {
                invalidCount++
                recorder.recordInvalid()
                continue
            }
            val matches = regex.findAll(sample).toList()
            var totalLength = 0
            for (match in matches) {
                totalLength += match.range.last - match.range.first + 1
            }
            val score = matches.size * HIT_WEIGHT + totalLength
            scores.add(PickScore(rule.id, rule.pattern, matches.size, totalLength, score))
        }
        if (scores.isEmpty()) {
            initialized = true
            last = PickResult(emptyList(), zeroScore(), PickMark.INVALID, nowMs)
            return last
        }
        val top = scores.maxBy { it.score }
        if (top.score == 0L) {
            recorder.recordAllMiss()
            initialized = true
            last = PickResult(scores, zeroScore(), PickMark.ALL_MISS, nowMs)
            return last
        }
        val ranked = scores.sortedWith(
            compareByDescending<PickScore> { it.score }.thenBy { it.id },
        )
        degraded = invalidCount > 0
        recorder.recordWinner()
        val mark = PickMark.OK
        initialized = true
        last = PickResult(ranked, ranked.first(), mark, nowMs)
        return last
    }

    /** 当前打分只读结果。 */
    fun state(): PickResult = last

    /** 当前宿主显式状态。 */
    fun stage(): PickStage = when {
        !initialized -> PickStage.Empty
        last.mark == PickMark.INVALID -> PickStage.Failed
        last.mark == PickMark.ALL_MISS -> PickStage.Empty
        degraded -> PickStage.Degraded
        else -> PickStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RegexpickStats = recorder.snapshot()

    private fun onReset(): PickResult {
        initialized = false
        degraded = false
        last = PickResult(emptyList(), zeroScore(), PickMark.ALL_MISS, 0L)
        return last
    }

    private fun zeroScore(): PickScore = PickScore("", "", 0, 0, 0L)

    private companion object {

        /** 命中数权重：一条命中折算的分值，高于命中长度的细粒度差异。 */
        const val HIT_WEIGHT = 1000L
    }
}

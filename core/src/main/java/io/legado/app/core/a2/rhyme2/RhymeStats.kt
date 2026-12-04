package io.legado.app.core.a2.rhyme2

/**
 * 韵脚归并画像只读快照。
 *
 * @param poemCount 参与归并的诗篇数（按篇计）
 * @param noRhymeCount 全诗无一个可归韵部韵脚的篇数
 * @param mixedCount 跨韵部混押的篇数
 * @param distribution 主韵部 → 命中篇数；全诗 noRhyme 的篇不入此表
 */
data class RhymeStats(
    val poemCount: Long,
    val noRhymeCount: Long,
    val mixedCount: Long,
    val distribution: Map<String, Long>,
) {
    companion object {
        /** 空基线：计数归零、分布为空，避免下游对 null 快照拆字段。 */
        val Empty: RhymeStats = RhymeStats(0, 0, 0, emptyMap())
    }
}

/**
 * 可变累加器：每篇归并回执就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么 noRhyme 按篇判而不是按韵脚计：统计口径里「无韵诗」是篇级概念，句级
 * noRhyme 数留在归并回执上；篇级计数与主韵分布并排，上层才能直接算无韵诗占比。
 */
class RhymeStatsRecorder {

    private var poemCount = 0L
    private var noRhymeCount = 0L
    private var mixedCount = 0L
    private val distribution = mutableMapOf<String, Long>()

    /** 上报一篇归并回执：篇数 +1；全诗无韵脚计入 noRhyme，混押计入 mixed，主韵入分布。 */
    fun recordPoem(report: RhymeGroupReport) {
        poemCount++
        if (report.rhymeFootCount == 0) {
            noRhymeCount++
            return
        }
        if (report.mixed) {
            mixedCount++
        }
        report.mainRhyme?.let { main ->
            distribution[main] = (distribution[main] ?: 0L) + 1L
        }
    }

    /** 取当前计数只读快照；分布冻结为普通 Map。 */
    fun snapshot(): RhymeStats = RhymeStats(
        poemCount = poemCount,
        noRhymeCount = noRhymeCount,
        mixedCount = mixedCount,
        distribution = distribution.toMap(),
    )
}

package io.legado.app.core.lexicon.rhyme2

/**
 * 查韵统计只读快照。
 *
 * @property lookups 累计查韵次数（命中 + miss + invalid 合计）
 * @property missCount 未收录韵目 / 字的次数
 * @property invalidCount 调类判不出的次数
 * @property byTone 各四声命中分布；未出现的声类取 0
 */
data class RhymeStats2(
    val lookups: Int,
    val missCount: Int,
    val invalidCount: Int,
    val byTone: Map<Tone2, Int>,
) {
    /** 取某声类命中数；未出现返 0，不抛。 */
    fun countFor(tone: Tone2): Int = byTone[tone] ?: 0

    companion object {
        /** 空基线：计数归零、分布为空，避免下游对 null 快照拆字段。 */
        val Empty: RhymeStats2 = RhymeStats2(0, 0, 0, emptyMap())
    }
}

/**
 * 可变累加器：每次查韵回执就地递增；[snapshot] 冻结一帧，后续改动不回写快照。
 *
 * 为什么统计独立成件：韵目表与声调判定门面不承担对账口径；上层概览 / 自检只读本快照。
 */
class RhymeStatsRecorder {

    private var lookups = 0
    private var miss = 0
    private var invalid = 0
    private val byTone = mutableMapOf<Tone2, Int>()

    /** 命中一次：查韵次数 +1，计入对应声类。 */
    fun recordHit(tone: Tone2) {
        lookups++
        byTone[tone] = (byTone[tone] ?: 0) + 1
    }

    /** 未收录一次：查韵次数 +1，计入 miss。 */
    fun recordMiss() {
        lookups++
        miss++
    }

    /** 调类判不出一次：查韵次数 +1，计入 invalid。 */
    fun recordInvalid() {
        lookups++
        invalid++
    }

    /** 取当前计数只读快照；分布冻结为普通 Map。 */
    fun snapshot(): RhymeStats2 = RhymeStats2(lookups, miss, invalid, byTone.toMap())
}

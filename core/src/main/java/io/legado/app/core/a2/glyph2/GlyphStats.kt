package io.legado.app.core.a2.glyph2

/**
 * 字形画像只读快照：缓存命中/未命中/淘汰、missing/invalid 计数、平均前进宽。
 *
 * 为什么用不可变快照：计数在缓存与度量链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param hits 缓存命中次数
 * @param misses 缓存未命中次数
 * @param evictions 容量淘汰次数
 * @param missing 缺字形（豆腐）次数
 * @param invalid 非法键/非法字号次数
 * @param measured 有效度量次数（含缺字形，不含 invalid）
 * @param averageAdvance 有效度量的平均前进宽；无度量为 0，不除零
 */
data class GlyphStats(
    val hits: Long,
    val misses: Long,
    val evictions: Long,
    val missing: Long,
    val invalid: Long,
    val measured: Long,
    val requests: Long,
    val averageAdvance: Double,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: GlyphStats = GlyphStats(0, 0, 0, 0, 0, 0, 0, 0.0)
    }

    /** 命中率：无请求时记 0，不除零。 */
    val hitRate: Double
        get() = if (requests == 0L) 0.0 else hits.toDouble() / requests
}

/**
 * 可变累加器：缓存事件与度量事件就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，LRU 淘汰归 [GlyphCache]、字形度量归 [GlyphMetrics]。
 */
class GlyphStatsRecorder {

    private var hits = 0L
    private var misses = 0L
    private var evictions = 0L
    private var missing = 0L
    private var invalid = 0L
    private var measured = 0L
    private var requests = 0L
    private var advanceSum = 0.0

    /** 上报一次缓存访问（读 / 写均计入请求分母）。 */
    fun recordRequest() { requests++ }

    /** 上报一次缓存命中。 */
    fun recordHit() { hits++ }

    /** 上报一次缓存未命中。 */
    fun recordMiss() { misses++ }

    /** 上报一次容量淘汰。 */
    fun recordEviction() { evictions++ }

    /** 上报一次缺字形（豆腐）。 */
    fun recordMissing() { missing++ }

    /** 上报一次非法键或非法字号；非法支路不进度量分母。 */
    fun recordInvalid() { invalid++ }

    /** 上报一次有效度量的前进宽；缺字形的豆腐宽同样计入平均。 */
    fun recordAdvance(advance: Double) {
        measured++
        advanceSum += advance
    }

    /** 取当前计数只读快照；平均前进宽按有效度量条数摊，无度量返 0 不除零。 */
    fun snapshot(): GlyphStats {
        val avg = if (measured == 0L) 0.0 else advanceSum / measured
        return GlyphStats(
            hits = hits,
            misses = misses,
            evictions = evictions,
            missing = missing,
            invalid = invalid,
            measured = measured,
            requests = requests,
            averageAdvance = avg,
        )
    }
}

/**
 * 码点合法闸：0..0x10FFFF 且不在 UTF-16 代理区。
 * 为什么缓存与度量共用这一处：键合法性与度量合法性必须同一口径，
 * 否则缓存放进来的码点度量层判非法，画像两边对不上。
 */
internal fun isValidCodePoint(codePoint: Int): Boolean =
    codePoint in 0..0x10FFFF && codePoint !in 0xD800..0xDFFF

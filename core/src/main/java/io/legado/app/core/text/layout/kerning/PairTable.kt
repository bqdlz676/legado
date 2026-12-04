package io.legado.app.core.text.layout.kerning

/**
 * 字对查表结果（不可变）。
 *
 * @param ratio 生效间距比（以一个字宽为 1）；越界被钳后写钳后值。
 * @param clamped 表项原始比越界 [MIN_RATIO]..[MAX_RATIO] 被钳制的留痕；未越界 false。
 * @param fallback 未登记任何字对、回落缺省 0 的留痕；登记过为 false。
 */
data class PairKern(
    val ratio: Double,
    val clamped: Boolean,
    val fallback: Boolean,
)

/**
 * 字对间距比表：前字类 × 后字类 → 基准间距比。
 *
 * 〔上下文无关〕查表只认两个类型，不认位置 / 前后文；同一对类在任何上下文必须查到
 * 同一个值，避免同一对字在不同位置宽度漂移导致分页不稳。
 *
 * 〔缺省口径〕未登记字对回落 0（不加缝）并标 [PairKern.fallback]；宁可不留缝也不猜。
 *
 * 〔钳制口径〕注入比越 [-0.5, 0.5] 钳到界内并标 [PairKern.clamped]；越界属表配错，
 * 不抛异常，坏配置留痕交上层排查。[put] 重复入同一对时整体覆盖旧值与旧标记。
 */
class PairTable {

    private data class Record(val ratio: Double, val clamped: Boolean)

    private val records = mutableMapOf<Pair<GlyphClass, GlyphClass>, Record>()

    /** 登记 / 覆盖一字对比；越界先钳再存，覆盖即清掉旧记录。 */
    fun put(left: GlyphClass, right: GlyphClass, ratio: Double) {
        val clamped = ratio < MIN_RATIO || ratio > MAX_RATIO
        records[left to right] = Record(ratio.coerceIn(MIN_RATIO, MAX_RATIO), clamped)
    }

    /** 查一字对；未登记返 0 标 fallback，登记项带回存时的 clamped 留痕。 */
    operator fun get(left: GlyphClass, right: GlyphClass): PairKern {
        val rec = records[left to right]
            ?: return PairKern(0.0, clamped = false, fallback = true)
        return PairKern(rec.ratio, clamped = rec.clamped, fallback = false)
    }

    /** 登记项快照：供整表缩放层逐对换算；未登记项不进快照，缺省 0 由 Apply 层标 fallback。 */
    internal fun snapshot(): List<Triple<GlyphClass, GlyphClass, PairKern>> =
        records.map { (pair, rec) ->
            Triple(pair.first, pair.second, PairKern(rec.ratio, rec.clamped, fallback = false))
        }

    companion object {

        /** 间距比下界：负缝最多收半格，再深交叠字钳制兜底。 */
        const val MIN_RATIO: Double = -0.5

        /** 间距比上界：正缝最多放半格，超出视为表配错。 */
        const val MAX_RATIO: Double = 0.5
    }
}

package io.legado.app.core.chapcache.keyidx

/**
 * 区间身份键的稳定编码与解析（纯函数，纯 JVM，零平台依赖）。
 *
 * 为什么单列键件：缓存表、命中判定与复盘留痕都需要一个不依赖对象身份（== / 哈希）的字符串键；
 * 同一段章号区间两次编码必须逐串一致，确定性来自区间端点的数值格式，不依赖哈希表迭代序。
 *
 * 〔编码口径〕
 * - 合法区间：`start-endInclusive`（如 `3-7`）。
 * - 非法区间：`invalid:start:endInclusive` 前缀，便于回源排查空区间；不与合法键混淆。
 * - 解析只认 `数字-数字` 形态；端点为负、空串、乱码一律返 `null`，不猜默认区间。
 */
object RangeKey {

    /** 编码为稳定键串；非法区间走 invalid 前缀，仍可回源看到原始端点。 */
    fun encode(range: ChapterRange): String =
        if (range.valid) {
            "${range.start}-${range.endInclusive}"
        } else {
            "invalid:${range.start}:${range.endInclusive}"
        }

    /**
     * 解析键串回区间；形态不符、端点为负或起点晚于终点时返 `null`。
     *
     * 解析口径与 [ChapterRange.valid] 对齐：解析成功即合法区间，调用方不必再判一次。
     */
    fun parse(text: String?): ChapterRange? {
        if (text.isNullOrBlank()) return null
        // 只按单个连字符切分；多连字符（如 "1-2-3"）形态不符，直接拒绝。
        val parts = text.split("-")
        if (parts.size != 2) return null
        val start = parts[0].toIntOrNull() ?: return null
        val end = parts[1].toIntOrNull() ?: return null
        val range = ChapterRange(start, end)
        return if (range.valid) range else null
    }

    /** 同位判定：两端编码串逐串相等；不依赖对象引用，缓存表去重可用。 */
    fun same(a: ChapterRange, b: ChapterRange): Boolean = encode(a) == encode(b)
}

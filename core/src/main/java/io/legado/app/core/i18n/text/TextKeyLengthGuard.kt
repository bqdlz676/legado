package io.legado.app.core.i18n.text

/**
 * 文案键长度上限守卫件：全长 / 单段长度双口径检查，超长时在段边界截断收口。
 *
 * 为什么独立成件：字符合法性与长度口径正交；本件只量长度、给截断，不改字符集。
 * 纯 JVM 纯函数，上限入参可调，缺省值集中在本件常量，别处不另造长度档。
 *
 * 边界：上限入参 ≤0 时钳回缺省档（避免零长键把一切判超长）；空串落 [Mark.INVALID]；
 * 超长优先在完整段边界截断，首段本身即超长时才硬截并标 CLAMPED，不留半段歧义。
 */
object TextKeyLengthGuard {

    /** 缺省全长上限：文案键常见档位，超此值视为键设计过长。 */
    const val DEFAULT_MAX_TOTAL: Int = 64

    /** 缺省单段上限：单段（点分之间）过长同样不利于层级可读性。 */
    const val DEFAULT_MAX_SEGMENT: Int = 24

    /** 长度标记：OK 合规；CLAMPED 超长已收口 / 检出超限；INVALID 空串。 */
    enum class Mark { OK, CLAMPED, INVALID }

    /** 检查回执：[totalLength] 键全长；[maxTotal]/[maxSegment] 实际生效上限；
     *  [longestSegment] 最长段长度；[mark] 三态；[reason] 超限留痕。 */
    data class LengthReport(
        val totalLength: Int,
        val maxTotal: Int,
        val maxSegment: Int,
        val longestSegment: Int,
        val mark: Mark,
        val reason: String,
    )

    /** 截断回执：[key] 收口后键名；[mark] 收口口径；[reason] 截断留痕。 */
    data class TrimResult(
        val key: String,
        val mark: Mark,
        val reason: String,
    )

    /** 上限钳制：非正上限钳回缺省档；调用方传 0 / 负值不应导致守卫失效。 */
    private fun clampLimit(value: Int, fallback: Int): Int = if (value > 0) value else fallback

    /** 长度检查：全长与最长段分别比对，任一超限即 CLAMPED，原因分开写便于回源。 */
    fun report(
        key: String,
        maxTotal: Int = DEFAULT_MAX_TOTAL,
        maxSegment: Int = DEFAULT_MAX_SEGMENT,
    ): LengthReport {
        val limitTotal = clampLimit(maxTotal, DEFAULT_MAX_TOTAL)
        val limitSegment = clampLimit(maxSegment, DEFAULT_MAX_SEGMENT)
        if (key.isEmpty()) {
            return LengthReport(0, limitTotal, limitSegment, 0, Mark.INVALID, "键为空串")
        }
        val segments = key.split('.')
        val longest = segments.maxOf { it.length }
        val overTotal = key.length > limitTotal
        val overSegment = longest > limitSegment
        val mark = if (overTotal || overSegment) Mark.CLAMPED else Mark.OK
        val reason = when {
            overTotal && overSegment ->
                "全长 ${key.length} 超上限 $limitTotal，且最长段 $longest 超上限 $limitSegment"
            overTotal -> "全长 ${key.length} 超上限 $limitTotal"
            overSegment -> "最长段 $longest 超上限 $limitSegment"
            else -> "长度合规"
        }
        return LengthReport(key.length, limitTotal, limitSegment, longest, mark, reason)
    }

    /**
     * 超长收口：全长未超直接原样返回 OK；超长时按段累加，保留最后一个装得下的完整段；
     * 首段即超上限时硬截到上限长度。截断后不补点、不造新词。
     */
    fun trimToLimit(key: String, maxTotal: Int = DEFAULT_MAX_TOTAL): TrimResult {
        val limit = clampLimit(maxTotal, DEFAULT_MAX_TOTAL)
        if (key.isEmpty()) return TrimResult("", Mark.INVALID, "键为空串")
        if (key.length <= limit) return TrimResult(key, Mark.OK, "长度合规")

        val segments = key.split('.')
        val kept = ArrayList<String>()
        var len = 0
        for (seg in segments) {
            val add = if (kept.isEmpty()) seg.length else seg.length + 1
            if (len + add > limit) break
            kept.add(seg)
            len += add
        }

        if (kept.isEmpty()) {
            return TrimResult(
                key = key.substring(0, limit),
                mark = Mark.CLAMPED,
                reason = "首段超上限，按全长硬截到 $limit",
            )
        }
        return TrimResult(
            key = kept.joinToString("."),
            mark = Mark.CLAMPED,
            reason = "超长，在段边界截断到 $limit",
        )
    }
}

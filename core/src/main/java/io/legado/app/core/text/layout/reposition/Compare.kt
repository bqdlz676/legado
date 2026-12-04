package io.legado.app.core.text.layout.reposition

import kotlin.math.abs

/**
 * 两锚比对结果态：
 * [DIFF_CHAPTER] 章不同；[SAME_SPOT] 同章且偏移差在容差内；[NEAR_SPOT] 同章偏移差过大（同段不同句）；
 * [MISSING] 任一锚为 null——缺失不当作相同。
 */
enum class CompareStatus { DIFF_CHAPTER, SAME_SPOT, NEAR_SPOT, MISSING }

/** 比对结果：状态 + 是否指同一处；[missing] 态恒为 false。 */
data class CompareResult(
    val status: CompareStatus,
    val sameSpot: Boolean,
)

/** 两锚是否指同一处；偏移容差可注入，默认 [DEFAULT_OFFSET_TOLERANCE]。 */
object Compare {
    /** 默认偏移容差：章内字符差 ≤2 视为同一句。 */
    const val DEFAULT_OFFSET_TOLERANCE: Int = 2

    /** 主入口；b（或 a）为 null 返 [CompareStatus.MISSING] 且 sameSpot=false。 */
    fun compare(a: Anchor?, b: Anchor?, offsetTolerance: Int = DEFAULT_OFFSET_TOLERANCE): CompareResult {
        if (a == null || b == null) {
            return CompareResult(CompareStatus.MISSING, sameSpot = false)
        }
        if (a.chapterIndex != b.chapterIndex) {
            return CompareResult(CompareStatus.DIFF_CHAPTER, sameSpot = false)
        }
        val offsetDiff = abs(a.charOffset - b.charOffset)
        return if (offsetDiff <= offsetTolerance) {
            CompareResult(CompareStatus.SAME_SPOT, sameSpot = true)
        } else {
            CompareResult(CompareStatus.NEAR_SPOT, sameSpot = false)
        }
    }
}

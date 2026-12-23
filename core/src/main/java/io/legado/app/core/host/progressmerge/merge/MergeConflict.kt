package io.legado.app.core.host.progressmerge.merge

import io.legado.app.core.host.progressmerge.record.ProgressRecord
import kotlin.math.abs

/**
 * 两条进度记录的冲突判定结果。
 *
 * 冲突口径（满足其一即冲突）：章序差 ≥1；或同章字符下标差 ≥ [offsetThreshold]。
 * 阈值由上层按书口径传入；本类只做差值与判定，不读表、不查网。
 *
 * @property a 候选之一。
 * @property b 候选之二。
 * @property offsetThreshold 下标差冲突阈值（含阈值本身：差 ≥ 阈值记冲突）。
 */
data class MergeConflict(
    val a: ProgressRecord,
    val b: ProgressRecord,
    val offsetThreshold: Int,
) {
    /** 章序绝对差。 */
    val chapterDiff: Int get() = abs(a.chapter - b.chapter)

    /** 字符下标绝对差。 */
    val offsetDiff: Int get() = abs(a.charOffset - b.charOffset)

    /** 是否构成冲突：跨章，或下标差达到 / 超过阈值。 */
    val isConflict: Boolean get() = chapterDiff >= 1 || offsetDiff >= offsetThreshold

    companion object {
        /** 工厂：对两条候选做冲突判定。 */
        fun between(a: ProgressRecord, b: ProgressRecord, offsetThreshold: Int): MergeConflict =
            MergeConflict(a, b, offsetThreshold)
    }
}

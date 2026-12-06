package io.legado.app.core.notes.ref

import io.legado.app.core.notes.model.NoteSpan

/** 自检违例类别：越界 / 乱序 / 重叠。 */
enum class ViolationKind {
    OUT_OF_RANGE,
    OUT_OF_ORDER,
    OVERLAP,
}

/** 一条违例记录：类别 + 定位 + 说明。 */
data class Violation(
    val kind: ViolationKind,
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val message: String,
)

/**
 * 自检报告：三不违例——不越界、不乱序、不重叠。
 */
data class CheckReport(
    val violations: List<Violation>,
) {

    val ok: Boolean get() = violations.isEmpty()

    /** 按类别统计违例条数，供上层分流修复。 */
    fun countOf(kind: ViolationKind): Int =
        violations.count { it.kind == kind }
}

/**
 * 引用自检：按章分组逐条校验。
 *
 * - 不越界：端点落在 `[0, 章长]`，章序存在。
 * - 不乱序：同章内按下标升序，后一件起点不得早于前一件起点。
 * - 不重叠：同章内半开区间相交即违例（贴边相接不算重叠）。
 */
object RefCheck {

    fun check(spans: List<NoteSpan>, chapterLengths: List<Int>): CheckReport {
        val violations = mutableListOf<Violation>()

        spans.forEach { span ->
            val length = chapterLengths.getOrNull(span.chapterIndex)
            when {
                length == null -> violations.add(
                    Violation(
                        ViolationKind.OUT_OF_RANGE,
                        span.chapterIndex,
                        span.charStart,
                        span.charEnd,
                        "章 ${span.chapterIndex} 不存在",
                    )
                )

                !span.within(length) -> violations.add(
                    Violation(
                        ViolationKind.OUT_OF_RANGE,
                        span.chapterIndex,
                        span.charStart,
                        span.charEnd,
                        "区间 [${span.charStart},${span.charEnd}) 越界（章长 $length）",
                    )
                )
            }
        }

        val byChapter = spans
            .filter { chapterLengths.getOrNull(it.chapterIndex) != null }
            .groupBy { it.chapterIndex }

        byChapter.values.forEach { list ->
            for (i in 1 until list.size) {
                if (list[i].charStart < list[i - 1].charStart) {
                    violations.add(
                        Violation(
                            ViolationKind.OUT_OF_ORDER,
                            list[i].chapterIndex,
                            list[i].charStart,
                            list[i].charEnd,
                            "同章内顺序回跳：第 ${i + 1} 件起点 ${list[i].charStart} " +
                                "早于前一件 ${list[i - 1].charStart}",
                        )
                    )
                }
            }
            val ordered = list.sortedBy { it.charStart }
            for (i in 1 until ordered.size) {
                val prev = ordered[i - 1]
                val cur = ordered[i]
                if (cur.charStart < prev.charEnd) {
                    violations.add(
                        Violation(
                            ViolationKind.OVERLAP,
                            cur.chapterIndex,
                            cur.charStart,
                            cur.charEnd,
                            "与前一段 [${prev.charStart},${prev.charEnd}) 重叠",
                        )
                    )
                }
            }
        }

        return CheckReport(violations.toList())
    }
}

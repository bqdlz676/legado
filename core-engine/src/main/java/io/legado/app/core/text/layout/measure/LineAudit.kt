package io.legado.app.core.text.layout.measure

/** 逐行裁决口径：落区间内 / 过短 / 过长 / 空行 / 孤字行。 */
enum class LineVerdict {
    IN_RANGE, TOO_SHORT, TOO_LONG, BLANK, LONELY,
}

/**
 * 单行裁决回执。
 *
 * 〔口径〕[deviation] 为偏离字数：短于下限记缺口、长于上限记超出；[LineVerdict.BLANK] 恒 0，
 * 不计入总偏离；[charCount] 为该行实测字数，原样带上供统计层复算。
 */
data class LineAudit(
    val index: Int,
    val charCount: Int,
    val verdict: LineVerdict,
    val deviation: Int,
)

/** 整批行裁决汇总：分类计数与偏离汇总，快照式只读。 */
data class AuditResult(
    val lines: List<LineAudit>,
    val blankCount: Int,
    val lonelyCount: Int,
    val shortCount: Int,
    val longCount: Int,
    val inRangeCount: Int,
    val totalDeviation: Int,
    val maxDeviation: Int,
)

/**
 * 逐行对照舒适区间裁决：落区 / 过短 / 过长，零字行标 blank 不计偏离，单字行标 lonely。
 *
 * 为什么 blank 不计偏离：空行是段落分隔与留白，不是排版缺陷，混进偏离会把空白段顶成优先改项；
 * lonely 是过短的特例（换行断裂残留单字），仍计缺口偏离，但单独计数便于上层识别断行问题。
 */
class LineAuditor {

    /**
     * @param lines 各行实测字数（非字符文本，字数由接线层先数好喂入）。
     * @param range 舒适区间；invalid 区间按其回落后的默认上下限裁决。
     */
    fun audit(lines: List<Int>, range: CharRangeBand): AuditResult {
        val audited = lines.mapIndexed { index, count -> judge(index, count, range) }

        var blank = 0
        var lonely = 0
        var short = 0
        var long = 0
        var inRange = 0
        var totalDeviation = 0
        var maxDeviation = 0
        for (line in audited) {
            when (line.verdict) {
                LineVerdict.BLANK -> blank += 1
                LineVerdict.LONELY -> {
                    lonely += 1
                    totalDeviation += line.deviation
                    maxDeviation = maxOf(maxDeviation, line.deviation)
                }
                LineVerdict.TOO_SHORT -> {
                    short += 1
                    totalDeviation += line.deviation
                    maxDeviation = maxOf(maxDeviation, line.deviation)
                }
                LineVerdict.TOO_LONG -> {
                    long += 1
                    totalDeviation += line.deviation
                    maxDeviation = maxOf(maxDeviation, line.deviation)
                }
                LineVerdict.IN_RANGE -> inRange += 1
            }
        }

        return AuditResult(
            lines = audited,
            blankCount = blank,
            lonelyCount = lonely,
            shortCount = short,
            longCount = long,
            inRangeCount = inRange,
            totalDeviation = totalDeviation,
            maxDeviation = maxDeviation,
        )
    }

    private fun judge(index: Int, count: Int, range: CharRangeBand): LineAudit {
        if (count <= 0) {
            return LineAudit(index, count, LineVerdict.BLANK, deviation = 0)
        }
        if (count == 1) {
            val deviation = maxOf(0, range.lower - count)
            return LineAudit(index, count, LineVerdict.LONELY, deviation)
        }
        if (count < range.lower) {
            return LineAudit(index, count, LineVerdict.TOO_SHORT, range.lower - count)
        }
        if (count > range.upper) {
            return LineAudit(index, count, LineVerdict.TOO_LONG, count - range.upper)
        }
        return LineAudit(index, count, LineVerdict.IN_RANGE, deviation = 0)
    }
}

package io.legado.app.core.text.layout.breath

import kotlin.math.abs

/**
 * 行距承接标记：回收 / 回松 / 持平。
 *
 * 〔档义〕TIGHTENED 回补后低于基准行高；LOOSENED 高于目标行高；STEADY 落在基准与目标之间。
 */
enum class LeadingMark {
    TIGHTENED,
    LOOSENED,
    STEADY,
}

/**
 * 行距承接结果（不可变）。
 *
 * @property linePx 生效行距 px。
 * @property mark 回补后落档标记。
 * @property compensationPx 本行承接的回补量绝对值 px（字距偏差的一半）。
 * @property invalid 行高区间非法（baseLine ≥ targetLine），已回落基准行高。
 */
data class LeadingResult(
    val linePx: Double,
    val mark: LeadingMark,
    val compensationPx: Double,
    val invalid: Boolean,
)

/**
 * 行距承接：上一字距被压 / 被放后，行距按「字距偏差的一半」回补，避免整块越走越歪。
 *
 * 〔回补口径〕偏差为上一行字距相对基准缝的差值：负为被压、正为被放。
 * 候选行距 = baseLinePx − 偏差 / 2：被压时行距上抬回松，被放时行距下压回收，只补一半，
 * 留一半给后续行逐步消化，不在单行内把偏差一次扳平。
 *
 * 〔落档口径〕候选 < baseLine 标 TIGHTENED；> targetLine 标 LOOSENED；区间内标 STEADY。
 * baseLine ≥ targetLine 判 invalid，回落 baseLine，不做回补。
 */
class Leading {

    /**
     * 出一行承接行距。
     *
     * @param prevTrackingPx 上一行字距偏差 px（负被压、正被放）。
     * @param baseLinePx 基准行高 px。
     * @param targetLinePx 目标行高 px；须大于 baseLine。
     */
    fun leading(
        prevTrackingPx: Double,
        baseLinePx: Double,
        targetLinePx: Double,
    ): LeadingResult {
        if (baseLinePx >= targetLinePx) {
            return LeadingResult(
                linePx = baseLinePx,
                mark = LeadingMark.STEADY,
                compensationPx = 0.0,
                invalid = true,
            )
        }
        val compensation = prevTrackingPx / 2.0
        val candidate = baseLinePx - compensation
        val mark = when {
            candidate < baseLinePx -> LeadingMark.TIGHTENED
            candidate > targetLinePx -> LeadingMark.LOOSENED
            else -> LeadingMark.STEADY
        }
        return LeadingResult(
            linePx = candidate,
            mark = mark,
            compensationPx = abs(compensation),
            invalid = false,
        )
    }
}

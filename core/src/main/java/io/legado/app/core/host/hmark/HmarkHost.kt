package io.legado.app.core.host.hmark

/**
 * 五种高亮参数宿主（纯 JVM 整数内核，可单测）。
 *
 * 为什么要有这一层：划线 / 波浪 / 底色 / 包围 / 点线的高亮几何参数此前在 core 侧
 * 没有可计算层；本类按类型回查高度、上下偏移与点距，壳层只读数落画笔。
 *
 * 判据口径：
 * - 类型闭区间 [0, 4]，越界直接落 Failed，不向区间内夹紧；
 * - 高度 / 偏移按字高千分比折算，点线类点距 = 笔画宽 × 2；
 * - 笔画宽超过字高一半年落 Degraded；字高或笔画宽为零落 Empty；负值落 Failed。
 */
class HmarkHost {

    /**
     * 高亮入口：先挡时刻非法与尺寸负值，再挡类型非法，随后挡缺参、过粗，最后出 Ready。
     * 校验按固定顺序逐级收口，非法输入在几何折算前被拦下，避免脏尺寸算出不可用的画笔参数。
     */
    fun evaluate(input: MarkInput): MarkResult {
        if (input.nowMs < 0L) {
            return MarkResult.Failed(CODE_NEGATIVE_MS, KEY_NEGATIVE_MS, input.nowMs)
        }
        if (input.glyphHeightPx < 0 || input.strokeWidthPx < 0) {
            return MarkResult.Failed(CODE_NEGATIVE, KEY_NEGATIVE, input.nowMs)
        }
        if (input.markType < 0 || input.markType >= MARK_COUNT) {
            return MarkResult.Failed(CODE_ILLEGAL_TYPE, KEY_TYPE_OUT_OF_RANGE, input.nowMs)
        }
        if (input.glyphHeightPx == 0 || input.strokeWidthPx == 0) {
            return MarkResult.Empty(KEY_GEOMETRY_MISSING, SUG_SET_GEOMETRY, input.nowMs)
        }

        val geom = compute(input.markType, input.glyphHeightPx, input.strokeWidthPx)
        val tooThick = input.strokeWidthPx > input.glyphHeightPx.toLong() * THICK_RATIO_PER_MILLE / 1000

        if (tooThick) {
            return MarkResult.Degraded(
                markType = input.markType,
                markHeightPx = geom.height,
                upperOffsetPx = geom.upper,
                lowerOffsetPx = geom.lower,
                dotGapPx = geom.gap,
                reasonKey = KEY_THICK,
                nowMs = input.nowMs,
            )
        }
        return MarkResult.Ready(
            markType = input.markType,
            markHeightPx = geom.height,
            upperOffsetPx = geom.upper,
            lowerOffsetPx = geom.lower,
            dotGapPx = geom.gap,
            nowMs = input.nowMs,
        )
    }

    /** 按类型回查几何参数；千分比常量 1000 不为零，字高已在入口判零。 */
    private fun compute(type: Int, glyph: Int, stroke: Int): MarkGeom = when (type) {
        TYPE_UNDERLINE -> MarkGeom(
            height = stroke,
            upper = (glyph.toLong() * 950 / 1000).toInt(),
            lower = (glyph.toLong() * 50 / 1000).toInt(),
            gap = 0,
        )
        TYPE_WAVE -> MarkGeom(
            height = (glyph.toLong() * 180 / 1000).toInt(),
            upper = (glyph.toLong() * 820 / 1000).toInt(),
            lower = (glyph.toLong() * 120 / 1000).toInt(),
            gap = 0,
        )
        TYPE_SHADE -> MarkGeom(
            height = (glyph.toLong() * 920 / 1000).toInt(),
            upper = (glyph.toLong() * 60 / 1000).toInt(),
            lower = (glyph.toLong() * 60 / 1000).toInt(),
            gap = 0,
        )
        TYPE_BOX -> MarkGeom(
            height = glyph,
            upper = (glyph.toLong() * 100 / 1000).toInt(),
            lower = (glyph.toLong() * 100 / 1000).toInt(),
            gap = 0,
        )
        else -> MarkGeom(
            height = stroke,
            upper = (glyph.toLong() * 950 / 1000).toInt(),
            lower = (glyph.toLong() * 50 / 1000).toInt(),
            gap = if (stroke > 0) (stroke.toLong() * 2).toInt() else (glyph.toLong() * 80 / 1000).toInt(),
        )
    }

    /** 结果对应原因键：Ready 回 ok 键，其余回各自原因键。 */
    fun reasonOf(result: MarkResult): String = when (result) {
        is MarkResult.Ready -> KEY_OK
        is MarkResult.Degraded -> result.reasonKey
        is MarkResult.Empty -> result.reasonKey
        is MarkResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：Ready 无建议，其余给可执行建议。 */
    fun suggestionOf(result: MarkResult): String = when (result) {
        is MarkResult.Ready -> SUG_NONE
        is MarkResult.Degraded -> SUG_THIN
        is MarkResult.Empty -> result.suggestionKey
        is MarkResult.Failed -> SUG_CHECK_INPUT
    }

    /** 结果错误码：仅 Failed 携带非零码，其余态为 0。 */
    fun codeOf(result: MarkResult): Int = when (result) {
        is MarkResult.Failed -> result.code
        else -> 0
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: MarkResult): Long = when (result) {
        is MarkResult.Ready -> result.nowMs
        is MarkResult.Degraded -> result.nowMs
        is MarkResult.Empty -> result.nowMs
        is MarkResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: MarkResult): Boolean = when (result) {
        is MarkResult.Ready -> false
        is MarkResult.Degraded -> true
        is MarkResult.Empty -> true
        is MarkResult.Failed -> true
    }

    /** 内部几何四元组：不出包，供 Host 折算后装入结果快照。 */
    private data class MarkGeom(val height: Int, val upper: Int, val lower: Int, val gap: Int)

    companion object {
        /** 高亮类型总数：合法闭区间 [0, 4]。 */
        const val MARK_COUNT: Int = 5

        /** 笔画过粗阈值千分比：笔画宽 > 字高的 500/1000 判过粗。 */
        const val THICK_RATIO_PER_MILLE: Int = 500

        const val TYPE_UNDERLINE: Int = 0
        const val TYPE_WAVE: Int = 1
        const val TYPE_SHADE: Int = 2
        const val TYPE_BOX: Int = 3
        const val TYPE_DOTTED: Int = 4

        const val CODE_NEGATIVE: Int = 1
        const val CODE_NEGATIVE_MS: Int = 2
        const val CODE_ILLEGAL_TYPE: Int = 3

        const val KEY_OK = "hmark.ok"
        const val KEY_GEOMETRY_MISSING = "hmark.geometry_missing"
        const val KEY_THICK = "hmark.thick"
        const val KEY_TYPE_OUT_OF_RANGE = "hmark.type_out_of_range"
        const val KEY_NEGATIVE = "hmark.negative"
        const val KEY_NEGATIVE_MS = "hmark.negative_ms"

        const val SUG_NONE = "hmark.sug_none"
        const val SUG_SET_GEOMETRY = "hmark.sug_set_geometry"
        const val SUG_THIN = "hmark.sug_thin_stroke"
        const val SUG_CHECK_INPUT = "hmark.sug_check_input"
    }
}

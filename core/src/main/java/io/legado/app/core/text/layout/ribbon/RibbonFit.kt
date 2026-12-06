package io.legado.app.core.text.layout.ribbon

import kotlin.math.floor

/**
 * 绶带文字落位结果：缩号 / 截断收口、最终字号与可容纳字数。
 *
 * @property charCount 保留字数（截断后留下的字）。
 * @property capacityChars 可用宽在下限字号下能容纳的字数；无样本为 0。
 * @property finalCharSizePx 最终字号（px）：起始、缩号或钳到下限后的所用药字号。
 * @property availableWidthPx 文字可用宽（px）：带长上限扣掉两端内缩。
 * @property shrunk 字宽总和超可用宽、按比例缩过字号时为 true。
 * @property truncated 缩到字号下限仍放不下、需截尾时为 true。
 */
data class RibbonFit(
    val charCount: Int,
    val capacityChars: Int,
    val finalCharSizePx: Float,
    val availableWidthPx: Float,
    val shrunk: Boolean,
    val truncated: Boolean,
)

/**
 * 绶带文字适配核算：先按比例缩号，触下限仍不够再截尾；只算字宽与字数，不测量真实笔迹。
 *
 * 〔字宽口径〕表内按等身全宽估算，单字宽 = 字号；西文 / 标点真实比例宽由上层测量器回灌，
 * 本层不混半宽。
 * 〔收口顺序〕字号非法钳默认 18；超可用宽按「可用宽 / 需求宽」比例缩号标 shrunk；
 * 缩到下限仍放不下，按下限字号算容量、截尾标 truncated，可容纳字数记 [RibbonFit.capacityChars]。
 */
object RibbonFitOps {

    /** 起始字号缺省档（px）：入参非法时回落到此档。 */
    const val DEFAULT_CHAR_SIZE_PX: Float = 18f

    /** 字号下限（px）：缩到此值仍放不下即截断，不再往下压；可由调用方注入覆盖。 */
    const val DEFAULT_MIN_SIZE_PX: Float = 10f

    /**
     * 绶带文字适配核算：先按比例缩号，触下限仍不够再截尾；只算字宽与字数，不测量真实笔迹。
     *
     * 〔字宽口径〕表内按等身全宽估算，单字宽 = 字号；西文 / 标点真实比例宽由上层测量器回灌，
     * 本层不混半宽。
     * 〔收口顺序〕字号非法钳默认 18；超可用宽按「可用宽 / 需求宽」比例缩号标 shrunk；
     * 缩到下限仍放不下，按下限字号算容量、截尾标 truncated，可容纳字数记 [RibbonFit.capacityChars]。
     */
    companion object {

        /** 起始字号缺省档（px）：入参非法时回落到此档。 */
        const val DEFAULT_CHAR_SIZE_PX: Float = 18f

        /** 字号下限（px）：缩到此值仍放不下即截断，不再往下压；可由调用方注入覆盖。 */
        const val DEFAULT_MIN_SIZE_PX: Float = 10f

        /**
         * 适配核算。
         *
         * @param text 标签文字；空串出零容量。
         * @param spec 已钳制规格。
         * @param charSizePx 起始字号（px）；≤0 或非有限钳默认。
         * @param minSizePx 字号下限（px），可注入；默认 [DEFAULT_MIN_SIZE_PX]。
         */
        fun fit(
            text: String,
            spec: RibbonSpec,
            charSizePx: Float = DEFAULT_CHAR_SIZE_PX,
            minSizePx: Float = DEFAULT_MIN_SIZE_PX,
        ): RibbonFit {
            val inset = maxOf(spec.cutPx, spec.tailPx)
            val availableW = (spec.maxWidthPx - 2f * inset).coerceAtLeast(0f)

            var size = if (charSizePx.isFinite() && charSizePx > 0f) charSizePx else DEFAULT_CHAR_SIZE_PX
            val minSize = if (minSizePx.isFinite() && minSizePx > 0f) minSizePx else DEFAULT_MIN_SIZE_PX

            val chars = text.toList()
            if (chars.isEmpty()) {
                return RibbonFit(
                    charCount = 0,
                    capacityChars = 0,
                    finalCharSizePx = size,
                    availableWidthPx = availableW,
                    shrunk = false,
                    truncated = false,
                )
            }

            var shrunk = false
            val neededW = chars.size * size
            if (availableW > 0f && neededW > availableW) {
                val ratio = availableW / neededW
                size = size * ratio
                shrunk = true
            }
            // 下限只管缩号路径：起始字号低于下限且放得下时原样保留，不反向抬高。
            if (shrunk && size < minSize) {
                size = minSize
            }

            val capacity = if (availableW > 0f) floor(availableW / size).toInt().coerceAtLeast(0) else 0
            val truncated = capacity < chars.size
            val kept = capacity.coerceAtMost(chars.size)

            return RibbonFit(
                charCount = kept,
                capacityChars = capacity,
                finalCharSizePx = size,
                availableWidthPx = availableW,
                shrunk = shrunk,
                truncated = truncated,
            )
        }
    }
}

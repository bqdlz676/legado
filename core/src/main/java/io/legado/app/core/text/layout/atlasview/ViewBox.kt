package io.legado.app.core.text.layout.atlasview

/**
 * 图版适配模式：按宽贴合 / 按高贴合 / 双向贴合 / 自由平移缩放。
 */
enum class FitMode {
    FIT_WIDTH,
    FIT_HEIGHT,
    FIT_BOTH,
    FREE,
}

/**
 * 图版视口（不可变纯数据）：平移量、缩放级别、适配模式。本件只收口数值合法性，
 * 不画线、不持有 Canvas，图版尺寸与视口尺寸归 [Bound] 折算。
 *
 * 〔非法收口口径〕scale ≤0 或非有限 → 回落 1.0 并标 [assumed]；fitMode 名称未命中枚举
 * → 归 FIT_BOTH 并标 [assumed]；panX/panY 非有限 → 归 0 并标 [clamped]。任一输入非法
 * 置 [invalid]，调用方只看修正后数值与标记，不在上层重复兜底。
 *
 * @property panX 水平平移（px，向左拖为负方向口径由接线层定，本件只存数值）。
 * @property panY 垂直平移（px）。
 * @property scale 缩放级别（收口后 >0 且有限）。
 * @property fitMode 适配模式（未知名称回落 FIT_BOTH）。
 * @property invalid 任一输入字段非法；合法视口为 false。
 * @property assumed 缩放或适配模式走了默认回落值。
 * @property clamped 平移量因非有限被收口到 0。
 */
data class ViewBox(
    val panX: Double,
    val panY: Double,
    val scale: Double,
    val fitMode: FitMode,
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
) {

    companion object {

        /** 由原始视口字段收口：非法值按口径回落，返回修正后的不可变视口。 */
        fun of(
            panX: Double,
            panY: Double,
            scale: Double,
            fitModeName: String?,
        ): ViewBox {
            val scaleBad = !scale.isFinite() || scale <= 0.0
            val safeScale = if (scaleBad) 1.0 else scale

            val modeKnown = fitModeName != null && FitMode.entries.any { it.name == fitModeName }
            val safeMode = if (modeKnown) FitMode.valueOf(fitModeName!!) else FitMode.FIT_BOTH

            val panXBad = !panX.isFinite()
            val panYBad = !panY.isFinite()
            val safePanX = if (panXBad) 0.0 else panX
            val safePanY = if (panYBad) 0.0 else panY

            return ViewBox(
                panX = safePanX,
                panY = safePanY,
                scale = safeScale,
                fitMode = safeMode,
                invalid = scaleBad || !modeKnown || panXBad || panYBad,
                assumed = scaleBad || !modeKnown,
                clamped = panXBad || panYBad,
            )
        }

        /** 默认视口：1:1、双向贴合、平移归零，无任何标记。 */
        fun default(): ViewBox =
            ViewBox(
                panX = 0.0,
                panY = 0.0,
                scale = 1.0,
                fitMode = FitMode.FIT_BOTH,
                invalid = false,
                assumed = false,
                clamped = false,
            )
    }
}

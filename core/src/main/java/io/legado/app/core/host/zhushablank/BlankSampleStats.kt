package io.legado.app.core.host.zhushablank

/**
 * 空样本兜底 · 只读快照。
 * 字段全为 val，构造后不可变；任何类别都产出字段齐全的快照，禁止 null 流出。
 */
data class BlankSampleStats(
    val kind: BlankKind,
    val valid: Boolean,
    val fallback: Boolean,
    val fallbackLevel: FallbackLevel,
    val radius: Double,
    val opacity: Double,
    val concentration: Double,
    val centerConcentration: Double,
    val edgeSharpness: Double,
    val haloRadius: Double,
    val validSampleCount: Int,
    val coverage: Double,
    val reasonCode: String,
    val message: String
) {

    companion object {

        /** 空态快照：未解析任何输入时的确定初始值。 */
        fun empty(): BlankSampleStats = BlankSampleStats(
            kind = BlankKind.EMPTY,
            valid = false,
            fallback = true,
            fallbackLevel = FallbackLevel.SAMPLE,
            radius = 0.0,
            opacity = 0.0,
            concentration = 0.0,
            centerConcentration = 0.0,
            edgeSharpness = 0.0,
            haloRadius = 0.0,
            validSampleCount = 0,
            coverage = 0.0,
            reasonCode = "EMPTY",
            message = "未解析"
        )
    }

    /** 是否病态兜底：fallback 为 true 即走过回退分支。 */
    fun needsFallback(): Boolean = fallback

    /** 是否可渲染：有效且有有效样本。 */
    fun renderable(): Boolean = valid && validSampleCount > 0

    /** 类别中文名：与 message 口径一致，供界面直接展示。 */
    fun kindLabel(): String = kind.label()

    /** 样本是否完整：覆盖率达 1.0 且无兜底。 */
    fun sampleComplete(): Boolean = !fallback && coverage >= 1.0
}

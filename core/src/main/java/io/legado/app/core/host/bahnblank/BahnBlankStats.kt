package io.legado.app.core.host.bahnblank

/**
 * 空态兜底结果。
 *
 * 所有几何量都已解析为确定数值：无 NaN、无 null、无负尺寸。
 * fallback 标记表示是否用过保底值，clamped 标记是否被上限钳制，
 * 前台据此决定要不要提示“尺寸已兜底”。
 */
data class BahnBlankStats(
    /** 变体名分回显，恒非空。 */
    val variant: String,
    /** 变体编号。 */
    val variantCode: Int,
    /** 解析后件数，非负。 */
    val resolvedCount: Int,
    /** 解析后跨度（尺），非 NaN 非负。 */
    val resolvedSpan: Double,
    /** 解析后宽（尺），非 NaN 非负。 */
    val resolvedWidth: Double,
    /** 解析后高（尺），非 NaN 非负。 */
    val resolvedHeight: Double,
    /** 是否启用过保底默认值。 */
    val fallback: Boolean,
    /** 是否被极繁上限钳制过。 */
    val clamped: Boolean,
    /** 错误码：0 正常兜底；1 变体未识别；2 尺寸全缺已兜底。 */
    val errorCode: Int,
    /** 状态说明文本，恒非空。 */
    val message: String
) {

    /** 结果是否干净：未用保底也未钳制。空态本身仍算有效对象；前台据此决定要不要提示兜底。 */
    val clean: Boolean
        get() = !fallback && !clamped

    /** 尺寸回显文本：宽、高、跨度一行陈列；解析值保证非 NaN，文本恒可拼接，展示层不必自己组串。 */
    fun dimensionsText(): String =
        "宽 ${resolvedWidth} · 高 ${resolvedHeight} · 跨 ${resolvedSpan}"

    companion object {
        const val ERR_OK = 0
        const val ERR_UNKNOWN = 1
        const val ERR_NAN_FALLBACK = 2

        /** 统一装配口：宿主只给解析量与标记，名分按变体查表，避免各分支自己拼名分造成口径漂移。 */
        fun of(
            variant: BahnVariant,
            count: Int,
            span: Double,
            width: Double,
            height: Double,
            fallback: Boolean,
            clamped: Boolean,
            errorCode: Int,
            message: String
        ): BahnBlankStats =
            BahnBlankStats(
                variant = variant.label,
                variantCode = variant.code,
                resolvedCount = count,
                resolvedSpan = span,
                resolvedWidth = width,
                resolvedHeight = height,
                fallback = fallback,
                clamped = clamped,
                errorCode = errorCode,
                message = message
            )

        /** 未识别变体的兜底对象：落 EMPTY 口径，字段齐全，不回 null；异常入口也能拿到可渲染对象。 */
        fun unknown(message: String): BahnBlankStats =
            of(
                variant = BahnVariant.EMPTY,
                count = 0,
                span = 0.0,
                width = 0.0,
                height = 0.0,
                fallback = true,
                clamped = false,
                errorCode = ERR_UNKNOWN,
                message = message
            )
    }
}

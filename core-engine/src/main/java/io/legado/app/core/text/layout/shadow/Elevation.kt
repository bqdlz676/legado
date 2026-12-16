package io.legado.app.core.text.layout.shadow

/**
 * 层级投影规格（不可变纯数据）：层级 0..5，附基础偏移、每层追加偏移、每层追加模糊。
 * 本件只算层级与钳制留痕，不画影；双影拼层归 [StackShadow]，单层参数归 [ShadowLayer]。
 *
 * 〔钳制口径〕level <0 钳 0、>5 钳 5，越界即置 [clamped]；level 0 为平面层，
 * 给零投影并置 [flat]，不参与偏移 / 模糊放大。偏移增量若算出负值兜 0，不探负半径。
 *
 * @property level 钳制后层级（0..5）。
 * @property baseOffsetPx 层级 1 的基础偏移（px）。
 * @property offsetPerLevel 每升一级追加的偏移（px）。
 * @property blurPerLevel 每升一级追加的模糊半径（px）。
 * @property clamped 输入 level 越界被钳过。
 * @property flat 钳后层级为 0，平面层零投影。
 */
data class Elevation(
    val level: Int,
    val baseOffsetPx: Int,
    val offsetPerLevel: Int,
    val blurPerLevel: Int,
    val clamped: Boolean,
    val flat: Boolean,
) {

    /** 本层偏移（px）；平面层记 0，负增量兜 0。 */
    val offsetPx: Int
        get() = if (flat) 0 else (baseOffsetPx + level * offsetPerLevel).coerceAtLeast(0)

    /** 本层模糊半径（px）；平面层记 0。 */
    val blurPx: Int
        get() = if (flat) 0 else (level * blurPerLevel).coerceAtLeast(0)

    companion object {

        /** 层级上界；0 为平面层。 */
        const val MAX_LEVEL: Int = 5

        /** 缺省基础偏移：一级浮层离开纸面的最小下沉量（px）。 */
        const val DEFAULT_BASE_OFFSET: Int = 2

        /** 缺省每级追加偏移：层级越高投影离层越远（px）。 */
        const val DEFAULT_OFFSET_PER_LEVEL: Int = 1

        /** 缺省每级追加模糊：层级越高影边越散（px）。 */
        const val DEFAULT_BLUR_PER_LEVEL: Int = 2

        /**
         * 由请求层级拼规格：越 [0,5] 钳端点并留痕；level 0 同时置 flat。
         * 三类增量不做越界钳制，负增量在派生偏移 / 半径处兜 0。
         */
        fun of(
            level: Int,
            baseOffsetPx: Int = DEFAULT_BASE_OFFSET,
            offsetPerLevel: Int = DEFAULT_OFFSET_PER_LEVEL,
            blurPerLevel: Int = DEFAULT_BLUR_PER_LEVEL,
        ): Elevation {
            val clamped = level < 0 || level > MAX_LEVEL
            val safeLevel = level.coerceIn(0, MAX_LEVEL)
            return Elevation(
                level = safeLevel,
                baseOffsetPx = baseOffsetPx,
                offsetPerLevel = offsetPerLevel,
                blurPerLevel = blurPerLevel,
                clamped = clamped,
                flat = safeLevel == 0,
            )
        }
    }
}

package io.legado.app.core.text.layout.grid

/**
 * 四边留白（天头 / 地脚 / 书口 / 切口），纯几何不可变值对象；单位与页面同系，
 * 本件不做 px / dp / sp 换算，也不读皮肤或平台状态。
 *
 * 〔东方书卷口径〕天头恒按倍率宽于地脚。传统雕版版式中，眉批、夹批与书眉记号要落
 * 正文上方，天头必须给这些批注留位；地脚只承正文尾行与页码，故上留白是下留白的
 * [TOP_OVER_BOTTOM_RATIO] 倍。倍率集中在本件推出，各页不得各写一套比例。
 *
 * 〔留白偏好口径〕[preference] 只给基准留白一个倍率系数：偏好疏朗则四边同乘偏大的系数，
 * 偏好紧凑则同乘偏小的系数；天头 / 地脚的上下倍率关系不随偏好改变。
 *
 * 〔钳制口径〕原始边为负一律夹到 0；单侧边超过页面半幅时夹到半幅——左右 / 上下各守
 * 半幅上限，避免对边相加把版心吞成负值。任一原始边被夹即置 [clamped]，上层统计留痕，
 * 本层不静默回写原值。
 */
data class PageInsets(
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
    val clamped: Boolean,
) {

    /** 四边留白合计（中性版面单位）。 */
    val total: Float get() = top + bottom + left + right

    companion object {

        /** 天头 : 地脚倍率（天头 = 地脚 × 倍率）；眉批 / 夹批要上方落位，故天头更宽。 */
        const val TOP_OVER_BOTTOM_RATIO: Float = 1.4f

        /** 左右书口相对地脚留白的倍率；竖排正文竖向贯通，左右留白略收。 */
        const val SIDE_OVER_BOTTOM_RATIO: Float = 1.0f

        /**
         * 按页面尺寸与留白偏好推四边。
         *
         * @param pageWidth 页面宽（非负；≤ 0 时左右边夹到 0）。
         * @param pageHeight 页面高（非负；≤ 0 时上下边夹到 0）。
         * @param baseMargin 地脚基准留白（中性版面单位；负值按 0 钳制）。
         * @param preference 留白偏好倍率，缺省 [MarginPreference.REGULAR]。
         * @param topRatio 天头对地脚倍率，缺省 [TOP_OVER_BOTTOM_RATIO]。
         * @param sideRatio 左右对地脚倍率，缺省 [SIDE_OVER_BOTTOM_RATIO]。
         */
        fun of(
            pageWidth: Float,
            pageHeight: Float,
            baseMargin: Float,
            preference: MarginPreference = MarginPreference.REGULAR,
            topRatio: Float = TOP_OVER_BOTTOM_RATIO,
            sideRatio: Float = SIDE_OVER_BOTTOM_RATIO,
        ): PageInsets {
            val scaled = baseMargin * preference.factor
            val rawTop = scaled * topRatio
            val rawBottom = scaled
            val rawLeft = scaled * sideRatio
            val rawRight = scaled * sideRatio

            val halfWidth = (pageWidth / 2f).coerceAtLeast(0f)
            val halfHeight = (pageHeight / 2f).coerceAtLeast(0f)

            val top = rawTop.coerceIn(0f, halfHeight)
            val bottom = rawBottom.coerceIn(0f, halfHeight)
            val left = rawLeft.coerceIn(0f, halfWidth)
            val right = rawRight.coerceIn(0f, halfWidth)

            val clamped = top != rawTop || bottom != rawBottom ||
                left != rawLeft || right != rawRight
            return PageInsets(top = top, bottom = bottom, left = left, right = right, clamped = clamped)
        }
    }
}

/**
 * 留白偏好：只调基准留白的倍率系数，不改天头地脚的相对关系。
 *
 * @property factor 基准留白倍率；系数集中此处，调用方不散落魔法数。
 */
enum class MarginPreference(val factor: Float) {

    /** 紧凑：基准留白收窄到四分之三，密排长章用。 */
    NARROW(0.75f),

    /** 适中：基准留白原样。 */
    REGULAR(1.0f),

    /** 疏朗：基准留白放到四分之五，批注与呼吸感优先。 */
    GENEROUS(1.25f),
}

package io.legado.app.core.text.layout.plate

/**
 * 版框（不可变纯数据）：书页四边外沿坐标与四向独立线宽，内空为文字 / 界行 / 鱼尾
 * 的排布区。本件只算矩形与内空，不画线、不持有 Canvas。
 *
 * 〔线宽口径〕任一边线宽 ≤0 钳到 1：零宽 / 负宽线在绘制侧会被吞掉，版框即刻漏边，
 * 故底线 1px；任一被钳即置 [clamped] 留痕，钳后值不回写用户偏好。
 *
 * 〔内空口径〕内空沿各边向内收进对应线宽：左 / 上收进左边 / 上边线宽，右 / 下收进
 * 右边 / 下边线宽。内空宽或高 ≤0 判 [collapsed]——框线已把内部吃光，文字无处落，
 * 对象仍保留数值供统计对账，不在本件里悄悄改坐标。
 *
 * @property leftX 左外沿 x。
 * @property topY 上外沿 y。
 * @property rightX 右外沿 x。
 * @property bottomY 下外沿 y。
 * @property leftW 左边线宽（钳后 ≥1，px）。
 * @property topW 上边线宽（钳后 ≥1，px）。
 * @property rightW 右边线宽（钳后 ≥1，px）。
 * @property bottomW 下边线宽（钳后 ≥1，px）。
 * @property clamped 任一边线宽 ≤0 被钳到 1。
 */
data class PlateFrame(
    val leftX: Double,
    val topY: Double,
    val rightX: Double,
    val bottomY: Double,
    val leftW: Int,
    val topW: Int,
    val rightW: Int,
    val bottomW: Int,
    val clamped: Boolean,
) {

    /** 内空左沿（含左边线宽）。 */
    val innerLeft: Double = leftX + leftW
    /** 内空上沿（含上边线宽）。 */
    val innerTop: Double = topY + topW
    /** 内空右沿（不含右边线宽，半开区间口径）。 */
    val innerRight: Double = rightX - rightW
    /** 内空下沿（不含下边线宽，半开区间口径）。 */
    val innerBottom: Double = bottomY - bottomW

    /** 内空宽（≥0 收口，负宽不落进下游除法）。 */
    val innerWidth: Double = (innerRight - innerLeft).coerceAtLeast(0.0)
    /** 内空高（≥0 收口）。 */
    val innerHeight: Double = (innerBottom - innerTop).coerceAtLeast(0.0)

    /** 内空塌陷：宽或高 ≤0，排布区已被框线 / 反向坐标吃光。 */
    val collapsed: Boolean = innerRight - innerLeft <= 0.0 || innerBottom - innerTop <= 0.0

    companion object {

        /**
         * 由外沿坐标与四向线宽拼版框：线宽 ≤0 一律钳到 1 并标 [clamped]。
         * 坐标方向颠倒（左 > 右 / 上 > 下）不在本件翻转，留给 [collapsed] 兜底。
         */
        fun of(
            leftX: Double,
            topY: Double,
            rightX: Double,
            bottomY: Double,
            leftW: Int,
            topW: Int,
            rightW: Int,
            bottomW: Int,
        ): PlateFrame {
            val safeLeft = leftW.coerceAtLeast(1)
            val safeTop = topW.coerceAtLeast(1)
            val safeRight = rightW.coerceAtLeast(1)
            val safeBottom = bottomW.coerceAtLeast(1)
            val clamped = leftW <= 0 || topW <= 0 || rightW <= 0 || bottomW <= 0
            return PlateFrame(
                leftX = leftX,
                topY = topY,
                rightX = rightX,
                bottomY = bottomY,
                leftW = safeLeft,
                topW = safeTop,
                rightW = safeRight,
                bottomW = safeBottom,
                clamped = clamped,
            )
        }
    }
}

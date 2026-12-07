package io.legado.app.core.host.warpblank

/**
 * 归一化结果：兜底后的确定数值、命中情形、钳制标记与逐字段兜底标记。
 *
 * 口径说明：
 * - [lengthMm] / [widthMm] / [angleDeg] 归一化后的最终值，绝不允许 NaN 或 null 流出。
 * - [status] 命中的兜底情形，供界面层标注“已兜底”。
 * - [wasClamped] 是否做过截断/抬升/钳零：巨值、微值、负尺寸为 true。
 * - [lengthFilled] / [widthFilled] / [angleFilled] 该字段是否由默认值或兜底填入。
 * - [note] 兜底说明文字，可直接展示。
 */
data class BlankStats(
    val lengthMm: Double,
    val widthMm: Double,
    val angleDeg: Double,
    val status: BlankModel.BlankStatus,
    val note: String,
    val wasClamped: Boolean,
    val lengthFilled: Boolean,
    val widthFilled: Boolean,
    val angleFilled: Boolean
) {

    companion object {
        /** 构造器：集中收口兜底结果，保证流出对象字段完整。 */
        fun build(
            lengthMm: Double,
            widthMm: Double,
            angleDeg: Double,
            status: BlankModel.BlankStatus,
            note: String,
            wasClamped: Boolean,
            lengthFilled: Boolean = false,
            widthFilled: Boolean = false,
            angleFilled: Boolean = false
        ): BlankStats = BlankStats(
            lengthMm = lengthMm,
            widthMm = widthMm,
            angleDeg = angleDeg,
            status = status,
            note = note,
            wasClamped = wasClamped,
            lengthFilled = lengthFilled,
            widthFilled = widthFilled,
            angleFilled = angleFilled
        )
    }

    /** 确定性自检：三个数值都必须是有限非 NaN 值。 */
    fun isDeterminate(): Boolean =
        !lengthMm.isNaN() && !widthMm.isNaN() && !angleDeg.isNaN() &&
            !lengthMm.isInfinite() && !widthMm.isInfinite() && !angleDeg.isInfinite()

    /** 尺寸自检：归一化后尺寸不得为负。 */
    fun dimensionsNonNegative(): Boolean = lengthMm >= 0.0 && widthMm >= 0.0

    /** 被兜底填入的字段个数：供清单统计缺数据比例。 */
    fun fallbackFieldCount(): Int =
        listOf(lengthFilled, widthFilled, angleFilled).count { it }

    /** 是否整行都由默认值补齐：三项全填视为缺行占位。 */
    fun isEntirelyFallback(): Boolean =
        lengthFilled && widthFilled && angleFilled

    /** 是否命中兜底：除正常态外都需要界面标注。 */
    fun needsFallback(): Boolean = status != BlankModel.BlankStatus.NORMAL

    /** 情形中文标签：与枚举 label 同源，供列表直接展示。 */
    fun statusLabel(): String = status.label

    /** 钳制状态文字：已钳制/未钳制，供清单标记。 */
    fun clampedLabel(): String = if (wasClamped) "已钳制" else "未钳制"

    /** 是否零角情形。 */
    fun isZeroAngle(): Boolean = status == BlankModel.BlankStatus.ZERO_ANGLE
}

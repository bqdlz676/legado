package io.legado.app.core.host.thumb.size

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * 非整倍缩放后的取整策略：比例乘出来是小数像素，必须定一种落整口径。
 * 为什么单列枚举：CONTAIN 偏好向下取整（不超出框），COVER 偏好向上取整（盖满），
 * 中间档就近；口径写死在计算层，渲染层不再各自解释小数。
 */
enum class ThumbRound {
    /** 向下取整：结果偏小，绝不超出目标框。 */
    FLOOR,

    /** 向上取整：结果偏大，保证盖满目标框。 */
    CEIL,

    /** 就近取整（0.5 进位）：日常列表图的默认口径。 */
    NEAREST;

    /** 把 [value] 按本策略落为整数；负值与 0 不由本件兜底，调用方保证入参非负。 */
    fun apply(value: Double): Int = when (this) {
        FLOOR -> floor(value).toInt()
        CEIL -> ceil(value).toInt()
        NEAREST -> value.roundToLong().toInt()
    }
}

/**
 * 九宫格对齐：非整倍缩放 / 盖满裁剪时，保留原图的哪一角（或哪一中轴）。
 *
 * 为什么九格全列：书封面多为竖图，裁横框时常见「保留顶部书名」与「居中人脸」两种诉求；
 * 固定枚举比自由传 float 偏移更可测、排序更确定。
 *
 * [offsetX] / [offsetY] 返回裁切块在原图上的起点偏移：原图小于目标块时偏移钳 0。
 */
enum class ThumbAlign(val h: H, val v: V) {
    TOP_LEFT(H.LEFT, V.TOP),
    TOP_CENTER(H.CENTER, V.TOP),
    TOP_RIGHT(H.RIGHT, V.TOP),
    MIDDLE_LEFT(H.LEFT, V.MIDDLE),
    MIDDLE_CENTER(H.CENTER, V.MIDDLE),
    MIDDLE_RIGHT(H.RIGHT, V.MIDDLE),
    BOTTOM_LEFT(H.LEFT, V.BOTTOM),
    BOTTOM_CENTER(H.CENTER, V.BOTTOM),
    BOTTOM_RIGHT(H.RIGHT, V.BOTTOM);

    /** 水平落位。 */
    enum class H { LEFT, CENTER, RIGHT }

    /** 垂直落位。 */
    enum class V { TOP, MIDDLE, BOTTOM }

    /** 水平裁剪起点：[src] 原图宽，[dst] 目标块宽；原图更宽时按落位给偏移。 */
    fun offsetX(src: Int, dst: Int): Int = axisOffset(h, src, dst)

    /** 垂直裁剪起点：[src] 原图高，[dst] 目标块高；原图更高时按落位给偏移。 */
    fun offsetY(src: Int, dst: Int): Int = axisOffset(v, src, dst)

    private fun axisOffset(axis: Any, src: Int, dst: Int): Int {
        require(src >= 0 && dst >= 0) { "offsets require non-negative sizes: ${src}x$dst" }
        val spare = src - dst
        if (spare <= 0) return 0
        val isStart = axis === H.LEFT || axis === V.TOP
        val isCenter = axis === H.CENTER || axis === V.MIDDLE
        return when {
            isStart -> 0
            isCenter -> floor(spare / 2.0).toInt()
            else -> spare
        }
    }

    companion object {
        /** 按名解析；非法名回落 [MIDDLE_CENTER]（居中是最稳的兜底）。 */
        fun fromName(name: String?): ThumbAlign =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MIDDLE_CENTER
    }
}

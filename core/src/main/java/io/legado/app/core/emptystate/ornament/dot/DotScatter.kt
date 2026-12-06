package io.legado.app.core.emptystate.ornament.dot

import kotlin.math.abs

/**
 * 墨点确定性散布：由序号经整数哈希生成偏移，不引随机源；越界坐标按镜面反射回画框内。
 *
 * 为什么不用 Random：同一份序号两次排出的点位必须完全一致，复绘 / 重排不漂移；
 * 反射替代直接裁切，点不会被压到边缘挤成一排。纯坐标计算，不碰时间 / IO / 平台。
 */
object DotScatter {

    /** 哈希混合常数（仅做位混淆，与随机源无关，结果可复现）。 */
    private const val MIX_1: Long = 0x45D9F3B1L
    private const val MIX_2: Long = 0x89E377B9L

    /**
     * 序号→确定性整数哈希；负数序号先取正再混，保证同序号同哈希。
     */
    fun hash(index: Int): Int {
        var x = abs(index).toLong() and 0xFFFFFFFFL
        x = x xor (x ushr 16)
        x = x * MIX_1
        x = x xor (x ushr 13)
        x = x * MIX_2
        x = x xor (x ushr 16)
        return x.toInt()
    }

    /**
     * 把原始坐标反射进 [0, span-1]：越界后以边界为镜面折回，负坐标先折正。
     * span ≤0 兜底为 1，不返负坐标。
     */
    fun reflect(raw: Int, span: Int): Int {
        val s = span.coerceAtLeast(1)
        var r = abs(raw)
        val period = 2 * s
        r %= period
        if (r >= s) r = period - r
        return r.coerceIn(0, s - 1)
    }

    /** 序号在某一方向上的确定性偏移，落在 [0, span-1]。 */
    fun offset(index: Int, span: Int): Int {
        val h = hash(index)
        return reflect(h, span)
    }

    /**
     * 把第 [index] 个点落进宽 [frameWidth]、高 [frameHeight] 的画框；
     * 宽高 ≤0 兜底为 1，点位恒在框内。半径取最小值，分档缩放见 [DotScale]。
     */
    fun place(index: Int, frameWidth: Int, frameHeight: Int): InkDot {
        val w = frameWidth.coerceAtLeast(1)
        val h = frameHeight.coerceAtLeast(1)
        return InkDot.create(
            cx = offset(index, w),
            cy = offset(index * 31 + 7, h),
            radius = InkDot.MIN_RADIUS,
        )
    }
}

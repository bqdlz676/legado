package io.legado.app.core.host.thumb.size

import kotlin.math.floor

/**
 * 缩略图边长二次压缩规则：适配缩放之后，若最长边仍越过硬上限，再等比压一轮。
 *
 * 为什么需要第二轮：原图尺寸未知，第一档 [ThumbFit] 只对目标框负责；
 * 详情页高清规格也不能无限放大 / 保留超大位图，必须有一条与目标框解耦的硬上限。
 * 适用条件：纯比例计算，不碰解码、不碰磁盘；压缩后最短边仍夹到 1，不出 0 边长。
 */
object ThumbLimit {

    /** 硬上限默认最长边（像素）；上层可按内存预算传更小的值。 */
    const val DEFAULT_MAX_EDGE: Int = 1024

    /** 判断 [srcW]×[srcH] 的最长边是否越过 [maxEdge]。 */
    fun isOverLimit(srcW: Int, srcH: Int, maxEdge: Int = DEFAULT_MAX_EDGE): Boolean {
        require(srcW > 0 && srcH > 0) { "source size must be positive: ${srcW}x${srcH}" }
        require(maxEdge > 0) { "maxEdge must be positive: $maxEdge" }
        return maxOf(srcW, srcH) > maxEdge
    }

    /**
     * 二次压缩：未超限原样返回；超限则按最长边等比缩到 [maxEdge] 以内，向下取整。
     *
     * @return 压缩后的整数宽高对；任一维最小为 1。
     */
    fun apply(srcW: Int, srcH: Int, maxEdge: Int = DEFAULT_MAX_EDGE): Pair<Int, Int> {
        if (!isOverLimit(srcW, srcH, maxEdge)) return srcW to srcH
        val scale = maxEdge.toDouble() / maxOf(srcW, srcH)
        val w = maxOf(1, floor(srcW * scale).toInt())
        val h = maxOf(1, floor(srcH * scale).toInt())
        return w to h
    }
}

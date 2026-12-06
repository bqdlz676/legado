package io.legado.app.core.host.thumb.size

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 缩略图适配方式：原图按目标框等比缩放时的三种落位。
 * 为什么只做纯计算：真实裁剪 / 拉伸在渲染层，本件只给出整数宽高，便于缓存键与预算估算。
 */
enum class ThumbFit {

    /** 等比缩放进框：整张原图可见，框内可能留白；结果宽高都不超过目标框。 */
    CONTAIN,

    /** 等比缩放盖满框：框内不挽留白，超出部分由对齐策略裁掉；结果宽高都不小于目标框。 */
    COVER,

    /** 非等比拉伸：直接铺满目标框，宽高与目标框一致，可能变形。 */
    FILL;

    /**
     * 按本适配方式把原图 [srcW]×[srcH] 落进目标框 [targetW]×[targetH]。
     *
     * @return 缩放后的整数宽高对；边长最小夹到 1，避免取整后出 0。
     * @throws IllegalArgumentException 原图或目标框任一维非正。
     */
    fun compute(srcW: Int, srcH: Int, targetW: Int, targetH: Int): Pair<Int, Int> {
        require(srcW > 0 && srcH > 0) { "source size must be positive: ${srcW}x${srcH}" }
        require(targetW > 0 && targetH > 0) { "target size must be positive: ${targetW}x${targetH}" }
        return when (this) {
            FILL -> targetW to targetH
            CONTAIN -> {
                val scale = minOf(targetW.toDouble() / srcW, targetH.toDouble() / srcH)
                val w = maxOf(1, floor(srcW * scale).toInt())
                val h = maxOf(1, floor(srcH * scale).toInt())
                w to h
            }
            COVER -> {
                val scale = maxOf(targetW.toDouble() / srcW, targetH.toDouble() / srcH)
                val w = maxOf(1, ceil(srcW * scale).toInt())
                val h = maxOf(1, ceil(srcH * scale).toInt())
                w to h
            }
        }
    }

    companion object {
        /** 解析档位名；非法名回落 [CONTAIN]，与既有 host 包「种类回落」口径一致。 */
        fun fromName(name: String?): ThumbFit =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: CONTAIN
    }
}

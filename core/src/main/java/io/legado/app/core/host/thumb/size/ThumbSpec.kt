package io.legado.app.core.host.thumb.size

/**
 * 缩略图质量档：决定编码压缩强度与缓存优先级，纯枚举不碰编码器。
 * 为什么分档：同一目标尺寸下，列表小图可用低质量，详情页大图必须高质量；
 * 适用条件：解码 / 编码在 android 层落地，本包只声明档位语义。
 */
enum class ThumbQuality {
    /** 详情页 / 点开查看：最高质量。 */
    HIGH,

    /** 书架常规格子：中等质量。 */
    MEDIUM,

    /** 信息流 / 密集列表：最低质量、体积最小。 */
    LOW,
}

/**
 * 缩略图目标规格（不可变）：目标宽高 + 质量档。
 *
 * 为什么宽高必须为正：0 或负尺寸会让缩放比例与缓存键失去意义，构造期直接拒收，
 * 而不是在渲染期爆出除零；适用条件：所有上层缩略图请求都先归一成本规格。
 *
 * @property width 目标宽度（像素），域 [1, 无穷)。
 * @property height 目标高度（像素），域 [1, 无穷)。
 * @property quality 质量档，见 [ThumbQuality]。
 */
data class ThumbSpec(
    val width: Int,
    val height: Int,
    val quality: ThumbQuality,
) {
    init {
        require(width > 0) { "thumb width must be positive, got $width" }
        require(height > 0) { "thumb height must be positive, got $height" }
    }

    /** 目标框最长边，供二次压缩与缓存预算取用。 */
    val maxEdge: Int get() = maxOf(width, height)

    /** 目标框最短边，供非正方形封面判断取用。 */
    val minEdge: Int get() = minOf(width, height)

    /** 目标框宽高比（宽 / 高），浮点只作比较用，不参与像素取整。 */
    val aspect: Double get() = width.toDouble() / height.toDouble()
}

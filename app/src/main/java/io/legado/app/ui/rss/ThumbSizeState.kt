package io.legado.app.ui.rss

/**
 * RSS 文章缩略图「尺寸档位 + 裁切比换算」的状态模型、sealed 状态、拒绝原因与集中阈值定义
 * （纯 Kotlin，纯整数 / 浮点算术，不碰平台与视图类型）。
 *
 * 为什么存在：RSS 列表 / 收藏 / 详情链加载缩略图时，需要先按档位（小 / 中 / 大）算出目标
 * 长边像素与源图裁切宽高比，再交给上层加载链裁图；若把档位边长、放大比、极端比例判断藏进
 * ViewModel 的可空字段，档位未知、源图尺寸非正、目标边长非法、源图过小时被静默上采样拉伸、
 * 超长条被当成普通图压格、源图低于最小档仍硬算，都会退化成默认图。本件把每个出口钉成 sealed
 * 分支，消费方按态穷尽；禁 `null` 兜底、禁默认值降级、禁静默夹取。
 *
 * 〔分工〕本件只定义模型、档位、状态、原因码与集中阈值；守卫顺序与换算规则见 [ThumbSizeResolver]。
 * 动画节奏归 [RssFoldTimingPlanner]，分组折叠记忆归 [RssGroupFoldState]，图片占位符与占位色板
 * 归图片占位域与 [ComponentPalette]（ui/components）；本件只算「边长与裁切比」，不管动画、
 * 不管可见性、不管占位绘制、不持有视图对象。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.rss` 非 import；同包类型可直接引用）。
 */

/**
 * 缩略图换算集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ThumbSizeLimits {

    /**
     * 小档长边像素（源图按此长边等比出缩略图）。
     *
     * 〔W21 兜底〕规格切片与设计规格均未给 RSS 缩略图档位边长；仓内 RSS 加载链
     * `app/src/main/java/io/legado/app/ui/rss/article/RssArticlesAdapter.kt:68`
     * 等件只走 Glide 加载与宽高比缓存，无档位数值可引。兜底取 120px：列表首屏小图位长边
     * 口径；规格补档位表后回源改一处。
     */
    const val TIER_EDGE_SMALL: Int = 120

    /**
     * 中档长边像素。
     *
     * 〔W21 兜底〕同 [TIER_EDGE_SMALL]，规格无条目；兜底取 240px：约为小档两倍，供双列
     * 卡片位使用。
     */
    const val TIER_EDGE_MEDIUM: Int = 240

    /**
     * 大档长边像素。
     *
     * 〔W21 兜底〕同 [TIER_EDGE_SMALL]，规格无条目；兜底取 480px：详情 / 预览大图位长边，
     * 不超过既有单边上限 [MAX_SIDE_PX]。
     */
    const val TIER_EDGE_LARGE: Int = 480

    /**
     * 源图长边下限：源图长边低于本值即判 [ThumbSizeRejectReason.SOURCE_BELOW_MIN_TIER]，
     * 不在内核把小图硬撑到档位。取值派生自最小档边长 [TIER_EDGE_SMALL]。
     */
    const val MIN_TIER_LONG_EDGE: Int = TIER_EDGE_SMALL

    /**
     * 允许的最大上采样比例：目标长边 / 源图长边 严格大于本值即判
     * [ThumbSizeRejectReason.UPSCALE_EXCEEDED]，拒绝拉伸；恰等于本值不算超限（临界不夹取）。
     *
     * 〔W21 兜底〕规格未给缩略放大口径；仓内无同类放大比常量可引。兜底取 1.5f：放大超过
     * 50% 人眼可见发虚，宁可交上层换源或落原图位，不在内核静默上采样。
     */
    const val MAX_UPSCALE_RATIO: Float = 1.5f

    /**
     * 极端宽高比阈值：长边 / 短边 严格大于本值记超长条；恰等于本值不算极端（临界不夹取）。
     *
     * 〔W21 锚点〕`core/src/main/java/io/legado/app/core/bubble/BubbleImageFitState.kt:33`
     * `EXTREME_RATIO: Float = 16.0f`（仓内既有 16:1 长条判定线；该处判气泡占位方向，本件
     * 借同一数值作缩略图超长条拒收线，数值回源既有常量口径）。
     */
    const val EXTREME_RATIO: Float = 16.0f

    /**
     * 单边像素硬上限：显式目标长边超过本值即判 [ThumbSizeRejectReason.TARGET_NON_POSITIVE]
     * 越界，不在内核放行超大目标。
     *
     * 〔W21 锚点〕`app/src/main/java/io/legado/app/ui/components/inkslate/contract/InkExportPayload.kt:29`
     * `MAX_SIDE: Int = 4096`（仓内既有大图单边上限；该处为导出位图降采样口径，本件借同一
     * 数值作目标边长天花板，数值回源既有常量口径）。
     */
    const val MAX_SIDE_PX: Int = 4096

    /** 浮点比较容差：浮点累计误差约 1e-6，留此容差避免「恰好压到边界线」被误判溢出。 */
    const val RATIO_EPSILON: Float = 1e-6f
}

/**
 * 缩略图尺寸封闭档位集合：小 / 中 / 大三档；档名自给命名，加载层按档名对账，不靠自由文案猜档。
 *
 * @property tierName 稳定档名（拒绝分支与单测按名对账，大小写不敏感、忽略首尾空白）
 * @property longEdgePx 该档默认目标长边像素；显式目标边长入参可覆盖，覆盖后仍受硬上限守卫
 */
enum class ThumbSizeTier(val tierName: String, val longEdgePx: Int) {

    /** 小档：列表首屏小图位，长边 [ThumbSizeLimits.TIER_EDGE_SMALL]。 */
    SMALL("small", ThumbSizeLimits.TIER_EDGE_SMALL),

    /** 中档：双列卡片位，长边 [ThumbSizeLimits.TIER_EDGE_MEDIUM]。 */
    MEDIUM("medium", ThumbSizeLimits.TIER_EDGE_MEDIUM),

    /** 大档：详情 / 预览大图位，长边 [ThumbSizeLimits.TIER_EDGE_LARGE]。 */
    LARGE("large", ThumbSizeLimits.TIER_EDGE_LARGE);

    companion object {

        /**
         * 按档名解析档位；空白串与不在枚举内的名字返回 `null`（由上层落 [ThumbSizeRejectReason.UNKNOWN_TIER]）。
         * 比对忽略首尾空白与大小写。
         */
        fun fromName(name: String?): ThumbSizeTier? =
            values().firstOrNull { it.tierName == name?.trim()?.lowercase() }
    }
}

/** 拒绝原因码：输入几何非法、档位未知或尺寸档不匹配，不补默认边长、不静默降级。 */
enum class ThumbSizeRejectReason {

    /** 档位未知：档名为空白或不在小 / 中 / 大枚举内，没有可换算的档位基准。 */
    UNKNOWN_TIER,

    /** 源图宽度非正（≤ 0）：没有可等比换算的宽度基准。 */
    SOURCE_NON_POSITIVE,

    /** 目标边长非法：显式边长 ≤ 0，或超过 [ThumbSizeLimits.MAX_SIDE_PX] 硬上限。 */
    TARGET_NON_POSITIVE,

    /** 极端比例：源图长边 / 短边 严格大于 [ThumbSizeLimits.EXTREME_RATIO]，超长条不进缩略格。 */
    EXTREME_RATIO,

    /** 源图小于最小档：源图长边低于 [ThumbSizeLimits.MIN_TIER_LONG_EDGE]，小图不硬撑档位。 */
    SOURCE_BELOW_MIN_TIER,

    /** 上采样比例超限：目标长边 / 源图长边 严格大于 [ThumbSizeLimits.MAX_UPSCALE_RATIO]，拒绝拉伸。 */
    UPSCALE_EXCEEDED,
}

/**
 * 一次缩略图换算的输入口径：档位、源图宽高（整数像素）、可选显式目标长边。
 *
 * @property tier 解析后的档位；未知档由入口拒绝，不进本数据类。
 * @property sourceWidth 源图宽度（像素）；必须 > 0，否则走拒绝分支。
 * @property sourceHeight 源图高度（像素）；必须 > 0，否则走拒绝分支。
 * @property targetEdgePx 显式目标长边（像素）；`null` 表示取档位默认长边，非空时必须落在
 *   (0, MAX_SIDE_PX] 闭区间内。
 */
data class ThumbSizeRequest(
    val tier: ThumbSizeTier,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetEdgePx: Int?,
)

/**
 * 缩略图换算封闭状态集：两态互斥，覆盖「已算出边长与裁切比 / 输入非法拒绝」全部出口。
 *
 * 上层 `when(state)` 须穷尽两分支；拒绝态携带原因码与实测取值，不允许读成默认空图位。
 */
sealed class ThumbSizeState {

    /**
     * 已换算：目标边长与裁切比落定，携带档位、源图尺寸与放大比；宽边为四舍五入到整数像素后的最终值。
     *
     * @property tier 落定档位（原样带回）。
     * @property sourceWidth 源图宽度（输入口径，原样带回）。
     * @property sourceHeight 源图高度（输入口径，原样带回）。
     * @property targetLongEdge 目标长边（整数像素，等比换算后的长向边长）。
     * @property targetShortEdge 目标短边（整数像素，四舍五入 half-up，最小为 1）。
     * @property aspectRatio 源图宽高比（宽 / 高，浮点）；竖图该值小于 1。
     * @property ratioWidth 裁切比约分后宽（与 [ratioHeight] 互质，恒 ≥ 1）。
     * @property ratioHeight 裁切比约分后高（与 [ratioWidth] 互质，恒 ≥ 1）。
     * @property upscaleRatio 实际放大比：目标长边 / 源图长边，落定时不超过
     *   [ThumbSizeLimits.MAX_UPSCALE_RATIO]。
     */
    data class Resolved(
        val tier: ThumbSizeTier,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val targetLongEdge: Int,
        val targetShortEdge: Int,
        val aspectRatio: Float,
        val ratioWidth: Int,
        val ratioHeight: Int,
        val upscaleRatio: Float,
    ) : ThumbSizeState()

    /**
     * 拒绝：档位未知或几何 / 尺寸档非法，携带原因码、细节与回源尺寸；不补默认边长、不补默认裁切比。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property detail 人读细节（带实测数值，供接线层追溯）。
     * @property sourceWidth 源图宽度（输入口径原样带回；入口即拒时可能为非法值）。
     * @property sourceHeight 源图高度（输入口径原样带回；入口即拒时可能为非法值）。
     */
    data class Rejected(
        val reason: ThumbSizeRejectReason,
        val detail: String,
        val sourceWidth: Int,
        val sourceHeight: Int,
    ) : ThumbSizeState()
}

/**
 * 换算留痕事件序列：按判定顺序记录观测与落定节点，供接线层追溯「为什么出这个态」；
 * 事件只留痕，不参与几何计算。
 */
sealed class ThumbSizeEvent {

    /** 收到一次缩略图换算请求。 */
    data class Requested(val request: ThumbSizeRequest) : ThumbSizeEvent()

    /** 守卫通过，已按档位 / 显式边长等比算出目标长边与短边。 */
    data class EdgesComputed(val longEdge: Int, val shortEdge: Int) : ThumbSizeEvent()

    /** 换算结论落定，携带最终状态。 */
    data class Recorded(val state: ThumbSizeState) : ThumbSizeEvent()
}

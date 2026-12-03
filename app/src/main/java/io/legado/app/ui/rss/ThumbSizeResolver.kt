package io.legado.app.ui.rss

import kotlin.math.abs
import kotlin.math.maxOf
import kotlin.math.minOf
import kotlin.math.roundToInt

/**
 * RSS 缩略图尺寸档位与裁切比纯函数换算器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 职责边界：本件只管「档位解析 → 六类守卫 → 等比边长换算 → 裁切比约分」；折叠 / 展开动画节奏归
 * [RssFoldTimingPlanner]，分组折叠记忆归 [RssGroupFoldState]，图片占位符与占位色板归图片占位域
 * 与 [ComponentPalette]（ui/components）。本件不翻转可见性、不绘占位、不读系统状态、不持有视图。
 *
 * 守卫顺序（任一闸不过即终结，不再进入换算分支；顺序固定，拒绝码与实测取值一并留痕）：
 * 1. 档位未知（[ThumbSizeRejectReason.UNKNOWN_TIER]）；
 * 2. 源图宽 / 高非正（[ThumbSizeRejectReason.SOURCE_NON_POSITIVE]）；
 * 3. 显式目标边长非正或超单边硬上限（[ThumbSizeRejectReason.TARGET_NON_POSITIVE]）；
 * 4. 极端比例超 16:1（[ThumbSizeRejectReason.EXTREME_RATIO]）；
 * 5. 源图小于最小档（[ThumbSizeRejectReason.SOURCE_BELOW_MIN_TIER]）；
 * 6. 上采样比例超限（[ThumbSizeRejectReason.UPSCALE_EXCEEDED]）。
 *
 * 纯度承诺：不读系统时钟、不抛运行时异常、不就地改动入参与集合；同一输入两次调用结论逐字段
 * 一致（幂等）。所有几何量全为入参，区间外落确定拒绝分支，不外推、不夹取默认值。
 */
object ThumbSizeResolver {

    /**
     * 按档名换算入口：档名解析失败落 [ThumbSizeState.Rejected]，其余转交参数形态入口。
     *
     * @param tierName 档位名（small / medium / large，忽略空白与大小写）
     * @param sourceWidth 源图宽度（像素，须 > 0）
     * @param sourceHeight 源图高度（像素，须 > 0）
     * @param targetEdgePx 显式目标长边（像素）；`null` 取档位默认长边
     */
    fun resolve(
        tierName: String?,
        sourceWidth: Int,
        sourceHeight: Int,
        targetEdgePx: Int? = null,
    ): ThumbSizeState {
        val tier = ThumbSizeTier.fromName(tierName) ?: return rejected(
            reason = ThumbSizeRejectReason.UNKNOWN_TIER,
            detail = "档位名「$tierName」不在 small / medium / large 枚举内，缩略图边长未换算；" +
                "档名须为非空归一标识",
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
        )
        return resolve(tier, sourceWidth, sourceHeight, targetEdgePx)
    }

    /**
     * 按档位枚举换算入口（参数形态）：守卫通过后等比算出目标长边 / 短边与约分裁切比。
     */
    fun resolve(
        tier: ThumbSizeTier,
        sourceWidth: Int,
        sourceHeight: Int,
        targetEdgePx: Int? = null,
    ): ThumbSizeState = resolve(
        ThumbSizeRequest(
            tier = tier,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetEdgePx = targetEdgePx,
        ),
    )

    /**
     * 按请求数据类换算入口：六类守卫逐条过闸，通过后落 [ThumbSizeState.Resolved]。
     */
    fun resolve(request: ThumbSizeRequest): ThumbSizeState {
        val (tier, srcW, srcH, targetEdgePx) = request

        if (srcW <= 0 || srcH <= 0) {
            return rejected(
                reason = ThumbSizeRejectReason.SOURCE_NON_POSITIVE,
                detail = "源图尺寸 ${srcW}×${srcH} 非正：宽与高都必须 > 0，缩略图边长未换算",
                sourceWidth = srcW,
                sourceHeight = srcH,
            )
        }

        if (targetEdgePx != null && (targetEdgePx <= 0 || targetEdgePx > ThumbSizeLimits.MAX_SIDE_PX)) {
            return rejected(
                reason = ThumbSizeRejectReason.TARGET_NON_POSITIVE,
                detail = "显式目标边长 $targetEdgePx 非法：须落在闭区间 (0, " +
                    "${ThumbSizeLimits.MAX_SIDE_PX}] 内，缩略图边长未换算",
                sourceWidth = srcW,
                sourceHeight = srcH,
            )
        }

        val longSide = maxOf(srcW, srcH)
        val shortSide = minOf(srcW, srcH)
        val extremeRatio = longSide.toFloat() / shortSide.toFloat()
        if (extremeRatio - ThumbSizeLimits.EXTREME_RATIO > ThumbSizeLimits.RATIO_EPSILON) {
            return rejected(
                reason = ThumbSizeRejectReason.EXTREME_RATIO,
                detail = "源图 ${srcW}×${srcH} 宽高比 ${"%.2f".format(extremeRatio)} 超 " +
                    "${ThumbSizeLimits.EXTREME_RATIO}:1 极端长条线，不进缩略格",
                sourceWidth = srcW,
                sourceHeight = srcH,
            )
        }

        if (longSide < ThumbSizeLimits.MIN_TIER_LONG_EDGE) {
            return rejected(
                reason = ThumbSizeRejectReason.SOURCE_BELOW_MIN_TIER,
                detail = "源图长边 $longSide 低于最小档边长 " +
                    "${ThumbSizeLimits.MIN_TIER_LONG_EDGE}px，小图不硬撑档位",
                sourceWidth = srcW,
                sourceHeight = srcH,
            )
        }

        val targetLong = targetEdgePx ?: tier.longEdgePx
        val upscaleRatio = targetLong.toFloat() / longSide.toFloat()
        if (upscaleRatio - ThumbSizeLimits.MAX_UPSCALE_RATIO > ThumbSizeLimits.RATIO_EPSILON) {
            return rejected(
                reason = ThumbSizeRejectReason.UPSCALE_EXCEEDED,
                detail = "目标长边 $targetLong 相对源图长边 $longSide 放大比 " +
                    "${"%.2f".format(upscaleRatio)} 超 " +
                    "${ThumbSizeLimits.MAX_UPSCALE_RATIO} 上限，拒绝上采样拉伸",
                sourceWidth = srcW,
                sourceHeight = srcH,
            )
        }

        val targetShort = (targetLong.toFloat() * shortSide / longSide).roundToInt()
            .coerceAtLeast(1)
        val gcd = gcd(abs(srcW), abs(srcH))
        val resolved = ThumbSizeState.Resolved(
            tier = tier,
            sourceWidth = srcW,
            sourceHeight = srcH,
            targetLongEdge = targetLong,
            targetShortEdge = targetShort,
            aspectRatio = srcW.toFloat() / srcH.toFloat(),
            ratioWidth = srcW / gcd,
            ratioHeight = srcH / gcd,
            upscaleRatio = upscaleRatio,
        )
        return resolved
    }

    /**
     * 换算入口（留痕形态）：返回最终状态与按序记录的事件序列；只取结论用 [resolve]，需追溯
     * 判定路径用本入口。同一输入两次调用，事件清单逐项相等。
     */
    fun resolveWithEvents(request: ThumbSizeRequest): Pair<ThumbSizeState, List<ThumbSizeEvent>> {
        val events = mutableListOf<ThumbSizeEvent>(ThumbSizeEvent.Requested(request))
        val state = resolve(request)
        when (state) {
            is ThumbSizeState.Resolved -> events.add(
                ThumbSizeEvent.EdgesComputed(state.targetLongEdge, state.targetShortEdge),
            )
            is ThumbSizeState.Rejected -> Unit
        }
        events.add(ThumbSizeEvent.Recorded(state))
        return state to events
    }

    /** 两数最大公约数（欧几里得）；入参取绝对值，约分结果恒为正整数对。 */
    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0) 1 else x
    }

    /** 统一装配拒绝态：原因码、细节与回源尺寸一次带齐。 */
    private fun rejected(
        reason: ThumbSizeRejectReason,
        detail: String,
        sourceWidth: Int,
        sourceHeight: Int,
    ): ThumbSizeState.Rejected = ThumbSizeState.Rejected(
        reason = reason,
        detail = detail,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
    )
}

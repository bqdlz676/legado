package io.legado.app.core.text.layout.thumb

/**
 * 缩略降级档位：短边越短，越只保结构、不保字形。
 *
 * 〔档位口径〕
 * - [STRIPE] 极简：只画横条带，看不出字与段；目录 / 书签列表的指甲盖缩略。
 * - [BLOCK] 色块：按段落归成大块色块，保留分段感。
 * - [DETAIL] 真缩略：短边够大，走整页缩小渲染。
 */
enum class ThumbTier { STRIPE, BLOCK, DETAIL }

/**
 * 档位阈值：短边 < [stripeBelow] 进 STRIPE；≥ [stripeBelow] 且 < [blockBelow] 进 BLOCK；
 * ≥ [blockBelow] 进 DETAIL。
 *
 * 〔非法口径〕两阈值必须非负且严格升序；逆序 / 相等 / 负值判 [invalid]，
 * 调用方回落默认 24 / 96，不用坏阈值再切档位。
 */
data class TierThresholds(
    val stripeBelow: Int,
    val blockBelow: Int,
) {

    /** 阈值逆序、相等或负值：非法，切档回落默认。 */
    val invalid: Boolean
        get() = stripeBelow < 0 || blockBelow < 0 || stripeBelow >= blockBelow

    companion object {

        /** 默认阈值：短边 <24 条带，<96 色块，≥96 真缩略。 */
        val DEFAULT: TierThresholds = TierThresholds(stripeBelow = 24, blockBelow = 96)
    }
}

/**
 * 档位回执：[tier] 为选定档；[invalid] 表示申请阈值逆序、已回落默认。
 */
data class ThumbTierResult(
    val tier: ThumbTier,
    val invalid: Boolean,
)

/** 切档器：按短边像素选档位，阈值可注入。 */
object ThumbTierPlanner {

    /**
     * 按短边像素切档；阈值非法时回落默认 24 / 96 并标 [ThumbTierResult.invalid]。
     *
     * @param targetShortSidePx 目标框短边（px）；≤0 按最小档 [ThumbTier.STRIPE] 处理。
     * @param thresholds 可注入阈值；不传走默认。
     */
    fun tierOf(
        targetShortSidePx: Int,
        thresholds: TierThresholds = TierThresholds.DEFAULT,
    ): ThumbTierResult {
        val bad = thresholds.invalid
        val use = if (bad) TierThresholds.DEFAULT else thresholds
        val px = targetShortSidePx.coerceAtLeast(0)
        val tier = when {
            px < use.stripeBelow -> ThumbTier.STRIPE
            px < use.blockBelow -> ThumbTier.BLOCK
            else -> ThumbTier.DETAIL
        }
        return ThumbTierResult(tier = tier, invalid = bad)
    }
}

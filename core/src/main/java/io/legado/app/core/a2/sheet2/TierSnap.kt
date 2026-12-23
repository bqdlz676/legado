package io.legado.app.core.a2.sheet2

import kotlin.math.abs

/**
 * 档位吸附门面：把松手时的当前高度解析到离散档位。
 *
 * 为什么独立成件：[PanelHeight] 回答「内容该多高」，本件回答「松手落哪一档」；
 * 前者是测量问题，后者是离散匹配问题，混在一起会让吸附口径随测量口径改动而漂移。
 * 本件不监听手势、不持有状态，档位表由调用方按屏幕尺寸注入。
 */
object TierSnap {

    /** 档位定义：标签与占屏比例，比例必须落在 (0,1] 才允许参与吸附。 */
    data class Tier(
        val label: String,
        val ratio: Double,
    )

    /** 吸附回执三态。 */
    sealed interface SnapOutcome {

        /** 就近命中某一档，高度按档位比例换算。 */
        data class Assumed(
            val tierLabel: String,
            val heightPx: Double,
        ) : SnapOutcome

        /** 命中档位后仍被最大高度夹取，落点不是档位原高。 */
        data class Clamped(
            val tierLabel: String,
            val heightPx: Double,
            val reason: String,
        ) : SnapOutcome

        /** 请求非法：屏高 / 档位表 / 当前高坏，兜底高度随回执返回。 */
        data class Invalid(
            val field: String,
            val rawValue: Double,
            val fallback: Double,
        ) : SnapOutcome
    }

    /**
     * 就近吸附：在档位表里找与当前高度差值最小的档。
     *
     * 纯函数：不依赖抛掷速度与全局状态，档位顺序不影响命中结论。
     * 档位表为空、屏高非正、当前高为负或非有限时返回 [SnapOutcome.Invalid]。
     */
    fun resolve(currentHeight: Double, screenHeight: Double, tiers: List<Tier>): SnapOutcome {
        if (!screenHeight.isFinite() || screenHeight <= 0.0) {
            return SnapOutcome.Invalid(
                field = "screenHeight",
                rawValue = screenHeight,
                fallback = 0.0,
            )
        }
        if (tiers.isEmpty()) {
            return SnapOutcome.Invalid(
                field = "tiers",
                rawValue = currentHeight,
                fallback = 0.0,
            )
        }
        if (!currentHeight.isFinite() || currentHeight < 0.0) {
            return SnapOutcome.Invalid(
                field = "currentHeight",
                rawValue = currentHeight,
                fallback = 0.0,
            )
        }
        var best = tiers.first()
        var bestGap = abs(currentHeight - screenHeight * best.ratio)
        for (tier in tiers.drop(1)) {
            val gap = abs(currentHeight - screenHeight * tier.ratio)
            if (gap < bestGap) {
                best = tier
                bestGap = gap
            }
        }
        val natural = screenHeight * best.ratio
        val maxHeight = screenHeight * MAX_RATIO_CEILING
        return if (natural > maxHeight) {
            SnapOutcome.Clamped(
                tierLabel = best.label,
                heightPx = maxHeight,
                reason = "tier-above-ceiling",
            )
        } else {
            SnapOutcome.Assumed(tierLabel = best.label, heightPx = natural)
        }
    }

    /**
     * 抛掷步进：按速度方向在档位序列上跳一档；越界回弹到端点档。
     *
     * 速度落在阈值内视为停留，不跳档；档位计数或当前索引非法返回 invalid 回执。
     */
    fun flingStep(velocityPxPerSec: Double, currentIndex: Int, tierCount: Int): SnapOutcome {
        if (tierCount <= 0) {
            return SnapOutcome.Invalid(
                field = "tierCount",
                rawValue = tierCount.toDouble(),
                fallback = 0.0,
            )
        }
        if (currentIndex < 0 || currentIndex >= tierCount) {
            return SnapOutcome.Invalid(
                field = "currentIndex",
                rawValue = currentIndex.toDouble(),
                fallback = 0.0,
            )
        }
        if (!velocityPxPerSec.isFinite()) {
            return SnapOutcome.Invalid(
                field = "velocity",
                rawValue = velocityPxPerSec,
                fallback = currentIndex.toDouble(),
            )
        }
        val direction = when {
            velocityPxPerSec > FLING_THRESHOLD -> 1
            velocityPxPerSec < -FLING_THRESHOLD -> -1
            else -> 0
        }
        val target = (currentIndex + direction).coerceIn(0, tierCount - 1)
        return if (target == currentIndex) {
            SnapOutcome.Assumed(tierLabel = "stay", heightPx = currentIndex.toDouble())
        } else {
            SnapOutcome.Assumed(tierLabel = "step", heightPx = target.toDouble())
        }
    }

    /**
     * 档位合法性自检：比例必须在 (0,1]，标签非空；非法档位定义不进吸附表。
     * 为什么需要：档位表由调用方拼装，脏档位直接参与就近匹配会污染落点。
     */
    fun isValidTier(tier: Tier): Boolean {
        if (tier.label.isBlank()) return false
        if (!tier.ratio.isFinite() || tier.ratio <= 0.0 || tier.ratio > 1.0) return false
        return true
    }

    /** 默认档位：低 / 中 / 高三档比例，按阅读器半屏卡片起手口径兜底。 */
    fun defaultTiers(): List<Tier> = listOf(
        Tier(label = "low", ratio = 0.35),
        Tier(label = "mid", ratio = 0.55),
        Tier(label = "high", ratio = 0.80),
    )

    /** 抛掷速度阈值（px/s）：超过才按方向跳档，否则就近吸附。规格未给，按手感起手兜底。 */
    const val FLING_THRESHOLD: Double = 420.0

    /** 档位允许的最高占屏比例：超过它的档位定义不参与吸附。 */
    const val MAX_RATIO_CEILING: Double = 1.0
}

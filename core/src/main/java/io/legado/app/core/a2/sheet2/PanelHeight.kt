package io.legado.app.core.a2.sheet2

import kotlin.math.max
import kotlin.math.min

/**
 * 半屏面板高度测量内核（纯 JVM，零平台依赖）。
 *
 * 为什么存在：内容多高、面板最多能抬到多高、还剩多少滚动余量都属于功能侧裁定，
 * 跟手势绑定的视图层不该各自算一套；本件只输出数值结论，不绘制、不持有视图引用、
 * 不读取时钟或随机源，同一输入两次调用结论逐字段一致。
 */
object PanelHeight {

    /** 比较容差（px）：差值小于该值视为等高，避免浮点抖动把临界帧误判成档位缺失。 */
    const val COMPARE_EPSILON: Double = 1e-6

    /**
     * 高度测量回执三态。
     */
    sealed interface HeightOutcome {

        /** 自然高度落在可接受区间，未做夹取。 */
        data class Assumed(
            val heightPx: Double,
            val slackPx: Double,
        ) : HeightOutcome

        /** 自然高度被顶到最大高度（或压到地板），落点是夹取后的值。 */
        data class Clamped(
            val heightPx: Double,
            val reason: String,
        ) : HeightOutcome

        /** 输入非法：没有可算的高度，兜底值随回执一并给出，不抛异常、不返 null。 */
        data class Invalid(
            val field: String,
            val rawValue: Double,
            val fallback: Double,
        ) : HeightOutcome
    }

    /**
     * 滚动余量回执三态。
     */
    sealed interface SlackOutcome {

        /** 合法余量：内容超出可视区的可滚动距离，不为负。 */
        data class Assumed(val slackPx: Double) : SlackOutcome

        /** 高度参数非法：余量无法计算，调用方按无余量兜底。 */
        data class Invalid(
            val field: String,
            val rawValue: Double,
        ) : SlackOutcome
    }

    /**
     * 测量一次面板应占的高度。
     *
     * 纯函数：不读全局状态、不调平台 API；屏高 / 内容高 / 上限比例任一非法即返回
     * [HeightOutcome.Invalid]，合法路径再按是否触顶拆成 Assumed 或 Clamped。
     *
     * @param contentHeight 内容自然高度（px）；≤0 判 invalid
     * @param screenHeight 屏幕高度（px）；≤0 或非有限值判 invalid
     * @param maxRatio 最大高度占屏比例；必须在 (0,1]，否则判 invalid
     */
    fun measure(
        contentHeight: Double,
        screenHeight: Double,
        maxRatio: Double,
    ): HeightOutcome {
        if (!screenHeight.isFinite() || screenHeight <= COMPARE_EPSILON) {
            return HeightOutcome.Invalid(
                field = "screenHeight",
                rawValue = screenHeight,
                fallback = 0.0,
            )
        }
        if (!contentHeight.isFinite() || contentHeight <= COMPARE_EPSILON) {
            return HeightOutcome.Invalid(
                field = "contentHeight",
                rawValue = contentHeight,
                fallback = 0.0,
            )
        }
        if (!maxRatio.isFinite() || maxRatio <= 0.0 || maxRatio > 1.0) {
            return HeightOutcome.Invalid(
                field = "maxRatio",
                rawValue = maxRatio,
                fallback = 0.0,
            )
        }
        val maxHeight = screenHeight * maxRatio
        val natural = contentHeight
        return when {
            natural > maxHeight -> HeightOutcome.Clamped(
                heightPx = maxHeight,
                reason = "content-above-max",
            )
            else -> {
                val slack = max(0.0, maxHeight - natural)
                HeightOutcome.Assumed(heightPx = natural, slackPx = slack)
            }
        }
    }

    /**
     * 计算内容相对可视区还剩多少可滚动余量。
     * 高度为负或非有限值时返回 invalid 回执，不抛异常、不静默给负数。
     */
    fun remainingSlack(contentHeight: Double, visibleHeight: Double): SlackOutcome {
        if (!contentHeight.isFinite() || contentHeight < 0.0) {
            return SlackOutcome.Invalid(field = "contentHeight", rawValue = contentHeight)
        }
        if (!visibleHeight.isFinite() || visibleHeight < 0.0) {
            return SlackOutcome.Invalid(field = "visibleHeight", rawValue = visibleHeight)
        }
        val rawSlack = contentHeight - visibleHeight
        return SlackOutcome.Assumed(slackPx = max(0.0, rawSlack))
    }

    /**
     * 把候选高度夹进 [floor, ceiling]；区间非法或候选非有限时回退 floor。
     * 为什么单独成函数：夹取口径在测量、吸附、复位三处复用，散落实现会出现夹边不一致。
     */
    fun clampHeight(candidate: Double, floor: Double, ceiling: Double): Double {
        if (!candidate.isFinite() || !floor.isFinite() || !ceiling.isFinite()) return floor
        if (floor > ceiling) return floor
        val lower = max(floor, candidate)
        return min(ceiling, lower)
    }

    /**
     * 面板是否还可上抬：当前高未达最大高，且内容确实比当前可视区高。
     * 高度参数非法时返回 false，不把坏输入当成可展开。
     */
    fun canExpand(currentHeight: Double, contentHeight: Double, maxHeight: Double): Boolean {
        if (maxHeight <= COMPARE_EPSILON || contentHeight <= COMPARE_EPSILON) return false
        if (currentHeight < 0.0) return false
        val notAtCeiling = currentHeight < maxHeight - COMPARE_EPSILON
        val hasMoreContent = contentHeight > currentHeight + COMPARE_EPSILON
        return notAtCeiling && hasMoreContent
    }

    /**
     * 内容占屏比例：内容高 / 屏高；屏高非法时返回 0，由上层按无效比例兜底。
     */
    fun contentRatio(contentHeight: Double, screenHeight: Double): Double {
        if (!screenHeight.isFinite() || screenHeight <= COMPARE_EPSILON) return 0.0
        if (!contentHeight.isFinite() || contentHeight < 0.0) return 0.0
        return min(1.0, contentHeight / screenHeight)
    }

    /**
     * 推荐初始高度：取内容高与最大高的较小值，并保底不为负。
     * 纯计算，不触碰视图；上层拿到推荐值后再决定动画起点。
     */
    fun recommendedHeight(contentHeight: Double, screenHeight: Double, maxRatio: Double): Double {
        val maxHeight = if (screenHeight > 0.0 && maxRatio > 0.0) screenHeight * maxRatio else 0.0
        val natural = if (contentHeight > 0.0) contentHeight else 0.0
        return min(maxHeight, max(0.0, natural))
    }
}

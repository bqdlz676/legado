package io.legado.app.core.text.layout.marginalia

/**
 * 用户手动边距覆写：四个方向各自可空。
 *
 * @property top 天头手动值；null 表示沿用默认比例。
 * @property bottom 地脚手动值；null 表示沿用默认比例。
 * @property outer 外侧手动值；null 表示沿用默认比例。
 * @property inner 内侧手动值；null 表示沿用默认比例。
 */
data class ManualMargin(
    val top: Float? = null,
    val bottom: Float? = null,
    val outer: Float? = null,
    val inner: Float? = null,
)

/**
 * 覆写回执：收口后的留白比 + 覆写留痕。
 *
 * @property ratio 覆写并按上限压缩后的比例。
 * @property ignored 存在被忽略的手动项（负值或非有限）。
 * @property noOverride 没有任何有效覆写项，沿用原比例。
 */
data class OverrideResult(
    val ratio: MarginRatio,
    val ignored: Boolean,
    val noOverride: Boolean,
)

/**
 * 手动边距覆写：有效手动值压过默认比例；无效项忽略；合并后仍走同一上限校验。
 */
object Override {
    /**
     * 以 manual 覆写 base。
     *
     * @param base 原留白比；manual 为 null 的方向沿用它。
     * @param manual 用户手动边距；负值 / 非有限判忽略并标 [OverrideResult.ignored]。
     * @param maxRatio 留白总额度上限，与 [MarginRatio.of] 同一口径。
     */
    fun override(
        base: MarginRatio,
        manual: ManualMargin,
        maxRatio: Float = MarginRatio.DEFAULT_MAX_RATIO,
    ): OverrideResult {
        var ignored = false
        var hasValid = false

        var top = base.top
        var bottom = base.bottom
        var outer = base.outer
        var inner = base.inner

        manual.top?.let { v ->
            if (!v.isFinite() || v < 0f) ignored = true else { top = v; hasValid = true }
        }
        manual.bottom?.let { v ->
            if (!v.isFinite() || v < 0f) ignored = true else { bottom = v; hasValid = true }
        }
        manual.outer?.let { v ->
            if (!v.isFinite() || v < 0f) ignored = true else { outer = v; hasValid = true }
        }
        manual.inner?.let { v ->
            if (!v.isFinite() || v < 0f) ignored = true else { inner = v; hasValid = true }
        }

        // 无任何有效覆写：原样沿用 base，不重复走压缩，避免把 base 既有留痕洗掉。
        if (!hasValid) {
            return OverrideResult(ratio = base, ignored = ignored, noOverride = true)
        }

        val merged = MarginRatio.of(top, bottom, outer, inner, maxRatio)
        return OverrideResult(ratio = merged, ignored = ignored, noOverride = false)
    }
}

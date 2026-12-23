package io.legado.app.core.emptystate.skeleton.reveal

/**
 * 骨架 → 真内容的交接计划：淡出时长、最短显示时长。
 *
 * 为什么要最短显示时长：内容回灌极快时骨架一闪而过，页面闪一下反而更晃；骨架至少挂够
 * [minDisplayMs] 再淡出。内容一旦就绪且挂够时长即开始交接，不必等满周期。本类不碰系统钟，
 * 已展示时长由上层以 `shownMs: Long` 注入。
 *
 * @param fadeOutMs 骨架淡出时长（毫秒），交接动画取用；≥0。
 * @param minDisplayMs 骨架最短展示时长（毫秒）；未挂够不交接。
 */
data class RevealPlan(
    val fadeOutMs: Int,
    val minDisplayMs: Int,
) {

    /** 非法值归一：时长不为负；返回修正副本。 */
    fun normalized(): RevealPlan = copy(
        fadeOutMs = fadeOutMs.coerceAtLeast(0),
        minDisplayMs = minDisplayMs.coerceAtLeast(0),
    )

    /**
     * 是否可以开始交接：内容已就绪，且骨架已挂够最短显示时长，两条同时成立。
     * 未就绪或时长不足都不交，避免骨架被半成品内容顶掉。
     */
    fun canHandOff(contentReady: Boolean, shownMs: Long): Boolean {
        val s = normalized()
        return contentReady && shownMs.coerceAtLeast(0L) >= s.minDisplayMs
    }

    companion object {
        /** 默认淡出 220ms，贴合 spring 收势节奏。 */
        const val DEFAULT_FADE_OUT_MS: Int = 220

        /** 默认最短展示 300ms，快回灌时也不至于一闪而过。 */
        const val DEFAULT_MIN_DISPLAY_MS: Int = 300

        /** 出厂默认计划。 */
        val DEFAULT: RevealPlan = RevealPlan(
            fadeOutMs = DEFAULT_FADE_OUT_MS,
            minDisplayMs = DEFAULT_MIN_DISPLAY_MS,
        )
    }
}

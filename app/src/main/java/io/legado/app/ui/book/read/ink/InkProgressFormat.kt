package io.legado.app.ui.book.read.ink

import kotlin.math.roundToInt

/**
 * 章内阅读进度百分比的**唯一格式化来源**（收口第二套进度文案，N-044 续波）。
 *
 * 背景：收口前头尾提示条可见文本在 [InkTipBar] 内联 `(progress * 100).roundToInt()%`，
 * 底栏读屏描述在 [InkA11y.progressDescription] 内联 `(safe * 100).toInt()%`——
 * 夹取 / NaN 兜底 / 取整规则各写一份，同一进度下两处数值可能打架（截断 vs 四舍五入）。
 *
 * 口径分工：数值口径只有一条（本件 [percentOf]）；可见模板 `nn%` 与读屏模板 `已读 nn%`
 * 是两套措辞，都从同一个整数百分比出，允许前缀 / 单位不同，数值不许分叉。
 *
 * 本件不持有 View / Context / Compose 状态，普通 JVM 单测可构造。
 */
object InkProgressFormat {

    /**
     * 进度小数（约定 0f..1f）→ 0..100 整数百分比。
     *
     * 规则：NaN 不是合法进度，归 0；越界夹回 0f..1f；×100 后四舍五入，再夹回 0..100。
     * 取整沿用既有可见提示条的 `roundToInt`（四舍五入）口径，不改可见观感。
     */
    fun percentOf(progress: Float): Int {
        val safe = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
        return (safe * 100f).roundToInt().coerceIn(0, 100)
    }

    /** 可见文本模板：`nn%`（头尾提示条 / 页眉页脚进度段共用）。 */
    fun visibleLabel(progress: Float): String = "${percentOf(progress)}%"

    /** 读屏文本模板：`已读 nn%`（底栏进度条语义描述）。 */
    fun a11yDescription(progress: Float): String = "已读 ${percentOf(progress)}%"
}

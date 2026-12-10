package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.HighlightHost2State
import io.legado.app.ui.book.read.host.HighlightStyle2
import kotlin.ranges.LongRange

/**
 * FU-260 五种高亮样式面板视觉排布纯函数（乙-1 阅读页视觉层）。
 *
 * 本件不持 Compose 注解、不触 View；透明度 / 圆角 / 笔触宽一律从宿主快照
 * [HighlightHost2State.paint] 透传，排布层不写死任何绘制参数。
 *
 * 三态落点：
 *  - 无数据：[HighlightRender.EMPTY] —— 尚无高亮区间，不画高亮骨架；
 *  - 加载：[HighlightRender.SKELETON] —— 样式应用中；
 *  - 失败：[HighlightRender.FAILURE] —— 非法区间拒收，已有高亮保留并登记原因。
 */

/** 高亮面板渲染落点枚举。 */
enum class HighlightRender {
    /** 无高亮区间：空态。 */
    EMPTY,

    /** 样式应用中：骨架占位。 */
    SKELETON,

    /** 失败：原因提示，已有高亮保留。 */
    FAILURE,

    /** 已载态：区间与样式可交互。 */
    READY
}

/** 单个高亮样式 chip 排布决策。 */
data class HighlightStyleChipPlan(
    val style: HighlightStyle2,
    val label: String,
    val active: Boolean
)

/**
 * 高亮面板排布决策（不可变）。
 *
 * @param render 渲染落点
 * @param enabled 面板是否可交互
 * @param ranges 当前高亮字符区间（原样透传，不重排）
 * @param rangeCount 区间数量
 * @param style 当前高亮样式
 * @param alpha 填充透明度 0f..1f（主题侧取值，透传不改）
 * @param cornerRadiusDp 圆角 dp（主题侧取值，透传不改）
 * @param strokeWidthDp 笔触宽 dp（主题侧取值，透传不改）
 * @param chips 五种样式 chip，顺序固定
 * @param errorText 失败原因；非失败态为 null
 */
data class HighlightPanelPlan(
    val render: HighlightRender,
    val enabled: Boolean,
    val ranges: List<LongRange>,
    val rangeCount: Int,
    val style: HighlightStyle2,
    val alpha: Float,
    val cornerRadiusDp: Float,
    val strokeWidthDp: Float,
    val chips: List<HighlightStyleChipPlan>,
    val errorText: String?
)

/** 高亮视觉排布计算入口。 */
object HighlightVisualPlan {

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR = "高亮应用失败"

    /** 五种样式固定顺序。 */
    val STYLES: List<HighlightStyle2> = HighlightStyle2.entries

    /**
     * 样式展示名映射：簪毫 / 朱砂 / 泥金 / 水墨 / 下划线。
     */
    fun label(style: HighlightStyle2): String = when (style) {
        HighlightStyle2.QUILL -> "簪毫"
        HighlightStyle2.CINNABAR -> "朱砂"
        HighlightStyle2.GOLD -> "泥金"
        HighlightStyle2.INK_WASH -> "水墨"
        HighlightStyle2.UNDERLINE -> "下划线"
    }

    /**
     * 由宿主状态推导面板排布决策。
     *
     * 优先级：失败 > 无数据 > 应用中 > 已载态。绘制参数从宿主 paint 快照原样透传；
     * 区间列表保持宿主排序，排布层不做合并或截断。
     */
    fun plan(state: HighlightHost2State, applying: Boolean): HighlightPanelPlan {
        val reason = state.error?.ifBlank { FALLBACK_ERROR }
        return when {
            state.isFailure -> failure(state, reason ?: FALLBACK_ERROR)
            state.isNoData -> empty(state)
            applying -> skeleton(state)
            else -> ready(state)
        }
    }

    private fun empty(state: HighlightHost2State): HighlightPanelPlan = HighlightPanelPlan(
        render = HighlightRender.EMPTY,
        enabled = false,
        ranges = state.ranges,
        rangeCount = state.ranges.size,
        style = state.style,
        alpha = state.paint.alpha,
        cornerRadiusDp = state.paint.cornerRadiusDp,
        strokeWidthDp = state.paint.strokeWidthDp,
        chips = chipsOf(state.style),
        errorText = null
    )

    private fun skeleton(state: HighlightHost2State): HighlightPanelPlan = HighlightPanelPlan(
        render = HighlightRender.SKELETON,
        enabled = false,
        ranges = state.ranges,
        rangeCount = state.ranges.size,
        style = state.style,
        alpha = state.paint.alpha,
        cornerRadiusDp = state.paint.cornerRadiusDp,
        strokeWidthDp = state.paint.strokeWidthDp,
        chips = chipsOf(state.style),
        errorText = null
    )

    private fun failure(state: HighlightHost2State, reason: String): HighlightPanelPlan =
        HighlightPanelPlan(
            render = HighlightRender.FAILURE,
            enabled = true,
            ranges = state.ranges,
            rangeCount = state.ranges.size,
            style = state.style,
            alpha = state.paint.alpha,
            cornerRadiusDp = state.paint.cornerRadiusDp,
            strokeWidthDp = state.paint.strokeWidthDp,
            chips = chipsOf(state.style),
            errorText = reason
        )

    private fun ready(state: HighlightHost2State): HighlightPanelPlan = HighlightPanelPlan(
        render = HighlightRender.READY,
        enabled = true,
        ranges = state.ranges,
        rangeCount = state.ranges.size,
        style = state.style,
        alpha = state.paint.alpha,
        cornerRadiusDp = state.paint.cornerRadiusDp,
        strokeWidthDp = state.paint.strokeWidthDp,
        chips = chipsOf(state.style),
        errorText = null
    )

    private fun chipsOf(active: HighlightStyle2): List<HighlightStyleChipPlan> = STYLES.map { style ->
        HighlightStyleChipPlan(
            style = style,
            label = label(style),
            active = style == active
        )
    }
}

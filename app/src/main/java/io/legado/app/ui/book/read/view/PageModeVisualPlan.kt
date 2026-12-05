package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.Mode
import io.legado.app.ui.book.read.host.PageModeState

/**
 * FU-110 分页模式控件视觉排布纯函数（乙-1 阅读页视觉层）。
 *
 * 本件不持 Compose 注解、不触 View、不读 Android 资源；只把不可变 [PageModeState]
 * 换算成可渲染的排布决策 [PageModePlan]，供 [PageModeView] 消费。
 *
 * 三态落点（与宿主 [io.legado.app.ui.book.read.host.PageModeStore] 对齐）：
 *  - 无数据：[PageModeRender.DISABLED] —— 书未打开，控件禁用灰态；
 *  - 加载：[PageModeRender.SKELETON] —— 位置换算中，保留上一帧骨架；
 *  - 失败：[PageModeRender.FAILURE] —— 回退章节开头，给出提示与 toast 文案。
 */

/** 控件渲染落点枚举。 */
enum class PageModeRender {
    /** 书未打开：双侧页数为 0，控件禁用。 */
    DISABLED,

    /** 换算中：展示上一帧骨架占位。 */
    SKELETON,

    /** 换算失败：章节开头提示 + 失败原因 toast 文案。 */
    FAILURE,

    /** 已载态：两种模式按钮可点选切换。 */
    READY
}

/**
 * 分页模式控件排布决策（不可变）。
 *
 * @param render 渲染落点
 * @param enabled 控件是否可点选
 * @param activeMode 当前生效的分页模式
 * @param verticalPages 纵向模式当前章节页数
 * @param horizontalPages 横向模式当前章节页数
 * @param verticalLabel 纵向按钮文案
 * @param horizontalLabel 横向按钮文案
 * @param bannerText 失败态章节开头提示文案；非失败态为空串
 * @param toastText 失败态 toast 文案；非失败态为 null
 * @param skeletonSlots 骨架占位槽位数
 */
data class PageModePlan(
    val render: PageModeRender,
    val enabled: Boolean,
    val activeMode: Mode,
    val verticalPages: Int,
    val horizontalPages: Int,
    val verticalLabel: String,
    val horizontalLabel: String,
    val bannerText: String,
    val toastText: String?,
    val skeletonSlots: Int
)

/** 分页模式视觉排布计算入口。 */
object PageModeVisualPlan {

    /** 骨架固定槽位：竖 / 横两个模式按钮各一槽。 */
    const val SKELETON_SLOTS = 2

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR = "位置换算失败"

    /** 失败态章节开头提示文案。 */
    const val FAILURE_BANNER = "已回到章节开头"

    /**
     * 由宿主状态推导排布决策。
     *
     * 优先级：失败 > 无数据 > 换算中 > 已载态；失败态保留失败前模式，不允许换算中标记
     * 覆盖失败原因。
     *
     * @param state 宿主不可变状态
     * @param converting 位置换算进行中标记（来自宿主 Store）
     */
    fun plan(state: PageModeState, converting: Boolean): PageModePlan {
        val reason = state.error?.ifBlank { FALLBACK_ERROR }
        return when {
            state.isFailure -> failure(state, reason ?: FALLBACK_ERROR)
            state.isNoData -> disabled(state)
            converting -> skeleton(state)
            else -> ready(state)
        }
    }

    private fun disabled(state: PageModeState): PageModePlan = PageModePlan(
        render = PageModeRender.DISABLED,
        enabled = false,
        activeMode = state.mode,
        verticalPages = 0,
        horizontalPages = 0,
        verticalLabel = label(Mode.Vertical, 0),
        horizontalLabel = label(Mode.Horizontal, 0),
        bannerText = "",
        toastText = null,
        skeletonSlots = SKELETON_SLOTS
    )

    private fun skeleton(state: PageModeState): PageModePlan = PageModePlan(
        render = PageModeRender.SKELETON,
        enabled = false,
        activeMode = state.mode,
        verticalPages = state.verticalPageCount,
        horizontalPages = state.horizontalPageCount,
        verticalLabel = label(Mode.Vertical, state.verticalPageCount),
        horizontalLabel = label(Mode.Horizontal, state.horizontalPageCount),
        bannerText = "",
        toastText = null,
        skeletonSlots = SKELETON_SLOTS
    )

    private fun failure(state: PageModeState, reason: String): PageModePlan = PageModePlan(
        render = PageModeRender.FAILURE,
        enabled = false,
        activeMode = state.mode,
        verticalPages = state.verticalPageCount,
        horizontalPages = state.horizontalPageCount,
        verticalLabel = label(Mode.Vertical, state.verticalPageCount),
        horizontalLabel = label(Mode.Horizontal, state.horizontalPageCount),
        bannerText = FAILURE_BANNER,
        toastText = reason,
        skeletonSlots = SKELETON_SLOTS
    )

    private fun ready(state: PageModeState): PageModePlan = PageModePlan(
        render = PageModeRender.READY,
        enabled = true,
        activeMode = state.mode,
        verticalPages = state.verticalPageCount,
        horizontalPages = state.horizontalPageCount,
        verticalLabel = label(Mode.Vertical, state.verticalPageCount),
        horizontalLabel = label(Mode.Horizontal, state.horizontalPageCount),
        bannerText = "",
        toastText = null,
        skeletonSlots = SKELETON_SLOTS
    )

    /** 模式按钮文案：竖排 / 横排 + 当前章节页数。 */
    fun label(mode: Mode, pages: Int): String {
        val safePages = pages.coerceAtLeast(0)
        return when (mode) {
            Mode.Vertical -> "竖排 · $safePages 页"
            Mode.Horizontal -> "横排 · $safePages 页"
        }
    }
}

package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.PresetState

/**
 * FU-258 横排预设面板视觉排布纯函数（乙-1 阅读页视觉层）。
 *
 * 本件不持 Compose 注解、不触 View；只把不可变 [PresetState] 换算成可渲染的
 * [PresetPanelPlan]。预设列表缺失时回退内置默认参数，并在面板上标注「使用默认」。
 *
 * 三态落点：
 *  - 无数据：[PresetRender.DISABLED] —— 尚无预设与排版参数，入口置灰；
 *  - 加载：[PresetRender.SKELETON] —— 预设应用中，展示骨架占位；
 *  - 失败：[PresetRender.FAILURE] —— 保留当前排版，登记明确原因。
 */

/** 面板渲染落点枚举。 */
enum class PresetRender {
    /** 无数据：入口禁用。 */
    DISABLED,

    /** 应用中：骨架占位。 */
    SKELETON,

    /** 失败：原因提示，当前排版保留。 */
    FAILURE,

    /** 已载态：排版参数与预设列表可交互。 */
    READY
}

/** 单条预设行排布决策。 */
data class PresetRowPlan(
    val id: String,
    val label: String,
    val selected: Boolean
)

/**
 * 横排预设面板排布决策（不可变）。
 *
 * @param render 渲染落点
 * @param enabled 面板入口是否可用
 * @param fontPt 当前字号（磅）
 * @param lineGap 当前行距倍率
 * @param marginPt 当前页边距（磅）
 * @param columns 当前栏数（保底 1）
 * @param rows 预设行排布；内置默认兜底时为单行「使用默认」
 * @param showDefaultBadge 是否展示「使用默认」兜底标记
 * @param errorText 失败原因；非失败态为 null
 * @param skeletonSlots 骨架占位槽位数
 */
data class PresetPanelPlan(
    val render: PresetRender,
    val enabled: Boolean,
    val fontPt: Float,
    val lineGap: Float,
    val marginPt: Float,
    val columns: Int,
    val rows: List<PresetRowPlan>,
    val showDefaultBadge: Boolean,
    val errorText: String?,
    val skeletonSlots: Int
)

/** 横排预设视觉排布计算入口。 */
object HorizontalPresetVisualPlan {

    /** 骨架固定槽位：字号 / 行距 / 边距 / 栏数四个排版项。 */
    const val SKELETON_SLOTS = 4

    /** 内置默认兜底行 id（与宿主 Store 内置默认口径一致）。 */
    const val DEFAULT_ROW_ID = "built-in-default"

    /** 内置默认兜底行展示名。 */
    const val DEFAULT_ROW_LABEL = "使用默认"

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR = "预设应用失败"

    /**
     * 由宿主状态推导面板排布决策。
     *
     * 优先级：失败 > 无数据 > 应用中 > 已载态。预设列表为空且处于兜底态时，合成单行
     * 内置默认预设；栏数在排布层保底 1，禁止零栏 / 负栏渲染。
     */
    fun plan(state: PresetState, applying: Boolean): PresetPanelPlan {
        val reason = state.error?.ifBlank { FALLBACK_ERROR }
        val columns = state.columns.coerceAtLeast(1)

        return when {
            state.isFailure -> failure(state, columns, reason ?: FALLBACK_ERROR)
            state.isNoData -> disabled()
            applying -> skeleton(state, columns)
            else -> ready(state, columns)
        }
    }

    private fun disabled(): PresetPanelPlan = PresetPanelPlan(
        render = PresetRender.DISABLED,
        enabled = false,
        fontPt = 0f,
        lineGap = 0f,
        marginPt = 0f,
        columns = 1,
        rows = emptyList(),
        showDefaultBadge = false,
        errorText = null,
        skeletonSlots = SKELETON_SLOTS
    )

    private fun skeleton(state: PresetState, columns: Int): PresetPanelPlan = PresetPanelPlan(
        render = PresetRender.SKELETON,
        enabled = false,
        fontPt = state.fontPt,
        lineGap = state.lineGap,
        marginPt = state.marginPt,
        columns = columns,
        rows = rowsOf(state, columns),
        showDefaultBadge = state.usingDefault,
        errorText = null,
        skeletonSlots = SKELETON_SLOTS
    )

    private fun failure(state: PresetState, columns: Int, reason: String): PresetPanelPlan =
        PresetPanelPlan(
            render = PresetRender.FAILURE,
            enabled = true,
            fontPt = state.fontPt,
            lineGap = state.lineGap,
            marginPt = state.marginPt,
            columns = columns,
            rows = rowsOf(state, columns),
            showDefaultBadge = state.usingDefault,
            errorText = reason,
            skeletonSlots = SKELETON_SLOTS
        )

    private fun ready(state: PresetState, columns: Int): PresetPanelPlan = PresetPanelPlan(
        render = PresetRender.READY,
        enabled = true,
        fontPt = state.fontPt,
        lineGap = state.lineGap,
        marginPt = state.marginPt,
        columns = columns,
        rows = rowsOf(state, columns),
        showDefaultBadge = state.usingDefault,
        errorText = null,
        skeletonSlots = SKELETON_SLOTS
    )

    /**
     * 推导预设行列表。宿主列表为空且为兜底态时，合成单行内置默认；行选中判定以字号 /
     * 行距 / 边距 / 栏数四参数全等为准。
     */
    private fun rowsOf(state: PresetState, columns: Int): List<PresetRowPlan> {
        if (state.presets.isEmpty()) {
            return if (state.usingDefault) {
                listOf(
                    PresetRowPlan(
                        id = DEFAULT_ROW_ID,
                        label = DEFAULT_ROW_LABEL,
                        selected = true
                    )
                )
            } else {
                emptyList()
            }
        }
        return state.presets.map { preset ->
            val selected = preset.fontPt == state.fontPt &&
                preset.lineGap == state.lineGap &&
                preset.marginPt == state.marginPt &&
                preset.columns.coerceAtLeast(1) == columns
            PresetRowPlan(id = preset.id, label = preset.label, selected = selected)
        }
    }
}

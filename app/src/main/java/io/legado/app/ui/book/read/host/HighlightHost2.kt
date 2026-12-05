package io.legado.app.ui.book.read.host

import kotlin.ranges.LongRange

/**
 * FU-260 五种高亮宿主（乙-1 阅读页）。
 *
 * 命名说明：仓内既有 `help.HighlightStyle` / `help.HighlightColors` 等旧实现，本件按
 * 查重纪律以 `Host2` 后缀并存为对照组，不改既有件。本宿主只持有不可变
 * [HighlightHost2State] 与 [HighlightHost2Action]；不持 View、不 startActivity。
 *
 * 样式绘制参数（透明度 / 圆角 / 笔触宽）由 [HighlightPaintProvider] 从主题侧取，
 * 本宿主不写死裸参数；颜色语义与既有 `help.HighlightStyle` 不冲突。
 */

/** 五种高亮样式。 */
enum class HighlightStyle2 {
    /** 簪毫（米色淡底）。 */
    QUILL,

    /** 朱砂（红圈点染）。 */
    CINNABAR,

    /** 泥金（金粉描边）。 */
    GOLD,

    /** 水墨（晕染淡墨）。 */
    INK_WASH,

    /** 下划线（底线勾勒）。 */
    UNDERLINE
}

/**
 * 高亮绘制参数：由主题侧提供，宿主只持有不派生。
 *
 * @param alpha 填充透明度 0f..1f
 * @param cornerRadiusDp 圆角（dp）
 * @param strokeWidthDp 笔触宽（dp）
 */
data class HighlightPaintParams(
    val alpha: Float,
    val cornerRadiusDp: Float,
    val strokeWidthDp: Float
)

/** 高亮样式参数提供者：主接线层从主题 / 既有样式件取值，测试注入固定实现。 */
fun interface HighlightPaintProvider {
    fun params(style: HighlightStyle2): HighlightPaintParams
}

/**
 * 高亮宿主状态（不可变）。
 *
 * @param ranges 当前高亮的字符区间列表
 * @param style 当前高亮样式
 * @param paint 当前样式对应的绘制参数快照
 * @param error 失败原因；null 表示无失败态
 */
data class HighlightHost2State(
    val ranges: List<LongRange>,
    val style: HighlightStyle2,
    val paint: HighlightPaintParams,
    val error: String? = null
) {
    /** 无数据态：尚无任何高亮区间。 */
    val isNoData: Boolean
        get() = ranges.isEmpty() && error == null

    val isFailure: Boolean
        get() = error != null
}

/** 高亮宿主动作。 */
sealed interface HighlightHost2Action {
    /** 追加一个高亮区间。 */
    data class Add(val range: LongRange) : HighlightHost2Action

    /** 摘除一个高亮区间。 */
    data class Remove(val range: LongRange) : HighlightHost2Action

    /** 切换高亮样式。 */
    data class SelectStyle(val style: HighlightStyle2) : HighlightHost2Action
}

/**
 * 高亮 Store：状态持有 + 副作用登记。
 *
 * 三态落点：
 *  - 无数据：初始空区间，界面不画高亮骨架；
 *  - 加载：样式切换期间 [applying] 为 true；
 *  - 失败：非法区间（负起点 / 起点大于终点）拒收，落失败态并保留已有高亮。
 */
class HighlightHost2Store(
    private val provider: HighlightPaintProvider,
    private val onRepaint: () -> Unit = {}
) {
    private val initialPaint: HighlightPaintParams =
        provider.params(HighlightStyle2.QUILL)

    var state: HighlightHost2State =
        HighlightHost2State(emptyList(), HighlightStyle2.QUILL, initialPaint)
        private set

    /** 样式应用进行中标记。 */
    var applying: Boolean = false
        private set

    /** 动作分发入口。 */
    fun dispatch(action: HighlightHost2Action) {
        when (action) {
            is HighlightHost2Action.Add -> add(action.range)
            is HighlightHost2Action.Remove -> remove(action.range)
            is HighlightHost2Action.SelectStyle -> selectStyle(action.style)
        }
    }

    /** 追加高亮区间；非法区间拒收并落失败态。 */
    fun add(range: LongRange) {
        if (range.first < 0 || range.last < range.first) {
            state = state.copy(error = "高亮区间非法：${range.first}..${range.last}")
            return
        }
        if (state.ranges.any { it == range }) return
        val merged: List<LongRange> = (state.ranges + listOf(range)).sortedBy { it.first }
        state = state.copy(ranges = merged, error = null)
    }

    /** 摘除已有高亮区间；不存在则状态不变。 */
    fun remove(range: LongRange) {
        val left = state.ranges.filterNot { it == range }
        state = state.copy(ranges = left, error = null)
    }

    /** 切换样式：从提供者取绘制参数，进入再退出加载态，登记重绘副作用。 */
    fun selectStyle(style: HighlightStyle2) {
        applying = true
        val paint = provider.params(style)
        applying = false
        state = state.copy(style = style, paint = paint, error = null)
        onRepaint()
    }

    /** 清空全部高亮，回到无数据态。 */
    fun clear() {
        state = state.copy(ranges = emptyList(), error = null)
    }

    /** 失败兜底：保留已有高亮，登记原因。 */
    fun applyFailure(reason: String) {
        applying = false
        state = state.copy(error = reason.ifBlank { "高亮应用失败" })
    }
}

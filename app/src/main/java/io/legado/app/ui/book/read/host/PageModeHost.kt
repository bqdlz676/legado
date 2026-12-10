package io.legado.app.ui.book.read.host

/**
 * FU-110 分页模式切换宿主（乙-1 阅读页，挂载 U5 / D20）。
 *
 * 宿主层只持有不可变 [PageModeState] 与 [PageModeAction]；不持 View、不 startActivity，
 * 一切跨层动作（模式切换请求、失败 toast）以副作用回调登记，由视觉层接线执行。
 *
 * 位置保留口径：两种分页模式下页号不等价，切换时一律以「字符偏移」换算阅读位置，
 * 禁止携带页号跨模式换算。
 */

/** 分页模式：纵向翻页 / 横向翻页。 */
sealed interface Mode {
    object Vertical : Mode
    object Horizontal : Mode
}

/**
 * 分页模式宿主状态（不可变）。
 *
 * @param mode 当前分页模式
 * @param verticalPageCount 纵向模式下当前章节页数；书未打开为 0
 * @param horizontalPageCount 横向模式下当前章节页数；书未打开为 0
 * @param error 位置换算失败原因；null 表示当前不处于失败态
 */
data class PageModeState(
    val mode: Mode,
    val verticalPageCount: Int,
    val horizontalPageCount: Int,
    val error: String?
) {
    /** 无数据态：书未打开，页数双侧为 0 且无失败原因，控件禁用。 */
    val isNoData: Boolean
        get() = verticalPageCount == 0 && horizontalPageCount == 0 && error == null

    /** 失败态：位置换算失败，携带明确原因。 */
    val isFailure: Boolean
        get() = error != null

    /** 当前模式下的页数。 */
    fun pageCountOf(mode: Mode): Int = when (mode) {
        Mode.Vertical -> verticalPageCount
        Mode.Horizontal -> horizontalPageCount
    }
}

/** 分页模式宿主动作。 */
sealed interface PageModeAction {
    /** 请求切换到目标分页模式。 */
    data class Switch(val mode: Mode) : PageModeAction
}

/**
 * 分页模式宿主 Store：状态持有 + 副作用登记。
 *
 * 三态落点：
 *  - 无数据：[bookClosed] —— 书未打开，页数清零，控件禁用；
 *  - 加载：[switchMode] —— 位置换算中，保留上一帧骨架与当前字符偏移；
 *  - 失败：[onConvertFailure] —— 回退章节开头（字符偏移归零），登记失败 toast 副作用。
 */
class PageModeStore(
    private val onSwitchRequested: (Mode) -> Unit = {},
    private val onFailureToast: (String) -> Unit = {}
) {
    /** 宿主当前状态，外部只读。 */
    var state: PageModeState = PageModeState(Mode.Vertical, 0, 0, null)
        private set

    /** 当前阅读位置，按字符偏移计量（跨模式换算的唯一锚点）。 */
    var charOffset: Long = 0L
        private set

    /** 换算进行中标记；加载态期间视觉层展示上一帧骨架。 */
    var converting: Boolean = false
        private set

    /** 书未打开：进入无数据态，控件禁用。 */
    fun bookClosed() {
        converting = false
        charOffset = 0L
        state = PageModeState(Mode.Vertical, 0, 0, null)
    }

    /** 书已打开：载入章节在两种模式下的页数，落地已载态。 */
    fun bookOpened(verticalPages: Int, horizontalPages: Int) {
        converting = false
        state = PageModeState(
            mode = state.mode,
            verticalPageCount = verticalPages.coerceAtLeast(0),
            horizontalPageCount = horizontalPages.coerceAtLeast(0),
            error = null
        )
    }

    /** 动作分发入口。 */
    fun dispatch(action: PageModeAction) {
        when (action) {
            is PageModeAction.Switch -> switchMode(action.mode)
        }
    }

    /**
     * 请求切换模式：进入加载态，登记切换副作用；字符偏移在换算期间保留，
     * 换算成功后由 [onConvertSuccess] 落地，失败由 [onConvertFailure] 兜底。
     */
    fun switchMode(target: Mode) {
        converting = true
        state = state.copy(mode = target, error = null)
        onSwitchRequested(target)
    }

    /** 位置换算成功：落地新模式页数，保留换算后的字符偏移。 */
    fun onConvertSuccess(offset: Long, verticalPages: Int, horizontalPages: Int) {
        converting = false
        charOffset = offset.coerceAtLeast(0L)
        state = PageModeState(
            mode = state.mode,
            verticalPageCount = verticalPages.coerceAtLeast(0),
            horizontalPageCount = horizontalPages.coerceAtLeast(0),
            error = null
        )
    }

    /**
     * 位置换算失败：回退章节开头（字符偏移归零），保留失败前模式，
     * 登记明确原因的 toast 副作用，禁止静默失败。
     */
    fun onConvertFailure(reason: String) {
        converting = false
        charOffset = 0L
        val safeReason = reason.ifBlank { "位置换算失败" }
        state = state.copy(error = safeReason)
        onFailureToast(safeReason)
    }

    /** 失败后重试：重新发起当前模式的换算请求。 */
    fun retryConvert() {
        if (state.isFailure) {
            converting = true
            state = state.copy(error = null)
            onSwitchRequested(state.mode)
        }
    }
}

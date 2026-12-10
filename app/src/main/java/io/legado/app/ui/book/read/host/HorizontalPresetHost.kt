package io.legado.app.ui.book.read.host

/**
 * FU-258 横排预设宿主（乙-1 阅读页）。
 *
 * 宿主层持有不可变 [PresetState] 与 [PresetAction]；不持 View、不 startActivity，
 * 应用 / 另存动作以副作用回调登记。预设与 FU-259 主题联动口径：切主题只改色，
 * 字号 / 行距 / 边距 / 栏数等排版参数一律不动（见 [onThemeChanged]）。
 */

/** 一条横排排版预设。 */
data class Preset(
    val id: String,
    val label: String,
    val fontPt: Float,
    val lineGap: Float,
    val marginPt: Float,
    val columns: Int
)

/**
 * 横排预设宿主状态（不可变）。
 *
 * @param fontPt 当前字号（磅）
 * @param lineGap 当前行距倍率
 * @param marginPt 当前页边距（磅）
 * @param columns 当前栏数
 * @param presets 可选预设列表；为空时回退内置默认并标注 [usingDefault]
 * @param usingDefault 是否处于内置默认兜底态
 * @param error 失败原因；null 表示无失败态
 */
data class PresetState(
    val fontPt: Float,
    val lineGap: Float,
    val marginPt: Float,
    val columns: Int,
    val presets: List<Preset>,
    val usingDefault: Boolean = false,
    val error: String? = null
) {
    /** 无数据态：尚无任何预设与排版参数。 */
    val isNoData: Boolean
        get() = presets.isEmpty() && fontPt == 0f && lineGap == 0f && marginPt == 0f && error == null

    val isFailure: Boolean
        get() = error != null
}

/** 横排预设宿主动作。 */
sealed interface PresetAction {
    /** 应用指定 id 的预设。 */
    data class Apply(val id: String) : PresetAction

    /** 把当前排版参数另存为指定 id 的预设。 */
    data class SaveAs(val id: String) : PresetAction
}

/**
 * 横排预设 Store：状态持有 + 副作用登记。
 *
 * 三态落点：
 *  - 无数据：初始态，预设列表为空，入口置灰；
 *  - 加载：[apply] 期间 [applying] 为 true，视觉层展示骨架；
 *  - 失败：预设缺失或另存非法时 [applyFailure] / [saveFailure] 登记明确原因，
 *    已有预设列表与排版参数保留，不静默失败。
 */
class HorizontalPresetStore(
    private val onApplyRequested: (String) -> Unit = {},
    private val onSaveAsRequested: (String) -> Unit = {}
) {
    /** 内置默认兜底参数（预设缺失时使用，并在界面标注「使用默认」）。 */
    val builtInDefaults: Preset = Preset(
        id = "built-in-default",
        label = "使用默认",
        fontPt = DEFAULT_FONT_PT,
        lineGap = DEFAULT_LINE_GAP,
        marginPt = DEFAULT_MARGIN_PT,
        columns = DEFAULT_COLUMNS
    )

    var state: PresetState = PresetState(0f, 0f, 0f, 0, emptyList())
        private set

    /** 应用进行中标记。 */
    var applying: Boolean = false
        private set

    /** 载入预设列表；空列表回退内置默认并标注。 */
    fun loadPresets(list: List<Preset>) {
        applying = false
        if (list.isEmpty()) {
            state = PresetState(
                fontPt = builtInDefaults.fontPt,
                lineGap = builtInDefaults.lineGap,
                marginPt = builtInDefaults.marginPt,
                columns = builtInDefaults.columns,
                presets = emptyList(),
                usingDefault = true
            )
        } else {
            state = state.copy(presets = list, usingDefault = false, error = null)
        }
    }

    /** 动作分发入口。 */
    fun dispatch(action: PresetAction) {
        when (action) {
            is PresetAction.Apply -> apply(action.id)
            is PresetAction.SaveAs -> saveAs(action.id)
        }
    }

    /** 应用预设：命中则进入加载态并登记副作用；未命中落失败态。 */
    fun apply(id: String) {
        val preset = state.presets.firstOrNull { it.id == id }
            ?: run {
                state = state.copy(error = "预设 $id 未找到，已保留当前排版")
                return
            }
        applying = true
        state = state.copy(
            fontPt = preset.fontPt,
            lineGap = preset.lineGap,
            marginPt = preset.marginPt,
            columns = preset.columns.coerceAtLeast(1),
            error = null
        )
        onApplyRequested(id)
    }

    /** 另存当前排版为预设；id 空白落失败态。 */
    fun saveAs(id: String) {
        if (id.isBlank()) {
            state = state.copy(error = "预设名称不能为空")
            return
        }
        onSaveAsRequested(id)
    }

    /**
     * 主题联动回调：切主题只重绘颜色，排版四参数原样保留。
     * 由 FU-259 主题切换触发。
     */
    fun onThemeChanged() {
        state = state.copy(error = null)
    }

    /** 应用成功落地（由视觉层/接线层回调）。 */
    fun onApplySucceeded() {
        applying = false
    }

    /** 应用失败兜底：保留当前排版，登记原因。 */
    fun applyFailure(reason: String) {
        applying = false
        state = state.copy(error = reason.ifBlank { "预设应用失败" })
    }

    companion object {
        const val DEFAULT_FONT_PT = 16f
        const val DEFAULT_LINE_GAP = 1.5f
        const val DEFAULT_MARGIN_PT = 12f
        const val DEFAULT_COLUMNS = 1
    }
}

package io.legado.app.ui.map.enter

/**
 * MAP-ENTER-01 · 3D 入景约束契约（纯 JVM，平台无关）。
 *
 * 〔口径〕从任何页面进 3D 都经「入景」单入口；固定「回原文」按钮恒在；默认最多四枚主控件；
 * 入景不自动播动画、不强制引导。本件只收规则与校验，渲染壳按校验结果摆控件。
 *
 * 〔二阶影响〕控件计数只数主控件（回原文 / 视图切换 / 图层 / 缩放等），HUD 读数件与失败提示条
 * 不计入主控件额度，避免把罗盘 / 比例尺误算进四枚上限。
 */
data class MapEnterControl(
    val id: String,
    val label: String,
    /** 是否为「回原文」主控件；整组必须恰有一枚。 */
    val isBackToOriginal: Boolean = false,
)

/**
 * 一次入景的控件与约束快照。
 *
 * @param entrySource 入口标识（阅读页 / 发现页 / 人物行迹等）；null 表示由壳默认入口进入
 * @param controls 主控件列表；HUD 读数件不列入
 * @param autoPlayAnimation 是否入景即自动播动画（规格禁，恒应为 false）
 * @param forcedGuide 是否入景强制弹引导（规格禁，恒应为 false）
 */
data class MapEnterContract(
    val entrySource: String?,
    val controls: List<MapEnterControl>,
    val autoPlayAnimation: Boolean = false,
    val forcedGuide: Boolean = false,
) {
    /** 主控件数量。 */
    val mainControlCount: Int get() = controls.size

    /** 是否满足「最多四枚主控件」。 */
    fun controlsWithinLimit(): Boolean = controls.size <= MAX_MAIN_CONTROLS

    /** 回原文控件是否存在且唯一。 */
    fun hasBackToOriginal(): Boolean = controls.count { it.isBackToOriginal } == 1

    /**
     * 校验违例清单；空表即满足入景约束。逐条可读，供壳层自检 / 测试断言。
     */
    fun violations(): List<String> = buildList {
        if (!hasBackToOriginal()) add("回原文按钮缺失或不唯一")
        if (!controlsWithinLimit()) add("主控件 ${controls.size} 枚，超过上限 $MAX_MAIN_CONTROLS")
        if (autoPlayAnimation) add("入景自动播放动画被禁止")
        if (forcedGuide) add("入景强制引导被禁止")
    }

    /** 是否全部满足约束。 */
    fun isValid(): Boolean = violations().isEmpty()

    companion object {
        /** 主控件上限：规格默认最多四枚。 */
        const val MAX_MAIN_CONTROLS: Int = 4
    }
}

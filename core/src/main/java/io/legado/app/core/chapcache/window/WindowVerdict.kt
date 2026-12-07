package io.legado.app.core.chapcache.window

/**
 * 窗口规划的封闭结论（零平台依赖）。
 *
 * 为什么留痕字段独立成项：卷首 / 卷末收缩与跳变钳制都会改变实际窗口规模，接线层与复盘需要
 * 知道「本轮窗口为什么比请求窄」，故收缩与钳制分别留布尔标记，中心跳变距离单独回传。
 * 两态互斥，禁 `null`、禁静默降级到默认窗口。
 */
sealed interface WindowVerdict {

    /**
     * 正常结论：窗口已按拓扑收缩、按跳变限制钳制。
     *
     * @param span 展开后的章号快照
     * @param clippedHead 前侧是否被卷首收缩（请求的上邻章号 < 0）
     * @param clippedTail 后侧是否被卷末收缩（请求的下邻章号 ≥ 总章数）
     * @param jumpClipped 中心章跳变是否超限并触发窄窗钳制
     * @param centerJump 与上一轮窗口中心章的距离；无上一轮时为 0
     */
    data class Planned(
        val span: WindowSpan,
        val clippedHead: Boolean,
        val clippedTail: Boolean,
        val jumpClipped: Boolean,
        val centerJump: Int,
    ) : WindowVerdict

    /** 不可受理：锚点拓扑非法或跳变限制为负；本态不做任何窗口展开。 */
    data class Rejected(val reason: String) : WindowVerdict
}

package io.legado.app.ui2.reader.gesture

/**
 * 阅读手势开关与边带比例。纯数据类，零 Compose 依赖，可序列化回写设置层。
 *
 * @property tapZoneEnabled 点按分区是否启用；关闭后一切手势裁决归 None。
 * @property swipeEnabled 滑动是否启用；关闭后上层只投递点按意图。
 * @property edgeRatio 左右边带占比，合法区间 0.15f..0.45f，越界由 [clamped] 夹取。
 */
data class GestureSettings(
    val tapZoneEnabled: Boolean,
    val swipeEnabled: Boolean,
    val edgeRatio: Float,
) {

    /**
     * 返回边界夹取后的副本：边带比例不压进 0.15（防止中央带吞掉翻页区），
     * 不超过 0.45（防止左右带叠到一起、中央带消失）；布尔开关原样保留。
     */
    fun clamped(): GestureSettings = copy(
        edgeRatio = edgeRatio.coerceIn(MIN_EDGE_RATIO, MAX_EDGE_RATIO),
    )

    companion object {

        /** 边带占比下限：低于此值翻页区过窄，误触率升高。 */
        const val MIN_EDGE_RATIO = 0.15f

        /** 边带占比上限：高于此值左右带相接，中央菜单带被挤没。 */
        const val MAX_EDGE_RATIO = 0.45f

        /** 默认档：点按 / 滑动双开，边带各 30%。 */
        val Default = GestureSettings(
            tapZoneEnabled = true,
            swipeEnabled = true,
            edgeRatio = TapZone.DEFAULT_EDGE_RATIO,
        )
    }
}

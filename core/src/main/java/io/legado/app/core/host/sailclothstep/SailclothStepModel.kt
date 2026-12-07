package io.legado.app.core.host.sailclothstep

/**
 * 风阶注记模型：把一个风速读数归入五档风阶之一，并回写该档的边界区间。
 * 适用条件：风速单位为米每秒；越界（负值）与非数值不抛异常，写入 [errorCode]。
 */
data class SailclothStepModel(
    val windSpeed: Double,
    val bandIndex: Int,
    val bandName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val isBoundary: Boolean,
    val seaNote: String,
    val errorCode: Int,
    val note: String
) {
    val isValid: Boolean
        get() = errorCode == 0

    companion object {
        const val CODE_OK = 0
        const val CODE_INVALID = 1

        // 五档风阶序号固定：0 软风 / 1 轻风 / 2 和风 / 3 劲风 / 4 狂风。
        const val BAND_CALM = 0
        const val BAND_LIGHT = 1
        const val BAND_GENTLE = 2
        const val BAND_FRESH = 3
        const val BAND_STORM = 4

        // 阶边界（米每秒）：区间为「下界闭、上界开」。
        // 归属写死：3.0 归轻风、6.0 归和风、10.0 归劲风、17.0 归狂风，
        // 即恰在边界值上时归入高一阶，避免同一读数两档都收或两档都不收。
        const val EDGE_LIGHT = 3.0
        const val EDGE_GENTLE = 6.0
        const val EDGE_FRESH = 10.0
        const val EDGE_STORM = 17.0

        // 风速合法下界：低于零属读数错误；上界不设硬顶，17.0 以上一律狂风。
        const val SPEED_MIN = 0.0
    }
}

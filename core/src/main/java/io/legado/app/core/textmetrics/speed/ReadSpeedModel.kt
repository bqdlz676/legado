package io.legado.app.core.textmetrics.speed

/**
 * 阅读速度模型：每分钟可读完的中文数与拉丁词数。
 * 数值为非负整数；0 表示缺失/未校准，由下游做兜底，本层不抛错。
 */
data class ReadSpeedModel(
    val cjkPerMinute: Int,
    val latinPerMinute: Int
) {
    companion object {
        // 默认速度：中文 300/分、拉丁 200 词/分；模型缺失或速度为 0 时作为兜底基准。
        val DEFAULT = ReadSpeedModel(cjkPerMinute = 300, latinPerMinute = 200)
    }
}

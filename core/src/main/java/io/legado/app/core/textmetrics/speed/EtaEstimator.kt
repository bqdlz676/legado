package io.legado.app.core.textmetrics.speed

import io.legado.app.core.textmetrics.count.CountReport
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 剩余阅读时长估算：按中文/拉丁比例把字符量拆到两条速度曲线上，取较慢一侧折算分钟再转毫秒。
 */
object EtaEstimator {

    /**
     * 估算读完 report 所需毫秒数。
     * @param cjkRatio 中文占比，夹到 0f..1f；其余按拉丁口径处理。
     * @param model 速度模型；任一速度为 0 时用对应默认速度兜底，避免除零。
     */
    fun estimate(report: CountReport, cjkRatio: Float, model: ReadSpeedModel): Long {
        val ratio = cjkRatio.coerceIn(0f, 1f) // 占比非法时夹紧，防止负占比或超 100% 导致时长发散
        val cjkSpeed = if (model.cjkPerMinute <= 0) ReadSpeedModel.DEFAULT.cjkPerMinute else model.cjkPerMinute
        val latinSpeed = if (model.latinPerMinute <= 0) ReadSpeedModel.DEFAULT.latinPerMinute else model.latinPerMinute

        val totalChars = report.chars
        val cjkChars = (totalChars * ratio).roundToInt()
        val latinChars = totalChars - cjkChars

        val cjkMinutes = cjkChars.toDouble() / cjkSpeed
        val latinMinutes = latinChars.toDouble() / latinSpeed
        val minutes = max(cjkMinutes, latinMinutes) // 两类内容串行读完，取较慢一侧作为总时长
        return (minutes * 60_000.0).roundToLong()
    }
}

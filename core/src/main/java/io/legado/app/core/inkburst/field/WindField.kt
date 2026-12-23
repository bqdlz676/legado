package io.legado.app.core.inkburst.field

import kotlin.math.sin

/**
 * 风场向量：水平 / 垂直风速分量（px/秒）。
 */
data class WindVector(val wx: Double, val wy: Double)

/**
 * 确定性风场：基准风 + 位置 / 时间正弦阵风，不含随机源。
 *
 * 〔为什么需要本件〕墨爆飘移需要一层可复算的环境风：同位置、同时间戳两次取风场必得
 * 同一向量，单测可写死断言；阵风用正弦叠加，节奏平滑不抖。
 *
 * 〔时间口径〕时间一律 tMs: Long 入参，不读系统钟；纯函数，无 IO 无随机。
 *
 * 〔分工边界〕本件只算风向量；不把风加速叠加到粒子速度上，叠加由 FieldHost 收口。
 */
class WindField(
    private val baseWx: Double,
    private val baseWy: Double,
    private val gustAmp: Double,
    private val gustFreq: Double,
    private val phase: Double,
) {
    init {
        // 阵风幅度非负；频率 ≥0：负频率等价于反向相位，交给相位参数表达。
        require(gustAmp.isFinite() && gustAmp >= 0.0) { "gustAmp 不可为负" }
        require(gustFreq.isFinite() && gustFreq >= 0.0) { "gustFreq 不可为负" }
        require(baseWx.isFinite() && baseWy.isFinite() && phase.isFinite())
    }

    /**
     * 取某点某时刻的风向量。
     *
     * @param x 粒子 x（px）：参与横向空间相位，使相邻粒子错峰受风
     * @param y 粒子 y（px）：当前不参与梯度，留作垂直阵风扩展位
     * @param tMs 已播放时长（ms）；≤0 按 0 处理
     */
    fun at(x: Double, y: Double, tMs: Long): WindVector {
        val t = if (tMs <= 0L) 0.0 else tMs / 1000.0
        // 阵风相位：时间 + 位置横向偏移；垂直阵风取反相小波幅，避免风只推水平。
        val wave = sin(gustFreq * t + phase + x * SPATIAL_WAVE)
        val wx = baseWx + gustAmp * wave
        val wy = baseWy - gustAmp * 0.3 * sin(gustFreq * t + phase)
        return WindVector(wx = wx, wy = wy)
    }

    private companion object {
        // 空间相位系数：每 px 偏移多少弧度；小系数保证相邻粒子风向接近。
        const val SPATIAL_WAVE: Double = 0.01
    }
}

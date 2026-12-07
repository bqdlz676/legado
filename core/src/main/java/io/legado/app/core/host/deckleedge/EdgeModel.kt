package io.legado.app.core.host.deckleedge

/**
 * 书口毛边（深度 / 页高）计算结果四态：
 * Ready 参数齐备可出图；Degraded 参数越界但仍可降级展示；
 * Empty 毛边深度为零；Failed 输入非法。
 */
sealed class EdgeState {

    data class Ready(val profile: EdgeProfile) : EdgeState()

    data class Degraded(val profile: EdgeProfile, val reason: String) : EdgeState()

    object Empty : EdgeState()

    data class Failed(val reason: String) : EdgeState()
}

/**
 * 毛边轮廓采样结果。全部字段为整数，nowMs 由调用方传入，不读系统时钟。
 */
data class EdgeProfile(
    val depth: Int,
    val pageHeight: Int,
    val samplePoints: Int,
    val peakSpacing: Int,
    val limitNeeded: Boolean,
    val atMs: Long
)

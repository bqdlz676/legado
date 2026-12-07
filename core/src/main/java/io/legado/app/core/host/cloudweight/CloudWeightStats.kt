package io.legado.app.core.host.cloudweight

/**
 * 压深测算结果。
 *
 * raisedHeight：纸面反向隆起的凸起高（压深之半，向下取整）；
 * pressedThrough：压深大于纸厚三分之二时判定为压透；
 * suggestedDepth：压透时取纸厚三分之二，否则沿用现压深。
 */
data class CloudWeightStats(
    val raisedHeight: Int,
    val pressedThrough: Boolean,
    val suggestedDepth: Int
)

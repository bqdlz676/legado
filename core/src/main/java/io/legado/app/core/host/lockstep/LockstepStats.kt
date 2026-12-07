package io.legado.app.core.host.lockstep

/**
 * 环序排布结果。
 *
 * totalWidth：环数乘以单环宽所得的总宽；
 * offsets：自内向外各环的起边偏移，第 k 环偏移为 k * 环宽（环宽整数倍）；
 * needsLimit：环数大于五道时判定为需限层；
 * maxRings：需限层时取五道为建议环数，否则沿用现环数。
 */
data class LockstepStats(
    val totalWidth: Int,
    val offsets: List<Int>,
    val needsLimit: Boolean,
    val maxRings: Int
)

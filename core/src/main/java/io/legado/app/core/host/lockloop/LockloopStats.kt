package io.legado.app.core.host.lockloop

/**
 * 回字环框测算结果。
 *
 * ringWidth：外内边长之差折半，即单道环宽（向下取整）；
 * residual：外内边长之差扣除两道环宽后的奇偶余数（0 或 1）；
 * tooSmall：内框小于外框三分之一时判定为过小；
 * layers：沿外框边长按单道环宽可排的回字道数（环宽非零时外框边长除以环宽）。
 */
data class LockloopStats(
    val ringWidth: Int,
    val residual: Int,
    val tooSmall: Boolean,
    val layers: Int
)

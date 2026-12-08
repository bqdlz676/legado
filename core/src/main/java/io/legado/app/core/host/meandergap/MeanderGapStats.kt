package io.legado.app.core.host.meandergap

/**
 * 间隙测算结果。
 *
 * stuck：间隙不大于线宽时，相邻笔画判定为粘连；
 * suggestedGap：不粘连所需的建议间隙（粘连时取线宽加一，否则沿用现隙）；
 * totalOccupiedWidth：单个回纹单元（线宽加间隙）的总占宽。
 */
data class MeanderGapStats(
    val stuck: Boolean,
    val suggestedGap: Int,
    val totalOccupiedWidth: Long
)

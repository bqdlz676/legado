package io.legado.app.core.kinsoku.report

/**
 * 单条断点调整记录。
 * @property index 候选断点序号（从扫描顺序编号，便于回查原始位置）
 * @property from 调整前断点位置
 * @property to 调整后断点位置；from == to 表示该点保持原位
 */
data class AdjustRecord(
    val index: Int,
    val from: Int,
    val to: Int
)

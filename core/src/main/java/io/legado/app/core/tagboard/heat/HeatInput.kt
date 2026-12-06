package io.legado.app.core.tagboard.heat

/**
 * 热度降级包输入模型：一条待定级的标签计数（纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载原始字段；标签归一、计数归冷、分档、并列排序、去重合并
 * 都在 [HeatDegrader] 内完成，本类不做任何加工。
 *
 * @param originalIndex 在原始序列中的下标；并列兜底与留痕回源都凭它定位
 * @param tag 标签名；`null` 或纯半角 / 全角空白在定级时剔入留痕、不占位
 * @param count 热度计数；≤0 视为无数据，归冷档并计入零值留痕
 */
data class HeatInput(
    val originalIndex: Int,
    val tag: String?,
    val count: Int,
)

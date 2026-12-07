package io.legado.app.core.host.linekern

/** 单个待排版字符；width 为原始宽度（纯数值），负值在 Host 侧判 Failed。 */
data class KernGlyph(val char: Char, val width: Float)

/** 单字挤压结论；squeezed=true 表示该字属于被压缩的全角标点。 */
data class KernEntry(
    val index: Int,
    val char: Char,
    val originalWidth: Float,
    val compressedWidth: Float,
    val squeezed: Boolean,
)

/** 一轮字距结论快照；savedWidth = 原始总宽 − 压缩后总宽。 */
data class KernState(
    val entries: List<KernEntry>,
    val totalOriginal: Float,
    val totalCompressed: Float,
    val savedWidth: Float,
    val nowMs: Long,
)

/** 事件封闭集合：批量计算挤压宽度 / 复位，输入收口在 LinekernHost。 */
sealed interface LinekernEvent {
    /** 按规则计算一组字符挤压后的宽度。 */
    data class Kern(val glyphs: List<KernGlyph>, val nowMs: Long) : LinekernEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : LinekernEvent
}

/** 处置标记：PLAIN 无压缩；SQUEEZED 有单字压缩；CLUSTER 三连及以上标点连排；FAILED 脏数据。 */
enum class KernMark { PLAIN, SQUEEZED, CLUSTER, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（长标点簇或压到可读下限以下）/ Empty（无字符）/ Failed（负宽度）。 */
enum class LinekernStage { Ready, Degraded, Empty, Failed }

package io.legado.app.core.host.rubyclip

/** 一轮注音裁切结论；ratio 为 0–1000 的压缩千分比，kept/dropped 为字符数。 */
data class RubyClipState(
    val ratio: Int,
    val truncated: Boolean,
    val keptChars: Int,
    val droppedChars: Int,
    val rubyWidth: Int,
    val textWidth: Int,
    val nowMs: Long,
)

/** 事件封闭集合：按注音宽与正文宽求压缩/截断 / 复位。 */
sealed interface RubyclipEvent {
    /** rubyWidth 注音总宽；textWidth 正文宽；rubyCharCount 注音字符数；rubyCharWidth 单字符宽；minRatio 可读下限千分比。 */
    data class Clip(
        val rubyWidth: Int,
        val textWidth: Int,
        val rubyCharCount: Int,
        val rubyCharWidth: Int,
        val minRatio: Int,
        val nowMs: Long,
    ) : RubyclipEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubyclipEvent
}

/** 处置标记：FIT 不压；SCALED 按比例缩；CLIPPED 截断；REJECTED/FAILED 脏数据。 */
enum class RubyClipMark { FIT, SCALED, CLIPPED, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（需压缩或截断）/ Empty（无注音字符）/ Failed（非正宽或下限越界）。 */
enum class RubyclipStage { Ready, Degraded, Empty, Failed }

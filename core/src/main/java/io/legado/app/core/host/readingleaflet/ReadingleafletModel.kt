package io.legado.app.core.host.readingleaflet

/**
 * 单页装填模型：在给定行高 / 段距 / 首行缩进下估算行数与页尾留白。纯 JVM，不引用其他 host 包。
 */

/**
 * 版式参数。
 * @property charsPerLine 满行字数，必须 > 0；[linesPerPage] 每页行数，必须 > 0。
 * @property paragraphGap 段后留白行数，必须 >= 0；[indentChars] 首行缩进字数，落在 [0, charsPerLine)。
 */
data class LeafStyle(
    val charsPerLine: Int,
    val lineHeight: Int,
    val paragraphGap: Int,
    val indentChars: Int,
    val linesPerPage: Int,
)

/**
 * 一页装填结果。
 * @property tailLines 页尾剩余空白行数；[tailRatio] 留白比例 tailLines / linesPerPage。
 */
data class LeafPage(
    val pageIndex: Int,
    val lineCount: Int,
    val filledChars: Int,
    val tailLines: Int,
    val tailRatio: Double,
)

/** 装填快照（不可变，外部只读）。 */
data class LeafletState(
    val pages: List<LeafPage>,
    val style: LeafStyle?,
)

/** 事件封闭集合：装填侧发动作，收口规则在 [ReadingleafletHost]。 */
sealed interface LeafletEvent {

    /** 应用新版式；参数越界记 INVALID，旧版式保留。 */
    data class ApplyStyle(val style: LeafStyle) : LeafletEvent

    /** 按当前版式装填段落序列；尚无版式记 INVALID。 */
    data class FillContent(val paragraphs: List<String>) : LeafletEvent

    /** 内容数据缺失，落 Failed。 */
    data class ContentMissing(val reason: String) : LeafletEvent

    /** 复位：清空页序列与版式。 */
    data object Reset : LeafletEvent
}

/** 收口标记：[PLAIN] 常规；[INVALID] 版式越界或缺版式；[DEGRADED] 有段超一页被钳制。 */
enum class LeafletMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 常规；[Degraded] 有段超页被钳制；[Empty] 零段落；[Failed] 数据缺失。 */
sealed interface LeafletStage {
    data object Ready : LeafletStage
    data object Degraded : LeafletStage
    data object Empty : LeafletStage
    data object Failed : LeafletStage
}

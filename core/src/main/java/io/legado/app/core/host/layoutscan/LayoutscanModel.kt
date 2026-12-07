package io.legado.app.core.host.layoutscan

/** 正文切块模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 段落类型：PROSE 正文；QUOTE 引文（对话引号起首）；HEADING 短标题；VERSE 缩进诗行。 */
enum class BlockKind {
    PROSE,
    QUOTE,
    HEADING,
    VERSE,
}

/**
 * 切块结果：[index] 块序号（从 0 起）；[text] 去首尾空白后的正文；
 * [kind] 段落类型；[indent] 行首缩进空格数。
 */
data class ScanBlock(
    val index: Int,
    val text: String,
    val kind: BlockKind,
    val indent: Int,
)

/**
 * 切块快照：[blocks] 已识别块序列；四类计数与 [blockCount] 对齐；
 * [configured] 表示切块阈值已定义；[degraded] 出现过超长行。
 */
data class ScanState(
    val blocks: List<ScanBlock>,
    val blockCount: Int,
    val proseCount: Int,
    val quoteCount: Int,
    val headingCount: Int,
    val verseCount: Int,
    val configured: Boolean,
    val degraded: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [LayoutscanHost]。 */
sealed interface ScanEvent {
    /** 定义标题字数上限 [headingMax] 与单行超长阈值 [maxLineLen]；任一非正落 Failed。 */
    data class Define(val headingMax: Int, val maxLineLen: Int, val nowMs: Long) : ScanEvent

    /** 喂入一行原文；空行按分隔符跳过。nowMs 仅作入参，不读系统钟。 */
    data class FeedLine(val line: String, val nowMs: Long) : ScanEvent

    /** 收口切块：无块时保持 Empty。 */
    data class Close(val nowMs: Long) : ScanEvent

    /** 复位：清空已切块（统计计数不清零）。 */
    data object Reset : ScanEvent
}

/** 本包内收口标记：PLAIN 常规；QUOTE/HEADING/VERSE/PROSE 分类结果；BLANK 空行；EMPTY 尚无块；INVALID 参数非法；OFF 阈值未定义；LONG 超长行。 */
enum class ScanMark {
    PLAIN,
    QUOTE,
    HEADING,
    VERSE,
    PROSE,
    BLANK,
    EMPTY,
    INVALID,
    OFF,
    LONG,
}

/** 宿主显式四态：Ready 常规；Degraded 出现超长行；Empty 阈值未定义或尚无块；Failed 参数非法。 */
sealed interface ScanStage {

    data object Ready : ScanStage

    data object Degraded : ScanStage

    data object Empty : ScanStage

    data object Failed : ScanStage
}
